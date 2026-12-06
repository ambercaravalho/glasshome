package io.github.ambercaravalho.glasshome;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Where a Top Shelf picture's bytes come from. The connector only opens the stream; Home decodes it, downsampled
 * to where it is shown. {@link #open} may be called more than once for one decode, on a worker thread.
 */
public interface ShelfImage {
    /** The same for the same picture, different for different ones: decoded pictures are cached by it. */
    String key();

    InputStream open(Context ctx) throws IOException;

    static ShelfImage file(File f) {
        return new ShelfImage() {
            @Override
            public String key() {
                return f.getAbsolutePath();
            }

            @Override
            public InputStream open(Context ctx) throws IOException {
                return new FileInputStream(f);
            }
        };
    }
}
