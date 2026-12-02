package app.videorotationfixer;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.Consumer;

/** Shared, bitmap-free glass surfaces. Text and video are never blurred. */
final class GlassStyle {
    private GlassStyle() {}

    static boolean dark(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static float dp(Context context, int value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    static Drawable background(Context context) {
        return new Ambient(context);
    }

    static Drawable panel(Context context, int color, int radius) {
        return new Face(context, color, radius, true);
    }

    static FrameLayout card(Context context, int color, int radius) {
        boolean dark = dark(context);
        int tint = ColorUtils.blendARGB(context.getColor(color),
                dark ? context.getColor(R.color.vrf_surface) : Color.WHITE,
                color == R.color.vrf_primary_container ? .12f : .48f);
        GradientDrawable surface = new GradientDrawable();
        float corner = dp(context, radius);
        surface.setCornerRadii(new float[]{corner, corner, corner, corner,
                corner, corner, corner, corner});
        surface.setColor(ColorUtils.setAlphaComponent(tint, dark ? 195 : 185));
        surface.setStroke(Math.max(1, Math.round(dp(context, 1))),
                ColorUtils.setAlphaComponent(dark ? 0xffc4f8e9 : Color.WHITE, dark ? 90 : 210));

        // An elevated view can show the shadow beneath its translucent fill.
        // A plain, flat container draws just the tint and border at rest.
        FrameLayout card = new FrameLayout(context);
        card.setBackground(surface);
        card.setClipToOutline(true);
        card.setDefaultFocusHighlightEnabled(false);
        return card;
    }

    static RippleDrawable cardRipple(Context context, int radius) {
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(context, radius));
        mask.setColor(Color.WHITE);
        int ripple = ColorUtils.setAlphaComponent(context.getColor(R.color.vrf_primary), 28);
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, mask);
    }

