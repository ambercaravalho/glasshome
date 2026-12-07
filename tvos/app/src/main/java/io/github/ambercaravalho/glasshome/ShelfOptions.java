package io.github.ambercaravalho.glasshome;

import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;

import java.util.Collections;
import java.util.List;

/**
 * The owner's Top Shelf settings a connector may read, from config.json, which only Home Settings writes. Read
 * afresh for every load, so a change shows once Home is back in front.
 */
public final class ShelfOptions {
    /** The defaults: no channels or topics, Trending on, no ListenBrainz username and no Live TV lineup. */
    public static final ShelfOptions NONE = new ShelfOptions(Collections.emptyList(), Collections.emptyList(), true,
            "");

    /** The YouTube channels (an @handle or a UC… id each) and search topics, in the owner's order. */
    public final List<String> youtubeChannels, youtubeTopics;
    public final boolean youtubeTrending;
    /** Whose listening the music apps' Top Shelf shows; never null, "" when the owner has set none. */
    public final String listenBrainzUser;
    /** The lineup the Live TV Top Shelf's listings come from, or null when the owner has set no postal code. */
    public final Lineup liveTv;

    public ShelfOptions(List<String> youtubeChannels, List<String> youtubeTopics, boolean youtubeTrending,
                        String listenBrainzUser) {
        this(youtubeChannels, youtubeTopics, youtubeTrending, listenBrainzUser, null);
    }

    public ShelfOptions(List<String> youtubeChannels, List<String> youtubeTopics, boolean youtubeTrending,
                        String listenBrainzUser, Lineup liveTv) {
        this.youtubeChannels = Collections.unmodifiableList(youtubeChannels);
        this.youtubeTopics = Collections.unmodifiableList(youtubeTopics);
        this.youtubeTrending = youtubeTrending;
        this.listenBrainzUser = listenBrainzUser == null ? "" : listenBrainzUser;
        this.liveTv = liveTv;
    }

    static ShelfOptions of(Config c) {
        return new ShelfOptions(c.youtubeChannels, c.youtubeTopics, c.youtubeTrending, c.listenBrainzUser,
                c.liveTvLineup());
    }
}
