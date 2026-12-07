package io.github.ambercaravalho.glasshome.connectors.livetv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gracenote's TV listings, the guide behind Zap2it and TitanTV, as plain Java. */
final class GracenoteParser {
    /** Program pictures, by the name the grid gives; this host answers over https. */
    static final String PICTURES = "https://zpmc.tmsimg.com/assets/";
    private static final Pattern PICTURE = Pattern.compile("[A-Za-z0-9_]{1,80}"),
            DIGITAL = Pattern.compile("([KWC][A-Z]{2,3})DT\\d*");

    /** A TV provider that serves a postal code, as Gracenote lists it. */
    static final class Provider {
        /** OTA, CABLE, SATELLITE or another service. */
        final String type, name, headend, device;

        Provider(String type, String name, String headend, String device) {
            this.type = type;
            this.name = name;
            this.headend = headend;
            this.device = device;
        }

        boolean antenna() {
            return "OTA".equalsIgnoreCase(type);
        }
    }

    private GracenoteParser() {
    }

    /**
     * The providers for a postal code: the antenna first, then cable, then satellite, then the rest, each kept in
     * Gracenote's order. Ones without a usable headend are left out.
     */
    static List<Provider> providers(String json) throws JSONException {
        JSONArray all = new JSONObject(json).optJSONArray("Providers");
        List<Provider> out = new ArrayList<>();
        if (all == null) return out;
        String[] order = {"OTA", "CABLE", "SATELLITE", null};
        for (String type : order) {
            for (int i = 0; i < all.length(); i++) {
                JSONObject p = all.optJSONObject(i);
                if (p == null) continue;
                String t = string(p, "type");
                boolean listed = false;
                for (String o : order) listed |= o != null && o.equalsIgnoreCase(t);
                if (type == null ? listed : !type.equalsIgnoreCase(t)) continue;
                String headend = Lineup.headend(string(p, "headendId"));
                String d = string(p, "device");
                String device = Lineup.device(d == null ? "" : d);
                String name = Lineup.name(string(p, "name"));
                if (headend == null || device == null || name.isEmpty()) continue;
                out.add(new Provider(t == null ? "" : t.toUpperCase(Locale.ROOT), name, headend, device));
            }
        }
        return out;
    }

    /** Every show in the grid, channel after channel; ones without a channel, a title or a time are left out. */
    static List<Airing> grid(String json) throws JSONException {
        JSONArray channels = new JSONObject(json).optJSONArray("channels");
        List<Airing> out = new ArrayList<>();
        if (channels == null) return out;
        for (int i = 0; i < channels.length(); i++) {
            JSONObject c = channels.optJSONObject(i);
            if (c == null) continue;
            String number = string(c, "channelNo");
            if (ChannelNumbers.key(number) == null) continue;
            String station = station(string(c, "callSign"));
            JSONArray events = c.optJSONArray("events");
            if (events == null) continue;
            for (int j = 0; j < events.length(); j++) {
                JSONObject e = events.optJSONObject(j);
                Airing a = e == null ? null : airing(number, station, e);
                if (a != null) out.add(a);
            }
        }
        return out;
    }

    private static Airing airing(String number, String station, JSONObject e) {
        JSONObject program = e.optJSONObject("program");
        String title = program == null ? null : string(program, "title");
        long start = time(string(e, "startTime")), end = time(string(e, "endTime"));
        if (title == null || start < 0 || end <= start) return null;
        boolean sports = false, movie = false, fresh = false;
        JSONArray filters = e.optJSONArray("filter");
        for (int i = 0; filters != null && i < filters.length(); i++) {
            String f = filters.optString(i, "");
            sports |= "filter-sports".equals(f);
            movie |= "filter-movie".equals(f);
        }
        JSONArray flags = e.optJSONArray("flag");
        for (int i = 0; flags != null && i < flags.length(); i++) {
            String f = flags.optString(i, "");
            fresh |= "New".equalsIgnoreCase(f) || "Live".equalsIgnoreCase(f) || "Premiere".equalsIgnoreCase(f);
        }
        return new Airing(number, station, title, string(program, "episodeTitle"), picture(string(e, "thumbnail")),
                start, end, sports, movie, fresh);
    }

    /** The picture named {@code thumbnail}, {@code PICTURES}{name}.jpg, or null for none or an odd name. */
    static String picture(String thumbnail) {
        return thumbnail != null && PICTURE.matcher(thumbnail).matches() ? PICTURES + thumbnail + ".jpg" : null;
    }

    /** A call sign without its digital subchannel suffix: "WNBCDT2" is WNBC; others are kept as they are. */
    static String station(String callSign) {
        if (callSign == null) return null;
        Matcher m = DIGITAL.matcher(callSign);
        return m.matches() ? m.group(1) : callSign;
    }

    /** An ISO-8601 time such as "2026-12-07T21:00:00Z" in milliseconds, or -1. */
    static long time(String iso) {
        if (iso == null) return -1;
        try {
            return Instant.parse(iso).toEpochMilli();
        } catch (DateTimeParseException e) {
            return -1;
        }
    }

    /** The text at {@code key}, trimmed, or null when it is missing, blank or not text ("null" included). */
    private static String string(JSONObject o, String key) {
        Object v = o.opt(key);
        if (!(v instanceof String)) return null;
        String t = ((String) v).trim();
        return t.isEmpty() || "null".equals(t) ? null : t;
    }
}
