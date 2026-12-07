package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class UpdatesTest {
    private static final String HASH = "92c9433d9c7ccb82a2aaa3833279443a316ed4dcc27d56e22ec8cd418cd2bd9e";

    /** GitHub's answer for v1.4.0, cut down to the fields glasshome reads. */
    private static String latest() throws IOException {
        try (InputStream in = UpdatesTest.class.getResourceAsStream("/releases-latest.json")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static JSONObject latestJson() throws Exception {
        return new JSONObject(latest());
    }

    @Test
    public void readsTheRealRelease() throws Exception {
        Updates.Release r = Updates.parse(latest());
        assertNotNull(r);
        assertEquals("v1.4.0", r.tag);
        assertEquals("1.4.0", r.version);
        assertEquals("https://github.com/ambercaravalho/glasshome/releases/download/v1.4.0/glasshome-1.4.0.apk",
                r.apkUrl);
        assertEquals(r.apkUrl + ".sha256", r.shaUrl);
        assertEquals(332342, r.size);
        assertTrue(r.notes.contains("### Added"));
    }

    @Test
    public void takesFilesOnlyFromThisRepositorysRelease() throws Exception {
        JSONObject other = latestJson();
        other.getJSONArray("assets").getJSONObject(0).put("browser_download_url",
                "https://example.com/glasshome-1.4.0.apk");
        assertNull(Updates.parse(other.toString()));

        JSONObject otherTag = latestJson();
        otherTag.getJSONArray("assets").getJSONObject(0).put("browser_download_url",
                "https://github.com/ambercaravalho/glasshome/releases/download/v1.3.2/glasshome-1.4.0.apk");
        assertNull(Updates.parse(otherTag.toString()));

        JSONObject noHash = latestJson();
        noHash.getJSONArray("assets").remove(1);
        assertNull(Updates.parse(noHash.toString()));

        JSONObject huge = latestJson();
        huge.getJSONArray("assets").getJSONObject(0).put("size", Updates.MAX_APK + 1);
        assertNull(Updates.parse(huge.toString()));

        JSONObject none = latestJson();
        none.put("assets", new JSONArray());
        assertNull(Updates.parse(none.toString()));
    }

    @Test
    public void skipsDraftsAndPreReleases() throws Exception {
        assertNull(Updates.parse(latestJson().put("draft", true).toString()));
        assertNull(Updates.parse(latestJson().put("prerelease", true).toString()));
    }

    @Test(expected = IOException.class)
    public void aTagThatIsNotAVersionFails() throws Exception {
        Updates.parse(latestJson().put("tag_name", "v1.4.0-rc1").toString());
    }

    @Test(expected = IOException.class)
    public void notJsonFails() throws Exception {
        Updates.parse("<html>rate limited</html>");
    }

    @Test
    public void comparesVersionsAsNumbers() {
        assertTrue(Updates.newer("1.4.1", "1.4.0"));
        assertTrue(Updates.newer("1.10.0", "1.9.9"));
        assertTrue(Updates.newer("2.0.0", "1.99.99"));
        assertTrue(Updates.newer("v1.4.1", "1.4.0"));
        assertFalse(Updates.newer("1.4.0", "1.4.0"));
        assertFalse(Updates.newer("1.3.2", "1.4.0"));
        assertFalse(Updates.newer("nightly", "1.4.0"));
        assertTrue(Updates.newer("1.4.0", "1.4.0-local"));
        assertNull(Updates.version("1.4"));
        assertNull(Updates.version("1.4.0.1"));
    }

    @Test
    public void readsTheHashFile() {
        assertEquals(HASH, Updates.sha256(HASH + "  glasshome-1.4.0.apk\n", "glasshome-1.4.0.apk"));
        assertEquals(HASH, Updates.sha256(HASH.toUpperCase() + " *glasshome-1.4.0.apk", "glasshome-1.4.0.apk"));
        assertEquals(HASH, Updates.sha256(HASH, "glasshome-1.4.0.apk"));
        assertNull(Updates.sha256(HASH + "  glasshome-1.3.2.apk", "glasshome-1.4.0.apk"));
        assertNull(Updates.sha256(HASH.substring(1) + "  glasshome-1.4.0.apk", "glasshome-1.4.0.apk"));
        assertNull(Updates.sha256("Not Found", "glasshome-1.4.0.apk"));
        assertNull(Updates.sha256(null, "glasshome-1.4.0.apk"));
    }

    @Test
    public void checksAtMostOnceADayAndAnHourAfterAFailure() {
        long day = Updates.DAY_MS, hour = Updates.RETRY_MS, t = 1_800_000_000_000L;
        assertTrue(Updates.due(t, 0, 0));
        assertFalse(Updates.due(t + day - 1, t, 0));
        assertTrue(Updates.due(t + day, t, 0));
        assertFalse(Updates.due(t + hour - 1, t - day, t));
        assertTrue(Updates.due(t + hour, t - day, t));
        assertEquals(t + day, Updates.nextDue(t + 5, t, 0));
        assertEquals(t + hour, Updates.nextDue(t + 5, t - day, t));
        // A clock set back past the last check asks at once rather than waiting for the old time to come round.
        assertTrue(Updates.due(t - day, t, 0));
    }

    @Test
    public void notesArePlainLinesUpToTheInstallSection() throws Exception {
        List<String> notes = Updates.notes(Updates.parse(latest()).notes);
        assertEquals("Stremio on the Top Shelf: Continue Watching and your Library, kept fresh while Home is on "
                + "screen.", notes.get(0));
        assertEquals("Added", notes.get(1));
        assertTrue(notes.get(2).startsWith("\u2022 A Stremio Top Shelf. Stremio Origin's Top Shelf"));
        assertTrue(notes.get(2).endsWith("See Stremio Top Shelf."));
        assertTrue(notes.contains("Removed"));
        for (String line : notes) {
            assertFalse(line, line.contains("Install") || line.contains("SHA-256") || line.contains("**")
                    || line.contains("`") || line.contains("](") || line.contains("Full Changelog"));
        }
    }

    @Test
    public void notesAreCapped() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 100; i++) b.append("- line ").append(i).append('\n');
        assertEquals(Updates.MAX_NOTES, Updates.notes(b.toString()).size());
        assertTrue(Updates.notes(null).isEmpty());
    }
}
