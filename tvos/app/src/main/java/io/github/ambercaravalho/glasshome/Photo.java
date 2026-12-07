package io.github.ambercaravalho.glasshome;

import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One screensaver photo a {@link PhotoSource} found: where to download it, and what to say about it. */
public final class Photo {
    /** Narrower than this is not high resolution enough to fill a TV. */
    public static final int MIN_WIDTH = 1920;
    /** Wider than tall by at least this much, so it fills a 16:9 screen without losing most of the picture. */
    public static final float MIN_ASPECT = 1.3f;
    private static final int MAX_TITLE = 90, MAX_CREDIT = 120;
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern ENTITY = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);");

    /** Unique within its source. */
    public final String id;
    /** An https URL of the image, already sized for the screen. */
    public final String url;
    public final int width, height;
    /** What or where the picture is; may be empty. */
    public final String title;
    /** Who made it and under what licence; may be empty. */
    public final String credit;
    /** A URL the source asks to be fetched when the photo is first shown, or null. */
    public final String trackUrl;

    public Photo(String id, String url, int width, int height, String title, String credit, String trackUrl) {
        this.id = id;
        this.url = url;
        this.width = width;
        this.height = height;
        this.title = shorten(title, MAX_TITLE);
        this.credit = shorten(credit, MAX_CREDIT);
        this.trackUrl = trackUrl;
    }

    /** True for a picture big and wide enough to fill the screen. */
    public static boolean fits(int width, int height) {
        return width >= MIN_WIDTH && height > 0 && width >= height * MIN_ASPECT;
    }

    /** {@code html} as plain text: tags dropped, entities decoded and white space collapsed; null is "". */
    public static String plain(String html) {
        if (html == null) return "";
        String text = TAG.matcher(html).replaceAll(" ");
        Matcher m = ENTITY.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(entity(m.group(1), m.group())));
        m.appendTail(out);
        return out.toString().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String entity(String name, String whole) {
        try {
            if (name.startsWith("#x") || name.startsWith("#X")) return new String(Character.toChars(Integer.parseInt(name.substring(2), 16)));
            if (name.startsWith("#")) return new String(Character.toChars(Integer.parseInt(name.substring(1))));
        } catch (IllegalArgumentException e) {
            return whole;
        }
        switch (name.toLowerCase(Locale.ROOT)) {
            case "amp": return "&";
            case "lt": return "<";
            case "gt": return ">";
            case "quot": return "\"";
            case "apos": return "'";
            case "nbsp": return " ";
            default: return whole;
        }
    }

    /** {@code s} cut at a word before {@code max} characters, with an ellipsis; null is "". */
    static String shorten(String s, int max) {
        String t = s == null ? "" : s.trim();
        if (t.length() <= max) return t;
        int cut = t.lastIndexOf(' ', max - 1);
        return t.substring(0, cut > max / 2 ? cut : max - 1).trim() + "\u2026";
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("url", url).put("width", width).put("height", height).put("title", title)
                    .put("credit", credit);
            if (trackUrl != null) o.put("track", trackUrl);
        } catch (Exception ignored) {
            // put only fails on a null key or a non-finite number, and there are neither.
        }
        return o;
    }

    /** The photo {@link #toJson} wrote, or null when it is not one. */
    static Photo fromJson(JSONObject o) {
        if (o == null) return null;
        String id = o.optString("id", ""), url = o.optString("url", "");
        if (id.isEmpty() || !url.startsWith("https://")) return null;
        String track = o.optString("track", "");
        return new Photo(id, url, o.optInt("width"), o.optInt("height"), o.optString("title", ""),
                o.optString("credit", ""), track.startsWith("https://") ? track : null);
    }
}
