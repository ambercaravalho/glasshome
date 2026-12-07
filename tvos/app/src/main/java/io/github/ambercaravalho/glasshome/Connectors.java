package io.github.ambercaravalho.glasshome;

import io.github.ambercaravalho.glasshome.connectors.SettingsConnector;
import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.play.PlayStoreConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** The Top Shelf connectors built into Home. Adding one is a class in connectors/ and a line here. */
final class Connectors {
    static final List<ShelfConnector> ALL = Collections.unmodifiableList(Arrays.asList(
            new StremioConnector(), new YouTubeConnector(), new ListenBrainzConnector(), new LiveTvConnector(),
            new PlayStoreConnector(), new SettingsConnector()));

    private Connectors() {
    }

    static ShelfConnector byId(List<ShelfConnector> all, String id) {
        if (id == null) return null;
        for (ShelfConnector c : all) if (id.equals(c.id())) return c;
        return null;
    }

    /** The connector config.json sets for {@code pkg}, or null for the picture: none set, unknown, or not for it. */
    static ShelfConnector forPackage(Config cfg, String pkg) {
        return forPackage(ALL, cfg.shelfConnectors, pkg);
    }

    static ShelfConnector forPackage(List<ShelfConnector> all, Map<String, String> chosen, String pkg) {
        if (pkg == null) return null;
        ShelfConnector c = byId(all, chosen.get(pkg));
        return c != null && c.serves(pkg) ? c : null;
    }

    /** The connectors that have content for {@code pkg}, in the order they are listed. */
    static List<ShelfConnector> serving(List<ShelfConnector> all, String pkg) {
        List<ShelfConnector> out = new ArrayList<>();
        for (ShelfConnector c : all) if (c.serves(pkg)) out.add(c);
        return out;
    }
}
