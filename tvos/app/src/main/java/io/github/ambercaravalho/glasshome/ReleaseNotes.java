package io.github.ambercaravalho.glasshome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A release's notes, read from the Markdown GitHub keeps them in, as blocks Software Update formats: headings,
 * bullets and paragraphs, each a list of plain, bold and code runs, with a link reduced to its text. It stops at the
 * install instructions the release adds for the script, and leaves out comments, the full-changelog link and the
 * SHA-256 line. Plain Java, for the unit tests.
 */
final class ReleaseNotes {
    static final int MAX_BLOCKS = 80;

    private static final Pattern HEADING = Pattern.compile("(#{1,6})\\s+(.*?)\\s*#*\\s*"),
            BULLET = Pattern.compile("(?:[-*+]|\\d{1,3}[.)])\\s+(.*)"),
            LINK = Pattern.compile("\\[([^\\]]*)\\]\\([^)]*\\)"),
            AUTOLINK = Pattern.compile("<(https?://[^>\\s]*)>");

    enum Kind { HEADING, BULLET, PARAGRAPH }

    /** A stretch of text in one style. */
    static final class Run {
        final String text;
        final boolean bold, code;

        Run(String text, boolean bold, boolean code) {
            this.text = text;
            this.bold = bold;
            this.code = code;
        }
    }

    static final class Block {
        final Kind kind;
        final List<Run> runs;

        Block(Kind kind, List<Run> runs) {
            this.kind = kind;
            this.runs = Collections.unmodifiableList(runs);
        }

        /** The block's text without its styles. */
        String text() {
            StringBuilder b = new StringBuilder();
            for (Run r : runs) b.append(r.text);
            return b.toString();
        }
    }

    private ReleaseNotes() {
    }

    /** The blocks of {@code markdown}, at most {@link #MAX_BLOCKS}; none for null. */
    static List<Block> parse(String markdown) {
        List<Block> out = new ArrayList<>();
        if (markdown == null) return out;
        Kind kind = null;
        StringBuilder text = new StringBuilder();
        boolean comment = false;
        for (String raw : markdown.split("\r?\n")) {
            String line = raw.trim();
            if (comment) {
                if (line.contains("-->")) comment = false;
                continue;
            }
            if (line.startsWith("<!--")) {
                comment = !line.contains("-->");
                continue;
            }
            Matcher h = HEADING.matcher(line);
            Matcher b = BULLET.matcher(line);
            boolean skip = line.startsWith("**Full Changelog**") || line.startsWith("SHA-256");
            if (line.isEmpty() || skip || h.matches() || b.matches()) {
                add(out, kind, text);
                kind = null;
                text.setLength(0);
                if (out.size() >= MAX_BLOCKS) break;
            }
            if (line.isEmpty() || skip) continue;
            if (h.matches()) {
                if (h.group(2).equalsIgnoreCase("Install")) break;
                add(out, Kind.HEADING, new StringBuilder(h.group(2)));
            } else if (b.matches()) {
                kind = Kind.BULLET;
                text.append(b.group(1));
            } else {
                if (kind == null) kind = Kind.PARAGRAPH;
                else text.append(' ');
                text.append(line);
            }
        }
        add(out, kind, text);
        return out.size() > MAX_BLOCKS ? new ArrayList<>(out.subList(0, MAX_BLOCKS)) : out;
    }

    private static void add(List<Block> out, Kind kind, CharSequence markdown) {
        if (kind == null) return;
        List<Run> runs = runs(markdown.toString());
        if (!runs.isEmpty()) out.add(new Block(kind, runs));
    }

    /** One block's inline Markdown as runs: **bold** or __bold__, `code`, links as their text, \ escapes. */
    static List<Run> runs(String markdown) {
        String s = AUTOLINK.matcher(LINK.matcher(markdown).replaceAll("$1")).replaceAll("$1");
        List<Run> out = new ArrayList<>();
        StringBuilder now = new StringBuilder();
        boolean bold = false;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                now.append(s.charAt(i + 1));
                i += 2;
            } else if (c == '`') {
                int end = s.indexOf('`', i + 1);
                if (end < 0) {
                    now.append(c);
                    i++;
                    continue;
                }
                flush(out, now, bold, false);
                now.append(s, i + 1, end);
                flush(out, now, bold, true);
                i = end + 1;
            } else if ((c == '*' || c == '_') && s.startsWith(c == '*' ? "**" : "__", i)) {
                flush(out, now, bold, false);
                bold = !bold;
                i += 2;
            } else {
                now.append(c);
                i++;
            }
        }
        flush(out, now, bold, false);
        trim(out);
        return out;
    }

    private static void flush(List<Run> out, StringBuilder text, boolean bold, boolean code) {
        if (text.length() == 0) return;
        Run last = out.isEmpty() ? null : out.get(out.size() - 1);
        if (last != null && last.bold == bold && last.code == code) {
            out.set(out.size() - 1, new Run(last.text + text, bold, code));
        } else {
            out.add(new Run(text.toString(), bold, code));
        }
        text.setLength(0);
    }

    /** Drops the spaces at either end of the block, and runs left with nothing. */
    private static void trim(List<Run> runs) {
        while (!runs.isEmpty() && runs.get(0).text.trim().isEmpty()) runs.remove(0);
        while (!runs.isEmpty() && runs.get(runs.size() - 1).text.trim().isEmpty()) runs.remove(runs.size() - 1);
        if (runs.isEmpty()) return;
        Run first = runs.get(0);
        runs.set(0, new Run(first.text.replaceAll("^\\s+", ""), first.bold, first.code));
        Run last = runs.get(runs.size() - 1);
        runs.set(runs.size() - 1, new Run(last.text.replaceAll("\\s+$", ""), last.bold, last.code));
    }
}
