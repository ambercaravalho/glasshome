package io.github.ambercaravalho.glasshome.connectors.youtube;

import io.github.ambercaravalho.glasshome.Http;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * YouTube's own web API (InnerTube), signed out, the way youtube.com and YouTube Music call it: JSON posted with the
 * web client's name and version, no key. It is unofficial, so the versions below may need a bump when YouTube stops
 * taking them. Every call goes through {@link Http}, from the connector's {@code load} only.
 */
final class InnerTube {
    static final String WEB = "WEB", WEB_VERSION = "2.20261002.01.00",
            MUSIC = "WEB_REMIX", MUSIC_VERSION = "1.20261201.01.00";
    /** A channel's Videos tab, newest first. */
    static final String VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA";
    /** Search results uploaded this week, most viewed first. */
    static final String THIS_WEEK_BY_VIEWS = "CAMSAggD";
    /** YouTube Music's charts, with the Trending playlist among its video charts. */
    static final String CHARTS = "FEmusic_charts";
    private static final String API = "https://www.youtube.com/youtubei/v1/",
            MUSIC_API = "https://music.youtube.com/youtubei/v1/", QUERY = "?prettyPrint=false";

    private final Http http;
    private final String gl;

    /** {@code gl} is the country the answers are for, as two capital letters. */
    InnerTube(Http http, String gl) {
        this.http = http;
        this.gl = gl;
    }

    /** What a youtube.com link such as a channel's @handle page points to. */
    JSONObject resolve(String url) throws IOException {
        return call(API + "navigation/resolve_url", body(WEB, WEB_VERSION, gl, "url", url));
    }

    /** A page by its browse id: a channel's tab with {@code params}, or a playlist (VL…). */
    JSONObject browse(String browseId, String params) throws IOException {
        return call(API + "browse", body(WEB, WEB_VERSION, gl, "browseId", browseId, "params", params));
    }

    JSONObject search(String query, String params) throws IOException {
        return call(API + "search", body(WEB, WEB_VERSION, gl, "query", query, "params", params));
    }

    /** YouTube Music's charts for the country. */
    JSONObject musicCharts() throws IOException {
        return call(MUSIC_API + "browse", body(MUSIC, MUSIC_VERSION, gl, "browseId", CHARTS));
    }

    private JSONObject call(String url, String body) throws IOException {
        return InnerTubeParser.parse(http.post(url + QUERY, body));
    }

    /** A request: the client's context in English for {@code gl}, then the name, value pairs that aren't null. */
    static String body(String client, String version, String gl, String... pairs) {
        try {
            JSONObject c = new JSONObject().put("clientName", client).put("clientVersion", version)
                    .put("hl", "en").put("gl", gl);
            JSONObject o = new JSONObject().put("context", new JSONObject().put("client", c));
            for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i + 1] != null) o.put(pairs[i], pairs[i + 1]);
            return o.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
