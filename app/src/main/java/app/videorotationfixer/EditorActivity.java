package app.videorotationfixer;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.text.format.Formatter;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class EditorActivity extends PageActivity {
    private static final int PICK_VIDEO = 1;
    private static final int SAVE_ELSEWHERE = 2;
    private static final int PICK_AUDIO = 3;
    private static final int REQUEST_DOWNLOAD_ACCESS = 4;
    private static final int PREVIEW_SIZE = 640;
    private static final String TAG = "VideoRotationFixer";
    private static final ExecutorService PREVIEW_WORKER = Executors.newSingleThreadExecutor();

    private State state;
    private Tool tool;
    private ExtraToolView extra;
    private CropPreview cropPreview;
    private MaterialButton utilitySave;
    private LinearLayout utilityFeedback;
    private TextView selection;
    private TextView status;
    private TextView previewHint;
    private TextView sizeSummary;
    private RotationPreview preview;
    private MaterialButton choose;
    private MaterialButton save;
    private MaterialButton saveTurned;
    private MaterialButton exportCopy;
    private MaterialButton open;
    private MaterialButton saveElsewhere;
    private MaterialButtonToggleGroup directions;
    private ExportSettingsView settings;
    private LinearProgressIndicator progress;
    private LinearLayout feedback;
    private LinearLayout quickFeedback;
    private LinearLayout turnFeedback;
    private LinearLayout exportFeedback;
    private Section pendingExport;

    private enum Section { QUICK, TURN, EXPORT, UTILITY }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        String route = getIntent().getStringExtra("tool");
        tool = route == null ? Tool.QUICK : Tool.valueOf(route);
        if (saved != null && saved.containsKey("pendingExport")) {
            pendingExport = Section.values()[saved.getInt("pendingExport")];
        }
        state = (State) getLastCustomNonConfigurationInstance();
        if (state == null) {
            state = new State();
            state.input = getIntent().getData();
            if (state.input != null) {
                state.name = VideoExport.displayName(getContentResolver(), state.input, "Selected video");
            }
            if (saved != null) {
                state.input = saved.getParcelable("input");
                state.output = saved.getParcelable("output");
                state.name = saved.getString("name");
                state.outputName = saved.getString("outputName");
                state.outputMime = saved.getString("outputMime", "video/mp4");
                state.degrees = saved.getInt("turn");
                state.section = Section.values()[saved.getInt("section")];
                state.options.restore(saved);
            }
        }

        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout content = page(tool.title, true);
        content.setFocusableInTouchMode(true);

        choose = button(tool == Tool.QUICK ? R.string.choose_mp4 : R.string.choose_video, false, this::pickVideo);
        add(content, choose, 14);
        selection = label(15, R.color.vrf_on_surface_variant);
        add(content, selection, 4);

        LinearLayout quickPanel = card(content, true);
        addQuickControls(quickPanel);
        ((View) quickPanel.getParent()).setVisibility(tool == Tool.QUICK ? View.VISIBLE : View.GONE);
        LinearLayout turnPanel = card(content, false);
        addManualControls(turnPanel);
        ((View) turnPanel.getParent()).setVisibility(tool == Tool.TURN ? View.VISIBLE : View.GONE);
        LinearLayout exportPanel = card(content, false);
        addExportControls(exportPanel);
        ((View) exportPanel.getParent()).setVisibility(tool == Tool.TURN || tool == Tool.EXPORT
                ? View.VISIBLE : View.GONE);
        exportCopy.setVisibility(tool == Tool.EXPORT ? View.VISIBLE : View.GONE);
        if (tool != Tool.QUICK && tool != Tool.TURN && tool != Tool.EXPORT) {
            addUtilityControls(card(content, false));
            if (saved != null) {
                extra.restore(saved);
            }
        }
        addFeedback();

        content.requestFocus();
        state.onChanged = this::render;
        if (state.input != null && !state.previewRequested) {
            loadPreview();
        }
        render();
    }

    private void addQuickControls(LinearLayout content) {
        addHeading(content, R.string.featured_fix, 25, R.color.vrf_on_primary_container, 0);
        addText(content, R.string.featured_fix_description, R.color.vrf_on_primary_container);
        save = button(R.string.fix_and_save, true, () -> startExport(Section.QUICK));
        add(content, save, 12);
        quickFeedback = column();
        add(content, quickFeedback, 0);
    }

    private void addManualControls(LinearLayout content) {
        addHeading(content, R.string.rotation_preview, 18, R.color.vrf_on_surface, 0);
        FrameLayout previewBox = new FrameLayout(this);
        previewBox.setBackground(roundedBackground(0xff10231e, 18));
        previewBox.setClipToOutline(true);
        preview = new RotationPreview(this);
        preview.setContentDescription(getString(R.string.video_preview));
        previewBox.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        previewHint = new TextView(this);
        previewHint.setTextSize(15);
        previewHint.setTextColor(Color.WHITE);
        previewHint.setGravity(Gravity.CENTER);
        previewHint.setPadding(dp(16), dp(8), dp(16), dp(8));
        previewHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        previewBox.addView(previewHint, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams previewLayout = new LinearLayout.LayoutParams(-1, dp(168));
        previewLayout.topMargin = dp(8);
        content.addView(previewBox, previewLayout);
        addText(content, R.string.manual_rotation_description, R.color.vrf_on_surface_variant);

        directions = (MaterialButtonToggleGroup) getLayoutInflater()
                .inflate(R.layout.rotation_choices, content, false);
        addDirection(R.string.turn_left, -90);
        addDirection(R.string.turn_right, 90);
        addDirection(R.string.turn_half, 180);
        directions.addOnButtonCheckedListener((group, id, checked) -> {
            View selected = group.findViewById(group.getCheckedButtonId());
            int degrees = selected == null ? 0 : (int) selected.getTag();
            if (degrees != state.degrees) {
                state.degrees = degrees;
                render();
            }
        });
        add(content, directions, 8);

        saveTurned = button(R.string.save_turned_copy, true, () -> startExport(Section.TURN));
        add(content, saveTurned, 8);
        turnFeedback = column();
        add(content, turnFeedback, 0);
    }

    private void addExportControls(LinearLayout content) {
        addHeading(content, R.string.export_settings, 22, R.color.vrf_on_surface, 0);
        addText(content, R.string.export_settings_description, R.color.vrf_on_surface_variant);
        settings = new ExportSettingsView(this, state.options, this::render);
        add(content, settings, 4);
        sizeSummary = label(14, R.color.vrf_on_surface_variant);
        add(content, sizeSummary, 8);
        exportCopy = button(R.string.export_copy, true, () -> startExport(Section.EXPORT));
        add(content, exportCopy, 12);
        exportFeedback = column();
        add(content, exportFeedback, 0);
    }

    private void addUtilityControls(LinearLayout content) {
        addText(content, tool.description, R.color.vrf_on_surface_variant);
        extra = new ExtraToolView(this, tool, () -> {
            if (feedback != null) {
                render();
            }
        }, this::pickAudio);
        if (tool == Tool.CROP) {
            cropPreview = new CropPreview(this, extra);
            cropPreview.setBackground(roundedBackground(0xff10231e, 18));
            cropPreview.setClipToOutline(true);
            LinearLayout.LayoutParams cropLayout = new LinearLayout.LayoutParams(-1, dp(280));
            cropLayout.topMargin = dp(10);
            content.addView(cropPreview, cropLayout);
        }
        add(content, extra, 8);
        utilitySave = button(R.string.export_copy, true, () -> startExport(Section.UTILITY));
        add(content, utilitySave, 12);
        utilityFeedback = column();
        add(content, utilityFeedback, 0);
    }

    private void addDirection(int text, int degrees) {
        MaterialButton option = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        option.setId(View.generateViewId());
        option.setAllCaps(false);
        option.setText(text);
        option.setTag(degrees);
        option.setMinHeight(dp(52));
        GlassStyle.button(option, false);
        directions.addView(option, new LinearLayout.LayoutParams(-1, -2));
        option.setMaxLines(2);
        option.setEllipsize(null);
        UiMotion.press(option);
        if (state.degrees == degrees) {
            directions.check(option.getId());
        }
    }

    private void addFeedback() {
        feedback = column();
        progress = new LinearProgressIndicator(this);
        progress.setIndeterminate(true);
        add(feedback, progress, 10);
        status = label(15, R.color.vrf_on_surface);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(feedback, status, 12);
        open = button(R.string.open_saved_video, false, this::openOutput);
        add(feedback, open, 10);
        saveElsewhere = button(R.string.save_elsewhere, false, this::pickSaveLocation);
        add(feedback, saveElsewhere, 6);
    }

    private void pickVideo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(tool == Tool.QUICK ? "video/mp4" : "video/*");
        startActivityForResult(intent, PICK_VIDEO);
    }

    private void pickAudio() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*");
        startActivityForResult(intent, PICK_AUDIO);
    }

    private void pickSaveLocation() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(state.outputMime)
                .putExtra(Intent.EXTRA_TITLE, state.outputName);
        startActivityForResult(intent, SAVE_ELSEWHERE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (request == SAVE_ELSEWHERE && state.output != null) {
            saveAt(data.getData());
        } else if (request == PICK_AUDIO && extra != null) {
            Uri audio = data.getData();
            extra.setAudio(audio, VideoExport.displayName(getContentResolver(), audio, "Replacement audio"));
        } else if (request == PICK_VIDEO) {
            state.input = data.getData();
            state.name = VideoExport.displayName(getContentResolver(), state.input, "Selected video");
            state.message = "";
            state.output = null;
            state.frame = null;
            state.sourceBytes = 0;
            state.durationMs = 0;
            state.freeBytes = -1;
            state.section = tool == Tool.TURN ? Section.TURN
                    : tool == Tool.EXPORT ? Section.EXPORT : extra == null ? Section.QUICK : Section.UTILITY;
            loadPreview();
            directions.clearChecked();
            render();
        }
    }

    private void loadPreview() {
        State job = state;
        Uri input = job.input;
        Context context = getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        boolean crop = tool == Tool.CROP;
        boolean needsFrame = tool == Tool.TURN || crop;
        if (job.previewWork != null) {
            job.previewWork.cancel(false);
        }
        int request = ++job.previewRequest;
        job.previewRequested = true;
        job.previewLoading = true;
        job.previewWork = PREVIEW_WORKER.submit(() -> {
            Bitmap frame = null;
            long duration = 0;
            float aspect = 0;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(context, input);
                String millis = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (millis != null) {
                    duration = Long.parseLong(millis);
                }
                if (needsFrame) {
                    frame = crop
                            ? VideoFrame.at(retriever, -1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                    PREVIEW_SIZE)
                            : rotationFrame(retriever, duration);
                }
                if (crop) {
                    int width = Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    int height = Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    String rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    boolean portraitHint = "90".equals(rotation) || "270".equals(rotation);
                    if (width > 0 && height > 0) {
                        aspect = portraitHint ? height / (float) width : width / (float) height;
                    }
                }
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not load video details", error);
            } finally {
                try {
                    retriever.release();
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Could not release video preview", error);
                }
            }
            long size = VideoExport.sourceSize(context.getContentResolver(), input);
            long freeBytes = availableSpace(context);
            long completedDuration = duration;
            float completedAspect = aspect;
            Bitmap completedFrame = frame;
            main.post(() -> {
                if (job.previewRequest == request) {
                    job.frame = completedFrame;
                    job.sourceBytes = size;
                    job.durationMs = completedDuration;
                    job.aspect = completedAspect;
                    job.freeBytes = freeBytes;
                    job.previewLoading = false;
                    job.previewWork = null;
                    job.notifyChanged();
                }
            });
        });
    }

    private static Bitmap rotationFrame(MediaMetadataRetriever retriever, long durationMs) {
        Bitmap frame = null;
        try {
            frame = VideoFrame.at(retriever, -1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    PREVIEW_SIZE);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not load the default preview frame", error);
        }
        if (frame == null) {
            long timeUs = Math.min(durationMs / 2, 1_000) * 1_000;
            frame = VideoFrame.at(retriever, timeUs, MediaMetadataRetriever.OPTION_CLOSEST,
                    PREVIEW_SIZE);
        }
        return frame;
    }

    private void startExport(Section section) {
        if (state.input == null || state.busy) {
            return;
        }

        boolean utility = section == Section.UTILITY;
        ExportOptions options = section == Section.TURN || section == Section.EXPORT
                ? settings.options(true) : null;
        if (!utility && section != Section.QUICK && options == null) {
            return;
        }
        ToolRequest request;
        try {
            request = utility ? extra.request(state.durationMs) : null;
        } catch (IllegalArgumentException error) {
            state.section = section;
            state.message = error.getMessage();
            render();
            return;
        }
        if (request != null && request.targetBytes > 0 && state.sourceBytes > 0
                && state.sourceBytes <= request.targetBytes) {
            state.section = section;
            state.message = getString(R.string.already_under_target);
            render();
            return;
        }
        String outputMime = request == null ? "video/mp4" : request.format.mime;
        boolean turning = section == Section.TURN;
        long estimate = utility ? request.targetBytes : options == null ? state.sourceBytes
                : options.estimatedBytes(state.durationMs, state.sourceBytes, turning);
        long available = availableSpace(this);
        state.section = section;
        state.freeBytes = available;
        state.output = null;
        if (available >= 0 && estimate > (section == Section.QUICK ? available : available / 2)) {
            state.message = getString(R.string.not_enough_space);
            render();
            return;
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            pendingExport = section;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_DOWNLOAD_ACCESS);
            return;
        }

        State job = state;
        Uri input = job.input;
        String name = job.name;
        Context context = getApplicationContext();
        ContentResolver resolver = context.getContentResolver();
        Handler main = new Handler(Looper.getMainLooper());
        job.busy = true;
        job.percent = -1;
        job.message = getString(switch (section) {
            case QUICK -> R.string.fixing_playback;
            case TURN -> R.string.turning_video;
            case EXPORT, UTILITY -> R.string.exporting_video;
        });
        render();

        VideoTranscode.Completion complete = (output, error) -> {
            String fileName = output == null ? null
                    : VideoExport.displayName(resolver, output, "video.mp4");
            String message = output == null ? error
                    : context.getString(R.string.saved_in_downloads, fileName);
            long freeBytes = availableSpace(context);
            main.post(() -> {
                job.busy = false;
                job.output = output;
                job.outputName = fileName;
                job.outputMime = outputMime;
                job.message = message;
                job.freeBytes = freeBytes;
                job.notifyChanged();
            });
        };

        if (request != null) {
            VideoTranscode.startUtility(context, input, name, request, job.durationMs, job.aspect,
                    percent -> updateProgress(job, percent), complete);
            return;
        }
        if (options != null) {
            VideoTranscode.start(context, input, name, turning ? job.degrees : 0, options,
                    percent -> updateProgress(job, percent), complete);
            return;
        }

        new Thread(() -> {
            try {
                Uri output = VideoExport.fix(context, input, name);
                complete.finish(output, context.getString(R.string.playback_rotation_already_normal));
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Export failed", error);
                String message = error instanceof IOException && error.getMessage() != null
                        ? error.getMessage()
                        : "Couldn't save a copy. Try another MP4 and check your available space.";
                complete.finish(null, message);
            }
        }, "mp4-orientation-fix").start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_DOWNLOAD_ACCESS || pendingExport == null) {
            return;
        }
        Section section = pendingExport;
        pendingExport = null;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startExport(section);
        } else {
            state.section = section;
            state.message = getString(R.string.download_permission_required);
            render();
        }
    }

    private static void updateProgress(State job, int percent) {
        if (job.percent != percent) {
            job.percent = percent;
            job.notifyChanged();
        }
    }

    private void saveAt(Uri destination) {
        State job = state;
        Uri source = job.output;
        Context context = getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        job.busy = true;
        job.percent = -1;
        job.message = getString(R.string.saving_elsewhere);
        render();
        new Thread(() -> {
            int message = R.string.saved_elsewhere;
            try {
                VideoExport.copyTo(context.getContentResolver(), source, destination);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Could not copy saved video", error);
                message = R.string.save_elsewhere_failed;
            }
            long freeBytes = availableSpace(context);
            String result = context.getString(message);
            main.post(() -> {
                job.busy = false;
                job.freeBytes = freeBytes;
                job.message = result;
                job.notifyChanged();
            });
        }, "copy-export-to-location").start();
    }

    private void openOutput() {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(state.output, state.outputMime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException error) {
            state.message = "Open your Downloads folder to find the saved video.";
            render();
        }
    }

    private void render() {
        selection.setText(state.name == null ? getString(R.string.no_video_selected) : state.name);
        choose.setEnabled(!state.busy);
        save.setEnabled(state.input != null && !state.busy);
        boolean canExport = state.input != null && !state.busy && !state.previewLoading;
        saveTurned.setEnabled(canExport && state.degrees != 0);
        exportCopy.setEnabled(canExport && settings.hasChanges());
        settings.setControlsEnabled(!state.busy);
        for (int i = 0; i < directions.getChildCount(); i++) {
            directions.getChildAt(i).setEnabled(state.input != null && !state.busy);
        }
        if (extra != null) {
            utilitySave.setEnabled(canExport);
            extra.setControlsEnabled(!state.busy);
            extra.setDuration(state.durationMs);
        }
        if (cropPreview != null) {
            cropPreview.setEnabled(!state.busy);
            cropPreview.show(state.frame);
        }
        renderPreview();
        renderSize();
        renderFeedback();
    }

    private void renderSize() {
        if (state.input == null) {
            sizeSummary.setText(R.string.choose_for_size);
            return;
        }
        ExportOptions options = settings.options(false);
        long estimate = options == null ? 0
                : options.estimatedBytes(state.durationMs, state.sourceBytes, false);
        String size = estimate == 0 ? getString(R.string.size_hint)
                : getString(R.string.estimated_size, Formatter.formatShortFileSize(this, estimate));
        if (state.freeBytes >= 0) {
            size += "\n" + getString(R.string.available_space,
                    Formatter.formatShortFileSize(this, state.freeBytes));
        }
        sizeSummary.setText(size);
    }

    private void renderFeedback() {
        LinearLayout destination = switch (state.section) {
            case QUICK -> quickFeedback;
            case TURN -> turnFeedback;
            case EXPORT -> exportFeedback;
            case UTILITY -> utilityFeedback;
        };
        if (destination == null) {
            return;
        }
        String message = state.busy && state.percent >= 0
                ? getString(R.string.progress_percent, state.message, state.percent) : state.message;
        int busyVisibility = state.busy ? View.VISIBLE : View.GONE;
        int messageVisibility = message.isEmpty() ? View.GONE : View.VISIBLE;
        int outputVisibility = !state.busy && state.output != null ? View.VISIBLE : View.GONE;
        if (feedback.getParent() != destination || progress.getVisibility() != busyVisibility
                || status.getVisibility() != messageVisibility || open.getVisibility() != outputVisibility) {
            UiMotion.layout(destination);
        }
        if (feedback.getParent() != destination) {
            if (feedback.getParent() instanceof LinearLayout current) {
                current.removeView(feedback);
            }
            destination.addView(feedback);
        }
        boolean indeterminate = state.percent < 0;
        if (progress.isIndeterminate() != indeterminate) {
            progress.setVisibility(View.INVISIBLE);
            progress.setIndeterminate(indeterminate);
        }
        if (!indeterminate) {
            progress.setProgressCompat(state.percent, true);
        }
        progress.setVisibility(busyVisibility);
        status.setText(message);
        status.setVisibility(messageVisibility);
        open.setVisibility(outputVisibility);
        saveElsewhere.setVisibility(open.getVisibility());
    }

    private void renderPreview() {
        Bitmap frame = state.frame;
        previewHint.setVisibility(frame == null ? View.VISIBLE : View.GONE);
        preview.setVisibility(frame == null ? View.INVISIBLE : View.VISIBLE);
        if (frame == null) {
            int text = R.string.preview_unavailable;
            if (state.input == null) {
                text = R.string.choose_for_preview;
            } else if (state.previewLoading) {
                text = R.string.loading_preview;
            }
            previewHint.setText(text);
        }

        preview.show(frame, state.degrees);
    }

    private static long availableSpace(Context context) {
        try {
            return new StatFs(context.getCacheDir().getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    private LinearLayout card(LinearLayout parent, boolean featured) {
        FrameLayout card = surface(featured ? R.color.vrf_primary_container : R.color.vrf_card,
                featured ? 32 : 24);
        LinearLayout content = column();
        content.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.addView(content, new FrameLayout.LayoutParams(-1, -2));
        add(parent, card, 14);
        return content;
    }

    private LinearLayout column() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private MaterialButton button(int text, boolean primary, Runnable action) {
        MaterialButton button = primary ? new MaterialButton(this)
                : new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setAllCaps(false);
        button.setText(text);
        GlassStyle.button(button, primary);
        UiMotion.press(button);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private void addHeading(LinearLayout parent, int text, int sp, int color, int top) {
        TextView heading = label(sp, color);
        heading.setTypeface(TITLE_TYPEFACE);
        ViewCompat.setAccessibilityHeading(heading, true);
        heading.setText(text);
        add(parent, heading, top);
    }

    private void addText(LinearLayout parent, int text, int color) {
        TextView description = label(16, color);
        description.setText(text);
        add(parent, description, 8);
    }

    private TextView label(int sp, int color) {
        TextView label = new TextView(this);
        label.setTextSize(sp);
        label.setTextColor(getColor(color));
        return label;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putParcelable("input", state.input);
        if (pendingExport != null) {
            out.putInt("pendingExport", pendingExport.ordinal());
        }
        out.putParcelable("output", state.output);
        out.putString("name", state.name);
        out.putString("outputName", state.outputName);
        out.putString("outputMime", state.outputMime);
        if (extra != null) {
            extra.save(out);
        }
        out.putInt("turn", state.degrees);
        out.putInt("section", state.section.ordinal());
        state.options.save(out);
    }

    @Override
    public void finish() {
        if (state != null && state.input != null) {
            setResult(RESULT_OK, new Intent().setData(state.input)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }
        super.finish();
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        return state;
    }

    @Override
    protected void onDestroy() {
        state.onChanged = null;
        if (isFinishing() && state.previewWork != null) {
            state.previewWork.cancel(false);
        }
        super.onDestroy();
    }

    private static final class State {
        Uri input;
        Uri output;
        String name;
        String outputName;
        String outputMime = "video/mp4";
        String message = "";
        Section section = Section.QUICK;
        int degrees;
        int percent = -1;
        long sourceBytes;
        long durationMs;
        float aspect;
        long freeBytes = -1;
        Bitmap frame;
        Future<?> previewWork;
        int previewRequest;
        boolean previewRequested;
        boolean previewLoading;
        boolean busy;
        final ExportSettingsView.Selection options = new ExportSettingsView.Selection();
        Runnable onChanged;

        void notifyChanged() {
            if (onChanged != null) {
                onChanged.run();
            }
        }
    }
}
