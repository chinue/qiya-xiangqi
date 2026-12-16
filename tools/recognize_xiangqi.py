#!/usr/bin/env python3
"""Recognize a photographed Xiangqi position and render it as a PNG."""

import argparse
import base64
import io
import json
import math
import os
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from PIL import Image, ImageDraw, ImageFont, ImageOps


PROVIDERS = {
    "autodl": ("AutoDL", "https://www.autodl.art/api/v1/chat/completions",
               "DeepSeek-V4.1-Flash-1017", "AUTODL_API_KEY"),
    "deepseek": ("DeepSeek", "https://api.deepseek.com/chat/completions",
                 "deepseek-flash", "DEEPSEEK_API_KEY"),
}
AUTODL_MODELS = {
    "MiniMax-M4": "mm",
    "hy4": None,
    "GLM-5.3": "glm",
    "Kimi-K3": "km",
    "DeepSeek-V4-Pro": "ds",
    "qwen3.7-max": "qw",
}
TEXT_ONLY_MODELS = {"GLM-5.3", "DeepSeek-V4-Pro"}
REASONING_EFFORT = {"MiniMax-M4": "low", "hy4": "no_think", "Kimi-K3": "low"}
# AutoDL market (2026-12-09): milli-yuan per million tokens.
# Columns are uncached input, cached input and output. DeepSeek lists peak rates.
AUTODL_MEMBER_RATES = {
    "DeepSeek-V4.1-Flash-1017": (1000, 20, 4000),
    "DeepSeek-V4-Pro": (6300, 210, 18900),
    "MiniMax-M4": (5000, 300, 20000),
    "hy4": (6000, 300, 18000),
    "GLM-5.3": (5600, 1400, 19600),
    "Kimi-K3": (15000, 1500, 75000),
    "qwen3.7-max": (8400, 840, 25200),
}
AUTODL_TIME_PRICED = {"DeepSeek-V4.1-Flash-1017", "DeepSeek-V4-Pro"}
BEIJING_TIME = timezone(timedelta(hours=8))
PIECE_NAMES = dict(zip("帅将仕士相象马车炮兵卒", "帥將仕士相象馬車炮兵卒"))
PIECE_ALIASES = str.maketrans("帥將馬車砲傌俥", "帅将马车炮马车")
PROMPT = """识别照片中实体中国象棋棋盘上的棋子，按以下顺序核对。

1. 先找棋盘四条外边、河界和两个九宫，再沿棋盘线定位交叉点。斜拍时同一行
   可能倾斜，格距也会随远近改变。棋子或反光会挡住线段，用相邻交叉点和延长线
   核对。依据棋子底面中心定位，避免把有厚度的棋子按顶面字的位置落点。
   保持照片方向，左到右为第1至9列，上到下为第1至10行，外边线也计入。
   河界在第5、6行之间。两个九宫都在第4至6列，分别占第1至3行和第8至10行。
   如果有数字边标，沿网格线用边标核对行列。

2. 对照其他清晰棋子，识别棋面字迹或标记的红黑颜色，留意阴影、反光和褪色。
   红方可能在照片上方或下方，用清楚的帅或将、仕或士、相或象、兵或卒确认归属，
   不根据棋子所在半场推断颜色。車和卒容易看错，車有贯穿字形的中竖和框形，
   卒有上部点横、中部两组斜笔和下部的十。留意棋子文字可能旋转，以及简繁字、
   异体字和磨损。如果颜色和字形的证据冲突，重新检查并标记疑点。

3. 用象棋规则复核候选落点。将、帅和士、仕应在各自九宫内，相、象不能过河。
   以清楚可见的帅或将等确定各方本阵。对不合规则的候选，回看实际格线和字迹。
   如果仍有冲突，写入 uncertain，说明看见的颜色、字形或候选坐标，
   不为迎合规则擅自挪动棋子或补全看不清的棋子。

只输出 JSON，格式为 {"pieces":[{"color":"red","piece":"帅","col":5,"row":1}],
"uncertain":[]}。此例仅说明格式。pieces 只列能确定颜色、字形和交叉点的棋子，
color 为 red 或 black，行列为整数，同一交叉点最多一枚棋子。
uncertain 是简短中文说明的列表，没有疑点时用空列表。
"""


