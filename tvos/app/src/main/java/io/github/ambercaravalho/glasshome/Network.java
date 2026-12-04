package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

/** What Control Center's network tile says: Ethernet, the Wi-Fi network's name, or not connected. */
final class Network {
    static final int NONE = 0, WIFI = 1, ETHERNET = 2;

    final int kind;
    /** The Wi-Fi name, or null when Android hides it (no location permission) or there is none. */
    final String ssid;

    private Network(int kind, String ssid) {
        this.kind = kind;
        this.ssid = ssid;
    }

    @SuppressWarnings("deprecation")
    static Network current(Context ctx) {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities caps = null;
        try {
            if (cm != null) caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        } catch (SecurityException ignored) {
        }
        if (caps == null) return new Network(NONE, null);
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return new Network(ETHERNET, null);
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return new Network(NONE, null);
        String ssid = null;
        WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            WifiInfo info = wm.getConnectionInfo();
            ssid = info == null ? null : cleanSsid(info.getSSID());
        }
        return new Network(WIFI, ssid);
    }

    static String cleanSsid(String raw) {
        if (raw == null || raw.isEmpty() || "<unknown ssid>".equals(raw)) return null;
        if (raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) raw = raw.substring(1, raw.length() - 1);
        return raw.isEmpty() ? null : raw;
    }
}
