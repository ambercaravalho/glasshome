package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The performance presets: what Automatic picks for a TV, what each preset turns on, and the owner's switches. */
public class PerformanceTest {
    private static final Performance.Device ONE_GB = new Performance.Device(900, false, 96);
    private static final Performance.Device LOW_RAM = new Performance.Device(1800, true, 192);
    private static final Performance.Device ONE_AND_A_HALF = new Performance.Device(1450, false, 192);
    private static final Performance.Device SMALL_HEAP = new Performance.Device(3800, false, 96);
    private static final Performance.Device TWO_GB = new Performance.Device(1850, false, 192);

    private static Performance.Flags flags(String json, Performance.Device d) {
        return Performance.resolve(Config.parse(json, Config.defaults()), d);
    }

    @Test
    public void automaticFollowsTheTvsMemory() {
        assertEquals(Performance.Preset.MINIMAL, Performance.auto(ONE_GB));
        assertEquals(Performance.Preset.MINIMAL, Performance.auto(LOW_RAM));
        assertEquals(Performance.Preset.REDUCED, Performance.auto(ONE_AND_A_HALF));
        assertEquals(Performance.Preset.REDUCED, Performance.auto(SMALL_HEAP));
        assertEquals(Performance.Preset.FULL, Performance.auto(TWO_GB));
        assertEquals(Performance.Preset.FULL, Performance.auto(Performance.Device.CAPABLE));
    }

    @Test
    public void presetsTurnThingsOff() {
        Performance.Flags full = flags("{\"performance\":\"full\"}", ONE_GB);
        assertTrue(full.animations && full.glass && full.screensaverMotion);
        Performance.Flags reduced = flags("{\"performance\":\"reduced\"}", Performance.Device.CAPABLE);
        assertTrue(reduced.animations);
        assertFalse(reduced.glass || reduced.screensaverMotion);
        Performance.Flags minimal = flags("{\"performance\":\"minimal\"}", Performance.Device.CAPABLE);
        assertFalse(minimal.animations || minimal.glass || minimal.screensaverMotion);
        assertFalse(full.custom || reduced.custom || minimal.custom);
    }

    @Test
    public void defaultAndUnknownAreAutomatic() {
        assertEquals(Performance.Preset.AUTO.id, Config.defaults().performance);
        assertEquals(Performance.Preset.MINIMAL, flags("{}", ONE_GB).preset);
        assertEquals(Performance.Preset.FULL, flags("{\"performance\":\"turbo\"}", TWO_GB).preset);
        assertEquals(Performance.Preset.REDUCED, flags("{\"performance\":\" reduced \"}", TWO_GB).preset);
        assertEquals(Performance.Preset.AUTO, Performance.Preset.of(null));
    }

    @Test
    public void switchesOverrideThePreset() {
        Performance.Flags f = flags("{\"performance\":\"minimal\",\"animations\":true}", TWO_GB);
        assertEquals(Performance.Preset.MINIMAL, f.preset);
        assertTrue(f.animations);
        assertFalse(f.glass);
        assertTrue(f.custom);

        Performance.Flags same = flags("{\"performance\":\"full\",\"glass_effects\":true}", TWO_GB);
        assertTrue(same.glass);
        assertFalse(same.custom);

        Performance.Flags notBoolean = flags("{\"performance\":\"full\",\"glass_effects\":\"no\"}", TWO_GB);
        assertTrue(notBoolean.glass);
    }

    @Test
    public void cacheBudgetsScaleWithMemoryClass() {
        assertEquals(32 << 20, Performance.cacheBytes(256, 8));
        assertEquals(12 << 20, Performance.cacheBytes(96, 8));
        assertEquals(4 << 20, Performance.cacheBytes(48, 16));
        assertEquals(4 << 20, Performance.cacheBytes(0, 0));
    }
}
