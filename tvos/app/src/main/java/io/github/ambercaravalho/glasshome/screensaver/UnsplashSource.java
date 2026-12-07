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
 * Unsplash's editorial topics, landscape photos only, sized to the screen. It needs the owner's own Access Key
 * (https://unsplash.com/developers), typed in Home Settings. As Unsplash's API terms ask, each photo credits its
 * photographer and Unsplash, and its download is reported when it is first shown.
 */
public final class UnsplashSource implements PhotoSource {
    private static final String API = "https://api.unsplash.com";
    private static final int PER_TOPIC = 30, PAGES = 3;
    private static final Random RANDOM = new Random();
    private static final List<PhotoCategory> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            new PhotoCategory("nature", "Nature", "nature", true),
            new PhotoCategory("wallpapers", "Wallpapers", "wallpapers", true),
            new PhotoCategory("travel", "Travel", "travel", true),
            new PhotoCategory("architecture", "Architecture and Interiors", "architecture-interior", false),
            new PhotoCategory("street", "Street Photography", "street-photography", false),
            new PhotoCategory("animals", "Animals", "animals", false)));

    @Override
    public String id() {
        return "unsplash";
    }

    @Override
    public String label() {
        return "Unsplash";
    }

    @Override
    public List<PhotoCategory> categories() {
        return CATEGORIES;
    }

    @Override
    public boolean needsKey() {
        return true;
    }

    @Override
    public String keySite() {
        return "unsplash.com/developers";
    }

    @Override
    public List<Photo> fetch(Http http, List<PhotoCategory> categories, int width, String key) throws IOException {
        if (key == null) throw new IOException("no access key");
        List<Photo> out = new ArrayList<>();
        IOException failure = null;
        for (PhotoCategory c : categories) {
            String url = API + "/topics/" + Http.encode(c.query) + "/photos?orientation=landscape&per_page=" + PER_TOPIC
                    + "&page=" + (1 + RANDOM.nextInt(PAGES));
            try {
                out.addAll(parse(http.text(url, headers(key)), width));
            } catch (IOException e) {
                failure = e;
            }
        }
        if (out.isEmpty() && failure != null) throw failure;
        Collections.shuffle(out);
        return out;
    }

    @Override
    public void shown(Http http, Photo photo, String key) throws IOException {
        if (key != null && photo.trackUrl != null && photo.trackUrl.startsWith(API + "/")) {
            http.text(photo.trackUrl, headers(key));
        }
    }

    private static String[] headers(String key) {
        return new String[] {"Authorization", "Client-ID " + key, "Accept-Version", "v1"};
    }

    static List<Photo> parse(String json, int width) throws IOException {
        List<Photo> out = new ArrayList<>();
        try {
            JSONArray photos = new JSONArray(json);
            for (int i = 0; i < photos.length(); i++) {
                JSONObject p = photos.optJSONObject(i);
                if (p == null) continue;
                int w = p.optInt("width"), h = p.optInt("height");
                JSONObject urls = p.optJSONObject("urls"), links = p.optJSONObject("links"), user = p.optJSONObject("user");
                String raw = urls == null ? "" : urls.optString("raw", "");
                if (!Photo.fits(w, h) || !raw.startsWith("https://")) continue;
                String url = raw + (raw.contains("?") ? "&" : "?") + "w=" + width + "&q=85&fm=jpg&fit=max";
                String title = p.isNull("description") ? "" : p.optString("description", "");
                if (title.trim().isEmpty() && !p.isNull("alt_description")) title = p.optString("alt_description", "");
                String name = user == null ? "" : user.optString("name", "").trim();
                String credit = name.isEmpty() ? "Unsplash" : "Photo by " + name + " on Unsplash";
                String track = links == null ? null : links.optString("download_location", null);
                out.add(new Photo("unsplash:" + p.optString("id"), url, w, h, sentence(title), credit,
                        track != null && track.startsWith("https://") ? track : null));
            }
        } catch (JSONException e) {
            throw new IOException("not the Unsplash API", e);
        }
        return out;
    }

    /** Unsplash's descriptions are often lower case: the first letter capitalised. */
    static String sentence(String s) {
        String t = Photo.plain(s);
        return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
    }
}
