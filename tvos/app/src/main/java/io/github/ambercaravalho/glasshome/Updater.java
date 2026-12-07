package io.github.ambercaravalho.glasshome;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Downloads a release, checks it is glasshome, newer and signed with the same key as this one, and hands it to
 * Android's installer, which asks the owner to confirm. Runs only when the owner chooses Download and Install;
 * every method but {@link #canInstall} and {@link #allowInstalls} blocks, so call them on a worker thread.
 */
final class Updater {
    /** Sent back to {@link SettingsActivity} with the installer's status. */
    static final String ACTION_STATUS = "io.github.ambercaravalho.glasshome.action.UPDATE_STATUS";

    /** Why an update can't go ahead, as a string Software Update shows. */
    static final class Failure extends IOException {
        final int message;

        Failure(int message) {
            super("update refused");
            this.message = message;
        }
    }

    private Updater() {
    }

    static File dir(Context ctx) {
        return new File(ctx.getCacheDir(), "update");
    }

    /** Deletes downloaded updates, for Reset All Settings and before a new download. */
    static void clear(Context ctx) {
        File[] files = dir(ctx).listFiles();
        if (files != null) for (File f : files) if (!f.delete()) f.deleteOnExit();
    }

    /** Downloads {@code r}'s APK and checks it; the file is ready for {@link #install}. */
    static File download(Context ctx, Http http, Updates.Release r, Http.Progress progress) throws IOException {
        File dir = dir(ctx);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no cache folder");
        clear(ctx);
        String name = Updates.apkName(r.version);
        String expected = Updates.sha256(http.text(r.shaUrl), name);
        if (expected == null) throw new Failure(R.string.su_failed_bad_file);
        File apk = new File(dir, name);
        http.file(r.apkUrl, apk, Updates.MAX_APK, progress, Updates.APK_TYPES);
        try {
            if (!expected.equals(sha256(apk))) throw new Failure(R.string.su_failed_bad_file);
            verify(ctx, apk);
        } catch (IOException e) {
            if (!apk.delete()) apk.deleteOnExit();
            throw e;
        }
        return apk;
    }

    static String sha256(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            StringBuilder b = new StringBuilder();
            for (byte x : md.digest()) b.append(String.format(Locale.ROOT, "%02x", x & 0xFF));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("no SHA-256");
        }
    }

    /**
     * Refuses anything but this package at a higher versionCode, signed by exactly the certificates the installed
     * glasshome is signed with. Android refuses another key too, but only after the owner confirms, and without
     * saying why.
     */
    @SuppressWarnings("deprecation")
    static void verify(Context ctx, File apk) throws IOException {
        PackageManager pm = ctx.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo update = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (update == null || !ctx.getPackageName().equals(update.packageName)) {
            throw new Failure(R.string.su_failed_bad_file);
        }
        long code = Build.VERSION.SDK_INT >= 28 ? update.getLongVersionCode() : update.versionCode;
        if (code <= UpdateCheck.installedCode(ctx)) throw new Failure(R.string.su_failed_not_newer);
        PackageInfo installed;
        try {
            installed = pm.getPackageInfo(ctx.getPackageName(), flags);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("not installed");
        }
        Set<String> want = signers(installed), got = signers(update);
        if (want.isEmpty() || !want.equals(got)) throw new Failure(R.string.su_failed_other_key);
    }

    @SuppressWarnings("deprecation")
    private static Set<String> signers(PackageInfo p) {
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28) {
            sigs = p.signingInfo != null ? p.signingInfo.getApkContentsSigners() : null;
        } else {
            sigs = p.signatures;
        }
        Set<String> out = new HashSet<>();
        if (sigs != null) for (Signature s : sigs) out.add(Arrays.toString(s.toByteArray()));
        return out;
    }

    /** Whether Android lets glasshome install apps: the "Install unknown apps" switch, or the script's appops. */
    static boolean canInstall(Context ctx) {
        return ctx.getPackageManager().canRequestPackageInstalls();
    }

    /** The TV's "Install unknown apps" page for glasshome, or null when the TV hides it. */
    static Intent allowInstalls(Context ctx) {
        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + ctx.getPackageName()));
        return i.resolveActivity(ctx.getPackageManager()) != null ? i : null;
    }

    /** Writes {@code apk} into an installer session and commits it; the status comes back to Home Settings. */
    static void install(Context ctx, File apk) throws IOException {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        params.setSize(apk.length());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (OutputStream out = session.openWrite("glasshome.apk", 0, apk.length());
                 InputStream in = new FileInputStream(apk)) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent status = new Intent(ctx, SettingsActivity.class).setAction(ACTION_STATUS)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, status,
                    PendingIntent.FLAG_UPDATE_CURRENT | mutable);
            session.commit(pi.getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
    }
}
