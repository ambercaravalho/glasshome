package io.github.ambercaravalho.glasshome;

import java.io.IOException;
import java.util.List;

/**
 * Where the screensaver's photos come from: one online service, with the categories it offers. Only
 * {@link AerialActivity} calls it, while the screensaver shows; nothing fetches in the background. Built-in sources
 * live in {@code screensaver/} and are listed in {@link PhotoSources#ALL}.
 */
public interface PhotoSource {
    /** Stable: it is stored in config.json. Lower case letters, digits and dashes. */
    String id();

    /** The name Home Settings shows. */
    String label();

    List<PhotoCategory> categories();

    /** True when the service needs an access key, which the owner types in Home Settings. */
    default boolean needsKey() {
        return false;
    }

    /** Where the owner gets that key, as Home Settings shows it (a short address, not a link), or null. */
    default String keySite() {
        return null;
    }

    /**
     * Photos of {@code categories}, in random order, each sized for a screen {@code width} pixels wide where the
     * service can size them; may be empty. {@code key} is the access key, or null. Off the main thread.
     */
    List<Photo> fetch(Http http, List<PhotoCategory> categories, int width, String key) throws IOException;

    /** {@code photo} is on screen for the first time; a source whose terms ask for it reports that here. */
    default void shown(Http http, Photo photo, String key) throws IOException {
    }
}
