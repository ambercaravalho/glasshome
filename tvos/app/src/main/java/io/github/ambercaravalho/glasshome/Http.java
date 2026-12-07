package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The launcher's only way onto the network, for photo sources, Top Shelf connectors and software updates. HTTPS
 * only, with timeouts and size limits; it logs nothing, so neither a URL nor a key ends up in logcat.
 */
public final class Http {
    public static final long MAX_TEXT = 2L << 20, MAX_POSTED = 4L << 20, MAX_PAGE = 4L << 20, MAX_IMAGE = 30L << 20;
    private static final int CONNECT_MS = 10_000, READ_MS = 20_000;
    private final String userAgent;

    public Http(Context ctx) {
        String version = "dev";
        try {
            version = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // Our own package is always installed; "dev" only names a build that somehow isn't.
        }
        userAgent = "glasshome/" + version + " (+https://github.com/ambercaravalho/glasshome)";
    }

    /** {@code s} encoded for a URL's query string. */
    public static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The body of {@code url} as UTF-8 text. {@code headers} are name, value pairs. */
    public String text(String url, String... headers) throws IOException {
        return read(open(url, null, headers), MAX_TEXT);
    }

    /** A web page at {@code url} as UTF-8 text, up to {@link #MAX_PAGE}: a store page with its data inline. */
    public String page(String url, String... headers) throws IOException {
        return read(open(url, null, headers), MAX_PAGE);
    }

    /**
     * Posts {@code json} to {@code url} and returns the answer as UTF-8 text, up to {@link #MAX_POSTED}: an API
     * that takes its arguments, an account key among them, in the body rather than the URL.
     */
    public String post(String url, String json, String... headers) throws IOException {
        return read(open(url, json.getBytes(StandardCharsets.UTF_8), headers), MAX_POSTED);
    }

    private static String read(HttpURLConnection c, long max) throws IOException {
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            copy(in, out, max);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    /** Saves the image at {@code url} to {@code to}, refusing anything that is not an image or is too large. */
    public void download(String url, File to, String... headers) throws IOException {
        HttpURLConnection c = open(url, null, headers);
        try {
            String type = c.getContentType();
            if (type == null || !type.startsWith("image/")) throw new IOException("not an image");
            if (c.getContentLengthLong() > MAX_IMAGE) throw new IOException("image too large");
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
                copy(in, out, MAX_IMAGE);
            }
        } catch (IOException e) {
            if (to.exists() && !to.delete()) to.deleteOnExit();
            throw e;
        } finally {
            c.disconnect();
        }
    }

    /** How far a {@link #file} download has got; {@code total} is -1 when the server didn't say. */
    public interface Progress {
        void bytes(long done, long total);
    }

    /**
     * Saves the file at {@code url} to {@code to}, refusing a content type not in {@code types} or more than
     * {@code max} bytes. It downloads to a ".part" file beside {@code to} and moves it into place once complete.
     */
    public void file(String url, File to, long max, Progress progress, String... types) throws IOException {
        File part = new File(to.getPath() + ".part");
        HttpURLConnection c = open(url, null, new String[0]);
        try {
            String type = c.getContentType();
            boolean ok = false;
            if (type != null) {
                String base = type.split(";", 2)[0].trim();
                for (String t : types) ok |= t.equalsIgnoreCase(base);
            }
            if (!ok) throw new IOException("unexpected type");
            long total = c.getContentLengthLong();
            if (total > max) throw new IOException("too large");
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[16 * 1024];
                long done = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    done += n;
                    if (done > max) throw new IOException("too large");
                    out.write(buf, 0, n);
                    if (progress != null) progress.bytes(done, total);
                }
            }
            if (to.exists() && !to.delete()) throw new IOException("can't replace");
            if (!part.renameTo(to)) throw new IOException("can't move");
        } catch (IOException e) {
            if (part.exists() && !part.delete()) part.deleteOnExit();
            throw e;
        } finally {
            c.disconnect();
        }
    }

    // SECURITY-REVIEW: URLs come from the services' JSON, so only https is followed, redirects included, and
    // every body is size-capped before it is read into memory or onto disk.
    // A posted body is never followed through a redirect: HttpURLConnection would resend it as a GET without it.
    private HttpURLConnection open(String url, byte[] body, String[] headers) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol())) throw new IOException("not https");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(CONNECT_MS);
        c.setReadTimeout(READ_MS);
        c.setInstanceFollowRedirects(body == null);
        c.setRequestProperty("User-Agent", userAgent);
        for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
        if (body != null) {
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body);
            } catch (IOException e) {
                c.disconnect();
                throw e;
            }
        }
        int code = c.getResponseCode();
        if (!"https".equals(c.getURL().getProtocol()) || code < 200 || code >= 300) {
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        return c;
    }

    private static void copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[16 * 1024];
        long total = 0;
        for (int n; (n = in.read(buf)) > 0; ) {
            total += n;
            if (total > max) throw new IOException("too large");
            out.write(buf, 0, n);
        }
    }
}
