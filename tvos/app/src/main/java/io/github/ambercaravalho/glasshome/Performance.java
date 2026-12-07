package io.github.ambercaravalho.glasshome;

import android.app.ActivityManager;
import android.content.Context;

/**
 * How much motion and glass Home draws: a preset (Automatic picks one from the TV's memory) and the owner's own
 * switches over it. {@link #apply} sets the flags every screen reads; {@link Motion#on()} also asks Android's
 * animator scale.
 */
final class Performance {
    enum Preset {
        AUTO("auto"), FULL("full"), REDUCED("reduced"), MINIMAL("minimal");

        final String id;

        Preset(String id) {
            this.id = id;
        }

        /** The preset named {@code id}; anything else is Automatic. */
        static Preset of(String id) {
            for (Preset p : values()) if (p.id.equals(id)) return p;
            return AUTO;
        }
    }

    /** What Automatic looks at. */
    static final class Device {
        /** A TV with memory to spare, for when there is no Context (the unit tests). */
        static final Device CAPABLE = new Device(4096, false, 512);

        final long totalMemMb;
        final boolean lowRam;
        final int memoryClassMb;

        Device(long totalMemMb, boolean lowRam, int memoryClassMb) {
            this.totalMemMb = totalMemMb;
            this.lowRam = lowRam;
            this.memoryClassMb = memoryClassMb;
        }

        static Device of(Context ctx) {
            ActivityManager am = ctx.getSystemService(ActivityManager.class);
            if (am == null) return CAPABLE;
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return new Device(mi.totalMem >> 20, am.isLowRamDevice(), am.getMemoryClass());
        }
    }

    /** The settings in effect: what the preset gives, with the owner's switches over it. */
    static final class Flags {
        /** The preset in effect, never {@link Preset#AUTO}. */
        final Preset preset;
        final boolean animations, glass, screensaverMotion;
        /** A switch differs from what the preset gives. */
        final boolean custom;

        Flags(Preset preset, boolean animations, boolean glass, boolean screensaverMotion, boolean custom) {
            this.preset = preset;
            this.animations = animations;
            this.glass = glass;
            this.screensaverMotion = screensaverMotion;
            this.custom = custom;
        }
    }

    /** Below these, Automatic is Minimal, then Reduced. A TV sold as 2 GB reports about 1.8 GB and stays Full. */
    static final long MINIMAL_BELOW_MB = 1100, REDUCED_BELOW_MB = 1700;
    static final int REDUCED_BELOW_CLASS_MB = 128;

    static volatile boolean animations = true, glass = true, screensaverMotion = true;
    private static Device device;

    private Performance() {
    }

    static Preset auto(Device d) {
        if (d.lowRam || d.totalMemMb < MINIMAL_BELOW_MB) return Preset.MINIMAL;
        if (d.totalMemMb < REDUCED_BELOW_MB || d.memoryClassMb < REDUCED_BELOW_CLASS_MB) return Preset.REDUCED;
        return Preset.FULL;
    }

    static Flags resolve(Config c, Device d) {
        Preset chosen = Preset.of(c.performance);
        Preset p = chosen == Preset.AUTO ? auto(d) : chosen;
        boolean a = p != Preset.MINIMAL, g = p == Preset.FULL, s = p == Preset.FULL;
        boolean anim = c.animations != null ? c.animations : a;
        boolean gl = c.glassEffects != null ? c.glassEffects : g;
        boolean sm = c.screensaverMotion != null ? c.screensaverMotion : s;
        return new Flags(p, anim, gl, sm, anim != a || gl != g || sm != s);
    }

    /** This TV, read once. */
    static synchronized Device device(Context ctx) {
        if (device == null) device = Device.of(ctx.getApplicationContext());
        return device;
    }

    /** Puts {@code c}'s settings into effect for every screen. */
    static Flags apply(Context ctx, Config c) {
        Flags f = resolve(c, device(ctx));
        animations = f.animations;
        glass = f.glass;
        screensaverMotion = f.screensaverMotion;
        return f;
    }

    /** Bytes for a picture cache that may take {@code 1/share} of the app's memory class, never under 4 MB. */
    static int cacheBytes(int memoryClassMb, int share) {
        return Math.max(4, memoryClassMb / Math.max(1, share)) << 20;
    }
}
