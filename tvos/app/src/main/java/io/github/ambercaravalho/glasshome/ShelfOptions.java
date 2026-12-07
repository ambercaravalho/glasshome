package io.github.ambercaravalho.glasshome;

import java.util.Collections;
import java.util.List;

/**
 * The owner's Top Shelf settings a connector may read, from config.json, which only Home Settings writes. Read
 * afresh for every load, so a change shows once Home is back in front.
 */
public final class ShelfOptions {
    /** The defaults: no channels or topics, Trending on, and no ListenBrainz username. */
    public static final ShelfOptions NONE = new ShelfOptions(Collections.emptyList(), Collections.emptyList(), true,
            "");

    /** The YouTube channels (an @handle or a UC… id each) and search topics, in the owner's order. */
    public final List<String> youtubeChannels, youtubeTopics;
    public final boolean youtubeTrending;
    /** Whose listening the music apps' Top Shelf shows; never null, "" when the owner has set none. */
    public final String listenBrainzUser;

    public ShelfOptions(List<String> youtubeChannels, List<String> youtubeTopics, boolean youtubeTrending,
                        String listenBrainzUser) {
        this.youtubeChannels = Collections.unmodifiableList(youtubeChannels);
        this.youtubeTopics = Collections.unmodifiableList(youtubeTopics);
        this.youtubeTrending = youtubeTrending;
        this.listenBrainzUser = listenBrainzUser == null ? "" : listenBrainzUser;
    }

    static ShelfOptions of(Config c) {
        return new ShelfOptions(c.youtubeChannels, c.youtubeTopics, c.youtubeTrending, c.listenBrainzUser);
    }
}
