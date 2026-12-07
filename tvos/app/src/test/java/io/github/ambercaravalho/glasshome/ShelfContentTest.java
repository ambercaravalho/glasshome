package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ShelfContentTest {
    private static ShelfImage image(String key) {
        return new ShelfImage() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public InputStream open(Context ctx) {
                return new ByteArrayInputStream(new byte[0]);
            }
        };
    }

    private static ShelfItem item(String title) {
        return new ShelfItem(title, title, null, ShelfItem.Shape.WIDE, image("img-" + title), null);
    }

    private static List<ShelfItem> items(int n) {
        List<ShelfItem> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(item("t" + i));
        return out;
    }

    @Test
    public void nothingIsEmpty() {
        assertSame(ShelfContent.EMPTY, ShelfContent.of(null));
        assertSame(ShelfContent.EMPTY, ShelfContent.of(Collections.emptyList()));
        assertTrue(ShelfContent.EMPTY.isEmpty());
    }

    @Test
    public void capsSectionsAndItems() {
        List<ShelfSection> sections = new ArrayList<>();
        for (int i = 0; i < 5; i++) sections.add(new ShelfSection("s" + i, items(30)));
        ShelfContent c = ShelfContent.of(sections);
        assertEquals(ShelfContent.MAX_SECTIONS, c.sections.size());
        for (ShelfSection s : c.sections) assertEquals(ShelfContent.MAX_ITEMS, s.items.size());
        assertEquals(ShelfContent.MAX_SECTIONS * ShelfContent.MAX_ITEMS, c.items().size());
    }

    @Test
    public void dropsItemsWithoutTitleOrPictureAndEmptySections() {
        ShelfItem noTitle = new ShelfItem("a", "  ", null, ShelfItem.Shape.WIDE, image("a"), null);
        ShelfItem noImage = new ShelfItem("b", "B", null, ShelfItem.Shape.WIDE, null, null);
        ShelfItem noKey = new ShelfItem("c", "C", null, ShelfItem.Shape.WIDE, image(null), null);
        ShelfContent c = ShelfContent.of(Arrays.asList(
                new ShelfSection("empty", Arrays.asList(noTitle, noImage, noKey, null)),
                null,
                new ShelfSection("kept", Arrays.asList(noTitle, item("ok")))));
        assertEquals(1, c.sections.size());
        assertEquals("kept", c.sections.get(0).title);
        assertEquals(1, c.sections.get(0).items.size());
        assertEquals("ok", c.sections.get(0).items.get(0).title);
    }

    @Test
    public void putsTextOnOneShortLine() {
        assertEquals("Two words", ShelfContent.text("  Two\n\twords "));
        assertNull(ShelfContent.text(" \n "));
        assertNull(ShelfContent.text(null));
        StringBuilder longTitle = new StringBuilder();
        for (int i = 0; i < 100; i++) longTitle.append('x');
        String cut = ShelfContent.text(longTitle.toString());
        assertEquals(ShelfContent.MAX_TITLE, cut.length());
        assertTrue(cut.endsWith("\u2026"));
    }

    @Test
    public void keepsOnlyLinksAnAppCanOpenAsAPage() {
        assertEquals("https://www.youtube.com/watch?v=abc", ShelfContent.link(" https://www.youtube.com/watch?v=abc "));
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", ShelfContent.link("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"));
        assertEquals("stremio:///detail/movie/tt0111161", ShelfContent.link("stremio:///detail/movie/tt0111161"));
        assertNull(ShelfContent.link("file:///sdcard/secret.txt"));
        assertNull(ShelfContent.link("content://com.android.contacts/contacts"));
        String channel = "content://android.media.tv/channel/42";
        assertEquals(channel, ShelfContent.link(" " + channel + " "));
        assertTrue(ShelfContent.isTvChannel("content://android.media.tv/channel/42"));
        assertNull(ShelfContent.link("content://android.media.tv/program/42"));
        assertNull(ShelfContent.link("content://android.media.tv/channel/42/logo"));
        assertNull(ShelfContent.link("content://android.media.tv/channel/"));
        assertNull(ShelfContent.link("content://android.media.tv.evil/channel/42"));
        assertFalse(ShelfContent.isTvChannel("https://www.youtube.com/watch?v=abc"));
        assertNull(ShelfContent.link("intent:#Intent;component=com.android.settings/.Settings;end"));
        assertNull(ShelfContent.link("JavaScript:alert(1)"));
        assertNull(ShelfContent.link("no scheme here"));
        assertNull(ShelfContent.link("https:"));
        assertNull(ShelfContent.link(null));
    }

    @Test
    public void keepsOnlyActionsShapedLikeAnIntentAction() {
        assertEquals("android.settings.WIFI_SETTINGS", ShelfContent.action(" android.settings.WIFI_SETTINGS "));
        assertEquals("com.example.app.action.OPEN", ShelfContent.action("com.example.app.action.OPEN"));
        assertNull(ShelfContent.action("WIFI_SETTINGS"));
        assertNull(ShelfContent.action("android.settings.wifi"));
        assertNull(ShelfContent.action("android.settings.WIFI SETTINGS"));
        assertNull(ShelfContent.action("intent:#Intent;action=android.settings.WIFI_SETTINGS;end"));
        assertNull(ShelfContent.action("https://example.com/A"));
        StringBuilder longAction = new StringBuilder("android.settings.");
        for (int i = 0; i < 100; i++) longAction.append('A');
        assertNull(ShelfContent.action(longAction.toString()));
        assertNull(ShelfContent.action(null));
        ShelfItem setting = new ShelfItem("s", "Wi-Fi", null, ShelfItem.Shape.WIDE, image("wifi"), null, null,
                "android.settings.WIFI_SETTINGS");
        ShelfItem bad = new ShelfItem("b", "Bad", null, ShelfItem.Shape.WIDE, image("bad"), null, null, "rm -rf");
        List<ShelfItem> kept = ShelfContent.of(Collections.singletonList(
                new ShelfSection("s", Arrays.asList(setting, bad)))).sections.get(0).items;
        assertEquals("android.settings.WIFI_SETTINGS", kept.get(0).action);
        assertNull(kept.get(1).action);
    }

    @Test
    public void cleansWhatACardAsksAMusicAppToPlay() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) longName.append('x');
        ShelfItem.Play raw = new ShelfItem.Play(null, "  Some\n Song ", longName.toString(), " ");
        ShelfItem song = new ShelfItem("s", "Song", null, ShelfItem.Shape.SQUARE, image("song"), null, null, null,
                raw);
        ShelfItem untitled = new ShelfItem("u", "Untitled", null, ShelfItem.Shape.SQUARE, image("u"), null, null,
                null, new ShelfItem.Play(ShelfItem.Play.Kind.ALBUM, " ", "Artist", null));
        List<ShelfItem> kept = ShelfContent.of(Collections.singletonList(
                new ShelfSection("s", Arrays.asList(song, untitled)))).sections.get(0).items;
        ShelfItem.Play p = kept.get(0).play;
        assertEquals(ShelfItem.Play.Kind.TRACK, p.kind);
        assertEquals("Some Song", p.title);
        assertEquals(ShelfContent.MAX_PLAY, p.artist.length());
        assertNull(p.album);
        assertEquals("Some Song " + p.artist, p.query());
        assertNull(kept.get(1).play);
        assertNull(ShelfContent.play(null));
        assertEquals("Blue", new ShelfItem.Play(ShelfItem.Play.Kind.ALBUM, "Blue", null, null).query());
    }

    @Test
    public void defaultsTheIdAndCleansEachItem() {
        ShelfItem raw = new ShelfItem(null, " Title ", "  ", null, image("pic"), "file:///x");
        ShelfItem i = ShelfContent.of(Collections.singletonList(
                new ShelfSection(" ", Collections.singletonList(raw)))).sections.get(0).items.get(0);
        assertEquals("pic", i.id);
        assertEquals("Title", i.title);
        assertNull(i.subtitle);
        assertEquals(ShelfItem.Shape.WIDE, i.shape);
        assertNull(i.link);
        assertNull(i.backdrop);
    }

    @Test
    public void keepsTheBackdropWhenItHasAKey() {
        ShelfImage backdrop = image("wide");
        ShelfItem with = new ShelfItem("a", "A", null, ShelfItem.Shape.POSTER, image("poster"), null, backdrop);
        ShelfItem keyless = new ShelfItem("b", "B", null, ShelfItem.Shape.POSTER, image("poster2"), null, image(null));
        List<ShelfItem> kept = ShelfContent.of(Collections.singletonList(
                new ShelfSection("s", Arrays.asList(with, keyless)))).sections.get(0).items;
        assertSame(backdrop, kept.get(0).backdrop);
        assertNull(kept.get(1).backdrop);
        assertEquals("poster2", kept.get(1).image.key());
    }
}
