package app.videorotationfixer;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MenuItem;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

public final class MainActivity extends PageActivity {
    private Uri selected;
    private TextView selection;

    @Override
    protected void onCreate(Bundle saved) {
        setTheme(R.style.AppTheme);
        super.onCreate(saved);
        selected = saved == null ? sharedVideo(getIntent()) : saved.getParcelable("clip");
        LinearLayout content = page(R.string.app_name, false);
        toolbar().getMenu().add(R.string.settings).setIcon(R.drawable.settings)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar().setOnMenuItemClickListener(item -> {
            startActivity(new Intent(this, InfoActivity.class));
            return true;
        });
        add(content, featured(), 0);
        selection = new TextView(this);
        selection.setTextSize(14);
        selection.setTextColor(getColor(R.color.vrf_on_surface_variant));
        add(content, selection, 10);
        showSelection();

        addGroup(content, R.string.home_edit_group, Tool.TURN, Tool.CROP, Tool.TRIM, Tool.SPEED);
        addGroup(content, R.string.home_output_group, Tool.EXPORT, Tool.COMPRESS, Tool.AUDIO, Tool.CONVERT);
    }

    private FrameLayout featured() {
        int radius = 24;
        FrameLayout card = surface(R.color.vrf_primary_container, radius);
        card.setForeground(GlassStyle.cardRipple(this, radius));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(16), dp(18), dp(18));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = iconTile(Tool.QUICK.icon, getColor(R.color.icon_background), 14);
        LinearLayout.LayoutParams iconLayout = new LinearLayout.LayoutParams(dp(32), dp(32));
        iconLayout.setMarginEnd(dp(10));
        header.addView(mark, iconLayout);
        UiMotion.accent(mark);

        int ink = getColor(R.color.vrf_on_primary_container);
        TextView eyebrow = new TextView(this);
        eyebrow.setText(R.string.home_feature_label);
        eyebrow.setTextSize(13);
        eyebrow.setTypeface(TITLE_TYPEFACE);
        eyebrow.setTextColor(ink);
        header.addView(eyebrow, new LinearLayout.LayoutParams(0, -2, 1));
        addChevron(header, ink);
        add(body, header, 0);

        TextView heading = new TextView(this);
        heading.setText(Tool.QUICK.title);
        heading.setTextSize(19);
        heading.setTypeface(TITLE_TYPEFACE);
        heading.setTextColor(ink);
        add(body, heading, 8);
        TextView detail = new TextView(this);
        detail.setText(Tool.QUICK.description);
        detail.setTextSize(13);
        detail.setLineSpacing(dp(2), 1);
        detail.setTextColor(ink);
        add(body, detail, 4);

        card.addView(body);
        card.setFocusable(true);
        ViewCompat.setScreenReaderFocusable(card, true);
        card.setOnClickListener(view -> open(Tool.QUICK));
        UiMotion.press(card, 0);
        return card;
    }

    private void addGroup(LinearLayout content, int title, Tool... tools) {
        add(content, sectionTitle(title), 20);
        FrameLayout card = surface(R.color.vrf_card, 22);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (Tool tool : tools) {
            if (rows.getChildCount() > 0) {
                divider(rows);
            }
            rows.addView(row(tool.icon, tool.title, tool.description, () -> open(tool)));
        }
        card.addView(rows);
        add(content, card, 8);
    }

    private void open(Tool tool) {
        Intent intent = new Intent(this, EditorActivity.class).putExtra("tool", tool.name());
        if (selected != null) {
            intent.setData(selected).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        startActivityForResult(intent, 1);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1) {
            selected = null;
            showSelection();
        }
    }

    private void showSelection() {
        selection.setText(selected == null ? getString(R.string.home_intro)
                : getString(R.string.home_current_clip, VideoExport.displayName(
                        getContentResolver(), selected, getString(R.string.choose_video))));
    }

    private static Uri sharedVideo(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) {
            return null;
        }
        Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        return stream != null && "content".equals(stream.getScheme()) ? stream : null;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putParcelable("clip", selected);
    }
}
