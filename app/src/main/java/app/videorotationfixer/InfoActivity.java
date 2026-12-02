package app.videorotationfixer;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import android.widget.FrameLayout;

public final class InfoActivity extends PageActivity {
    private static final int SETTINGS = 0;
    private static final int PRIVACY = 1;
    private static final int LICENSES = 2;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int route = getIntent().getIntExtra("info", SETTINGS);
        LinearLayout content = page(switch (route) {
            case PRIVACY -> R.string.privacy_policy;
            case LICENSES -> R.string.open_source;
            default -> R.string.settings;
        }, true);
        if (route == PRIVACY) {
            policy(content);
        } else if (route == LICENSES) {
            text(content, R.string.licenses_summary);
            link(content, R.string.license_media3, "https://github.com/androidx/media/blob/release/LICENSE");
            link(content, R.string.license_material, "https://github.com/material-components/material-components-android/blob/master/LICENSE");
            link(content, R.string.license_gif, "https://github.com/square/gifencoder/blob/master/LICENSE.txt");
            link(content, R.string.license_apache, "https://www.apache.org/licenses/LICENSE-2.0");
        } else {
            settings(content);
        }
    }

    private void settings(LinearLayout content) {
        add(content, sectionTitle(R.string.settings_about), 4);
        FrameLayout card = surface(R.color.vrf_card, 22);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(row(R.drawable.tool_privacy, R.string.privacy_policy,
                R.string.settings_privacy_summary, () -> open(PRIVACY)));
        divider(actions);
        actions.addView(row(R.drawable.tool_license, R.string.open_source,
                R.string.settings_licenses_summary, () -> open(LICENSES)));
        card.addView(actions);
        add(content, card, 10);
        TextView version = text(content, R.string.app_name);
        version.setTextSize(14);
        version.setTextColor(getColor(R.color.vrf_on_surface_variant));
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version.setText(getString(R.string.app_version, info.versionName));
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            version.setText(R.string.app_name);
        }
    }

    private void policy(LinearLayout content) {
        TextView updated = text(content, R.string.privacy_updated);
        updated.setTextSize(14);
        updated.setTextColor(getColor(R.color.vrf_on_surface_variant));
        text(content, R.string.privacy_intro);
        policySection(content, R.string.privacy_section_access);
        policySection(content, R.string.privacy_section_processing);
        policySection(content, R.string.privacy_section_storage);
        policySection(content, R.string.privacy_section_sharing);
        policySection(content, R.string.privacy_section_retention);
        policySection(content, R.string.privacy_section_support);
        link(content, R.string.privacy_email, "mailto:" + getString(R.string.privacy_email));
        policySection(content, R.string.privacy_section_updates);
        String publicPolicy = getString(R.string.privacy_public_url);
        if (!publicPolicy.trim().isEmpty()) {
            link(content, R.string.policy_online, publicPolicy);
        }
    }

    private void policySection(LinearLayout parent, int content) {
        String[] section = getString(content).split("\\n", 2);
        TextView title = new TextView(this);
        title.setText(section[0]);
        title.setTextSize(19);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(getColor(R.color.vrf_on_surface));
        ViewCompat.setAccessibilityHeading(title, true);
        add(parent, title, 20);
        if (section.length > 1) {
            TextView body = new TextView(this);
            body.setText(section[1]);
            body.setTextSize(16);
            body.setLineSpacing(dp(3), 1);
            body.setTextColor(getColor(R.color.vrf_on_surface_variant));
            add(parent, body, 5);
        }
    }

    private void open(int page) {
        startActivity(new Intent(this, InfoActivity.class).putExtra("info", page));
    }

    private TextView text(LinearLayout parent, int content) {
        TextView paragraph = new TextView(this);
        paragraph.setText(content);
        paragraph.setTextSize(16);
        paragraph.setTextColor(getColor(R.color.vrf_on_surface));
        add(parent, paragraph, 12);
        return paragraph;
    }

    private void action(LinearLayout parent, int title, Runnable action) {
        MaterialButton button = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(title);
        button.setAllCaps(false);
        GlassStyle.button(button, false);
        UiMotion.press(button);
        button.setOnClickListener(view -> action.run());
        add(parent, button, 8);
    }

    private void link(LinearLayout parent, int title, String url) {
        action(parent, title, () -> {
            String scheme = Uri.parse(url).getScheme();
            Intent intent = new Intent("mailto".equals(scheme) ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW,
                    Uri.parse(url));
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException error) {
                Toast.makeText(this, R.string.no_link_handler, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