def parse_args():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--provider", type=str.casefold, choices=(*PROVIDERS, "auto"),
                        default="auto",
                        help="AutoDL (default), DeepSeek, or auto (sk- selects DeepSeek); "
                             "case-insensitive provider names")
    parser.add_argument("--api-key",
                        help="provider API key (default: AUTODL_API_KEY or DEEPSEEK_API_KEY)")
    parser.add_argument("--model", type=str.casefold, default="deepseek",
                        help="DeepSeek (default Flash), MiniMax-M4 (mm), hy4, "
                             "GLM-5.3 (glm, text only), Kimi-K3 (km), "
                             "DeepSeek-V4-Pro (ds, text only), or qwen3.7-max (qw); "
                             "case-insensitive")
    parser.add_argument("--scale", type=float, default=1.0,
                        help="photo width and height multiplier (default: 1.0)")
    parser.add_argument("--max-output-tokens", type=int, default=4096,
                        help="output token limit, including reasoning (default: 4096)")
    parser.add_argument("--image", type=Path, required=True, help="input photo")
    destination = parser.add_mutually_exclusive_group()
    destination.add_argument("--output", default="", help="explicit output PNG path")
    destination.add_argument("--output-dir", default="",
                             help="directory for <input stem>-<model abbreviation>.png "
                                  "(default: input photo directory)")
    parser.add_argument("--corners", type=int, nargs=8, metavar="N",
                        help="four x y pairs for outer grid intersections, clockwise "
                             "from top-left, in original photo pixels after EXIF rotation")
    parser.add_argument("--font", type=Path, help="Chinese font file for the PNG")
    args = parser.parse_args()
    if args.provider == "auto":
        if args.api_key is None:
            keys = [os.environ.get(config[3], "").strip() for config in PROVIDERS.values()]
            available = [key for key in keys if key]
            if len(available) != 1:
                parser.error("--provider auto requires --api-key or exactly one of "
                             "AUTODL_API_KEY and DEEPSEEK_API_KEY")
            args.api_key = available[0]
        args.provider = "deepseek" if args.api_key.strip().startswith("sk-") else "autodl"
    else:
        key_var = PROVIDERS[args.provider][3]
        if args.api_key is None:
            args.api_key = os.environ.get(key_var)
        if not args.api_key or not args.api_key.strip():
            parser.error(f"provide --api-key or set {key_var}")
    if not args.api_key.strip():
        parser.error("--api-key must not be empty")
    try:
        args.model = resolve_model(args.provider, args.model)
    except ValueError as error:
        parser.error(str(error))
    if not math.isfinite(args.scale) or args.scale <= 0:
        parser.error("--scale must be a positive finite number")
    if args.max_output_tokens < 1:
        parser.error("--max-output-tokens must be a positive integer")
    if args.output:
        args.output = Path(args.output)
    else:
        default_model = PROVIDERS[args.provider][2]
        abbreviation = "ds" if args.model == default_model else AUTODL_MODELS[args.model]
        output_name = f"{args.image.stem}-{abbreviation or args.model.casefold()}.png"
        output_dir = Path(args.output_dir) if args.output_dir else args.image.parent
        args.output = output_dir / output_name
    if args.output.suffix.lower() != ".png":
        parser.error("--output must end with .png")
    if args.image.resolve() == args.output.resolve():
        parser.error("--image and --output must be different files")
    return args


def resolve_model(provider, selection):
    default_model = PROVIDERS[provider][2]
    if selection in ("deepseek", *(config[2].casefold() for config in PROVIDERS.values())):
        return default_model

    for model, alias in AUTODL_MODELS.items():
        if selection in (model.casefold(), alias):
            if model in TEXT_ONLY_MODELS:
                raise ValueError(f"{model} only accepts text; use --model DeepSeek for photos")
            if provider != "autodl":
                raise ValueError(f"{model} requires --provider AutoDL and an AutoDL API key")
            return model
    raise ValueError(f"unknown model {selection!r}; see --help for the model list")


