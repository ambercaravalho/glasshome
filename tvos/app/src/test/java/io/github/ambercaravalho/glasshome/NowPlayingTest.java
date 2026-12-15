package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.media.session.PlaybackState;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class NowPlayingTest {
    private static final String SELF = "io.github.ambercaravalho.glasshome";

    private static NowPlaying.Track track(String pkg, String title, int state) {
        return new NowPlaying.Track(pkg, title, "Artist", "Album", state, 0, 300_000, 32_000, 10_000, 1f);
    }

    private static NowPlaying.Track at(int state, long duration, long position, long updatedAt, float speed) {
        return new NowPlaying.Track("com.example.music", "Song", null, null, state, 0, duration, position, updatedAt,
                speed);
    }

    @Test
    public void picksThePlayingSessionOverAPausedOne() {
        NowPlaying.Track paused = track("com.example.a", "Paused", PlaybackState.STATE_PAUSED);
        NowPlaying.Track playing = track("com.example.b", "Playing", PlaybackState.STATE_PLAYING);
        assertEquals(1, NowPlaying.pick(Arrays.asList(paused, playing), SELF));
        assertEquals(0, NowPlaying.pick(Arrays.asList(paused, track("com.example.c", "Stopped",
                PlaybackState.STATE_STOPPED)), SELF));
        NowPlaying.Track buffering = track("com.example.d", "Buffering", PlaybackState.STATE_BUFFERING);
        assertEquals(1, NowPlaying.pick(Arrays.asList(paused, buffering), SELF));
    }

    @Test
    public void picksNothingWithoutATitleOrFromGlasshome() {
        assertEquals(-1, NowPlaying.pick(Collections.emptyList(), SELF));
        assertEquals(-1, NowPlaying.pick(Arrays.asList(track("com.example.a", null, PlaybackState.STATE_PLAYING),
                track("com.example.b", "", PlaybackState.STATE_PAUSED)), SELF));
        assertEquals(-1, NowPlaying.pick(Collections.singletonList(track(SELF, "Ours", PlaybackState.STATE_PLAYING)),
                SELF));
        assertEquals(-1, NowPlaying.pick(Arrays.asList(track("com.example.a", "Stopped", PlaybackState.STATE_STOPPED),
                track("com.example.b", "None", PlaybackState.STATE_NONE),
                track("com.example.c", "Error", PlaybackState.STATE_ERROR)), SELF));
    }

    @Test
    public void positionMovesOnOnlyWhilePlaying() {
        assertEquals(37_000, NowPlaying.position(at(PlaybackState.STATE_PLAYING, 300_000, 32_000, 10_000, 1f), 15_000));
        assertEquals(42_000, NowPlaying.position(at(PlaybackState.STATE_PLAYING, 300_000, 32_000, 10_000, 2f), 15_000));
        assertEquals(32_000, NowPlaying.position(at(PlaybackState.STATE_PAUSED, 300_000, 32_000, 10_000, 1f), 15_000));
        assertEquals(32_000, NowPlaying.position(at(PlaybackState.STATE_PLAYING, 300_000, 32_000, 10_000, 1f), 5_000));
    }

    @Test
    public void positionStopsAtTheEndAndNeverGoesBelowZero() {
        assertEquals(300_000, NowPlaying.position(at(PlaybackState.STATE_PLAYING, 300_000, 299_000, 10_000, 1f),
                20_000));
        assertEquals(400_000, NowPlaying.position(at(PlaybackState.STATE_PLAYING, 0, 390_000, 10_000, 1f), 20_000));
        assertEquals(0, NowPlaying.position(at(PlaybackState.STATE_REWINDING, 300_000, -5_000, 10_000, -1f), 20_000));
    }

    @Test
    public void progressIsAFractionOfTheDuration() {
        assertEquals(0.5f, NowPlaying.progress(150_000, 300_000), 0.0001f);
        assertEquals(0f, NowPlaying.progress(150_000, 0), 0f);
        assertEquals(1f, NowPlaying.progress(400_000, 300_000), 0f);
    }

    @Test
    public void formatsTimesAsTvOsDoes() {
        assertEquals("0:32", NowPlaying.elapsed(32_000));
        assertEquals("0:00", NowPlaying.elapsed(-1));
        assertEquals("4:48", NowPlaying.elapsed(288_999));
        assertEquals("1:02:05", NowPlaying.elapsed(3_725_000));
        assertEquals("-4:48", NowPlaying.remaining(32_000, 320_000));
        assertEquals("-0:00", NowPlaying.remaining(330_000, 320_000));
        assertEquals("", NowPlaying.remaining(32_000, 0));
    }

    @Test
    public void controlsFollowTheAppsActions() {
        NowPlaying.Track all = at(PlaybackState.STATE_PLAYING, 0, 0, 0, 1f);
        assertTrue(all.can(PlaybackState.ACTION_SKIP_TO_NEXT));
        assertTrue(all.canPlayPause());
        NowPlaying.Track pauseOnly = new NowPlaying.Track("p", "Song", null, null, PlaybackState.STATE_PLAYING,
                PlaybackState.ACTION_PAUSE, 0, 0, 0, 1f);
        assertTrue(pauseOnly.canPlayPause());
        assertFalse(pauseOnly.can(PlaybackState.ACTION_SKIP_TO_NEXT));
        NowPlaying.Track pausedWithoutPlay = new NowPlaying.Track("p", "Song", null, null, PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PAUSE, 0, 0, 0, 1f);
        assertFalse(pausedWithoutPlay.canPlayPause());
    }

    @Test
    public void readsAndroid8sListOfAllowedListeners() {
        String cls = SELF + ".NowPlayingListener";
        assertTrue(NowPlaying.listed("com.other/.Listener:" + SELF + "/" + cls, SELF, cls));
        assertTrue(NowPlaying.listed(SELF + "/.NowPlayingListener", SELF, cls));
        assertFalse(NowPlaying.listed("com.other/.Listener", SELF, cls));
        assertFalse(NowPlaying.listed(null, SELF, cls));
        assertFalse(NowPlaying.listed("", SELF, cls));
    }

    @Test
    public void coversComeOnlyFromTheTv() {
        assertTrue(NowPlaying.localUri("content://media/external/audio/albumart/1"));
        assertTrue(NowPlaying.localUri("android.resource://com.example.music/drawable/cover"));
        assertFalse(NowPlaying.localUri("https://example.com/cover.jpg"));
        assertFalse(NowPlaying.localUri("http://example.com/cover.jpg"));
        assertFalse(NowPlaying.localUri("file:///sdcard/cover.jpg"));
    }
}
