package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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

    /** Draws a picture on the TV, for a connector whose cards need nothing from the network. */
    interface Painter {
        Bitmap paint(Context ctx);
    }

    /** The picture {@code painter} draws, as PNG; {@code key} must change when the drawing does. */
    static ShelfImage drawn(String key, Painter painter) {
        return new ShelfImage() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public InputStream open(Context ctx) throws IOException {
                Bitmap b = painter.paint(ctx);
                if (b == null) throw new IOException("nothing drawn");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try {
                    if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("not encoded");
                } finally {
                    b.recycle();
                }
                return new ByteArrayInputStream(out.toByteArray());
            }
        };
    }
}
