package org.leolo.nrinfo.util;

import org.junit.jupiter.api.Test;


import java.time.Duration;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

public class DateUtilTest {

    @Test
    public void testFormatDuration() {
        assertEquals("0 seconds", DateUtil.formatDuration(Duration.ofSeconds(0), ChronoUnit.SECONDS));
        assertEquals("1 minute", DateUtil.formatDuration(Duration.ofSeconds(60), ChronoUnit.SECONDS));
        assertEquals("1 minute 30 seconds", DateUtil.formatDuration(Duration.ofSeconds(90), ChronoUnit.SECONDS));
        assertEquals("1 hour 30 seconds", DateUtil.formatDuration(Duration.ofSeconds(3630), ChronoUnit.SECONDS));
        assertEquals("1 day", DateUtil.formatDuration(Duration.ofSeconds(86400), ChronoUnit.SECONDS));
        assertEquals("0 days", DateUtil.formatDuration(Duration.ofSeconds(0), ChronoUnit.DAYS));
        assertEquals("6 days", DateUtil.formatDuration(Duration.ofDays(6), ChronoUnit.SECONDS));
        assertEquals("1 week 6 days", DateUtil.formatDuration(Duration.ofDays(13), ChronoUnit.SECONDS));
        assertEquals("1 day", DateUtil.formatDuration(Duration.ofSeconds(86400), ChronoUnit.DAYS));
        assertEquals("1 day", DateUtil.formatDuration(Duration.ofSeconds(86460), ChronoUnit.DAYS));
        assertEquals("2 days", DateUtil.formatDuration(Duration.ofSeconds(86460+86400), ChronoUnit.DAYS));
        //Autofill unit
        assertEquals("1 week 6 days 10 seconds", DateUtil.formatDuration(Duration.ofDays(13).plusSeconds(10)));
        //Missing param
        assertEquals("1 week 6 days 10 seconds", DateUtil.formatDuration(Duration.ofDays(13).plusSeconds(10), null));
        assertThrows(NullPointerException.class, () -> DateUtil.formatDuration(null, ChronoUnit.DAYS));
        assertThrows(NullPointerException.class, () -> DateUtil.formatDuration(null, null));
        assertThrows(NullPointerException.class, () -> DateUtil.formatDuration(null));
    }


}
