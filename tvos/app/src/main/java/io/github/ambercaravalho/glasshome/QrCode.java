package io.github.ambercaravalho.glasshome;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A QR code for a short text such as a web address: byte mode, error correction level M, versions 1 to 10, as ISO
 * 18004 lays them out. Plain Java with no library, so the unit tests check the matrix; Home Settings draws it.
 */
final class QrCode {
    static final int MIN_VERSION = 1, MAX_VERSION = 10;
    /** For level M, by version (index 0 unused): error correction codewords per block, and blocks. */
    private static final int[] ECC_PER_BLOCK = {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOCKS = {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    /** Level M's two format bits. */
    private static final int LEVEL_M = 0;

    final int version, size, mask;
    private final boolean[][] modules;
    private boolean[][] function;

    /** The smallest code for {@code text}, with the mask the standard's penalty rules pick. */
    static QrCode encode(String text) {
        return encode(text.getBytes(StandardCharsets.UTF_8), -1);
    }

    /** The smallest code for {@code data}; {@code mask} 0 to 7, or -1 for the best one. */
    static QrCode encode(byte[] data, int mask) {
        for (int v = MIN_VERSION; v <= MAX_VERSION; v++) {
            int countBits = v <= 9 ? 8 : 16;
            if (4 + countBits + data.length * 8L <= dataCodewords(v) * 8L) return new QrCode(v, data, mask);
        }
        throw new IllegalArgumentException("too long for a QR code here");
    }

    private QrCode(int version, byte[] data, int mask) {
        this.version = version;
        size = version * 4 + 17;
        modules = new boolean[size][size];
        function = new boolean[size][size];
        drawFunctionPatterns();
        drawCodewords(interleave(codewords(version, data)));
        if (mask < 0) {
            int best = Integer.MAX_VALUE;
            for (int m = 0; m < 8; m++) {
                applyMask(m);
                drawFormatBits(m);
                int p = penalty();
                if (p < best) {
                    best = p;
                    mask = m;
                }
                applyMask(m);
            }
        }
        this.mask = mask;
        applyMask(mask);
        drawFormatBits(mask);
        function = null;
    }

    /** Whether the module at column {@code x}, row {@code y} is dark. */
    boolean dark(int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size && modules[y][x];
    }

    /** Black on white ARGB pixels, {@code scale} per module, with the standard's quiet zone of four modules. */
    int[] pixels(int scale) {
        int side = (size + 8) * scale;
        int[] out = new int[side * side];
        for (int py = 0; py < side; py++) {
            for (int px = 0; px < side; px++) {
                out[py * side + px] = dark(px / scale - 4, py / scale - 4) ? 0xFF000000 : 0xFFFFFFFF;
            }
        }
        return out;
    }

    /** The width and height of {@link #pixels} at {@code scale}. */
    int side(int scale) {
        return (size + 8) * scale;
    }

    // ---- layout -----------------------------------------------------------------------------------

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        finder(3, 3);
        finder(size - 4, 3);
        finder(3, size - 4);
        int[] pos = alignmentPositions(version);
        int n = pos.length;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                boolean corner = (i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0);
                if (!corner) alignment(pos[i], pos[j]);
            }
        }
        drawFormatBits(0);
        drawVersion();
    }

    /** The 15 format bits: level and mask, their BCH code, and the fixed mask over both. */
    static int formatBits(int mask) {
        int data = LEVEL_M << 3 | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        return (data << 10 | rem) ^ 0x5412;
    }

    private void drawFormatBits(int mask) {
        int bits = formatBits(mask);
        for (int i = 0; i <= 5; i++) set(8, i, bit(bits, i));
        set(8, 7, bit(bits, 6));
        set(8, 8, bit(bits, 7));
        set(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) set(14 - i, 8, bit(bits, i));
        for (int i = 0; i < 8; i++) set(size - 1 - i, 8, bit(bits, i));
        for (int i = 8; i < 15; i++) set(8, size - 15 + i, bit(bits, i));
        set(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7) return;
        int rem = version;
        for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        int bits = version << 12 | rem;
        for (int i = 0; i < 18; i++) {
            boolean b = bit(bits, i);
            int a = size - 11 + i % 3, c = i / 3;
            set(a, c, b);
            set(c, a, b);
        }
    }

    private void finder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy)), xx = x + dx, yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) set(xx, yy, dist != 2 && dist != 4);
            }
        }
    }

    private void alignment(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
    }

    private void set(int x, int y, boolean dark) {
        modules[y][x] = dark;
        function[y][x] = true;
    }

    /** The centres of the alignment patterns along each axis. */
    static int[] alignmentPositions(int version) {
        if (version == 1) return new int[0];
        int n = version / 7 + 2;
        int step = (version * 4 + n * 2 + 1) / (n * 2 - 2) * 2;
        int[] out = new int[n];
        out[0] = 6;
        for (int i = n - 1, pos = version * 4 + 10; i >= 1; i--, pos -= step) out[i] = pos;
        return out;
    }

    /** The modules left for data and error correction once the function patterns are drawn. */
    static int rawModules(int version) {
        int r = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int n = version / 7 + 2;
            r -= (25 * n - 10) * n - 55;
            if (version >= 7) r -= 36;
        }
        return r;
    }

    static int dataCodewords(int version) {
        return rawModules(version) / 8 - ECC_PER_BLOCK[version] * BLOCKS[version];
    }

    // ---- data -------------------------------------------------------------------------------------

    /** Byte mode, the length, the bytes, the terminator and the padding, as codewords. */
    private static byte[] codewords(int version, byte[] data) {
        int capacity = dataCodewords(version) * 8;
        Bits b = new Bits(capacity);
        b.add(0x4, 4);
        b.add(data.length, version <= 9 ? 8 : 16);
        for (byte d : data) b.add(d & 0xFF, 8);
        b.add(0, Math.min(4, capacity - b.length));
        b.add(0, (8 - b.length % 8) % 8);
        for (int pad = 0xEC; b.length < capacity; pad ^= 0xEC ^ 0x11) b.add(pad, 8);
        return b.bytes();
    }

    private static final class Bits {
        final byte[] out;
        int length;

        Bits(int capacity) {
            out = new byte[capacity / 8];
        }

        void add(int value, int count) {
            for (int i = count - 1; i >= 0; i--, length++) {
                if (((value >>> i) & 1) != 0) out[length >>> 3] |= (byte) (0x80 >>> (length & 7));
            }
        }

        byte[] bytes() {
            return out;
        }
    }

    /** Splits the data into blocks, adds each block's error correction, and interleaves them. */
    private byte[] interleave(byte[] data) {
        int blocks = BLOCKS[version], ecc = ECC_PER_BLOCK[version], raw = rawModules(version) / 8;
        int shortBlocks = blocks - raw % blocks, shortLen = raw / blocks;
        byte[] divisor = rsDivisor(ecc);
        byte[][] all = new byte[blocks][];
        for (int i = 0, k = 0; i < blocks; i++) {
            byte[] dat = Arrays.copyOfRange(data, k, k + shortLen - ecc + (i < shortBlocks ? 0 : 1));
            k += dat.length;
            byte[] block = Arrays.copyOf(dat, shortLen + 1);
            byte[] rem = rsRemainder(dat, divisor);
            System.arraycopy(rem, 0, block, block.length - ecc, ecc);
            all[i] = block;
        }
        byte[] out = new byte[raw];
        for (int i = 0, k = 0; i < all[0].length; i++) {
            for (int j = 0; j < blocks; j++) {
                if (i != shortLen - ecc || j >= shortBlocks) out[k++] = all[j][i];
            }
        }
        return out;
    }

    static byte[] rsDivisor(int degree) {
        byte[] out = new byte[degree];
        out[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                out[j] = (byte) gfMultiply(out[j] & 0xFF, root);
                if (j + 1 < degree) out[j] ^= out[j + 1];
            }
            root = gfMultiply(root, 0x02);
        }
        return out;
    }

    static byte[] rsRemainder(byte[] data, byte[] divisor) {
        byte[] out = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ out[0]) & 0xFF;
            System.arraycopy(out, 1, out, 0, out.length - 1);
            out[out.length - 1] = 0;
            for (int i = 0; i < out.length; i++) out[i] ^= (byte) gfMultiply(divisor[i] & 0xFF, factor);
        }
        return out;
    }

    /** Multiplication in GF(2^8) modulo x^8 + x^4 + x^3 + x^2 + 1. */
    static int gfMultiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    /** Places the codewords in the zigzag of two-module columns, from the bottom right, around the patterns. */
    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!function[y][x] && i < data.length * 8) {
                        modules[y][x] = bit(data[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    /** Flips the data modules where mask {@code m} says; doing it twice undoes it. */
    private void applyMask(int m) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean flip;
                switch (m) {
                    case 0: flip = (x + y) % 2 == 0; break;
                    case 1: flip = y % 2 == 0; break;
                    case 2: flip = x % 3 == 0; break;
                    case 3: flip = (x + y) % 3 == 0; break;
                    case 4: flip = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: flip = x * y % 2 + x * y % 3 == 0; break;
                    case 6: flip = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: flip = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                if (flip && !function[y][x]) modules[y][x] = !modules[y][x];
            }
        }
    }

    // ---- penalty ----------------------------------------------------------------------------------

    private static final boolean[] FINDER_A = pattern("10111010000"), FINDER_B = pattern("00001011101");

    private static boolean[] pattern(String s) {
        boolean[] out = new boolean[s.length()];
        for (int i = 0; i < out.length; i++) out[i] = s.charAt(i) == '1';
        return out;
    }

    /** The standard's four penalties: long runs, 2x2 blocks, finder-like patterns and an uneven share of dark. */
    int penalty() {
        int p = 0, dark = 0;
        for (int a = 0; a < size; a++) {
            p += runs(a, true) + runs(a, false);
            for (int b = 0; b + 11 <= size; b++) {
                if (matches(a, b, true, FINDER_A) || matches(a, b, true, FINDER_B)) p += 40;
                if (matches(a, b, false, FINDER_A) || matches(a, b, false, FINDER_B)) p += 40;
            }
        }
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (modules[y][x]) dark++;
                if (x + 1 < size && y + 1 < size) {
                    boolean c = modules[y][x];
                    if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) p += 3;
                }
            }
        }
        int total = size * size;
        int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
        return p + k * 10;
    }

    /** The run penalty of row {@code a} ({@code row}) or column {@code a}: 3, plus one per module past five. */
    private int runs(int a, boolean row) {
        int p = 0, run = 1;
        for (int i = 1; i <= size; i++) {
            boolean same = i < size && at(a, i, row) == at(a, i - 1, row);
            if (same) {
                run++;
            } else {
                if (run >= 5) p += run - 2;
                run = 1;
            }
        }
        return p;
    }

    private boolean matches(int a, int start, boolean row, boolean[] pat) {
        for (int i = 0; i < pat.length; i++) if (at(a, start + i, row) != pat[i]) return false;
        return true;
    }

    private boolean at(int a, int i, boolean row) {
        return row ? modules[a][i] : modules[i][a];
    }

    private static boolean bit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }
}
