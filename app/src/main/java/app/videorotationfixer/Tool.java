package app.videorotationfixer;

enum Tool {
    QUICK(R.string.featured_fix, R.string.home_quick, R.drawable.rotation_mark),
    TURN(R.string.manual_rotation, R.string.home_turn, R.drawable.tool_turn),
    EXPORT(R.string.export_settings, R.string.home_export, R.drawable.tool_export),
    COMPRESS(R.string.compress, R.string.home_compress, R.drawable.tool_compress),
    CROP(R.string.crop, R.string.home_crop, R.drawable.tool_crop),
    TRIM(R.string.trim, R.string.home_trim, R.drawable.tool_trim),
    AUDIO(R.string.audio_tools, R.string.home_audio, R.drawable.tool_audio),
    SPEED(R.string.speed, R.string.home_speed, R.drawable.tool_speed),
    CONVERT(R.string.convert, R.string.home_convert, R.drawable.tool_convert);

    final int title;
    final int description;
    final int icon;

    Tool(int title, int description, int icon) {
        this.title = title;
        this.description = description;
        this.icon = icon;
    }
}
