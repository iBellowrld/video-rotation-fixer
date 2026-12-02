package app.videorotationfixer;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;

import androidx.appcompat.widget.AppCompatImageView;

final class RotationPreview extends AppCompatImageView {
    private final Matrix transform = new Matrix();
    private Bitmap frame;
    private int targetDegrees;
    private float angle;
    private ValueAnimator turn;

    RotationPreview(Context context) {
        super(context);
        setScaleType(ScaleType.MATRIX);
    }

    void show(Bitmap image, int degrees) {
        if (image == frame && degrees == targetDegrees) {
            return;
        }
        boolean newFrame = image != frame;
        cancelTurn();
        frame = image;
        targetDegrees = degrees;
        if (newFrame) {
            setImageBitmap(image);
            angle = degrees;
            updateTransform();
            if (image != null) {
                UiMotion.reveal(this, 0);
            }
            return;
        }
        if (image == null || !ValueAnimator.areAnimatorsEnabled()) {
            angle = degrees;
            updateTransform();
            return;
        }
        float destination = angle + (float) Math.IEEEremainder(degrees - angle, 360);
        turn = ValueAnimator.ofFloat(angle, destination);
        turn.setDuration(320);
        turn.setInterpolator(UiMotion.easing(this));
        turn.addUpdateListener(animation -> {
            angle = (float) animation.getAnimatedValue();
            updateTransform();
        });
        turn.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (turn == animation) {
                    angle = targetDegrees;
                    turn = null;
                    updateTransform();
                }
            }
        });
        turn.start();
    }

    private void updateTransform() {
        if (getDrawable() == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        float width = getDrawable().getIntrinsicWidth();
        float height = getDrawable().getIntrinsicHeight();
        double radians = Math.toRadians(angle);
        float cosine = (float) Math.abs(Math.cos(radians));
        float sine = (float) Math.abs(Math.sin(radians));
        float contentWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        float contentHeight = getHeight() - getPaddingTop() - getPaddingBottom();
        float scale = Math.min(contentWidth / (width * cosine + height * sine),
                contentHeight / (width * sine + height * cosine));
        transform.setTranslate(-width / 2f, -height / 2f);
        transform.postRotate(angle);
        transform.postScale(scale, scale);
        transform.postTranslate(contentWidth / 2f, contentHeight / 2f);
        setImageMatrix(transform);
    }

    private void cancelTurn() {
        if (turn != null) {
            ValueAnimator running = turn;
            turn = null;
            running.cancel();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        updateTransform();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelTurn();
        angle = targetDegrees;
        updateTransform();
        super.onDetachedFromWindow();
    }
}
