package io.github.ambercaravalho.glasshome;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The TV's sources for the Inputs menu: HDMI ports first (a CEC device takes its port's row), AV, then Live TV. */
final class Inputs {

    static final class Source {
        final String label;
        final int icon;
        /** True when the port reports a connected device; false for ports and jacks with nothing to report. */
        final boolean connected;
        /** The passthrough input to open, or null for the Live TV row. */
        final String inputId;
        final Intent intent;

        Source(String label, int icon, boolean connected, String inputId, Intent intent) {
            this.label = label;
            this.icon = icon;
            this.connected = connected;
            this.inputId = inputId;
            this.intent = intent;
        }
    }

    private Inputs() {
    }

    static List<Source> list(Context ctx, String liveTvPkg) {
        List<Source> out = new ArrayList<>();
        TvInputManager tim = (TvInputManager) ctx.getSystemService(Context.TV_INPUT_SERVICE);
        String tunerId = null;
        boolean tunerIsHw = false, tunerIsAnalog = false;
        if (tim != null) {
            List<TvInputInfo> inputs = new ArrayList<>(tim.getTvInputList());
            Collections.sort(inputs, (a, b) -> {
                boolean ha = a.getType() == TvInputInfo.TYPE_HDMI, hb = b.getType() == TvInputInfo.TYPE_HDMI;
                if (ha != hb) return ha ? -1 : 1;
                return String.valueOf(a.loadLabel(ctx)).compareToIgnoreCase(String.valueOf(b.loadLabel(ctx)));
            });
            Set<String> ids = new HashSet<>();
            for (TvInputInfo info : inputs) ids.add(info.getId());
            Map<String, List<TvInputInfo>> cec = new HashMap<>();
            for (TvInputInfo info : inputs) {
                String parent = info.getParentId();
                if (parent == null || !ids.contains(parent) || !info.isPassthroughInput() || info.isHidden(ctx)) continue;
                List<TvInputInfo> onPort = cec.get(parent);
                if (onPort == null) cec.put(parent, onPort = new ArrayList<>());
                onPort.add(info);
            }
            for (TvInputInfo info : inputs) {
                if (info.getType() == TvInputInfo.TYPE_TUNER
                        && (info.getServiceInfo().applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                    // A hardware tuner (".../HW<n>") over software ones, and digital over MediaTek's analog input.
                    boolean hw = info.getId().matches(".*/HW\\d+$");
                    boolean analog = info.getId().toLowerCase(Locale.ROOT).contains("analog");
                    if (tunerId == null || (hw && !tunerIsHw) || (hw == tunerIsHw && tunerIsAnalog && !analog)
                            || (hw == tunerIsHw && analog == tunerIsAnalog && info.getId().compareTo(tunerId) < 0)) {
                        tunerId = info.getId();
                        tunerIsHw = hw;
                        tunerIsAnalog = analog;
                    }
                }
                if (!info.isPassthroughInput() || info.isHidden(ctx)) continue;
                if (info.getParentId() != null && ids.contains(info.getParentId())) continue;
                CharSequence l = info.loadLabel(ctx);
                String label = l == null ? info.getId() : l.toString();
                boolean hdmi = info.getType() == TvInputInfo.TYPE_HDMI;
                if (hdmi && !label.toUpperCase(Locale.ROOT).contains("HDMI")) label = "HDMI " + label;
                CharSequence custom = tidy(info.loadCustomLabel(ctx));
                boolean named = custom != null && custom.length() > 0 && !custom.toString().equals(label);
                List<TvInputInfo> devices = cec.get(info.getId());
                if (devices != null) {
                    for (TvInputInfo device : devices) {
                        CharSequence name = tidy(device.loadCustomLabel(ctx));
                        if (name == null || name.length() == 0) name = named ? custom : device.loadLabel(ctx);
                        String deviceLabel = name == null || name.length() == 0 ? label : name + " \u00B7 " + label;
                        out.add(new Source(deviceLabel, R.drawable.ic_input,
                                tim.getInputState(device.getId()) == TvInputManager.INPUT_STATE_CONNECTED,
                                device.getId(), null));
                    }
                    continue;
                }
                if (named) label = custom + " \u00B7 " + label;
                // Analog jacks have no hotplug detection, so AV rows report nothing.
                boolean connected = hdmi && tim.getInputState(info.getId()) == TvInputManager.INPUT_STATE_CONNECTED;
                out.add(new Source(label, hdmi ? R.drawable.ic_input : R.drawable.ic_av, connected, info.getId(), null));
            }
        }
        Intent liveTv = liveTvIntent(ctx, liveTvPkg, tunerId);
        if (liveTv != null) out.add(new Source(ctx.getString(R.string.live_tv), R.drawable.ic_livetv, false, null, liveTv));
        return out;
    }

    /** The Live TV app tuned to the TV's tuner when it handles that URI itself, else its leanback entry point. */
    static Intent liveTvIntent(Context ctx, String liveTvPkg, String tunerId) {
        if (liveTvPkg == null || liveTvPkg.isEmpty()) return null;
        Intent launch = ctx.getPackageManager().getLeanbackLaunchIntentForPackage(liveTvPkg);
        if (launch == null || tunerId == null) return launch;
        Intent tuned = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(TvContract.buildChannelUriForPassthroughInput(tunerId), TvContract.Channels.CONTENT_ITEM_TYPE)
                .setPackage(liveTvPkg);
        ComponentName handler = tuned.resolveActivity(ctx.getPackageManager());
        return handler != null ? tuned : launch;
    }

    /** Switches to a passthrough input through the Live TV app first, so no other app's chooser gets in the way. */
    static boolean open(Context ctx, Source s, String liveTvPkg) {
        if (s.intent != null) return start(ctx, new Intent(s.intent));
        Uri uri = TvContract.buildChannelUriForPassthroughInput(s.inputId);
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel");
        if (liveTvPkg != null && !liveTvPkg.isEmpty() && start(ctx, new Intent(view).setPackage(liveTvPkg))) return true;
        return start(ctx, view);
    }

    private static boolean start(Context ctx, Intent i) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** A custom input name without control or bidi characters, which could redraw the row as something else. */
    static CharSequence tidy(CharSequence name) {
        if (name == null) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            int type = Character.getType(c);
            if (type == Character.CONTROL || type == Character.FORMAT || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR) continue;
            b.append(c);
        }
        String s = b.toString().trim();
        return s.length() > 40 ? s.substring(0, 40).trim() : s;
    }
}
