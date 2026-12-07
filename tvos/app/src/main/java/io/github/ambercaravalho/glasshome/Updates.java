package io.github.ambercaravalho.glasshome;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Software Update knows about glasshome's releases on GitHub: reading the latest one, whether it is newer than
 * this one, which of its files may be downloaded, and when to ask again. Plain Java, for the unit tests.
 */
final class Updates {
    static final String REPO = "ambercaravalho/glasshome";
    static final String PROJECT = "https://github.com/" + REPO;
    static final String LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    /** The API's headers: its JSON, at the version these fields come from. */
    static final String[] API_HEADERS = {"Accept", "application/vnd.github+json",
            "X-GitHub-Api-Version", "2022-11-28"};
    static final long DAY_MS = 24 * 60 * 60_000L, RETRY_MS = 60 * 60_000L;
    static final long MAX_APK = 50L << 20;
    static final String[] APK_TYPES = {"application/vnd.android.package-archive", "application/octet-stream"};
    static final int MAX_NOTES = 60;

    private static final Pattern TAG = Pattern.compile("v(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})"),
            VERSION = Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})"),
            SHA = Pattern.compile("([0-9a-fA-F]{64})(?:\\s+\\*?(\\S+))?\\s*"),
            LINK = Pattern.compile("\\[([^\\]]*)\\]\\([^)]*\\)");

    /** A release with an APK of glasshome: its tag, its version ("1.4.1"), its notes and its two files. */
    static final class Release {
        final String tag, version, notes, apkUrl, shaUrl;
        final long size;

        Release(String tag, String version, String notes, String apkUrl, String shaUrl, long size) {
            this.tag = tag;
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.shaUrl = shaUrl;
            this.size = size;
        }
    }

    private Updates() {
    }

    /** {@code major, minor, patch} of "1.4.1" or "v1.4.1", or null when it isn't that. */
    static int[] version(String s) {
        if (s == null) return null;
        Matcher m = VERSION.matcher(s.trim());
        if (!m.matches()) return null;
        return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }

    /** True when {@code release} is a later version than {@code installed}; anything is later than an odd build. */
    static boolean newer(String release, String installed) {
        int[] a = version(release), b = version(installed);
        if (a == null) return false;
        if (b == null) return true;
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return a[i] > b[i];
        return false;
    }

    /** Where a file of the release {@code tag} is downloaded from; nothing else is ever fetched for an update. */
    static String assetUrl(String tag, String name) {
        return PROJECT + "/releases/download/" + tag + "/" + name;
    }

    static String apkName(String version) {
        return "glasshome-" + version + ".apk";
    }

    /**
     * The latest release in GitHub's answer, or null when it has no APK of glasshome to install (still uploading,
     * or a draft or pre-release). Its files are taken only at the addresses {@link #assetUrl} gives.
     */
    static Release parse(String json) throws IOException {
        try {
            JSONObject o = new JSONObject(json);
            if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null;
            String tag = o.optString("tag_name", "");
            Matcher m = TAG.matcher(tag);
            if (!m.matches()) throw new IOException("bad tag");
            String version = tag.substring(1);
            String apk = apkName(version), sha = apk + ".sha256";
            String apkUrl = null, shaUrl = null;
            long size = -1;
            JSONArray assets = o.optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) continue;
                String name = a.optString("name", ""), url = a.optString("browser_download_url", "");
                if (!url.equals(assetUrl(tag, name))) continue;
                if (name.equals(apk)) {
                    apkUrl = url;
                    size = a.optLong("size", -1);
                } else if (name.equals(sha)) {
                    shaUrl = url;
                }
            }
            if (apkUrl == null || shaUrl == null || size > MAX_APK) return null;
            String body = o.optString("body", "");
            if (body.length() > 20_000) body = body.substring(0, 20_000);
            return new Release(tag, version, body, apkUrl, shaUrl, size);
        } catch (JSONException e) {
            throw new IOException("not json");
        }
    }

    /** The hash in a sha256sum line for {@code name}, in lower case, or null when the file says something else. */
    static String sha256(String file, String name) {
        if (file == null) return null;
        String line = file.trim();
        int nl = line.indexOf('\n');
        if (nl >= 0) line = line.substring(0, nl).trim();
        Matcher m = SHA.matcher(line);
        if (!m.matches()) return null;
        if (m.group(2) != null && !m.group(2).equals(name)) return null;
        return m.group(1).toLowerCase(Locale.ROOT);
    }

    /**
     * Whether it is time to ask again: a day after the last answer, an hour after a failure, and at once when
     * nothing was asked yet or the clock has gone back past the last time.
     */
    static boolean due(long now, long checkedAt, long failedAt) {
        return now >= nextDue(now, checkedAt, failedAt);
    }

    /** When it is next time to ask. */
    static long nextDue(long now, long checkedAt, long failedAt) {
        long last = Math.max(checkedAt, failedAt);
        if (last <= 0 || now < last) return now;
        return failedAt > checkedAt ? failedAt + RETRY_MS : checkedAt + DAY_MS;
    }

    /**
     * The release notes as plain lines for Home Settings: headings as they are, bullets with a dot, and no
     * markdown. It stops at the install instructions the release adds for the script.
     */
    static List<String> notes(String markdown) {
        List<String> out = new ArrayList<>();
        if (markdown == null) return out;
        for (String raw : markdown.split("\r?\n")) {
            String line = raw.trim();
            if (line.matches("#+\\s*Install\\s*")) break;
            if (line.isEmpty() || line.startsWith("<!--") || line.startsWith("**Full Changelog**")) continue;
            boolean bullet = line.startsWith("- ") || line.startsWith("* ");
            if (bullet) line = line.substring(2);
            line = line.replaceFirst("^#+\\s*", "");
            line = LINK.matcher(line).replaceAll("$1").replace("**", "").replace("__", "").replace("`", "").trim();
            if (line.isEmpty()) continue;
            out.add(bullet ? "\u2022 " + line : line);
            if (out.size() == MAX_NOTES) break;
        }
        return out;
    }
}
