package io.github.ambercaravalho.glasshome.screensaver;

import io.github.ambercaravalho.glasshome.Http;
import io.github.ambercaravalho.glasshome.Photo;
import io.github.ambercaravalho.glasshome.PhotoCategory;
import io.github.ambercaravalho.glasshome.PhotoSource;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The NASA Image and Video Library: Earth from orbit, galaxies, nebulae and more, as the original JPEGs (or the
 * large copy when an original is too big to download). No key.
 */
public final class NasaSource implements PhotoSource {
    private static final String API = "https://images-api.nasa.gov/search";
    private static final int PAGE_SIZE = 100, PAGES = 3;
    private static final Random RANDOM = new Random();
    private static final List<PhotoCategory> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            new PhotoCategory("earth", "Earth from Space", "earth from iss", true),
            new PhotoCategory("horizon", "Earth's Horizon", "earth limb", true),
            new PhotoCategory("galaxies", "Galaxies", "galaxy", true),
            new PhotoCategory("nebulae", "Nebulae", "nebula", true),
            new PhotoCategory("planets", "Planets", "planet", false),
            new PhotoCategory("aurora", "Aurora", "aurora", false),
            new PhotoCategory("webb", "James Webb Telescope", "james webb", false),
            new PhotoCategory("launches", "Launches", "rocket launch", false)));

    @Override
    public String id() {
        return "nasa";
    }

    @Override
    public String label() {
        return "NASA Image Library";
    }

    @Override
    public List<PhotoCategory> categories() {
        return CATEGORIES;
    }

    @Override
    public List<Photo> fetch(Http http, List<PhotoCategory> categories, int width, String key) throws IOException {
        List<Photo> out = new ArrayList<>();
        IOException failure = null;
        for (PhotoCategory c : categories) {
            try {
                int page = 1 + RANDOM.nextInt(PAGES);
                List<Photo> found = parse(http.text(url(c, page)));
                if (found.isEmpty() && page > 1) found = parse(http.text(url(c, 1)));
                out.addAll(found);
            } catch (IOException e) {
                failure = e;
            }
        }
        if (out.isEmpty() && failure != null) throw failure;
        Collections.shuffle(out);
        return out;
    }

    private static String url(PhotoCategory c, int page) {
        return API + "?media_type=image&page_size=" + PAGE_SIZE + "&page=" + page + "&q=" + Http.encode(c.query);
    }

    static List<Photo> parse(String json) throws IOException {
        List<Photo> out = new ArrayList<>();
        try {
            JSONObject collection = new JSONObject(json).optJSONObject("collection");
            JSONArray items = collection == null ? null : collection.optJSONArray("items");
            if (items == null) return out;
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                JSONArray data = item == null ? null : item.optJSONArray("data");
                JSONObject d = data == null ? null : data.optJSONObject(0);
                JSONObject image = d == null ? null : image(item.optJSONArray("links"));
                if (image == null) continue;
                String url = https(image.optString("href"));
                String credit = first(d, "secondary_creator", "photographer");
                if (credit.isEmpty()) credit = d.optString("center", "").isEmpty() ? "NASA" : "NASA " + d.optString("center");
                out.add(new Photo("nasa:" + d.optString("nasa_id"), url, image.optInt("width"), image.optInt("height"),
                        Photo.plain(d.optString("title", "")), Photo.plain(credit), null));
            }
        } catch (JSONException e) {
            throw new IOException("not the NASA API", e);
        }
        return out;
    }

    /** The original JPEG when it fits and is small enough, else the large copy, else null. */
    private static JSONObject image(JSONArray links) {
        if (links == null) return null;
        JSONObject canonical = null, large = null;
        for (int i = 0; i < links.length(); i++) {
            JSONObject l = links.optJSONObject(i);
            if (l == null || !Photo.fits(l.optInt("width"), l.optInt("height"))) continue;
            String href = l.optString("href", "").toLowerCase(Locale.ROOT);
            if (!href.endsWith(".jpg") && !href.endsWith(".jpeg")) continue;
            if ("canonical".equals(l.optString("rel"))) canonical = l;
            else if (href.contains("~large.")) large = l;
        }
        if (canonical != null && canonical.optLong("size") <= Http.MAX_IMAGE) return canonical;
        return large;
    }

    private static String https(String url) {
        return url.startsWith("http://") ? "https://" + url.substring(7) : url;
    }

    private static String first(JSONObject d, String... names) {
        for (String n : names) {
            String v = d.optString(n, "").trim();
            if (!v.isEmpty()) return v;
        }
        return "";
    }
}
