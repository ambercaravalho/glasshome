package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** The QR encoder against matrices a reference encoder (Python qrcode, level M, byte mode, the same mask) made. */
public class QrCodeTest {
    private static final String GITHUB = "https://github.com/ambercaravalho/glasshome";

    private static final String[] GITHUB_MASK_2 = {
            "111111100001100010111101001111111",
            "100000100011000100101100001000001",
            "101110101011001010001110001011101",
            "101110101101000100110100101011101",
            "101110101101001110001110001011101",
            "100000101100100001110001101000001",
            "111111101010101010101010101111111",
            "000000001010001010111101000000000",
            "101111100000111011010001001111100",
            "111101000110010011111001001101101",
            "001011101000011111001010100010100",
            "101100000111110101100000111011111",
            "000101100011001110001111110011011",
            "100001000110000100100000101001011",
            "010010101100001110001010011011010",
            "011100010100011100000100011101100",
            "101011101010111101000010110110001",
            "000100000011001010011101001101101",
            "010110110011101100101100101110110",
            "011110010001110000011110000111100",
            "111111111100110100110100110011001",
            "100011011000010110001111001001101",
            "100111100011011001110000010001010",
            "100110000010000010111110011101111",
            "101100101101100011010011111110001",
            "000000001100000011110001100010101",
            "111111100100000111001011101010110",
            "100000101010010101101001100011100",
            "101110101111011110011110111111011",
            "101110101011011100100001110011001",
            "101110101100110111101010001100100",
            "100000100111110100000110011011100",
            "111111101010101101000011111100010",
    };

    private static String[] rows(QrCode q) {
        String[] out = new String[q.size];
        for (int y = 0; y < q.size; y++) {
            StringBuilder b = new StringBuilder();
            for (int x = 0; x < q.size; x++) b.append(q.dark(x, y) ? '1' : '0');
            out[y] = b.toString();
        }
        return out;
    }

    private static String sha256(String[] rows) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        StringBuilder b = new StringBuilder();
        for (byte x : d) b.append(String.format("%02x", x & 0xFF));
        return b.toString();
    }

    private static QrCode code(String text, int mask) {
        return QrCode.encode(text.getBytes(StandardCharsets.UTF_8), mask);
    }

    @Test
    public void theProjectAddressMatchesTheReference() {
        QrCode q = code(GITHUB, 2);
        assertEquals(4, q.version);
        assertEquals(33, q.size);
        assertArrayEquals(GITHUB_MASK_2, rows(q));
    }

    @Test
    public void versionsWithOneAndManyBlocksMatchTheReference() throws Exception {
        StringBuilder seven = new StringBuilder(), ten = new StringBuilder();
        for (int i = 0; i < 120; i++) seven.append((char) (97 + (i * 7) % 26));
        for (int i = 0; i < 200; i++) ten.append((char) (33 + (i * 13) % 90));
        assertEquals("ba746fc2cc99bfbc1a9f7ce2b807778e4e5bc573e306afe3e0e27d323ff0b83b", sha256(rows(code("HELLO", 5))));
        QrCode v7 = code(seven.toString(), 0);
        assertEquals(7, v7.version);
        assertEquals("0ba7e2ab8ca4d01a00dab0e49e33212721106fb7e40929e4f7d5f905919a2a5c", sha256(rows(v7)));
        QrCode v10 = code(ten.toString(), 3);
        assertEquals(10, v10.version);
        assertEquals("30599e164e12dea4a2e5a0c8929f3bd50bbd6aa1e2dd2dd0da5cdabcec8c77f6", sha256(rows(v10)));
    }

    @Test
    public void finderAndTimingPatternsAreInPlace() {
        QrCode q = QrCode.encode(GITHUB);
        int[][] corners = {{0, 0}, {q.size - 7, 0}, {0, q.size - 7}};
        for (int[] c : corners) {
            for (int d = 0; d < 7; d++) {
                assertTrue(q.dark(c[0] + d, c[1]) && q.dark(c[0] + d, c[1] + 6));
                assertTrue(q.dark(c[0], c[1] + d) && q.dark(c[0] + 6, c[1] + d));
            }
            assertTrue(q.dark(c[0] + 3, c[1] + 3));
        }
        for (int i = 8; i < q.size - 8; i++) {
            assertEquals(i % 2 == 0, q.dark(i, 6));
            assertEquals(i % 2 == 0, q.dark(6, i));
        }
        assertTrue(q.dark(8, q.size - 8));
    }

    @Test
    public void formatBitsMatchTheStandardsTable() {
        int[] levelM = {0x5412, 0x5125, 0x5E7C, 0x5B4B, 0x45F9, 0x40CE, 0x4F97, 0x4AA0};
        for (int mask = 0; mask < 8; mask++) assertEquals(levelM[mask], QrCode.formatBits(mask));
    }

    @Test
    public void theBestMaskIsOneOfTheEight() {
        QrCode auto = QrCode.encode(GITHUB);
        assertTrue(auto.mask >= 0 && auto.mask < 8);
        assertArrayEquals(rows(code(GITHUB, auto.mask)), rows(auto));
    }

    @Test
    public void pixelsHaveAQuietZone() {
        QrCode q = QrCode.encode(GITHUB);
        int[] px = q.pixels(2);
        int side = q.side(2);
        assertEquals(side * side, px.length);
        assertEquals(0xFFFFFFFF, px[0]);
        assertEquals(0xFFFFFFFF, px[7 * side + 7]);
        assertEquals(0xFF000000, px[8 * side + 8]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void tooLongIsRefused() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 300; i++) b.append('x');
        QrCode.encode(b.toString());
    }
}
