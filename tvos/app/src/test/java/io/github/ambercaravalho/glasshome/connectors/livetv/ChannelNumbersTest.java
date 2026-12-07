package io.github.ambercaravalho.glasshome.connectors.livetv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChannelNumbersTest {
    @Test
    public void writesEveryChannelNumberOneWay() {
        assertEquals("4.1", ChannelNumbers.key("4.1"));
        assertEquals("4.1", ChannelNumbers.key("4-1"));
        assertEquals("4.1", ChannelNumbers.key(" 004.01 "));
        assertEquals("4.1", ChannelNumbers.key("4 1"));
        assertEquals("702", ChannelNumbers.key("702"));
        assertEquals("1.2.3", ChannelNumbers.key("1.2.3"));
    }

    @Test
    public void refusesWhatIsNoChannelNumber() {
        assertNull(ChannelNumbers.key(null));
        assertNull(ChannelNumbers.key(""));
        assertNull(ChannelNumbers.key("  "));
        assertNull(ChannelNumbers.key("WNBC"));
        assertNull(ChannelNumbers.key("4.1a"));
        assertNull(ChannelNumbers.key("4."));
        assertNull(ChannelNumbers.key("1-2-3-4"));
        assertNull(ChannelNumbers.key("1234567"));
        assertNull(ChannelNumbers.key("\u0664.\u0661"));
    }

    @Test
    public void ordersByMajorThenMinorNumber() {
        List<String> numbers = new ArrayList<>(Arrays.asList("11.1", "4.10", "radio", "4.2", "4", "2.1", "702"));
        numbers.sort(ChannelNumbers::compare);
        assertEquals(Arrays.asList("2.1", "4", "4.2", "4.10", "11.1", "702", "radio"), numbers);
        assertEquals(0, ChannelNumbers.compare("4-1", "4.1"));
        assertTrue(ChannelNumbers.compare("9.1", "10.1") < 0);
    }
}
