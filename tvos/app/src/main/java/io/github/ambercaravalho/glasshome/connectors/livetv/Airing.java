package io.github.ambercaravalho.glasshome.connectors.livetv;

/** One show on one channel at one time, from Gracenote's guide or the TV's own. */
final class Airing {
    /** The channel's number as the guide writes it, such as "4.1". */
    final String channel;
    /** The station's name, such as "WNBC"; may be null. */
    final String station;
    final String title;
    /** The episode's title; may be null. */
    final String episode;
    /** An https picture of the show, or null. */
    final String picture;
    final long startMs, endMs;
    final boolean sports, movie;
    /** New, live or a premiere. */
    final boolean fresh;

    Airing(String channel, String station, String title, String episode, String picture, long startMs, long endMs,
           boolean sports, boolean movie, boolean fresh) {
        this.channel = channel;
        this.station = station;
        this.title = title;
        this.episode = episode;
        this.picture = picture;
        this.startMs = startMs;
        this.endMs = endMs;
        this.sports = sports;
        this.movie = movie;
        this.fresh = fresh;
    }

    boolean onAt(long ms) {
        return startMs <= ms && ms < endMs;
    }
}
