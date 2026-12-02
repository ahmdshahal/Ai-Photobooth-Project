package com.pv.androidfacefusion;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import java.util.List;

/** Renders photos into one of the XML layouts (photo strip, magazine, newspaper...). */
public final class LayoutRenderer {

    private LayoutRenderer() {}

    /** Size and XML of a layout, or null when the layout has no template (LayoutType.NONE). */
    public static LayoutSpec specFor(LayoutType type) {
        switch (type) {
            case NEWSPAPER:
                return new LayoutSpec(R.layout.layout_template_newspaper, 1200, 1800);
            case MAGAZINE:
                return new LayoutSpec(R.layout.layout_template_magazine, 1200, 1800);
            case LAYOUT_A:
                return new LayoutSpec(R.layout.layout_template_a, 600, 1800);
            case LAYOUT_B:
                return new LayoutSpec(R.layout.layout_template_b, 600, 1800);
            case LAYOUT_C:
                return new LayoutSpec(R.layout.layout_template_c, 600, 1800);
            case LAYOUT_D:
                return new LayoutSpec(R.layout.layout_template_d, 600, 1800);
            case LAYOUT_E:
                return new LayoutSpec(R.layout.layout_template_e, 600, 1800);
            case LAYOUT_F:
                return new LayoutSpec(R.layout.layout_template_f, 600, 1800);
            case LAYOUT_G:
                return new LayoutSpec(R.layout.layout_template_g, 600, 1800);
             /*case LAYOUT_H:
                return new LayoutSpec(R.layout.layout_template_h, 1800, 600);
            case LAYOUT_I:
                return new LayoutSpec(R.layout.layout_template_i, 1800, 1200);
            case LAYOUT_J:
                //return new LayoutSpec(R.layout.layout_template_j, 1800, 1200);
            case LAYOUT_K:
                //return new LayoutSpec(R.layout.layout_template_k, 1800, 1200);
            case LAYOUT_L:
                //return new LayoutSpec(R.layout.layout_template_l, 1800, 1200);
            case LAYOUT_M:
                //return new LayoutSpec(R.layout.layout_template_m, 1800, 1200);
            case LAYOUT_N:
                //return new LayoutSpec(R.layout.layout_template_n, 1800, 1200);
            case LAYOUT_O:
                //return new LayoutSpec(R.layout.layout_template_o, 1200, 1800);*/
            case NONE:
            default:
                return null;
        }
    }

    /**
     * Renders the photos into the layout.
     *
     * The returned bitmap is ALWAYS a new bitmap owned by the caller: it is never one of the input
     * photos, not even for LayoutType.NONE. That makes it safe for the caller to recycle the inputs
     * (or the result) independently of each other.
     *
     * @return null when there are no photos
     */
    public static Bitmap render(Context context, List<Bitmap> photos, LayoutType type) {
        if (photos == null || photos.isEmpty()) {
            return null;
        }

        LayoutSpec spec = specFor(type);
        if (spec == null) {
            Bitmap first = photos.get(0);
            Bitmap copy = first.copy(Bitmap.Config.ARGB_8888, false);
            return copy != null ? copy : first; // only falls back to the original when out of memory
        }

        View layoutView = LayoutInflater.from(context).inflate(spec.layoutResId, null);

        for (int i = 0; i < photos.size(); i++) {
            int slotId = context.getResources()
                    .getIdentifier("photo_slot_" + (i + 1), "id", context.getPackageName());
            ImageView slotView = layoutView.findViewById(slotId);

            if (slotView != null) {
                slotView.setImageBitmap(photos.get(i));

                // Blend Multiply for Magazine and NewsPaper
                if (type == LayoutType.NEWSPAPER || type == LayoutType.MAGAZINE) {
                    Paint blendPaint = new Paint();
                    blendPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
                    slotView.setLayerType(View.LAYER_TYPE_SOFTWARE, blendPaint);
                }
            }
        }

        int width = spec.widthPx;
        int height = spec.heightPx;

        layoutView.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        );
        layoutView.layout(0, 0, width, height);

        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(Color.WHITE);
        layoutView.draw(canvas);

        return result;
    }
}