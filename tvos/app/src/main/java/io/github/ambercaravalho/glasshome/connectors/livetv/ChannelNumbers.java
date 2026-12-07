package io.github.ambercaravalho.glasshome.connectors.livetv;

/**
 * Channel numbers as the TV and a guide write them: "4-1", "4.1" and "004.1" are all channel 4.1, a broadcast's
 * major and minor number; a cable channel is one number.
 */
final class ChannelNumbers {
    private static final int MAX_PARTS = 3, MAX_DIGITS = 6;

    private ChannelNumbers() {
    }

    /** {@code number} written one way, such as "4.1", for matching; null when it isn't a channel number. */
    static String key(String number) {
        if (number == null) return null;
        String t = number.trim();
        if (t.isEmpty()) return null;
        String[] parts = t.split("[.\\-_ ]+", -1);
        if (parts.length > MAX_PARTS) return null;
        StringBuilder out = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty() || p.length() > MAX_DIGITS) return null;
            for (int i = 0; i < p.length(); i++) {
                char c = p.charAt(i);
                if (c < '0' || c > '9') return null;
            }
            if (out.length() > 0) out.append('.');
            out.append(Integer.parseInt(p));
        }
        return out.toString();
    }

    /** Channel order: by major number, then minor; numbers that aren't channel numbers last, by their text. */
    static int compare(String a, String b) {
        String ka = key(a), kb = key(b);
        if (ka == null || kb == null) {
            if (ka != null) return -1;
            if (kb != null) return 1;
            return String.valueOf(a).compareTo(String.valueOf(b));
        }
        String[] pa = ka.split("\\."), pb = kb.split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? Integer.parseInt(pa[i]) : -1, y = i < pb.length ? Integer.parseInt(pb[i]) : -1;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }
}
