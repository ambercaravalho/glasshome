package io.github.ambercaravalho.glasshome.connectors.livetv;

import android.content.Context;
import android.content.pm.PackageManager;

import io.github.ambercaravalho.glasshome.Http;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Gracenote's free TV listings, as tvlistings.gracenote.com's own grid asks for them: no key, US and Canadian
 * lineups only. The service is undocumented and may change. It refuses a client that doesn't name itself the way a
 * browser does, so these requests send a Mozilla-compatible user agent that still says glasshome.
 */
public final class Gracenote {
    static final String HOST = "https://tvlistings.gracenote.com/";
    /** How many hours of the grid one request covers: what is on now, and what starts within the hour. */
    static final int HOURS = 2;
    private static final long HALF_HOUR_MS = 30 * 60_000L;

    private Gracenote() {
    }

    /** The providers that serve {@code postalCode}, the antenna first; a lineup for each. Blocks. */
    public static List<Lineup> providers(Context ctx, Http http, String postalCode) throws IOException {
        try {
            List<Lineup> out = new ArrayList<>();
            for (GracenoteParser.Provider p : GracenoteParser.providers(http.text(
                    providersUrl(postalCode, Lineup.country(postalCode)), headers(ctx)))) {
                out.add(new Lineup(postalCode, p.antenna() ? Lineup.ANTENNA : p.headend, p.device, p.name));
            }
            return out;
        } catch (JSONException e) {
            throw new IOException("unexpected answer", e);
        }
    }

    /** What {@code lineup} shows for {@link #HOURS} from the start of {@code nowMs}'s half hour. Blocks. */
    static List<Airing> grid(Context ctx, Http http, Lineup lineup, long nowMs) throws IOException {
        try {
            return GracenoteParser.grid(http.page(gridUrl(lineup, nowMs), headers(ctx)));
        } catch (JSONException e) {
            throw new IOException("unexpected answer", e);
        }
    }

    static String providersUrl(String postalCode, String country) {
        return HOST + "gapzap_webapi/api/Providers/getPostalCodeProviders/" + Http.encode(country) + "/"
                + Http.encode(postalCode) + "/gapzap/en";
    }

    static String gridUrl(Lineup lineup, long nowMs) {
        long from = nowMs / HALF_HOUR_MS * HALF_HOUR_MS / 1000;
        return HOST + "api/grid?aid=orbebb&TMSID=&AffiliateID=lat&FromPage=TV%20Grid&lineupId=&timespan=" + HOURS
                + "&headendId=" + Http.encode(lineup.headend)
                + "&country=" + Http.encode(lineup.country)
                + "&device=" + Http.encode(lineup.device.isEmpty() ? "-" : lineup.device)
                + "&postalCode=" + Http.encode(lineup.postalCode)
                + "&time=" + from + "&isOverride=true&pref=-&userId=-";
    }

    static String userAgent(String version) {
        return "Mozilla/5.0 (compatible; glasshome/" + version + "; +https://github.com/ambercaravalho/glasshome)";
    }

    private static String[] headers(Context ctx) {
        String version = "dev";
        try {
            version = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // Our own package is always installed.
        }
        return new String[] {"User-Agent", userAgent(version), "Accept", "application/json"};
    }
}
