package app.videorotationfixer;

import android.content.Context;
import android.net.Uri;
import android.text.InputType;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

final class ExtraToolView extends LinearLayout {
    private static final float[] RATIOS = {9f / 16, 1, 16f / 9};
    private static final String[] CROP_NAMES = {"9:16 · TikTok and Reels", "1:1 · Square", "16:9 · YouTube"};
    private static final String[] AUDIO_NAMES = {"Mute audio", "Extract audio (M4A)", "Replace audio"};
    private static final ToolRequest.Format[] FORMATS = {
        ToolRequest.Format.MP4, ToolRequest.Format.MOV, ToolRequest.Format.WEBM, ToolRequest.Format.GIF
    };

    private final Tool tool;
    private final Runnable changed;
    private int choice;
    private MaterialButton selector;
    private String[] selectorValues;
    private Slider position;
    private Slider speed;
    private TextInputEditText start;
    private TextInputEditText end;
    private TextInputEditText target;
    private MaterialSwitch fast;
    private MaterialButton audioButton;
    private TextView audioName;
    private TextView durationHint;
    private Uri audio;

    ExtraToolView(Context context, Tool tool, Runnable changed, Runnable chooseAudio) {
        super(context);
        this.tool = tool;
        this.changed = changed;
        setOrientation(VERTICAL);
        switch (tool) {
            case CROP -> {
                select("Aspect ratio", CROP_NAMES);
                description("Move the crop to keep your subject inside the frame.");
                position = slider(0, 100, 1, 50, "Crop position");
            }
            case TRIM -> {
                durationHint = description("Choose a video to see its duration.");
                start = number("Start time (seconds)", "0", true);
                end = number("End time (seconds)", "", true);
                fast = new MaterialSwitch(context);
                fast.setText("Fast trim · start at a keyframe");
                fast.setMinHeight(dp(48));
                UiMotion.press(fast);
                fast.setOnCheckedChangeListener((button, checked) -> UiMotion.selected(button));
                add(fast);
                description("Leave the end blank to keep the rest of the video. Fast trim can move the start forward.");
            }
            case AUDIO -> {
                select("Audio action", AUDIO_NAMES);
                audioButton = button("Choose replacement audio");
                audioButton.setOnClickListener(view -> chooseAudio.run());
                add(audioButton);
                audioName = description("Short tracks repeat to fill the video.");
                setAudio(null, "");
            }
            case SPEED -> {
                TextView speedLabel = description("1× · Original speed");
                speed = slider(.5f, 4, .25f, 1, "Playback speed");
                speed.setLabelFormatter(value -> String.format(java.util.Locale.ROOT, "%s×", value));
                speed.addOnChangeListener((view, value, user) ->
                        speedLabel.setText(getResources().getString(R.string.speed_multiplier, value)));
            }
            case COMPRESS -> {
                target = number("Maximum file size (MB)", "25", true);
                description("The app chooses a bitrate and checks the saved size before publishing the copy.");
            }
            case CONVERT -> {
                select("Output format", new String[]{"MP4", "MOV", "WebM", "GIF"});
                description("GIF uses up to the first 8 seconds, at up to 480 pixels on the long edge.");
            }
            default -> throw new IllegalArgumentException("Unexpected utility");
        }
    }

    void save(android.os.Bundle bundle) {
        bundle.putInt("extraChoice", choice);
        bundle.putParcelable("extraAudio", audio);
        if (audioButton != null) {
            bundle.putString("extraAudioName", audioButton.getText().toString());
        }
        if (position != null) {
            bundle.putFloat("extraPosition", position.getValue());
        }
        if (speed != null) {
            bundle.putFloat("extraSpeed", speed.getValue());
        }
        if (start != null) {
            bundle.putString("extraStart", start.getText().toString());
            bundle.putString("extraEnd", end.getText().toString());
            bundle.putBoolean("extraFast", fast.isChecked());
        }
        if (target != null) {
            bundle.putString("extraTarget", target.getText().toString());
        }
    }

    void restore(android.os.Bundle bundle) {
        choice = bundle.getInt("extraChoice");
        if (selector != null) {
            selector.setText(selectorValues[choice]);
        }
        setAudio(bundle.getParcelable("extraAudio"), bundle.getString("extraAudioName", ""));
        if (position != null) {
            position.setValue(bundle.getFloat("extraPosition", 50));
        }
        if (speed != null) {
            speed.setValue(bundle.getFloat("extraSpeed", 1));
        }
        if (start != null) {
            start.setText(bundle.getString("extraStart", "0"));
            end.setText(bundle.getString("extraEnd", ""));
            fast.setChecked(bundle.getBoolean("extraFast"));
        }
        if (target != null) {
            target.setText(bundle.getString("extraTarget", "25"));
        }
    }

    void setControlsEnabled(boolean enabled) {
        for (int index = 0; index < getChildCount(); index++) {
            getChildAt(index).setEnabled(enabled);
        }
    }

    void setDuration(long millis) {
        if (durationHint != null && millis > 0) {
            durationHint.setText(getResources().getString(R.string.clip_duration, millis / 1000d));
        }
    }