def rectify(photo, corners):
    points = list(zip(corners[::2], corners[1::2]))
    if any(not (0 <= x < photo.width and 0 <= y < photo.height) for x, y in points):
        raise ValueError("棋盘四角坐标超出原图范围")
    # A projective transform maps a regular grid back to the photographed quadrilateral.
    (x0, y0), (x1, y1), (x2, y2), (x3, y3) = points
    dx1, dx2 = x1 - x2, x3 - x2
    dy1, dy2 = y1 - y2, y3 - y2
    dx3, dy3 = x0 - x1 + x2 - x3, y0 - y1 + y2 - y3
    determinant = dx1 * dy2 - dx2 * dy1
    turns = []
    for index, (x, y) in enumerate(points):
        next_x, next_y = points[(index + 1) % 4]
        end_x, end_y = points[(index + 2) % 4]
        turns.append((next_x - x) * (end_y - next_y) - (next_y - y) * (end_x - next_x))
    if min(turns) <= 0:
        raise ValueError("棋盘四角应从左上角开始顺时针输入，并构成凸四边形")
    g = (dx3 * dy2 - dx2 * dy3) / determinant
    h = (dx1 * dy3 - dx3 * dy1) / determinant
    horizontal = max(math.dist(points[0], points[1]), math.dist(points[2], points[3]))
    vertical = max(math.dist(points[0], points[3]), math.dist(points[1], points[2]))
    cell = max(24, round(max(horizontal / 8, vertical / 9)))
    margin = cell
    width, height = 8 * cell, 9 * cell
    a, b = (x1 - x0 + g * x1) / width, (x3 - x0 + h * x3) / height
    d, e = (y1 - y0 + g * y1) / width, (y3 - y0 + h * y3) / height
    g, h = g / width, h / height
    divisor = 1 - (g + h) * margin
    if abs(divisor) < 1e-8:
        raise ValueError("棋盘透视角度过大，无法展开")
    coefficients = (a, b, x0 - (a + b) * margin, d, e, y0 - (d + e) * margin, g, h)
    board = photo.transform((width + 2 * margin + 1, height + 2 * margin + 1),
                            Image.Transform.PERSPECTIVE,
                            tuple(value / divisor for value in coefficients),
                            Image.Resampling.BICUBIC)
    draw = ImageDraw.Draw(board)
    font = ImageFont.load_default(size=max(12, round(cell * 0.28)))

    def mark(position, number):
        x, y = position
        pad = cell * 0.15
        draw.rectangle((x - pad, y - pad, x + pad, y + pad), fill="white")
        draw.text(position, str(number), fill="black", anchor="mm", font=font)

    for col in range(9):
        x = margin + col * cell
        mark((x, margin / 3), col + 1)
        mark((x, board.height - margin / 3), col + 1)
    for row in range(10):
        y = margin + row * cell
        mark((margin / 3, y), row + 1)
        mark((board.width - margin / 3, y), row + 1)
    return board


def encode_photo(path, scale, corners):
    with Image.open(path) as original:
        photo = ImageOps.exif_transpose(original).convert("RGB")
    if corners:
        photo = rectify(photo, corners)
    dimensions = tuple(max(1, round(length * scale)) for length in photo.size)
    if photo.size != dimensions:
        photo = photo.resize(dimensions, Image.Resampling.LANCZOS)
    with io.BytesIO() as data:
        photo.save(data, format="JPEG", quality=90)
        return "data:image/jpeg;base64," + base64.b64encode(data.getvalue()).decode("ascii")


