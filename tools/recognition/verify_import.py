"""Exercise the installed Chinese release from its home screen via adb."""
import re
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

APP = "org.qiya.qiya_xiangqi"
FIXTURES = Path(__file__).with_name("fixtures")


def adb(*args):
    return subprocess.check_output(["adb", "-s", sys.argv[1], *args], timeout=20)


def wait_for(label, picker=False):
    for _ in range(5):
        data = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if b"<?xml" not in data or b"</hierarchy>" not in data:
            continue
        root = ET.fromstring(data[data.index(b"<?xml"):data.index(b"</hierarchy>") + 12])
        nodes = {}
        for n in root.iter("node"):
            package = n.get("package", "")
            if (package.endswith(".documentsui") if picker else package == APP):
                name = n.get("text") or n.get("content-desc") or ""
                nodes[name] = n
        for name in nodes:
            if name == label or (picker and label in name):
                return nodes[name], nodes
        time.sleep(.3)
    raise RuntimeError("Missing UI element " + label)


def tap(label, picker=False):
    node, _ = wait_for(label, picker)
    a, b, c, d = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((a+c)//2), str((b+d)//2))
    time.sleep(.45)


def check(message):
    _, labels = wait_for(message)
    cells = {}
    for label in labels:
        match = re.fullmatch(r"(?:(紅.|黑.)，)?第(\d+)列第(\d+)行", label)
        if match:
            piece, x, y = match.groups()
            cells[int(x), int(y)] = piece
    expected = {(x, y): None for x in range(1, 10) for y in range(1, 11)}
    expected.update({(4, 1): "黑將", (2, 3): "黑炮", (7, 3): "黑馬",
                     (5, 8): "紅相", (8, 8): "紅炮", (5, 10): "紅帥"})
    if cells != expected or "黑方先走" not in labels:
        raise RuntimeError(f"Board or turn mismatch ({len(cells)} cells): "
                           f"{[(p, v) for p, v in cells.items() if v != expected.get(p)]}")
    print(message, "OK", flush=True)


def scan(path):
    adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
        "-d", "file://" + path)


def main():
    tap("摆谱")
    tap("紅方先走")
    for fixture, message in [("valid.png", "请核对棋子和先手。"),
                             ("invalid.png", "识别失败，请拍全棋盘和将帅。"),
                             (None, "黑方先走")]:
        stem = "qy" + uuid.uuid4().hex[:10]
        path = "/sdcard/Download/" + stem + ".png"
        if fixture:
            adb("shell", "test", "!", "-e", path)
        try:
            if fixture:
                adb("push", str(FIXTURES / fixture), path)
                scan(path)
            tap("拍照或导入图片识别棋谱")
            tap("导入图片")
            if fixture:
                tap(stem, picker=True)
            else:
                wait_for("", picker=True)
                adb("shell", "input", "keyevent", "KEYCODE_BACK")
                time.sleep(.5)
            check(message)
        finally:
            if fixture:
                adb("shell", "rm", "-f", path)
                scan(path)
    tap("返回")


if __name__ == "__main__":
    main()
