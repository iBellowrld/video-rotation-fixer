package app.videorotationfixer;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

final class ExportSettingsView extends LinearLayout {
    private static final int[] RESOLUTIONS = {0, 480, 720, 1080};
    private static final int[] FRAME_RATES = {0, 60, 50, 30, 25, 24, 20, 15};
    private static final String[] RESOLUTION_LABELS = {"Original", "480p", "720p", "1080p"};
    private static final String[] FRAME_RATE_LABELS = {
        "Original", "60 fps", "50 fps", "30 fps", "25 fps", "24 fps", "20 fps", "15 fps"
    };

    private final Selection selection;
    private final MaterialButton resolution;
    private final MaterialButton frameRate;
    private final TextInputLayout bitrateField;
    private final TextInputEditText bitrate;
    private final MaterialSwitch mute;

    ExportSettingsView(Context context, Selection selection, Runnable onChanged) {
        super(context);
        this.selection = selection;
        setOrientation(VERTICAL);

        resolution = selector();
        frameRate = selector();
        updateLabels();
        resolution.setOnClickListener(view -> GlassStyle.dialog(context)
                .setTitle(R.string.resolution)
                .setSingleChoiceItems(RESOLUTION_LABELS, selection.resolution, (dialog, which) -> {
                    selection.resolution = which;
                    updateLabels();
                    UiMotion.selected(resolution);
                    dialog.dismiss();
                    onChanged.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        frameRate.setOnClickListener(view -> GlassStyle.dialog(context)
                .setTitle(R.string.frame_rate)
                .setSingleChoiceItems(FRAME_RATE_LABELS, selection.frameRate, (dialog, which) -> {
                    selection.frameRate = which;
                    updateLabels();
                    UiMotion.selected(frameRate);
                    dialog.dismiss();
                    onChanged.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());

        bitrateField = new TextInputLayout(context);
        bitrateField.setHint(getResources().getText(R.string.bitrate));
        bitrateField.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        bitrateField.setHelperText(getResources().getText(R.string.bitrate_help));
        bitrate = new TextInputEditText(bitrateField.getContext());
        bitrate.setInputType(InputType.TYPE_CLASS_NUMBER);
        bitrate.setSingleLine(true);
        bitrate.setText(selection.bitrate);
        bitrateField.addView(bitrate, new LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT));
        addControl(bitrateField);
        bitrate.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                selection.bitrate = text.toString();
                bitrateField.setError(null);
                onChanged.run();
            }

            @Override
            public void afterTextChanged(Editable text) {}
        });

        mute = new MaterialSwitch(context);
        mute.setMinHeight(dp(48));
        mute.setText(R.string.mute_audio);
        mute.setChecked(selection.mute);
        UiMotion.press(mute);
        mute.setOnCheckedChangeListener((view, checked) -> {
            selection.mute = checked;
            UiMotion.selected(view);
            onChanged.run();
        });
        addControl(mute);
    }

    ExportOptions options(boolean showError) {
        int kbps = 0;
        if (!selection.bitrate.isEmpty()) {
            try {
                kbps = Integer.parseInt(selection.bitrate);
            } catch (NumberFormatException ignored) {
                kbps = -1;
            }
            if (kbps < 500 || kbps > 100_000) {
                if (showError) {
                    bitrateField.setError(getResources().getText(R.string.bitrate_error));
                }
                return null;
            }
        }
        return new ExportOptions(RESOLUTIONS[selection.resolution],
                FRAME_RATES[selection.frameRate], kbps, selection.mute);
    }

    boolean hasChanges() {
        return selection.resolution != 0 || selection.frameRate != 0
                || !selection.bitrate.isEmpty() || selection.mute;
    }

    void setControlsEnabled(boolean enabled) {
        resolution.setEnabled(enabled);
        frameRate.setEnabled(enabled);
        bitrateField.setEnabled(enabled);
        mute.setEnabled(enabled);
    }

    private MaterialButton selector() {
        MaterialButton button = new MaterialButton(getContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setAllCaps(false);
        GlassStyle.button(button, false);
        UiMotion.press(button);
        addControl(button);
        return button;
    }

    private void updateLabels() {
        resolution.setText(getResources().getString(R.string.selected_resolution,
                RESOLUTION_LABELS[selection.resolution]));
        frameRate.setText(getResources().getString(R.string.selected_frame_rate,
                FRAME_RATE_LABELS[selection.frameRate]));
    }

    private void addControl(View view) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        addView(view, params);
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    static final class Selection {
        int resolution;
        int frameRate;
        String bitrate = "";
        boolean mute;

        void save(Bundle bundle) {
            bundle.putInt("exportResolution", resolution);
            bundle.putInt("exportFrameRate", frameRate);
            bundle.putString("exportBitrate", bitrate);
            bundle.putBoolean("exportMute", mute);
        }

        void restore(Bundle bundle) {
            resolution = bundle.getInt("exportResolution");
            frameRate = bundle.getInt("exportFrameRate");
            bitrate = bundle.getString("exportBitrate", "");
            mute = bundle.getBoolean("exportMute");
        }
    }
}
