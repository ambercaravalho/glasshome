package io.github.ambercaravalho.glasshome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

/** The TV's own settings screens (the main one, picture, and an app's info page), and the screensaver. */
final class SystemIntents {
    private static final ComponentName TV_SETTINGS =
            new ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings");

    private SystemIntents() {
    }

    static Intent settings(Context ctx) {
        return orTvSettings(ctx, new Intent(Settings.ACTION_SETTINGS));
    }

    static Intent picture(Context ctx) {
        return orTvSettings(ctx, new Intent(Settings.ACTION_DISPLAY_SETTINGS));
    }

    static Intent appInfo(String pkg) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
    }

    private static Intent orTvSettings(Context ctx, Intent standard) {
        PackageManager pm = ctx.getPackageManager();
        if (pm.resolveActivity(standard, PackageManager.MATCH_DEFAULT_ONLY) != null) return standard;
        return new Intent().setComponent(TV_SETTINGS);
    }

    static void open(Context ctx, Intent i) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(ctx, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    /** Fades to the screensaver, from Home or Home Settings. */
    static void startScreensaver(Activity from) {
        try {
            from.startActivity(new Intent(from, AerialActivity.class));
            Motion.fade(from);
        } catch (RuntimeException e) {
            Toast.makeText(from, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }
}
