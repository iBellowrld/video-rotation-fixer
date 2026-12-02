package app.videorotationfixer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

final class CropPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final ExtraToolView controls;
    private Bitmap frame;

    CropPreview(Context context, ExtraToolView controls) {
        super(context);
        this.controls = controls;
        setContentDescription("Crop preview");
    }

    void show(Bitmap bitmap) {
        frame = bitmap;
        setVisibility(bitmap == null ? GONE : VISIBLE);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (frame == null) {
            return;
        }
        float scale = Math.min(getWidth() / (float) frame.getWidth(),
                getHeight() / (float) frame.getHeight());
        float width = frame.getWidth() * scale;
        float height = frame.getHeight() * scale;
        image.set((getWidth() - width) / 2, (getHeight() - height) / 2,
                (getWidth() + width) / 2, (getHeight() + height) / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        canvas.drawBitmap(frame, null, image, paint);
        float ratio = controls.cropRatio();
        float cropWidth = Math.min(width, height * ratio);
        float cropHeight = Math.min(height, width / ratio);
        float left = image.left + (width - cropWidth) * controls.cropPosition();
        float top = image.top + (height - cropHeight) * controls.cropPosition();
        RectF crop = new RectF(left, top, left + cropWidth, top + cropHeight);

        canvas.save();
        canvas.clipOutRect(crop);
        paint.setColor(0xa0000000);
        canvas.drawRect(image, paint);
        canvas.restore();
        paint.setColor(0xffffffff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        canvas.drawRect(crop, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || frame == null || image.isEmpty()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                getParent().requestDisallowInterceptTouchEvent(true);
                float width = image.width();
                float height = image.height();
                float ratio = controls.cropRatio();
                float travelX = width - Math.min(width, height * ratio);
                float travelY = height - Math.min(height, width / ratio);
                float fraction = travelX > 0
                        ? (event.getX() - image.centerX()) / travelX + .5f
                        : travelY > 0 ? (event.getY() - image.centerY()) / travelY + .5f : .5f;
                controls.moveCrop(Math.max(0, Math.min(1, fraction)));
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                getParent().requestDisallowInterceptTouchEvent(false);
                performClick();
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
