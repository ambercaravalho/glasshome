package io.github.ambercaravalho.glasshome;

import android.content.Context;

import java.io.IOException;

/**
 * A source of Top Shelf content for some apps: what an app would put on its tvOS Top Shelf, fetched by the launcher
 * instead. config.json's shelf_connectors names one per package; {@link Connectors} lists the ones built in.
 * Home calls {@link #load} off the main thread and only while Home is in front: when it opens or comes back, when the
 * last result is older than {@link #maxAgeMs}, and when focus settles on an app with nothing loaded yet. A connector
 * never runs while another app, the screensaver or Home Settings is in front.
 */
public interface ShelfConnector {
    /** Stable: config.json stores it. Lower case letters, digits and dashes. */
    String id();

    /** The name Home Settings shows for it. */
    String label();

    /** Whether it has content for {@code pkg}, so Home Settings can offer it on that app's page. */
    boolean serves(String pkg);

    /**
     * The content for {@code pkg}, or {@link ShelfContent#EMPTY}. Runs on a worker thread; may block. Download the
     * pictures here, through {@link ShelfImages#fetch}, so the content is complete before Home shows it.
     */
    ShelfContent load(Context ctx, String pkg) throws IOException;

    /** {@link #load(Context, String)} for a connector that takes the owner's {@code options}; Home calls this one. */
    default ShelfContent load(Context ctx, String pkg, ShelfOptions options) throws IOException {
        return load(ctx, pkg);
    }

    /** How long a load stays good before Home loads it again. */
    default long maxAgeMs() {
        return 15 * 60_000L;
    }

    /** The account it signs in to from Home Settings, or null when it needs none. */
    default ShelfAccount account() {
        return null;
    }
}
