package app.videorotationfixer;

import android.content.res.Configuration;
import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.ImageView;
import android.widget.TextView;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

abstract class PageActivity extends AppCompatActivity {
    static final Typeface TITLE_TYPEFACE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private MaterialToolbar toolbar;
    private boolean detailPage;
    private boolean toolbarRaised;

    LinearLayout page(int title, boolean canGoBack) {
        detailPage = canGoBack;
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        var controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(light);
        controller.setAppearanceLightNavigationBars(light);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(GlassStyle.background(this));
        root.setClipChildren(false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom));
            return insets;
        });
        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(title);
        toolbar.setTitleTextColor(getColor(R.color.vrf_on_surface));
        toolbar.setBackground(GlassStyle.panel(this,
                androidx.core.graphics.ColorUtils.setAlphaComponent(getColor(R.color.vrf_card),
                        light ? 185 : 205), 20));
        toolbar.setElevation(dp(1));
        toolbar.setTitleTextAppearance(this, R.style.GlassToolbarTitle);
        if (canGoBack) {
            toolbar.setNavigationIcon(R.drawable.back);
            toolbar.setNavigationIconTint(getColor(R.color.vrf_on_surface));
            toolbar.setNavigationContentDescription(R.string.go_back);
            toolbar.setNavigationOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        }
        LinearLayout.LayoutParams toolbarLayout = new LinearLayout.LayoutParams(-1, dp(56));
        toolbarLayout.setMargins(dp(20), dp(8), dp(20), dp(4));
        root.addView(toolbar, toolbarLayout);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOnScrollChangeListener((View view, int x, int y, int oldX, int oldY) -> {
            boolean raised = y > 0;
            if (toolbarRaised != raised) {
                toolbarRaised = raised;
                UiMotion.lift(toolbar, raised);
            }
        });
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(24));
        frame.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
        // Size against the available window, including split screen and side system insets.
        frame.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(right - left, dp(680));
            if (content.getLayoutParams().width != width && width > 0) {
                content.getLayoutParams().width = width;
                content.requestLayout();
            }
        });
        setContentView(root);
        UiMotion.enter(content);
        if (canGoBack) {
            overridePendingTransition(ValueAnimator.areAnimatorsEnabled() ? R.anim.page_enter : 0,
                    ValueAnimator.areAnimatorsEnabled() ? R.anim.page_exit : 0);
        }
        return content;
    }

    @Override
    public void finish() {
        super.finish();
        if (detailPage) {
            overridePendingTransition(ValueAnimator.areAnimatorsEnabled() ? R.anim.page_pop_enter : 0,
                    ValueAnimator.areAnimatorsEnabled() ? R.anim.page_pop_exit : 0);
        }
    }

    MaterialToolbar toolbar() {
        return toolbar;
    }

    FrameLayout surface(int color, int radius) {
        return GlassStyle.card(this, color, radius);
    }

    LinearLayout row(int icon, int title, int description, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(14), dp(14), dp(14));
        TypedValue background = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true)) {
            row.setBackgroundResource(background.resourceId);
        }

        ImageView glyph = iconTile(icon, getColor(R.color.vrf_primary_container), 12);
        glyph.setColorFilter(getColor(R.color.vrf_on_primary_container));
        glyph.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams iconLayout = new LinearLayout.LayoutParams(dp(36), dp(36));
        iconLayout.setMarginEnd(dp(14));
        row.addView(glyph, iconLayout);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView headline = new TextView(this);
        headline.setText(title);
        headline.setTextSize(16);
        headline.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        headline.setTextColor(getColor(R.color.vrf_on_surface));
        text.addView(headline);
        TextView detail = new TextView(this);
        detail.setText(description);
        detail.setTextSize(13);
        detail.setLineSpacing(dp(1), 1);
        detail.setTextColor(getColor(R.color.vrf_on_surface_variant));
        add(text, detail, 3);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));

        addChevron(row, getColor(R.color.vrf_on_surface_variant));
        row.setFocusable(true);
        ViewCompat.setScreenReaderFocusable(row, true);
        row.setOnClickListener(view -> action.run());
        UiMotion.press(row);
        return row;
    }

    ImageView iconTile(int drawable, int background, int radius) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(drawable);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(GlassStyle.panel(this, background, radius));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    GradientDrawable roundedBackground(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    void addChevron(LinearLayout row, int tint) {
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.chevron_right);
        arrow.setColorFilter(tint);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(24)));
    }

    TextView sectionTitle(int title) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(16);
        label.setTypeface(TITLE_TYPEFACE);
        label.setTextColor(getColor(R.color.vrf_on_surface));
        ViewCompat.setAccessibilityHeading(label, true);
        return label;
    }

    void divider(LinearLayout group) {
        View divider = new View(this);
        divider.setBackgroundColor(getColor(R.color.vrf_on_surface_variant));
        divider.setAlpha(.12f);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, 1);
        layout.setMarginStart(dp(66));
        layout.setMarginEnd(dp(16));
        group.addView(divider, layout);
    }

    void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(top);
        parent.addView(child, layout);
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
