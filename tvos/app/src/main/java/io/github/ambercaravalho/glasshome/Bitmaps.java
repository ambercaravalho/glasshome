package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.IOException;
import java.io.InputStream;

/**
 * Decoding pictures for the screen: as RGB_565, downsampled by a power of two while the result still covers where it
 * is shown. Call it on a worker thread, never the main one.
 */
final class Bitmaps {
    /** Opens the picture's bytes; it is called twice for one decode, once for the size and once for the pixels. */
    interface Opener {
        InputStream open() throws IOException;
    }

    private Bitmaps() {
    }

    /** The picture, or null if it can't be read or there isn't the memory for it. */
    static Bitmap decodeSampled(Opener source, int maxW, int maxH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = source.open()) {
                BitmapFactory.decodeStream(in, null, o);
            }
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sampleSize(o.outWidth, o.outHeight, maxW, maxH);
            d.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream in = source.open()) {
                return BitmapFactory.decodeStream(in, null, d);
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    /** The largest power of two that keeps a {@code w} x {@code h} picture at least {@code maxW} x {@code maxH}. */
    static int sampleSize(int w, int h, int maxW, int maxH) {
        maxW = Math.max(1, maxW);
        maxH = Math.max(1, maxH);
        int sample = 1;
        while (w / (sample * 2) >= maxW && h / (sample * 2) >= maxH) sample *= 2;
        return sample;
    }
}
