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
import java.util.Random;

/**
 * Public-domain paintings from the Art Institute of Chicago, wide ones only, at 3000 pixels: the largest size its
 * image server gives. No key.
 */
public final class ArticSource implements PhotoSource {
    private static final String API = "https://api.artic.edu/api/v1/artworks/search";
    private static final String IIIF = "https://www.artic.edu/iiif/2";
    /** The image server only gives certain widths; this is the largest. */
    static final int WIDTH = 3000;
    private static final int PAGE_SIZE = 100, PAGES = 3;
    private static final Random RANDOM = new Random();
    private static final List<PhotoCategory> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            new PhotoCategory("landscapes", "Landscapes", "landscape", true),
            new PhotoCategory("impressionism", "Impressionism", "impressionism", true),
            new PhotoCategory("seascapes", "Seascapes", "seascape", true),
            new PhotoCategory("cityscapes", "Cityscapes", "cityscape", false),
            new PhotoCategory("gardens", "Gardens and Flowers", "garden flowers", false)));

    @Override
    public String id() {
        return "artic";
    }

    @Override
    public String label() {
        return "Art Institute of Chicago";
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
            String url = API + "?q=" + Http.encode(c.query) + "&" + Http.encode("query[term][is_public_domain]") + "=true"
                    + "&fields=id,title,artist_title,date_display,image_id,thumbnail&limit=" + PAGE_SIZE
                    + "&page=" + (1 + RANDOM.nextInt(PAGES));
            try {
                out.addAll(parse(http.text(url, "AIC-User-Agent", "glasshome (+https://github.com/ambercaravalho/glasshome)")));
            } catch (IOException e) {
                failure = e;
            }
        }
        if (out.isEmpty() && failure != null) throw failure;
        Collections.shuffle(out);
        return out;
    }

    static List<Photo> parse(String json) throws IOException {
        List<Photo> out = new ArrayList<>();
        try {
            JSONArray data = new JSONObject(json).optJSONArray("data");
            if (data == null) return out;
            for (int i = 0; i < data.length(); i++) {
                JSONObject a = data.optJSONObject(i);
                JSONObject thumb = a == null ? null : a.optJSONObject("thumbnail");
                String imageId = a == null || a.isNull("image_id") ? "" : a.optString("image_id", "");
                if (thumb == null || !imageId.matches("[0-9a-fA-F-]+")) continue;
                int w = thumb.optInt("width"), h = thumb.optInt("height");
                if (w < WIDTH || !Photo.fits(w, h)) continue;
                String artist = a.isNull("artist_title") ? "" : Photo.plain(a.optString("artist_title"));
                String date = a.isNull("date_display") ? "" : Photo.plain(a.optString("date_display"));
                String credit = artist.isEmpty() ? date : date.isEmpty() ? artist : artist + ", " + date;
                out.add(new Photo("artic:" + imageId, IIIF + "/" + imageId + "/full/" + WIDTH + ",/0/default.jpg",
                        WIDTH, Math.round(WIDTH * (h / (float) w)), Photo.plain(a.optString("title", "")), credit, null));
            }
        } catch (JSONException e) {
            throw new IOException("not the Art Institute API", e);
        }
        return out;
    }
}