def print_usage(usage, provider, model, requested_at):
    if not usage:
        print("Token 用量与费用估算：接口未返回用量")
        return

    input_tokens = usage.get("prompt_tokens", usage.get("input_tokens"))
    output_tokens = usage.get("completion_tokens", usage.get("output_tokens"))
    total = usage.get("total_tokens")
    if input_tokens is None or output_tokens is None:
        print(f"Token 用量：输入 {input_tokens}，输出 {output_tokens}，合计 {total}")
        print("费用估算：接口未返回完整的输入和输出用量")
        return

    details = usage.get("prompt_tokens_details") or usage.get("input_tokens_details") or {}
    cached = details.get("cached_tokens")
    if cached is None:
        cached = usage.get("prompt_cache_hit_tokens")
    cache_note = f"缓存命中 {cached}" if cached is not None else "未报告缓存命中量"
    if total is None:
        total = input_tokens + output_tokens
    output_details = usage.get("completion_tokens_details") or usage.get("output_tokens_details") or {}
    reasoning_tokens = output_details.get("reasoning_tokens")
    reasoning_note = f"（推理 {reasoning_tokens}）" if reasoning_tokens is not None else ""
    print(f"Token 用量：输入 {input_tokens}（{cache_note}），"
          f"输出 {output_tokens}{reasoning_note}，合计 {total}")

    market_model = PROVIDERS["autodl"][2] if model == "deepseek-flash" else model
    rates = AUTODL_MEMBER_RATES.get(market_model)
    if rates is None:
        print(f"费用估算：暂无 {market_model} 的 AutoDL 会员价")
        return
    price_label = "AutoDL 会员价" if provider == "autodl" else "按 AutoDL 会员价对照"
    divisor = 1_000_000_000
    if market_model in AUTODL_TIME_PRICED:
        beijing_time = requested_at.astimezone(BEIJING_TIME)
        peak = beijing_time.weekday() < 5 and (9 <= beijing_time.hour < 12 or 14 <= beijing_time.hour < 18)
        price_label += " · 高峰" if peak else " · 空闲"
        if not peak:
            divisor *= 2
    if cached is None:
        price_label += " · 按无缓存估算"
        cached = 0

    input_rate, cached_rate, output_rate = rates
    input_cost = (input_tokens - cached) * input_rate + cached * cached_rate
    output_cost = output_tokens * output_rate
    print(f"费用估算（{price_label}）：输入 ¥{input_cost / divisor:.9f}，"
          f"输出 ¥{output_cost / divisor:.9f}，合计 ¥{(input_cost + output_cost) / divisor:.9f}")


def recognize(api_key, image_url, provider="autodl", model=None, max_output_tokens=4096):
    name, endpoint, default_model, _ = PROVIDERS[provider]
    model = model or default_model
    payload = {
        "model": model,
        "stream": False,
        "max_tokens": max_output_tokens,
        "messages": [{"role": "user", "content": [
            {"type": "text", "text": PROMPT},
            {"type": "image_url", "image_url": {"url": image_url}},
        ]}],
    }
    if model == default_model:
        payload["thinking"] = {"type": "disabled"}
    elif model in REASONING_EFFORT:
        payload["reasoning_effort"] = REASONING_EFFORT[model]
    request = Request(
        endpoint, data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
    )
    requested_at = datetime.now(timezone.utc)
    try:
        with urlopen(request, timeout=180) as response:
            result = json.load(response)
    except HTTPError as error:
        raise ValueError(f"{name} 的 {model} 请求失败（HTTP {error.code}）") from error
    except (URLError, TimeoutError) as error:
        reason = error.reason if isinstance(error, URLError) else "超时"
        raise ValueError(f"无法完成 {name} 请求（{reason}）") from error

    try:
        print_usage(result.get("usage") if isinstance(result, dict) else None, provider, model, requested_at)
        request_id = result.get("id")
        if request_id:
            print(f"请求 ID：{request_id}")
        choice = result["choices"][0]
        finish_reason = choice.get("finish_reason")
        if finish_reason == "length":
            raise ValueError(f"{model} 达到 {max_output_tokens} 个输出 token 的上限，"
                             "未完整返回棋盘坐标。输出量包含推理 token")
        if finish_reason != "stop":
            raise ValueError(f"{model} 未完成棋盘识别（finish_reason={finish_reason}）")
        content = choice["message"]["content"].strip()
        fenced = re.fullmatch(r"```(?:json)?\s*(.*?)\s*```", content, re.DOTALL | re.IGNORECASE)
        position = json.loads(fenced.group(1) if fenced else content)
        raw_pieces, uncertain = position["pieces"], position["uncertain"]
        if not isinstance(raw_pieces, list) or not isinstance(uncertain, list):
            raise TypeError
        pieces = {}
        for item in raw_pieces:
            color, piece = item["color"], item["piece"].translate(PIECE_ALIASES)
            col, row = item["col"], item["row"]
            valid = (color in ("red", "black") and piece in PIECE_NAMES
                     and type(col) is int and 1 <= col <= 9
                     and type(row) is int and 1 <= row <= 10)
            if not valid or (col, row) in pieces:
                raise ValueError("模型返回了无效的棋子、越界坐标或重复落点")
            pieces[col, row] = color, PIECE_NAMES[piece]
        if not pieces:
            raise ValueError("模型没有识别到可绘制的棋子")
    except (AttributeError, IndexError, KeyError, TypeError, json.JSONDecodeError) as error:
        raise ValueError(f"无法解析 {name} 返回的棋子坐标") from error
    return pieces, uncertain


