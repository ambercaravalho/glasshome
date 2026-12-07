package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ReleaseNotesTest {
    /** The notes of v1.4.0 as GitHub gives them. */
    private static String notes() throws IOException {
        try (InputStream in = ReleaseNotesTest.class.getResourceAsStream("/releases-latest.json")) {
            assertNotNull(in);
            Updates.Release r = Updates.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertNotNull(r);
            return r.notes;
        }
    }

    private static List<String> texts(List<ReleaseNotes.Block> blocks, ReleaseNotes.Kind kind) {
        List<String> out = new ArrayList<>();
        for (ReleaseNotes.Block b : blocks) if (b.kind == kind) out.add(b.text());
        return out;
    }

    @Test
    public void readsTheRealNotesUpToTheInstallSection() throws Exception {
        List<ReleaseNotes.Block> blocks = ReleaseNotes.parse(notes());
        ReleaseNotes.Block first = blocks.get(0);
        assertEquals(ReleaseNotes.Kind.PARAGRAPH, first.kind);
        assertEquals("Stremio on the Top Shelf: Continue Watching and your Library, kept fresh while Home is on "
                + "screen.", first.text());
        List<String> headings = texts(blocks, ReleaseNotes.Kind.HEADING);
        assertEquals(Arrays.asList("Added", "Changed", "Removed"), headings);
        assertEquals(6, texts(blocks, ReleaseNotes.Kind.BULLET).size());
        for (ReleaseNotes.Block b : blocks) {
            String t = b.text();
            assertFalse(t, t.contains("Install") || t.contains("SHA-256") || t.contains("**") || t.contains("`")
                    || t.contains("](") || t.contains("Full Changelog"));
        }
    }

    @Test
    public void bulletsKeepTheirBoldCodeAndLinkText() throws Exception {
        List<ReleaseNotes.Block> blocks = ReleaseNotes.parse(notes());
        ReleaseNotes.Block stremio = blocks.get(2);
        assertEquals(ReleaseNotes.Kind.BULLET, stremio.kind);
        ReleaseNotes.Run lead = stremio.runs.get(0);
        assertEquals("A Stremio Top Shelf.", lead.text);
        assertTrue(lead.bold);
        assertFalse(stremio.runs.get(1).bold);
        assertTrue(stremio.text().endsWith("See Stremio Top Shelf."));

        ReleaseNotes.Block origin = null;
        for (ReleaseNotes.Block b : blocks) if (b.text().startsWith("Stremio Origin uses")) origin = b;
        assertNotNull(origin);
        boolean code = false;
        for (ReleaseNotes.Run r : origin.runs) code |= r.code && r.text.equals("shelf_connectors");
        assertTrue(code);
    }

    @Test
    public void joinsWrappedLinesAndSkipsComments() {
        List<ReleaseNotes.Block> blocks = ReleaseNotes.parse("<!-- a note\nfor maintainers -->\n"
                + "## Fixed ##\n- A bullet that\n  wraps.\n* Another, with \\*stars\\*.\n\nA paragraph\non two lines.\n"
                + "1. Numbered");
        assertEquals(5, blocks.size());
        assertEquals(ReleaseNotes.Kind.HEADING, blocks.get(0).kind);
        assertEquals("Fixed", blocks.get(0).text());
        assertEquals("A bullet that wraps.", blocks.get(1).text());
        assertEquals("Another, with *stars*.", blocks.get(2).text());
        assertEquals(ReleaseNotes.Kind.PARAGRAPH, blocks.get(3).kind);
        assertEquals("A paragraph on two lines.", blocks.get(3).text());
        assertEquals(ReleaseNotes.Kind.BULLET, blocks.get(4).kind);
        assertEquals("Numbered", blocks.get(4).text());
    }

    @Test
    public void runsMergeAndUnclosedMarksStayText() {
        List<ReleaseNotes.Run> runs = ReleaseNotes.runs("**Bold** and __more__ `x` and a ` alone <https://a.b/c>");
        assertEquals("Bold", runs.get(0).text);
        assertTrue(runs.get(0).bold);
        assertEquals(" and ", runs.get(1).text);
        assertTrue(runs.get(2).bold);
        assertEquals("x", runs.get(4).text);
        assertTrue(runs.get(4).code);
        assertEquals(" and a ` alone https://a.b/c", runs.get(5).text);
    }

    @Test
    public void emptyAndCapped() {
        assertTrue(ReleaseNotes.parse(null).isEmpty());
        assertTrue(ReleaseNotes.parse("\n\n<!-- -->\n**Full Changelog**: x\n").isEmpty());
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 200; i++) b.append("- line ").append(i).append('\n');
        assertEquals(ReleaseNotes.MAX_BLOCKS, ReleaseNotes.parse(b.toString()).size());
    }
}