    static void button(MaterialButton button, boolean primary) {
        Context context = button.getContext();
        button.setCornerRadius(Math.round(dp(context, 24)));
        button.setElevation(dp(context, primary ? 2 : 0));
        button.setStrokeWidth(Math.round(dp(context, 1)));
        button.setStrokeColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(
                context.getColor(primary ? R.color.vrf_on_primary : R.color.vrf_primary),
                primary ? 65 : 70)));
        if (!primary) {
            int fill = ColorUtils.setAlphaComponent(context.getColor(R.color.vrf_card),
                    dark(context) ? 225 : 205);
            button.setBackgroundTintList(new ColorStateList(
                    new int[][]{{-android.R.attr.state_enabled}, {android.R.attr.state_checked}, {}},
                    new int[]{ColorUtils.setAlphaComponent(fill, 90),
                            context.getColor(R.color.vrf_primary_container), fill}));
        }
        // Let Material draw the outline so it follows the real button insets and
        // connected toggle-group corners, rather than adding a second outline.
    }

    static MaterialAlertDialogBuilder dialog(Context context) {
        Face face = new Face(context, context.getColor(R.color.vrf_card), 28, true);
        return new MaterialAlertDialogBuilder(context) {
            @NonNull
            @Override
            public AlertDialog show() {
                AlertDialog dialog = super.show();
                Window window = dialog.getWindow();
                if (window != null && Build.VERSION.SDK_INT >= 31) {
                    DialogBlur.attach(window, face, context);
                }
                return dialog;
            }
        }.setBackground(face);
    }

    /** Shaders are allocated only on size changes, with no animation loop or captured bitmaps. */
    private static final class Face extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final float radius;
        private final float edge;
        private final int tint;
        private final boolean dark;
        private final boolean film;
        private Shader sheen;
        private Shader rim;
        private int opacity = 255;

        Face(Context context, int tint, int radius, boolean film) {
            this.tint = tint;
            this.radius = dp(context, radius);
            edge = dp(context, 1);
            dark = dark(context);
            this.film = film;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            area.set(bounds);
            area.inset(edge / 2, edge / 2);
            if (bounds.isEmpty()) return;
            sheen = new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                    new int[]{dark ? 0x14ffffff : 0x48ffffff, 0x00ffffff,
                            dark ? 0x0849d6bb : 0x1449bba0},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP);
            rim = new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                    new int[]{dark ? 0x60e0fff6 : 0xd0ffffff,
                            dark ? 0x2446ad92 : 0x38699d8c, dark ? 0x38c5f4e5 : 0x90ffffff},
                    new float[]{0f, .65f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (area.isEmpty()) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(tint);
            paint.setAlpha(Color.alpha(tint) * opacity / 255);
            canvas.drawRoundRect(area, radius, radius, paint);
            if (film) {
                paint.setShader(sheen);
                paint.setAlpha(opacity);
                canvas.drawRoundRect(area, radius, radius, paint);
            }
            paint.setShader(rim);
            paint.setAlpha(opacity);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(edge);
            canvas.drawRoundRect(area, radius, radius, paint);
            paint.setShader(null);
        }

        @Override public void getOutline(@NonNull Outline outline) {
            outline.setRoundRect(getBounds(), radius);
        }
        @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
        @Override public int getAlpha() { return opacity; }
        @Override public void setColorFilter(@Nullable ColorFilter filter) {
            paint.setColorFilter(filter);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class Ambient extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean dark;
        private final int base;
        private Shader mint;
        private Shader sky;
        private Shader lilac;
        private int opacity = 255;

        Ambient(Context context) {
            dark = dark(context);
            base = dark ? 0xff10201f : 0xffe1efe9;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            if (bounds.isEmpty()) return;
            float width = bounds.width();
            float height = bounds.height();
            mint = new RadialGradient(bounds.left + width * .9f, bounds.top + height * .12f,
                    width * 1.2f, dark ? 0x9c268e7c : 0xc840dab0, 0x0040dab0,
                    Shader.TileMode.CLAMP);
            sky = new RadialGradient(bounds.left + width * .04f, bounds.top + height * .56f,
                    width * 1.45f, dark ? 0x883b62a2 : 0x986998e7, 0x006998e7,
                    Shader.TileMode.CLAMP);
            lilac = new RadialGradient(bounds.left + width * .95f, bounds.top + height * .94f,
                    width * 1.15f, dark ? 0x704b426f : 0x70b8a3e8, 0x00b8a3e8,
                    Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            paint.setShader(null);
            paint.setColor(base);
            paint.setAlpha(opacity);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(mint);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(sky);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(lilac);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
        @Override public void setColorFilter(@Nullable ColorFilter filter) {
            paint.setColorFilter(filter); invalidateSelf();
        }
        @Override public int getOpacity() {
            return opacity == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT;
        }
    }

    /** Platform blur is limited to small floating dialogs; API 26-30 use the opaque face. */
    @RequiresApi(31)
    private static final class DialogBlur {
        static void attach(Window window, Face face, Context context) {
            WindowManager manager = context.getSystemService(WindowManager.class);
            View decor = window.getDecorView();
            Consumer<Boolean> update = enabled -> {
                face.setAlpha(enabled ? 225 : 255);
                window.setDimAmount(enabled ? .22f : .45f);
                window.setBackgroundBlurRadius(enabled ? Math.round(dp(context, 18)) : 0);
            };
            update.accept(manager.isCrossWindowBlurEnabled());
            // Attach to the window lifecycle so rotation/dismissal cannot retain the activity.
            View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    manager.addCrossWindowBlurEnabledListener(context.getMainExecutor(), update);
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    manager.removeCrossWindowBlurEnabledListener(update);
                    view.removeOnAttachStateChangeListener(this);
                }
            };
            decor.addOnAttachStateChangeListener(listener);
            if (decor.isAttachedToWindow()) listener.onViewAttachedToWindow(decor);
        }
    }
}
