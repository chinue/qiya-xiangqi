package org.qiya.qiya_xiangqi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import java.util.List;

final class ChessBoard extends ViewGroup {
    static final int PIECE_SURFACE = 0xfffff6dc;

    interface Input {
        void tap(int cell);
        void drag(int from, int to);
    }

    private final Input input;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowHead = new Path();
    private final RectF noticeBounds = new RectF();
    private final int touchSlop;
    private final int maxWidth;
    private final int preferredGutter;
    private final boolean[] targets = new boolean[Xiangqi.CELLS];
    private Xiangqi.Position position;
    private boolean playable;
    private boolean editing;
    private boolean flipped;
    private int selected = -1;
    private int lastFrom = -1;
    private int lastTo = -1;
    private int checked = -1;
    private int guideFrom = -1;
    private int guideTo = -1;
    private boolean trainingStar;
    private int adviceFrom = -1;
    private int adviceTo = -1;
    private Bitmap checkNotice;
    private Bitmap mateNotice;
    private Bitmap tacticNotice;
    private Bitmap captureNotice;
    private boolean captureAlongsideCheck;
    private long captureUntil;
    private long noticeUntil;
    private int cellSize;
    private int gutter;
    private int dragFrom = -1;
    private int dragTo = -1;
    private int pointer = -1;
    private float downX;
    private float downY;
    private boolean dragging;

