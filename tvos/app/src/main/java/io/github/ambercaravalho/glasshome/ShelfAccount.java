package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;

/**
 * The account a connector signs in to with a code, the way a TV app does: Home Settings shows the code and its QR
 * code, the owner approves it on a phone, and Home Settings checks every few seconds while the page is open. Every
 * method that takes an {@link Http} runs on a worker thread and may block; the others read app-private storage.
 */
public interface ShelfAccount {
    /** A sign-in code: what to type at {@link #link}, and a picture of the QR code for it. */
    final class Code {
        public final String code, link, qrUrl;

        public Code(String code, String link, String qrUrl) {
            this.code = code;
            this.link = link;
            this.qrUrl = qrUrl;
        }
    }

    /** What {@link #check} throws when the service refuses the code, as when it has expired: asking again won't help. */
    class CodeRefused extends IOException {
        public CodeRefused(String message) {
            super(message);
        }
    }

    /** The service's name, for the account row: "Stremio Account". */
    String name();

    boolean signedIn(Context ctx);

    /** What the account is called, such as its email, for Home Settings; null when unknown or signed out. */
    String user(Context ctx);

    /** A new sign-in code. */
    Code start(Context ctx, Http http) throws IOException;

    /**
     * Asks once whether {@code code} was approved. True once it was and the account is signed in, false while it is
     * still waiting; {@link CodeRefused} when the code is refused or gone, another exception when it couldn't ask.
     */
    boolean check(Context ctx, Http http, Code code) throws IOException;

    void signOut(Context ctx);

    /** Account keys live here, in app-private storage: never in config.json, never in a log. */
    String PREFS = "connectors";

    static String stored(Context ctx, String name) {
        String v = prefs(ctx).getString(name, null);
        return v == null || v.isEmpty() ? null : v;
    }

    /** Keeps {@code values} as name, value pairs; a null value forgets its name. Off the main thread. */
    static boolean store(Context ctx, String... values) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        for (int i = 0; i + 1 < values.length; i += 2) {
            if (values[i + 1] == null) e.remove(values[i]);
            else e.putString(values[i], values[i + 1]);
        }
        return e.commit();
    }

    /** Signs every connector out, for Reset All Settings. Off the main thread. */
    static boolean forgetAll(Context ctx) {
        return prefs(ctx).edit().clear().commit();
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
