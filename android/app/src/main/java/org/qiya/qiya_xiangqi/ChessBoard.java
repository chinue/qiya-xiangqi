package org.qiya.qiya_xiangqi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import java.util.List;

final class ChessBoard extends ViewGroup {
    interface Input {
        void tap(int cell);
        void drag(int from, int to);
    }

    private final Input input;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int touchSlop;
    private final int maxWidth;
    private final boolean[] targets = new boolean[Xiangqi.CELLS];
    private Xiangqi.Position position;
    private boolean playable;
    private int selected = -1;
    private int preview = -1;
    private int lastFrom = -1;
    private int lastTo = -1;
    private int checked = -1;
    private int cellSize;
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
        setWillNotDraw(false);
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            final int cell = at;
            View square = new View(context);
            square.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            square.setOnClickListener(view -> input.tap(cell));
            addView(square);
        }
    }

    void show(Xiangqi.Position position, int selected, int preview, int lastFrom, int lastTo,
            boolean playable) {
        this.position = position;
        this.selected = selected;
        this.preview = preview;
        this.lastFrom = lastFrom;
        this.lastTo = lastTo;
        this.playable = playable;
        checked = position.inCheck(position.redTurn) ? position.king(position.redTurn) : -1;
        List<Integer> legal = playable ? position.destinations(selected) : java.util.Collections.emptyList();
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = shownPiece(at);
            targets[at] = legal.contains(at);
            View cell = getChildAt(at);
            String prefix = piece == 0 ? "" : VoiceCopy.namedPiece(piece) + "，";
            cell.setContentDescription(prefix + "第" + (at % Xiangqi.WIDTH + 1) + "列第" +
                    (at / Xiangqi.WIDTH + 1) + "行");
            cell.setSelected(at == selected || at == preview);
            cell.setEnabled(playable);
        }
        invalidate();
    }

    private char shownPiece(int at) {
        if (preview >= 0) {
            if (at == selected) return 0;
            if (at == preview) return position.at(selected);
        }
        return position.at(at);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        cellSize = Math.min(maxWidth, MeasureSpec.getSize(widthMeasureSpec)) / Xiangqi.WIDTH;
        int childSize = MeasureSpec.makeMeasureSpec(cellSize, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(childSize, childSize);
        setMeasuredDimension(cellSize * Xiangqi.WIDTH, cellSize * Xiangqi.HEIGHT);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        for (int i = 0; i < getChildCount(); i++) {
            int x = (i % Xiangqi.WIDTH) * cellSize;
            int y = (i / Xiangqi.WIDTH) * cellSize;
            getChildAt(i).layout(x, y, x + cellSize, y + cellSize);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = cellSize * .4f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xfff4d9a7);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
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
        text(canvas, "楚 河", cellSize * 2.5f, cellSize * 5f, .36f);
        text(canvas, "汉 界", cellSize * 6.5f, cellSize * 5f, .36f);
        if (position == null) return;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            drawCell(canvas, at, shownPiece(at), radius);
        }
    }

    private void drawCell(Canvas canvas, int at, char piece, float radius) {
        float x = center(at % Xiangqi.WIDTH);
        float y = center(at / Xiangqi.WIDTH);
        boolean moved = at == lastFrom || at == lastTo;
        boolean active = at == selected || at == preview || (dragging && (at == dragFrom || at == dragTo));
        if (piece == 0) {
            if (moved || active || targets[at]) {
                paint.setColor(targets[at] ? 0xff287455 : 0x66759c72);
                canvas.drawCircle(x, y, targets[at] ? radius * .3f : radius * .8f, paint);
            }
            return;
        }
        int ink = Xiangqi.isRed(piece) ? 0xffa7372a : 0xff293833;
        paint.setColor(moved || active ? 0xffffedbd : 0xfffff6dc);
        canvas.drawCircle(x, y, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, cellSize * (active || at == checked ? .065f : .03f)));
        paint.setColor(at == checked ? 0xffa7602f : active || targets[at] ? 0xff287455 : ink);
        canvas.drawCircle(x, y, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ink);
        text(canvas, VoiceCopy.piece(piece), x, y, .51f);
    }

    private float center(int cell) { return (cell + .5f) * cellSize; }

    private void line(Canvas canvas, int x, int y, int toX, int toY) {
        canvas.drawLine(center(x), center(y), center(toX), center(toY), paint);
    }

    private void text(Canvas canvas, String label, float x, float y, float proportion) {
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(cellSize * proportion);
        canvas.drawText(label, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    private int hit(float x, float y) {
        if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight() || cellSize == 0) return -1;
        return Xiangqi.cell((int) (x / cellSize), (int) (y / cellSize));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                clearDrag();
                downX = event.getX();
                downY = event.getY();
                int source = hit(downX, downY);
                if (playable && position.canSelect(source)) {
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
