package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class ShelfScheduleTest {
    private static final long AGE = 5 * 60_000L;

    private static Map<String, Long> ages(String... keys) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (String k : keys) out.put(k, AGE);
        return out;
    }

    @Test
    public void neverLoadedIsDueAtOnce() {
        ShelfSchedule s = new ShelfSchedule();
        assertEquals(Arrays.asList("a", "b"), s.due(ages("a", "b"), 0));
        assertEquals(0, s.next(ages("a", "b"), 0));
    }

    @Test
    public void loadedIsDueOnceTooOld() {
        ShelfSchedule s = new ShelfSchedule();
        s.loading("a");
        assertTrue(s.isLoading("a"));
        assertTrue(s.due(ages("a"), 0).isEmpty());
        assertEquals(-1, s.next(ages("a"), 0));
        s.loaded("a", 1_000);
        assertFalse(s.isLoading("a"));
        assertTrue(s.due(ages("a"), 1_000 + AGE - 1).isEmpty());
        assertEquals(1_000 + AGE, s.next(ages("a"), 2_000));
        assertEquals(Collections.singletonList("a"), s.due(ages("a"), 1_000 + AGE));
    }

    @Test
    public void staleComesFirstAndClearsOnLoad() {
        ShelfSchedule s = new ShelfSchedule();
        s.loaded("a", 0);
        s.loaded("b", 100);
        s.markStale("b");
        assertTrue(s.isStale("b"));
        assertEquals(Collections.singletonList("b"), s.due(ages("a", "b"), 200));
        assertEquals(200, s.next(ages("a", "b"), 200));
        s.loaded("b", 300);
        assertFalse(s.isStale("b"));
        assertEquals(Arrays.asList("a", "b"), s.due(ages("a", "b"), 300 + AGE));
    }

    @Test
    public void neverLoadedBeforeStaleBeforeOldest() {
        ShelfSchedule s = new ShelfSchedule();
        s.loaded("old", 20);
        s.loaded("older", 10);
        s.loaded("stale", 50);
        s.markStale("stale");
        assertEquals(Arrays.asList("new", "stale", "older", "old"),
                s.due(ages("old", "older", "stale", "new"), AGE + 100));
    }

    @Test
    public void aFailureWaitsAMinuteAndKeepsTheLastGoodLoad() {
        ShelfSchedule s = new ShelfSchedule();
        s.loaded("a", 0);
        s.markStale("a");
        s.failed("a", AGE);
        assertFalse(s.isStale("a"));
        assertFalse(s.mayLoad("a", AGE + ShelfSchedule.RETRY_MS - 1));
        assertTrue(s.due(ages("a"), AGE + 1).isEmpty());
        assertEquals(AGE + ShelfSchedule.RETRY_MS, s.next(ages("a"), AGE + 1));
        assertTrue(s.mayLoad("a", AGE + ShelfSchedule.RETRY_MS));
        assertEquals(Collections.singletonList("a"), s.due(ages("a"), AGE + ShelfSchedule.RETRY_MS));
    }

    @Test
    public void clearForgetsEverything() {
        ShelfSchedule s = new ShelfSchedule();
        s.loaded("a", 0);
        s.failed("b", 0);
        s.clear();
        assertTrue(s.mayLoad("b", 1));
        assertEquals(Arrays.asList("a", "b"), s.due(ages("a", "b"), 1));
    }
}