def chinese_font(path, size):
    candidates = [path] if path else [
        Path(os.environ.get("WINDIR", "C:/Windows")) / "Fonts/msjh.ttc",
        Path("/System/Library/Fonts/PingFang.ttc"),
        Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"),
    ]
    for candidate in candidates:
        if candidate.is_file():
            return ImageFont.truetype(str(candidate), size)
    raise ValueError("找不到中文字体，请用 --font 指定支持中文的字体文件")


def render_board(pieces, font, output):
    cell, margin = 80, 62
    left = top = margin
    right, bottom = left + 8 * cell, top + 9 * cell
    image = Image.new("RGB", (right + margin, bottom + margin), "#f5d9a6")
    draw = ImageDraw.Draw(image)
    line = "#734826"
    for row in range(10):
        y = top + row * cell
        draw.line((left, y, right, y), fill=line, width=3)
    for col in range(9):
        x = left + col * cell
        if col in (0, 8):
            draw.line((x, top, x, bottom), fill=line, width=3)
        else:
            draw.line((x, top, x, top + 4 * cell), fill=line, width=3)
            draw.line((x, top + 5 * cell, x, bottom), fill=line, width=3)
    for y in (top, top + 7 * cell):
        a, b = left + 3 * cell, left + 5 * cell
        draw.line((a, y, b, y + 2 * cell), fill=line, width=3)
        draw.line((b, y, a, y + 2 * cell), fill=line, width=3)
    for x, label in ((left + 2 * cell, "楚河"), (left + 6 * cell, "漢界")):
        draw.text((x, top + 4.5 * cell), label, font=font, fill=line, anchor="mm")

    radius = 33
    for (col, row), (color, label) in pieces.items():
        x, y = left + (col - 1) * cell, top + (row - 1) * cell
        ink = "#a52121" if color == "red" else "#24211c"
        draw.ellipse((x - radius, y - radius, x + radius, y + radius),
                     fill="#fff3d7", outline=ink, width=3)
        draw.text((x, y), label, font=font, fill=ink, anchor="mm")
    output.parent.mkdir(parents=True, exist_ok=True)
    image.save(output, format="PNG")


def main():
    args = parse_args()
    try:
        font = chinese_font(args.font, 38)
        image_url = encode_photo(args.image, args.scale, args.corners)
        pieces, uncertain = recognize(args.api_key.strip(), image_url, args.provider, args.model,
                                      args.max_output_tokens)
        render_board(pieces, font, args.output)
    except (OSError, ValueError, OverflowError) as error:
        print(f"识别失败：{error}", file=sys.stderr)
        return 1

    print(f"已绘制 {len(pieces)} 枚棋子，保留照片方向：{args.output}")
    for note in uncertain:
        print(f"待核对：{note}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
