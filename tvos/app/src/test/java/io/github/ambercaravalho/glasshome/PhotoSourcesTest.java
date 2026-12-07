package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** The built-in photo sources, the categories the settings choose, and what a {@link Photo} keeps. */
public class PhotoSourcesTest {

    @Test
    public void builtInSourcesHaveStableIdsAndDefaultCategories() {
        Pattern id = Pattern.compile("[a-z0-9-]+");
        Set<String> ids = new HashSet<>();
        for (PhotoSource s : PhotoSources.ALL) {
            assertTrue(s.id(), id.matcher(s.id()).matches());
            assertTrue("two sources are " + s.id(), ids.add(s.id()));
            assertNotNull(s.label());
            Set<String> cats = new HashSet<>();
            boolean anyDefault = false;
            for (PhotoCategory c : s.categories()) {
                assertTrue(c.id, id.matcher(c.id).matches());
                assertTrue("two categories are " + c.id, cats.add(c.id));
                anyDefault |= c.byDefault;
            }
            assertTrue(s.id() + " has no default category", anyDefault);
        }
        assertEquals("wikimedia", PhotoSources.ALL.get(0).id());
        assertEquals(Config.DEFAULT_SOURCE, PhotoSources.ALL.get(0).id());
        assertTrue(PhotoSources.byId("unsplash").needsKey());
        assertNotNull(PhotoSources.byId("unsplash").keySite());
        assertFalse(PhotoSources.byId("wikimedia").needsKey());
    }

    @Test
    public void anUnknownSourceIsTheDefault() {
        assertEquals("wikimedia", PhotoSources.byId("gone").id());
        assertEquals("wikimedia", PhotoSources.byId(null).id());
        assertEquals("artic", PhotoSources.byId("artic").id());
    }

    @Test
    public void noChoiceForASourceMeansItsDefaults() {
        PhotoSource nasa = PhotoSources.byId("nasa");
        List<PhotoCategory> defaults = new ArrayList<>();
        for (PhotoCategory c : nasa.categories()) if (c.byDefault) defaults.add(c);
        assertEquals(defaults, PhotoSources.chosen(Collections.emptyList(), nasa));
        assertEquals(defaults, PhotoSources.chosen(Arrays.asList("wikimedia/coasts", "nasa/unknown"), nasa));
        List<PhotoCategory> one = PhotoSources.chosen(Arrays.asList("nasa/aurora"), nasa);
        assertEquals(1, one.size());
        assertEquals("aurora", one.get(0).id);
    }

    @Test
    public void togglingKeepsOtherSourcesAndRefusesTheLastOne() {
        PhotoSource nasa = PhotoSources.byId("nasa");
        PhotoCategory aurora = PhotoSources.chosen(Arrays.asList("nasa/aurora"), nasa).get(0);
        List<String> chosen = Arrays.asList("wikimedia/coasts", "nasa/aurora");
        assertNull(PhotoSources.toggled(chosen, nasa, aurora));

        PhotoCategory first = nasa.categories().get(0);
        assertEquals(Arrays.asList("wikimedia/coasts", "nasa/" + first.id, "nasa/aurora"),
                PhotoSources.toggled(chosen, nasa, first));

        List<String> fromDefaults = PhotoSources.toggled(Collections.emptyList(), nasa, aurora);
        assertNotNull(fromDefaults);
        assertTrue(fromDefaults.contains("nasa/aurora"));
        assertEquals(PhotoSources.chosen(Collections.emptyList(), nasa).size() + 1, fromDefaults.size());
    }

    @Test
    public void onlyBigWidePicturesFit() {
        assertTrue(Photo.fits(3840, 2160));
        assertTrue(Photo.fits(1920, 1080));
        assertFalse(Photo.fits(1600, 900));
        assertFalse(Photo.fits(3000, 3000));
        assertFalse(Photo.fits(4000, 3200));
        assertFalse(Photo.fits(3000, 0));
    }

    @Test
    public void plainTextFromHtml() {
        assertEquals("Didier Descouens", Photo.plain("<a href=\"//commons.wikimedia.org/wiki/User:D\" title=\"User:D\">Didier"
                + "\n  Descouens</a>"));
        assertEquals("Rock & Roll \"quoted\" it's <ok>", Photo.plain("Rock &amp; Roll &quot;quoted&quot; it&#39;s &lt;ok&gt;"));
        assertEquals("caf\u00e9 \u2014 a b", Photo.plain("caf&#xE9; &#8212;&nbsp;a&nbsp; b"));
        assertEquals("&bogus; stays", Photo.plain("&bogus; stays"));
        assertEquals("", Photo.plain(null));
    }

    @Test
    public void longTextIsShortenedAtAWord() {
        String s = Photo.shorten("one two three four five", 12);
        assertEquals("one two\u2026", s);
        assertEquals("short", Photo.shorten(" short ", 12));
        assertEquals("", Photo.shorten(null, 12));
        assertTrue(new Photo("a", "https://x/a.jpg", 1, 1, repeat('x', 200), null, null).title.length() <= 90);
    }

    @Test
    public void photosSurviveTheirJson() {
        Photo p = new Photo("nasa:PIA1", "https://example.org/a.jpg", 3000, 1500, "Nebula", "NASA/JPL", "https://example.org/t");
        Photo back = Photo.fromJson(p.toJson());
        assertNotNull(back);
        assertEquals(p.id, back.id);
        assertEquals(p.url, back.url);
        assertEquals(3000, back.width);
        assertEquals("Nebula", back.title);
        assertEquals("NASA/JPL", back.credit);
        assertEquals("https://example.org/t", back.trackUrl);

        Photo plain = Photo.fromJson(new Photo("x", "http://example.org/a.jpg", 1, 1, "", "", null).toJson());
        assertNull(plain);
        assertNull(Photo.fromJson(null));
    }

    private static String repeat(char c, int n) {
        char[] a = new char[n];
        Arrays.fill(a, c);
        return new String(a);
    }
}
