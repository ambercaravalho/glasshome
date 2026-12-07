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

/**
 * Featured pictures from Wikimedia Commons, the photos its community votes the best: random ones from a category
 * and its subcategories, at least 2400 pixels wide, with their title, author and licence. No key.
 */
public final class WikimediaSource implements PhotoSource {
    private static final String API = "https://commons.wikimedia.org/w/api.php";
    private static final int PER_CATEGORY = 30;
    private static final List<PhotoCategory> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            new PhotoCategory("landscapes", "Landscapes", "Featured_pictures_of_landscapes", true),
            new PhotoCategory("mountains", "Mountains", "Featured_pictures_of_mountains", true),
            new PhotoCategory("coasts", "Coasts", "Featured_pictures_of_coasts", true),
            new PhotoCategory("water", "Lakes and Rivers", "Featured_pictures_of_bodies_of_water", false),
            new PhotoCategory("forests", "Forests", "Featured_pictures_of_forests", false),
            new PhotoCategory("cityscapes", "Cityscapes", "Featured_pictures_of_cityscapes", true),
            new PhotoCategory("architecture", "Architecture", "Featured_pictures_of_architecture", false),
            new PhotoCategory("animals", "Animals", "Featured_pictures_of_animals", false),
            new PhotoCategory("space", "Space", "Featured_pictures_of_astronomy", false),
            new PhotoCategory("aurora", "Aurora", "Featured_pictures_of_aurora", false)));

    @Override
    public String id() {
        return "wikimedia";
    }

    @Override
    public String label() {
        return "Wikimedia Commons";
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
                out.addAll(parse(http.text(url(c, width))));
            } catch (IOException e) {
                failure = e;
            }
        }
        if (out.isEmpty() && failure != null) throw failure;
        Collections.shuffle(out);
        return out;
    }

    static String url(PhotoCategory c, int width) {
        return API + "?action=query&format=json&formatversion=2&generator=search&gsrnamespace=6&gsrsort=random"
                + "&gsrlimit=" + PER_CATEGORY
                + "&gsrsearch=" + Http.encode("deepcat:\"" + c.query + "\" filew:>2400")
                + "&prop=imageinfo&iiprop=" + Http.encode("url|size|extmetadata")
                + "&iiurlwidth=" + (width > 1920 ? 3840 : 1920)
                + "&iiextmetadatafilter=" + Http.encode("ObjectName|Artist|LicenseShortName");
    }

    static List<Photo> parse(String json) throws IOException {
        List<Photo> out = new ArrayList<>();
        try {
            JSONObject query = new JSONObject(json).optJSONObject("query");
            JSONArray pages = query == null ? null : query.optJSONArray("pages");
            if (pages == null) return out;
            for (int i = 0; i < pages.length(); i++) {
                JSONObject page = pages.optJSONObject(i);
                JSONArray infos = page == null ? null : page.optJSONArray("imageinfo");
                JSONObject info = infos == null ? null : infos.optJSONObject(0);
                if (info == null) continue;
                int w = info.optInt("width"), h = info.optInt("height");
                String url = info.optString("thumburl", info.optString("url", ""));
                int q = url.indexOf('?');
                if (q > 0) url = url.substring(0, q);
                if (!Photo.fits(w, h) || !url.startsWith("https://")) continue;
                JSONObject meta = info.optJSONObject("extmetadata");
                String title = Photo.plain(value(meta, "ObjectName"));
                if (title.isEmpty()) title = fileTitle(page.optString("title", ""));
                String artist = Photo.plain(value(meta, "Artist")), licence = Photo.plain(value(meta, "LicenseShortName"));
                String credit = artist.isEmpty() ? licence : licence.isEmpty() ? artist : artist + ", " + licence;
                out.add(new Photo("wikimedia:" + page.optString("title"), url, w, h, title, credit, null));
            }
        } catch (JSONException e) {
            throw new IOException("not the Commons API", e);
        }
        return out;
    }

    private static String value(JSONObject meta, String name) {
        JSONObject field = meta == null ? null : meta.optJSONObject(name);
        return field == null ? "" : field.optString("value", "");
    }

    /** "File:Lake Bled.jpg" as "Lake Bled". */
    static String fileTitle(String title) {
        String t = title.startsWith("File:") ? title.substring(5) : title;
        int dot = t.lastIndexOf('.');
        return (dot > 0 ? t.substring(0, dot) : t).replace('_', ' ').trim();
    }
}
