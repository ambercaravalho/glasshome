package io.github.ambercaravalho.glasshome.connectors.livetv;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The channel lineup the Live TV Top Shelf's listings come from: an antenna's channels for a ZIP or postal code, or
 * a cable or satellite provider's there, as Gracenote names them.
 */
public final class Lineup {
    /** Gracenote's headend for over-the-air channels, which the postal code alone picks. */
    public static final String ANTENNA = "lineupId";
    public static final String USA = "USA", CANADA = "CAN";
    public static final int MAX_HEADEND = 40, MAX_DEVICE = 8, MAX_NAME = 100;

    private static final Pattern ZIP = Pattern.compile("(\\d{5})(-\\d{4})?"),
            POSTAL = Pattern.compile("([A-Z]\\d[A-Z]) ?(\\d[A-Z]\\d)"),
            HEADEND = Pattern.compile("[A-Za-z0-9_-]{1," + MAX_HEADEND + "}"),
            DEVICE = Pattern.compile("[A-Za-z0-9-]{0," + MAX_DEVICE + "}");

    /** A five-digit US ZIP code, or a Canadian postal code without its space. */
    public final String postalCode;
    /** {@link #USA} or {@link #CANADA}, from the postal code. */
    public final String country;
    public final String headend, device;
    /** The provider's name, such as "Charter Spectrum - Digital"; "" for the antenna when it wasn't looked up. */
    public final String name;

    /** A lineup for {@code postalCode}, which must already be one {@link #postalCode(String)} gives. */
    public Lineup(String postalCode, String headend, String device, String name) {
        this.postalCode = postalCode;
        this.country = country(postalCode);
        this.headend = headend(headend) != null ? headend : ANTENNA;
        this.device = device(device) != null ? device : "";
        this.name = name(name);
    }

    /** The antenna's channels at {@code postalCode}. */
    public static Lineup antenna(String postalCode) {
        return new Lineup(postalCode, ANTENNA, "", "");
    }

    public boolean isAntenna() {
        return ANTENNA.equals(headend);
    }

    /**
     * {@code raw} as a five-digit ZIP code (a ZIP+4 loses its last four) or a Canadian postal code in capitals
     * without the space, such as "M5V3L9"; null when it is neither.
     */
    public static String postalCode(String raw) {
        if (raw == null) return null;
        String t = raw.trim().toUpperCase(Locale.ROOT);
        Matcher z = ZIP.matcher(t);
        if (z.matches()) return z.group(1);
        Matcher p = POSTAL.matcher(t);
        return p.matches() ? p.group(1) + p.group(2) : null;
    }

    /** {@link #CANADA} for a Canadian postal code, else {@link #USA}. */
    public static String country(String postalCode) {
        return postalCode != null && !postalCode.isEmpty() && Character.isLetter(postalCode.charAt(0)) ? CANADA : USA;
    }

    /** {@code s} when it can be a Gracenote headend, else null. */
    public static String headend(String s) {
        return s != null && HEADEND.matcher(s).matches() ? s : null;
    }

    /** {@code s} when it can be a Gracenote device ("" for none), else null. */
    public static String device(String s) {
        return s != null && DEVICE.matcher(s).matches() ? s : null;
    }

    /** {@code s} on one line, trimmed and cut to {@link #MAX_NAME}; "" for none. */
    public static String name(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > MAX_NAME ? t.substring(0, MAX_NAME).trim() : t;
    }

    /** The same provider for the same postal code. */
    public boolean sameAs(Lineup other) {
        return other != null && postalCode.equals(other.postalCode) && headend.equals(other.headend)
                && device.equals(other.device);
    }
}