    ChessBoard(Context context, Input input) {
        super(context);
        this.input = input;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        maxWidth = (int) (500 * getResources().getDisplayMetrics().density);
        preferredGutter = Math.round(14 * getResources().getDisplayMetrics().density);
        setWillNotDraw(false);
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            final int cell = at;
            View square = new View(context);
            square.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            square.setOnClickListener(view -> input.tap(cell));
            addView(square);
        }
    }

    void show(Xiangqi.Position position, int selected, int lastFrom, int lastTo,
            boolean playable) {
        boolean changedPosition = this.position != position || this.lastFrom != lastFrom || this.lastTo != lastTo;
        if (editing || changedPosition || lastFrom < 0) captureUntil = 0;
        this.position = position;
        this.selected = selected;
        this.lastFrom = lastFrom;
        this.lastTo = lastTo;
        this.playable = playable;
        checked = position.inCheck(position.redTurn) ? position.king(position.redTurn) : -1;
        if (editing) {
            tacticNotice = null;
        } else if (changedPosition) {
            boolean terminal = !position.hasLegalMove();
            if (terminal || (lastFrom >= 0 && checked >= 0)) {
                tacticNotice = noticeImage(terminal);
                long duration = terminal ? 2100 : 1500;
                noticeUntil = SystemClock.uptimeMillis() + duration;
                postInvalidateDelayed(duration);
            } else {
                tacticNotice = null;
            }
        }
        List<Integer> legal = playable && !editing ? position.destinations(selected) : java.util.Collections.emptyList();
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = position.at(at);
            targets[at] = legal.contains(at);
            View cell = getChildAt(at);
            String prefix = piece == 0 ? "" : VoiceCopy.namedPiece(piece) + "，";
            String guide = at == adviceTo ? "，建议落点" : at == adviceFrom ? "，建议棋子" :
                    at == guideTo ? "，目标" : at == guideFrom ? "，练习棋子" : "";
            cell.setContentDescription(prefix + "第" + (at % Xiangqi.WIDTH + 1) + "列第" +
                    (at / Xiangqi.WIDTH + 1) + "行" + guide);
            cell.setSelected(at == selected);
            cell.setEnabled(playable);
        }
        invalidate();
    }

    private Bitmap noticeImage(boolean mate) {
        if (mate) {
            if (mateNotice == null) mateNotice = BitmapFactory.decodeResource(getResources(), R.drawable.board_mate);
            return mateNotice;
        }
        if (checkNotice == null) checkNotice = BitmapFactory.decodeResource(getResources(), R.drawable.board_check);
        return checkNotice;
    }

    void showCapture(boolean alongsideCheck) {
        if (tacticNotice != null && tacticNotice == mateNotice) return;
        if (captureNotice == null) captureNotice = BitmapFactory.decodeResource(getResources(), R.drawable.board_capture);
        long duration = 650;
        long now = SystemClock.uptimeMillis();
        captureUntil = now + duration;
        captureAlongsideCheck = alongsideCheck;
        if (!alongsideCheck && tacticNotice != null && noticeUntil > now) {
            noticeUntil += duration;
            postInvalidateDelayed(noticeUntil - now);
        }
        invalidate();
        postInvalidateDelayed(duration);
    }

    void clearTacticNotice() {
        tacticNotice = null;
        captureUntil = 0;
    }

    void guide(int from, int to) {
        guideFrom = from;
        guideTo = to;
    }

    void emphasizeTrainingStar() { trainingStar = true; }

    void suggest(int from, int to) {
        adviceFrom = from;
        adviceTo = to;
    }

    void setFlipped(boolean flipped) {
        if (this.flipped != flipped) {
            this.flipped = flipped;
            requestLayout();
        }
    }

    private int oriented(int cell) { return flipped ? Xiangqi.CELLS - 1 - cell : cell; }

    void enableEditing() { editing = true; }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = Math.min(maxWidth, MeasureSpec.getSize(widthMeasureSpec));
        gutter = Math.min(preferredGutter, Math.max(0, (available - Xiangqi.WIDTH) / 2));
        cellSize = (available - 2 * gutter) / Xiangqi.WIDTH;
        int childSize = MeasureSpec.makeMeasureSpec(cellSize, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(childSize, childSize);
        setMeasuredDimension(cellSize * Xiangqi.WIDTH + 2 * gutter, cellSize * Xiangqi.HEIGHT + 2 * gutter);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        for (int i = 0; i < getChildCount(); i++) {
            int display = oriented(i);
            int x = gutter + (display % Xiangqi.WIDTH) * cellSize;
            int y = gutter + (display / Xiangqi.WIDTH) * cellSize;
            getChildAt(i).layout(x, y, x + cellSize, y + cellSize);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = cellSize * .4f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffebcf9e);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
        paint.setColor(0xfff4d9a7);
        canvas.drawRect(gutter, gutter, getWidth() - gutter, getHeight() - gutter, paint);
        paint.setColor(0xff8b643b);
        paint.setStrokeWidth(Math.max(1f, cellSize * .025f));
        for (int rank = 0; rank < Xiangqi.HEIGHT; rank++) line(canvas, 0, rank, 8, rank);
        line(canvas, 0, 0, 0, 9);
        line(canvas, 8, 0, 8, 9);
        for (int file = 1; file < 8; file++) {
            line(canvas, file, 0, file, 4);
            line(canvas, file, 5, file, 9);
        }
        line(canvas, 3, 0, 5, 2);
        line(canvas, 5, 0, 3, 2);
        line(canvas, 3, 7, 5, 9);
        line(canvas, 5, 7, 3, 9);
        text(canvas, "楚 河", center(2), gutter + cellSize * 5f, .36f);
        text(canvas, "汉 界", center(6), gutter + cellSize * 5f, .36f);
        drawCoordinates(canvas);
        if (position == null) return;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            drawCell(canvas, at, position.at(at), radius);
        }
        if (lastFrom >= 0 && lastTo >= 0) {
            int color = position.at(lastTo) != 0 && Xiangqi.isRed(position.at(lastTo))
                    ? 0x90a7372a : 0x902f5288;
            drawArrow(canvas, lastFrom, lastTo, color, false);
        }
        if (guideFrom >= 0) {
            paint.setColor(0xff287455);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, cellSize * .055f));
            canvas.drawCircle(x(guideFrom), y(guideFrom), radius * 1.12f, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        if (guideTo >= 0) {
            boolean occupied = position.at(guideTo) != 0;
            float offset = occupied ? cellSize * .29f : 0;
            paint.setColor(trainingStar ? 0xffbc2024 : 0xff285c47);
            drawText(canvas, paint, "★", x(guideTo) + offset, y(guideTo) - offset,
                    cellSize * (occupied ? .31f : .43f) * (trainingStar ? 3f : 1f));
        }
        if (adviceFrom >= 0 && adviceTo >= 0) drawArrow(canvas, adviceFrom, adviceTo, 0xff176a4d, true);
        long now = SystemClock.uptimeMillis();
        boolean capture = now < captureUntil;
        Bitmap tactic = now < noticeUntil ? tacticNotice : null;
        float centerY = getHeight() / 2f;
        if (capture && captureAlongsideCheck && tactic != null) {
            float captureY = centerY + (noticeHeight(tactic, .56f) + noticeHeight(captureNotice, .28f)) / 2;
            drawNotice(canvas, tactic, .56f, centerY);
            drawNotice(canvas, captureNotice, .28f, captureY);
        } else if (capture) {
            drawNotice(canvas, captureNotice, .28f, centerY);
        } else if (tactic != null) {
            drawNotice(canvas, tactic, .56f, centerY);
        }
    }

    private float noticeHeight(Bitmap notice, float widthFraction) {
        return getWidth() * widthFraction * notice.getHeight() / notice.getWidth();
    }

    private void drawNotice(Canvas canvas, Bitmap notice, float widthFraction, float centerY) {
        float width = getWidth() * widthFraction;
        float height = noticeHeight(notice, widthFraction);
        float left = (getWidth() - width) / 2;
        float top = centerY - height / 2;
        noticeBounds.set(left, top, left + width, top + height);
        paint.setColor(0xffffffff);
        paint.setFilterBitmap(true);
        canvas.drawBitmap(notice, null, noticeBounds, paint);
    }

    private void drawCoordinates(Canvas canvas) {
        if (gutter == 0) return;
        float size = gutter * .76f;
        float middle = gutter / 2f;
        for (int displayed = 0; displayed < Xiangqi.WIDTH; displayed++) {
            int file = flipped ? Xiangqi.WIDTH - 1 - displayed : displayed;
            paint.setColor(pieceInk(flipped ? 'P' : 'p'));
            drawText(canvas, paint, MoveNotation.fileLabel(file, flipped), center(displayed), middle, size);
            paint.setColor(pieceInk(flipped ? 'p' : 'P'));
            drawText(canvas, paint, MoveNotation.fileLabel(file, !flipped), center(displayed),
                    getHeight() - middle, size);
        }
        paint.setColor(0xff644d32);
        for (int displayed = 0; displayed < Xiangqi.HEIGHT; displayed++) {
            String rank = Integer.toString(flipped ? Xiangqi.HEIGHT - displayed : displayed + 1);
            drawText(canvas, paint, rank, middle, center(displayed), size);
            drawText(canvas, paint, rank, getWidth() - middle, center(displayed), size);
        }
    }

    private void drawCell(Canvas canvas, int at, char piece, float radius) {
        float x = x(at);
        float y = y(at);
        boolean moved = at == lastFrom || at == lastTo;
        boolean active = at == selected || (dragging && (at == dragFrom || at == dragTo));
        if (piece == 0) {
            if (moved || active || targets[at]) {
                paint.setColor(targets[at] ? 0xff287455 : 0x66759c72);
                canvas.drawCircle(x, y, targets[at] ? radius * .3f : radius * .8f, paint);
            }
            return;
        }
        int outline = at == checked ? 0xffa7602f : active || targets[at] ? 0xff287455 : pieceInk(piece);
        drawPiece(canvas, paint, piece, x, y, radius,
                moved || active ? 0xffffedbd : PIECE_SURFACE, outline,
                Math.max(1f, cellSize * (active || at == checked ? .065f : .03f)));
    }

    private void drawArrow(Canvas canvas, int from, int to, int color, boolean boxed) {
        float fromX = x(from), fromY = y(from);
        float toX = x(to), toY = y(to);
        float dx = toX - fromX, dy = toY - fromY;
        float length = (float) Math.hypot(dx, dy);
        if (length == 0) return;
        float nx = dx / length, ny = dy / length;
        float box = cellSize * .45f;
        float inset = position.at(to) == 0 ? 0 : cellSize * (boxed ? .17f : .30f);
        float tipX = toX - nx * inset, tipY = toY - ny * inset;
        float head = cellSize * .24f;
        float baseX = tipX - nx * head, baseY = tipY - ny * head;
        float half = head * .55f;
        float start = boxed ? box / Math.max(Math.abs(nx), Math.abs(ny)) : cellSize * .13f;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2, cellSize * (boxed ? .064f : .083f)));
        if (boxed) {
            canvas.drawRoundRect(fromX - box, fromY - box, fromX + box, fromY + box,
                    cellSize * .12f, cellSize * .12f, paint);
        }
        canvas.drawLine(fromX + nx * start, fromY + ny * start, baseX, baseY, paint);
        paint.setStyle(Paint.Style.FILL);
        arrowHead.reset();
        arrowHead.moveTo(tipX, tipY);
        arrowHead.lineTo(baseX - ny * half, baseY + nx * half);
        arrowHead.lineTo(baseX + ny * half, baseY - nx * half);
        arrowHead.close();
        canvas.drawPath(arrowHead, paint);
    }

    static int pieceInk(char piece) {
        return Xiangqi.isRed(piece) ? 0xffa7372a : 0xff293833;
    }

    static void drawPiece(Canvas canvas, Paint paint, char piece, float x, float y, float radius,
            int surface, int outline, float strokeWidth) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(surface);
        canvas.drawCircle(x, y, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidth);
        paint.setColor(outline);
        canvas.drawCircle(x, y, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pieceInk(piece));
        drawText(canvas, paint, VoiceCopy.piece(piece), x, y, radius * 1.275f);
    }

    private float center(int cell) { return gutter + (cell + .5f) * cellSize; }
    private float x(int at) { return center(oriented(at) % Xiangqi.WIDTH); }
    private float y(int at) { return center(oriented(at) / Xiangqi.WIDTH); }

    private void line(Canvas canvas, int x, int y, int toX, int toY) {
        canvas.drawLine(center(x), center(y), center(toX), center(toY), paint);
    }

    private void text(Canvas canvas, String label, float x, float y, float proportion) {
        drawText(canvas, paint, label, x, y, cellSize * proportion);
    }

    private static void drawText(Canvas canvas, Paint paint, String label, float x, float y, float size) {
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        canvas.drawText(label, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    int hit(float x, float y) {
        if (x < gutter || y < gutter || x >= getWidth() - gutter || y >= getHeight() - gutter ||
                cellSize == 0) return -1;
        return oriented(Xiangqi.cell((int) ((x - gutter) / cellSize), (int) ((y - gutter) / cellSize)));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                clearDrag();
                downX = event.getX();
                downY = event.getY();
                int source = hit(downX, downY);
                if (playable && (editing ? source >= 0 && position.at(source) != 0 : position.canSelect(source))) {
                    pointer = event.getPointerId(0);
                    dragFrom = source;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(pointer);
                if (index >= 0 && Math.hypot(event.getX(index) - downX, event.getY(index) - downY) > touchSlop) {
                    dragging = true;
                    dragTo = hit(event.getX(index), event.getY(index));
                    invalidate();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                clearDrag();
                return false;
            default:
                return false;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        int index = event.findPointerIndex(pointer);
        int target = index < 0 ? -1 : hit(event.getX(index), event.getY(index));
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                dragTo = target;
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
                int source = dragFrom;
                clearDrag();
                if (target >= 0 && target != source) input.drag(source, target);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointer) clearDrag();
                break;
            case MotionEvent.ACTION_CANCEL:
                clearDrag();
                break;
            default:
                break;
        }
        return true;
    }

    private void clearDrag() {
        if (dragging) invalidate();
        if (dragFrom >= 0) getParent().requestDisallowInterceptTouchEvent(false);
        dragging = false;
        dragFrom = dragTo = pointer = -1;
    }
}
