package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.IOException;

/**
 * Asks GitHub for glasshome's latest release and keeps the answer in app-private storage, for Home's daily check
 * and Software Update's Check Now. Every method reads or writes storage, so call them off the main thread; only
 * {@link #check} uses the network.
 */
final class UpdateCheck {
    static final String PREFS = "updates";
    private static final String CHECKED = "checked_at", FAILED = "failed_at", TAG = "tag", VERSION = "version",
            NOTES = "notes", APK = "apk", SHA = "sha", SIZE = "size", NOTIFIED = "notified";

    private UpdateCheck() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** This glasshome's version name, such as "1.4.1". */
    static String installed(Context ctx) {
        PackageInfo p = info(ctx);
        return p != null && p.versionName != null ? p.versionName : "";
    }

    @SuppressWarnings("deprecation")
    static long installedCode(Context ctx) {
        PackageInfo p = info(ctx);
        if (p == null) return 0;
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static PackageInfo info(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** The latest release last seen, or null. */
    static Updates.Release latest(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String tag = p.getString(TAG, null), apk = p.getString(APK, null), sha = p.getString(SHA, null);
        if (tag == null || apk == null || sha == null) return null;
        return new Updates.Release(tag, p.getString(VERSION, ""), p.getString(NOTES, ""), apk, sha,
                p.getLong(SIZE, -1));
    }

    /** The latest release when it is newer than this glasshome, else null. */
    static Updates.Release available(Context ctx) {
        Updates.Release r = latest(ctx);
        return r != null && Updates.newer(r.version, installed(ctx)) ? r : null;
    }

    static long checkedAt(Context ctx) {
        return prefs(ctx).getLong(CHECKED, 0);
    }

    /** When Home's automatic check is next due, in wall-clock time. */
    static long nextDue(Context ctx, long now) {
        SharedPreferences p = prefs(ctx);
        return Updates.nextDue(now, p.getLong(CHECKED, 0), p.getLong(FAILED, 0));
    }

    /** Asks GitHub once for the latest release and keeps it; a failure is kept too, so Home waits an hour. */
    static Updates.Release check(Context ctx, Http http) throws IOException {
        Updates.Release r;
        try {
            r = Updates.parse(http.text(Updates.LATEST, Updates.API_HEADERS));
        } catch (IOException e) {
            prefs(ctx).edit().putLong(FAILED, System.currentTimeMillis()).apply();
            throw e;
        }
        SharedPreferences.Editor e = prefs(ctx).edit().putLong(CHECKED, System.currentTimeMillis()).remove(FAILED);
        if (r == null) {
            e.remove(TAG).remove(VERSION).remove(NOTES).remove(APK).remove(SHA).remove(SIZE);
        } else {
            e.putString(TAG, r.tag).putString(VERSION, r.version).putString(NOTES, r.notes).putString(APK, r.apkUrl)
                    .putString(SHA, r.shaUrl).putLong(SIZE, r.size);
        }
        e.apply();
        return r;
    }

    /** True the first time it is asked about {@code tag}, for Home's one message per version. */
    static boolean firstNotice(Context ctx, String tag) {
        SharedPreferences p = prefs(ctx);
        if (tag.equals(p.getString(NOTIFIED, null))) return false;
        p.edit().putString(NOTIFIED, tag).apply();
        return true;
    }

    /** Forgets everything, for Reset All Settings. */
    static boolean clear(Context ctx) {
        return prefs(ctx).edit().clear().commit();
    }
}