    void setAudio(Uri uri, String name) {
        audio = uri;
        if (audioButton != null) {
            int visibility = choice == 2 ? VISIBLE : GONE;
            if (audioButton.getVisibility() != visibility) {
                UiMotion.layout(this);
            }
            audioButton.setVisibility(visibility);
            audioName.setVisibility(audioButton.getVisibility());
            audioButton.setText(uri == null ? "Choose replacement audio" : name);
        }
    }

    float cropRatio() {
        return tool == Tool.CROP ? RATIOS[choice] : 0;
    }

    float cropPosition() {
        return position == null ? .5f : position.getValue() / 100;
    }

    void moveCrop(float value) {
        position.setValue(Math.round(value * 100));
    }

    ToolRequest request(long durationMs) {
        ToolRequest request = new ToolRequest(tool);
        switch (tool) {
            case CROP -> {
                request.ratio = cropRatio();
                request.cropPosition = cropPosition();
            }
            case TRIM -> {
                if (durationMs <= 0) {
                    throw new IllegalArgumentException("Choose a video with a readable duration.");
                }
                request.startMs = Math.round(decimal(start, 0) * 1000);
                double last = decimal(end, -1);
                request.endMs = last < 0 ? ToolRequest.END_OF_VIDEO : Math.round(last * 1000);
                request.fastTrim = fast.isChecked();
                if (request.startMs < 0 || (durationMs > 0 && request.startMs >= durationMs)
                        || (request.endMs != ToolRequest.END_OF_VIDEO
                            && (request.endMs <= request.startMs
                                || (durationMs > 0 && request.endMs > durationMs)))
                        || (request.startMs == 0 && request.endMs == ToolRequest.END_OF_VIDEO)) {
                    throw new IllegalArgumentException("Choose a start and end within the video.");
                }
            }
            case AUDIO -> {
                request.mute = choice == 0;
                if (choice == 1) {
                    request.format = ToolRequest.Format.M4A;
                } else if (choice == 2) {
                    if (audio == null) {
                        throw new IllegalArgumentException("Choose a replacement audio file.");
                    }
                    request.audio = audio;
                }
            }
            case SPEED -> {
                request.speed = speed.getValue();
                if (request.speed == 1) {
                    throw new IllegalArgumentException("Choose a speed other than 1×.");
                }
            }
            case COMPRESS -> {
                double mb = decimal(target, 0);
                if (durationMs <= 0 || mb < 1 || mb > 1000) {
                    throw new IllegalArgumentException("Choose a readable video and enter 1–1,000 MB.");
                }
                request.targetBytes = Math.round(mb * 1_000_000);
            }
            case CONVERT -> request.format = FORMATS[choice];
            default -> throw new IllegalArgumentException("Unexpected utility");
        }
        return request;
    }

    private static double decimal(TextInputEditText field, double whenBlank) {
        String value = field.getText() == null ? "" : field.getText().toString().trim();
        if (value.isEmpty()) {
            return whenBlank;
        }
        try {
            double number = Double.parseDouble(value.replace(',', '.'));
            if (!Double.isFinite(number) || number < 0) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Enter a valid number.");
        }
    }

    private void select(String title, String[] values) {
        MaterialButton button = button(values[0]);
        selector = button;
        selectorValues = values;
        button.setOnClickListener(view -> GlassStyle.dialog(getContext())
                .setTitle(title)
                .setSingleChoiceItems(values, choice, (dialog, which) -> {
                    choice = which;
                    button.setText(values[which]);
                    UiMotion.selected(button);
                    if (audioButton != null) {
                        setAudio(audio, audioButton.getText().toString());
                    }
                    changed.run();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        add(button);
    }

    private Slider slider(float min, float max, float step, float value, String description) {
        Slider slider = new Slider(getContext());
        slider.setValueFrom(min);
        slider.setValueTo(max);
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(Slider view) {
                UiMotion.lift(view, true);
            }

            @Override
            public void onStopTrackingTouch(Slider view) {
                UiMotion.lift(view, false);
                UiMotion.selected(view);
            }
        });
        slider.setStepSize(step);
        slider.setValue(value);
        slider.setContentDescription(description);
        slider.addOnChangeListener((view, position, user) -> changed.run());
        add(slider);
        return slider;
    }

    private TextInputEditText number(String hint, String value, boolean decimal) {
        TextInputLayout layout = new TextInputLayout(getContext());
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        layout.setHint(hint);
        TextInputEditText field = new TextInputEditText(layout.getContext());
        field.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        field.setSingleLine(true);
        field.setText(value);
        layout.addView(field, new LayoutParams(-1, -2));
        add(layout);
        return field;
    }

    private TextView description(String text) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextSize(15);
        label.setTextColor(getContext().getColor(R.color.vrf_on_surface_variant));
        add(label);
        return label;
    }

    private MaterialButton button(String title) {
        MaterialButton button = new MaterialButton(getContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(title);
        button.setAllCaps(false);
        GlassStyle.button(button, false);
        UiMotion.press(button);
        return button;
    }

    private void add(android.view.View child) {
        LayoutParams layout = new LayoutParams(-1, -2);
        layout.topMargin = dp(9);
        addView(child, layout);
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
