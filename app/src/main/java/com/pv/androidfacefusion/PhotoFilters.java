package com.pv.androidfacefusion;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;

/** Pure bitmap -> bitmap color filters. No Activity or UI state involved. */
public final class PhotoFilters {

    private PhotoFilters() {}

    /**
     * Returns a filtered copy of the bitmap, or the very same instance for FilterType.NORMAL.
     * Callers that recycle the result must therefore check {@code result != original}.
     */
    public static Bitmap apply(Bitmap original, FilterType type) {
        if (type == null || type == FilterType.NORMAL) {
            return original;
        }

        Bitmap result = Bitmap.createBitmap(original.getWidth(), original.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(matrixFor(type)));
        // Rect-to-rect draw: never rescaled by bitmap density
        canvas.drawBitmap(original, null, new Rect(0, 0, original.getWidth(), original.getHeight()), paint);
        return result;
    }

    private static ColorMatrix matrixFor(FilterType type) {
        ColorMatrix matrix = new ColorMatrix();

        switch (type) {
            case GRAYSCALE:
                matrix.setSaturation(0);
                break;

            case SEPIA: {
                matrix.setSaturation(0);
                ColorMatrix tint = new ColorMatrix();
                tint.setScale(1.2f, 1.0f, 0.8f, 1.0f);
                matrix.postConcat(tint);
                break;
            }

            case INVERT:
                matrix.set(new float[] {
                        -1.0f, 0, 0, 0, 255, // Red
                        0, -1.0f, 0, 0, 255, // Green
                        0, 0, -1.0f, 0, 255, // Blue
                        0, 0, 0, 1.0f, 0     // Alpha
                });
                break;

            case WARM:
                matrix.setScale(1.2f, 1.1f, 0.9f, 1.0f);
                break;

            case BLACK_AND_WHITE: {
                matrix.setSaturation(0);
                float contrast = 1.5f;
                float translate = (-.5f * contrast + .5f) * 255f;
                ColorMatrix contrastMatrix = new ColorMatrix(new float[] {
                        contrast, 0, 0, 0, translate,
                        0, contrast, 0, 0, translate,
                        0, 0, contrast, 0, translate,
                        0, 0, 0, 1, 0
                });
                matrix.postConcat(contrastMatrix);
                break;
            }

            case VINTAGE:
                matrix.setScale(0.9f, 0.8f, 0.6f, 1.0f);
                break;

            case COOL:
                matrix.setScale(0.8f, 0.9f, 1.2f, 1.0f);
                break;

            case VIVID:
                matrix.setSaturation(1.5f);
                break;

            default:
                break;
        }

        return matrix;
    }
}