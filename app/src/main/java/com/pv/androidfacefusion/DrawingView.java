package com.pv.androidfacefusion;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class DrawingView extends View {

    private Path currentPath;
    private int currentColor = Color.BLACK;
    private float currentStrokeWidth = 12f;

    public static class DrawingPath {
        public Path path;
        public int color;
        public float strokeWidth;

        public DrawingPath(Path path, int color, float strokeWidth) {
            this.path = path;
            this.color = color;
            this.strokeWidth = strokeWidth;
        }
    }

    private List<DrawingPath> paths = new ArrayList<>();
    private List<DrawingPath> undonePaths = new ArrayList<>();

    public DrawingView(Context context) {
        super(context);
    }

    public DrawingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public DrawingView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // Draw all lines that already saved on histroy
        for (DrawingPath dp : paths) {
            Paint paint = createPaint(dp.color, dp.strokeWidth);
            canvas.drawPath(dp.path, paint);
        }

        // Draw active line that drawing by current finger
        if (currentPath != null) {
            Paint paint = createPaint(currentColor, currentStrokeWidth);
            canvas.drawPath(currentPath, paint);
        }
    }

    private Paint createPaint(int color, float strokeWidth) {
        Paint paint = new Paint();
        paint.setColor(color);
        paint.setAntiAlias(true);
        paint.setStrokeWidth(strokeWidth);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        return paint;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                // Prevent parent to intercept touch while drawing
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }

                currentPath = new Path();
                currentPath.moveTo(x, y);

                undonePaths.clear();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (currentPath != null) {
                    currentPath.lineTo(x, y);
                }
                break;

            case MotionEvent.ACTION_UP:
                // Allow parent to scroll
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }

                if (currentPath != null) {
                    paths.add(new DrawingPath(currentPath, currentColor, currentStrokeWidth));
                    currentPath = null;
                }
                break;

            default:
                return false;
        }

        invalidate();
        return true;
    }

    // --- Control ---
    public void undo() {
        if (!paths.isEmpty()) {
            DrawingPath removed = paths.remove(paths.size() - 1);
            undonePaths.add(removed);
            invalidate();
        }
    }

    public void redo() {
        if (!undonePaths.isEmpty()) {
            DrawingPath restored = undonePaths.remove(undonePaths.size() - 1);
            paths.add(restored);
            invalidate();
        }
    }

    public void clearCanvas() {
        paths.clear();
        undonePaths.clear();
        currentPath = null;
        invalidate();
    }

    public void setBrushColor(int color) {
        currentColor = color;
    }

    public void setBrushSize(float size) {
        currentStrokeWidth = size;
    }

    public Bitmap getBitmap() {
        Bitmap bitmap = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE); // White background for sign
        draw(canvas);
        return bitmap;
    }
}
