package io.github.ambercaravalho.glasshome;

import android.content.Context;

import java.io.IOException;

/**
 * A source of Top Shelf content for some apps: what an app would put on its tvOS Top Shelf, fetched by the launcher
 * instead. config.json's shelf_connectors names one per package; {@link Connectors} lists the ones built in.
 * Home calls {@link #load} only when focus settles on that app in the top row, off the main thread, and keeps the
 * result for {@link #maxAgeMs}. A connector never runs on a timer or in the background.
 */
public interface ShelfConnector {
    /** Stable: config.json stores it. Lower case letters, digits and dashes. */
    String id();

    /** The name Home Settings shows for it. */
    String label();

    /** Whether it has content for {@code pkg}, so Home Settings can offer it on that app's page. */
    boolean serves(String pkg);

    /** The content for {@code pkg}, or {@link ShelfContent#EMPTY}. Runs on a worker thread; may block. */
    ShelfContent load(Context ctx, String pkg) throws IOException;

    /** How long a load stays good before focus loads it again. */
    default long maxAgeMs() {
        return 15 * 60_000L;
    }
}
