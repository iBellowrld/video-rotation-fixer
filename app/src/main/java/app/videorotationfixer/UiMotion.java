package app.videorotationfixer;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.StateSet;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.view.animation.OvershootInterpolator;

import com.google.android.material.motion.MotionUtils;

final class UiMotion {
    private UiMotion() {}

    static void press(View view) {
        press(view, 1);
    }

    static void press(View view, int liftDp) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        StateListAnimator states = new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed},
                pressAnimation(view, true, liftDp));
        states.addState(StateSet.WILD_CARD, pressAnimation(view, false, liftDp));
        view.setStateListAnimator(states);
    }

    static void reveal(View view, float travel) {
        reveal(view, travel, 0);
    }

    private static void reveal(View view, float travel, long delay) {
        view.animate().cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(travel);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delay)
                .setDuration(duration(view, com.google.android.material.R.attr.motionDurationMedium2, 300))
                .setInterpolator(easing(view))
                .start();
    }

    static void enter(ViewGroup content) {
        content.post(() -> {
            if (!content.isAttachedToWindow()) {
                return;
            }
            int order = 0;
            for (int index = 0; index < content.getChildCount(); index++) {
                View child = content.getChildAt(index);
                if (child.getVisibility() == View.VISIBLE) {
                    reveal(child, dp(child, 16), Math.min(order++ * 40L, 180));
                }
            }
        });
    }

    static void accent(View view) {
        view.post(() -> {
            if (!view.isAttachedToWindow() || !ValueAnimator.areAnimatorsEnabled()) {
                return;
            }
            ObjectAnimator animation = ObjectAnimator.ofPropertyValuesHolder(view,
                    PropertyValuesHolder.ofFloat(View.ROTATION, -25f, 0f),
                    PropertyValuesHolder.ofFloat(View.SCALE_X, .75f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, .75f, 1f));
            animation.setDuration(420);
            animation.setInterpolator(new OvershootInterpolator(.8f));
            animation.start();
        });
    }

    static void selected(View view) {
        if (!view.isLaidOut()) {
            return;
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (ValueAnimator.areAnimatorsEnabled()) {
            ObjectAnimator animation = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y,
                    0f, -dp(view, 2), 0f);
            animation.setDuration(200);
            animation.setInterpolator(easing(view));
            animation.start();
        }
    }

    static void layout(ViewGroup content) {
        if (content.isLaidOut() && ValueAnimator.areAnimatorsEnabled()) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(180);
            transition.setInterpolator(easing(content));
            TransitionManager.beginDelayedTransition(content, transition);
        }
    }

    static void lift(View view, boolean raised) {
        view.animate().cancel();
        float height = raised ? dp(view, 2) : 0f;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            view.setTranslationZ(height);
            return;
        }
        view.animate().translationZ(height).setStartDelay(0).setDuration(180)
                .setInterpolator(easing(view)).start();
    }

    private static ObjectAnimator pressAnimation(View view, boolean pressed, int liftDp) {
        float size = pressed ? .965f : 1f;
        ObjectAnimator animation = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.SCALE_X, size),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, size),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Z, pressed ? dp(view, liftDp) : 0f));
        animation.setDuration(pressed ? 100 : 260);
        animation.setInterpolator(pressed ? easing(view) : new OvershootInterpolator(.8f));
        return animation;
    }

    private static float dp(View view, int value) {
        return value * view.getResources().getDisplayMetrics().density;
    }

    private static int duration(View view, int attr, int fallback) {
        return MotionUtils.resolveThemeDuration(view.getContext(), attr, fallback);
    }

    static android.animation.TimeInterpolator easing(View view) {
        return MotionUtils.resolveThemeInterpolator(view.getContext(),
                com.google.android.material.R.attr.motionEasingStandardInterpolator,
                AnimationUtils.loadInterpolator(view.getContext(), android.R.interpolator.fast_out_slow_in));
    }
}
