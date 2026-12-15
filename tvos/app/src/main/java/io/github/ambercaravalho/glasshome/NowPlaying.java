package io.github.ambercaravalho.glasshome;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * What another app is playing, for the status pill's Now Playing: the TV's media sessions, which Android shows only
 * to an allowed notification listener ({@link NowPlayingListener}). Home watches them between {@link #start} in
 * onResume and {@link #stop} in onPause, and never otherwise. Cover art comes from the session's own picture or a
 * content URI on the TV, never from the network. Main thread, but for the plain-Java parts the tests use.
 */
final class NowPlaying {
    interface Listener {
        /** The track, its state or its cover changed, or there stopped being one. */
        void nowPlayingChanged();
    }

    /** One session's song as the pill shows it. Plain Java. */
    static final class Track {
        final String pkg, title, artist, album;
        /** A {@code PlaybackState} state, and the actions the app offers (0 when it says nothing). */
        final int state;
        final long actions;
        /** Milliseconds; the duration is 0 when unknown. {@code updatedAtMs} is on the elapsedRealtime clock. */
        final long durationMs, positionMs, updatedAtMs;
        final float speed;

        Track(String pkg, String title, String artist, String album, int state, long actions, long durationMs,
              long positionMs, long updatedAtMs, float speed) {
            this.pkg = pkg;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.state = state;
            this.actions = actions;
            this.durationMs = durationMs;
            this.positionMs = positionMs;
            this.updatedAtMs = updatedAtMs;
            this.speed = speed;
        }

        boolean playing() {
            return NowPlaying.playing(state);
        }

        /** Whether the app offers {@code action}; one that lists no actions at all is taken to offer them all. */
        boolean can(long action) {
            return actions == 0 || (actions & action) != 0;
        }

        boolean canPlayPause() {
            return can(PlaybackState.ACTION_PLAY_PAUSE) || can(playing() ? PlaybackState.ACTION_PAUSE
                    : PlaybackState.ACTION_PLAY);
        }
    }

    private final Context ctx;
    private final Handler main;
    private final Executor worker;
    private final Listener listener;
    private final int artSize;
    private final MediaSessionManager sessions;
    private final ComponentName component;
    private final List<MediaController> controllers = new ArrayList<>();
    private MediaController current;
    private Track track;
    private Bitmap art;
    private String artKey;
    private int artGeneration;
    private boolean started;

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::watch;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            update();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            update();
        }

        @Override
        public void onSessionDestroyed() {
            update();
        }
    };

    /** {@code artSize} is the side the cover is shown at, in pixels. */
    NowPlaying(Context ctx, Handler main, Executor worker, int artSize, Listener listener) {
        this.ctx = ctx;
        this.main = main;
        this.worker = worker;
        this.artSize = artSize;
        this.listener = listener;
        sessions = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
        component = component(ctx);
    }

    /** Starts watching the sessions, if glasshome is allowed to; Home calls it in onResume. */
    void start() {
        if (started || sessions == null) return;
        try {
            sessions.addOnActiveSessionsChangedListener(changed, component, main);
            started = true;
            watch(sessions.getActiveSessions(component));
        } catch (SecurityException e) {
            watch(null);
        }
    }

    /** Stops watching and forgets the track; Home calls it in onPause. */
    void stop() {
        if (started) {
            try {
                sessions.removeOnActiveSessionsChangedListener(changed);
            } catch (RuntimeException ignored) {
            }
        }
        started = false;
        watch(null);
    }

    /** The track to show, or null. */
    Track track() {
        return track;
    }

    /** Its cover, scaled for the panel, or null. */
    Bitmap art() {
        return art;
    }

    void playPause() {
        if (current == null || track == null) return;
        MediaController.TransportControls t = current.getTransportControls();
        if (track.playing()) t.pause();
        else t.play();
    }

    void previous() {
        if (current != null) current.getTransportControls().skipToPrevious();
    }

    void next() {
        if (current != null) current.getTransportControls().skipToNext();
    }

    /** The screen the app says shows what's playing, or null. */
    PendingIntent sessionActivity() {
        return current == null ? null : current.getSessionActivity();
    }

    private void watch(List<MediaController> list) {
        for (MediaController c : controllers) c.unregisterCallback(callback);
        controllers.clear();
        if (list != null) {
            for (MediaController c : list) {
                if (ctx.getPackageName().equals(c.getPackageName())) continue;
                c.registerCallback(callback, main);
                controllers.add(c);
            }
        }
        update();
    }

    private void update() {
        List<Track> tracks = new ArrayList<>(controllers.size());
        for (MediaController c : controllers) tracks.add(trackOf(c));
        int i = pick(tracks, ctx.getPackageName());
        current = i < 0 ? null : controllers.get(i);
        track = i < 0 ? null : tracks.get(i);
        loadArt();
        listener.nowPlayingChanged();
    }

    private static Track trackOf(MediaController c) {
        MediaMetadata md = c.getMetadata();
        PlaybackState ps = c.getPlaybackState();
        String title = null, artist = null, album = null;
        long duration = 0;
        if (md != null) {
            title = first(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            artist = first(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                    MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
            album = first(md, MediaMetadata.METADATA_KEY_ALBUM);
            duration = Math.max(0, md.getLong(MediaMetadata.METADATA_KEY_DURATION));
        }
        if (ps == null) return new Track(c.getPackageName(), title, artist, album, PlaybackState.STATE_NONE, 0, duration,
                0, 0, 0f);
        return new Track(c.getPackageName(), title, artist, album, ps.getState(), ps.getActions(), duration,
                ps.getPosition(), ps.getLastPositionUpdateTime(), ps.getPlaybackSpeed());
    }

    private static String first(MediaMetadata md, String... keys) {
        for (String k : keys) {
            CharSequence v = md.getText(k);
            if (v != null && v.toString().trim().length() > 0) return v.toString().trim();
        }
        return null;
    }

    /** Fetches the cover once per song and picture, scaled on the worker; a newer song drops an older cover. */
    private void loadArt() {
        Bitmap source = null;
        Uri uri = null;
        MediaMetadata md = current == null ? null : current.getMetadata();
        if (md != null) {
            for (String k : new String[] {MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART,
                    MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
                source = md.getBitmap(k);
                if (source != null) break;
            }
            if (source == null) {
                for (String k : new String[] {MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI,
                        MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI}) {
                    String s = md.getString(k);
                    if (s != null && localUri(s)) {
                        uri = Uri.parse(s);
                        break;
                    }
                }
            }
        }
        String key = track == null ? null : track.pkg + "\n" + track.title + "\n" + track.artist + "\n" + track.album
                + "\n" + (source != null ? "b" + System.identityHashCode(source) : uri);
        if (key == null ? artKey == null : key.equals(artKey)) return;
        artKey = key;
        art = null;
        int generation = ++artGeneration;
        if (source == null && uri == null) return;
        final Bitmap picture = source;
        final Uri link = uri;
        try {
            worker.execute(() -> {
                Bitmap b = picture != null ? scaled(picture, artSize) : decode(ctx.getContentResolver(), link, artSize);
                main.post(() -> {
                    if (generation != artGeneration || b == null) return;
                    art = b;
                    listener.nowPlayingChanged();
                });
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private static Bitmap scaled(Bitmap b, int size) {
        try {
            int w = b.getWidth(), h = b.getHeight();
            if (w <= 0 || h <= 0) return null;
            float s = (float) size / Math.min(w, h);
            if (s >= 1f) return b;
            return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), true);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap decode(ContentResolver cr, Uri uri, int size) {
        return Bitmaps.decodeSampled(() -> cr.openInputStream(uri), size, size);
    }

    // ---- access ---------------------------------------------------------------------------------

    static ComponentName component(Context ctx) {
        return new ComponentName(ctx, NowPlayingListener.class);
    }

    /** Whether the owner has allowed {@link NowPlayingListener}, so the sessions can be read. */
    static boolean allowed(Context ctx) {
        ComponentName c = component(ctx);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                NotificationManager nm = ctx.getSystemService(NotificationManager.class);
                return nm != null && nm.isNotificationListenerAccessGranted(c);
            }
            return listed(Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners"),
                    c.getPackageName(), c.getClassName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The TV's screen for allowing it, or null when the TV has none. */
    static Intent settingsIntent(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(ctx).flattenToString());
            if (pm.resolveActivity(detail, 0) != null) return detail;
        }
        Intent list = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        return pm.resolveActivity(list, 0) != null ? list : null;
    }

    // ---- plain Java, for the tests --------------------------------------------------------------

    /** Playing, or about to: buffering, seeking or skipping. */
    static boolean playing(int state) {
        switch (state) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_BUFFERING:
            case PlaybackState.STATE_CONNECTING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
            case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
            case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                return true;
            default:
                return false;
        }
    }

    /**
     * The track to show, by index: the first that is playing, else the first that is paused; only one with a title,
     * and never {@code self}'s. -1 when there is none.
     */
    static int pick(List<Track> tracks, String self) {
        int paused = -1;
        for (int i = 0; i < tracks.size(); i++) {
            Track t = tracks.get(i);
            if (t == null || t.title == null || t.title.isEmpty() || t.pkg.equals(self)) continue;
            if (t.playing()) return i;
            if (paused < 0 && t.state == PlaybackState.STATE_PAUSED) paused = i;
        }
        return paused;
    }

    /** Where playback is at {@code nowMs} (elapsedRealtime), moving on from the app's last report while playing. */
    static long position(Track t, long nowMs) {
        long p = t.positionMs;
        if (t.state == PlaybackState.STATE_PLAYING && t.updatedAtMs > 0 && nowMs > t.updatedAtMs) {
            p += (long) ((nowMs - t.updatedAtMs) * t.speed);
        }
        if (t.durationMs > 0) p = Math.min(p, t.durationMs);
        return Math.max(0, p);
    }

    /** How far through, 0 to 1; 0 when the duration is unknown. */
    static float progress(long positionMs, long durationMs) {
        if (durationMs <= 0) return 0f;
        return Math.max(0f, Math.min(1f, (float) positionMs / durationMs));
    }

    /** "0:32", or "1:02:05" past an hour. */
    static String elapsed(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = (s / 60) % 60, sec = s % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /** "-4:48", or "" when the duration is unknown. */
    static String remaining(long positionMs, long durationMs) {
        if (durationMs <= 0) return "";
        return "-" + elapsed(Math.max(0, durationMs - positionMs));
    }

    /** Whether {@code setting} (Android 8.0's colon-separated list of allowed listeners) names the listener. */
    static boolean listed(String setting, String pkg, String cls) {
        if (setting == null) return false;
        String full = pkg + "/" + cls;
        String shortName = cls.startsWith(pkg + ".") ? pkg + "/" + cls.substring(pkg.length()) : full;
        for (String entry : setting.split(":")) {
            String e = entry.trim();
            if (e.equals(full) || e.equals(shortName)) return true;
        }
        return false;
    }

    /** Only a picture on the TV itself: a content provider or an app's resource, never a web address. */
    static boolean localUri(String uri) {
        String u = uri.trim().toLowerCase(Locale.ROOT);
        return u.startsWith("content://") || u.startsWith("android.resource://");
    }
}
