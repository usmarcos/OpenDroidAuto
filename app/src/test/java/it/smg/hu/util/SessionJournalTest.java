package it.smg.hu.util;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class SessionJournalTest {
    @Test
    public void namesTheLastStepWhenTheUnitRebootsWithASessionOpen() {
        assertEquals("usb reset", SessionJournal.rebootedDuring(
                Arrays.asList("app start", "session opening usb", "usb reset"), 1000L, 2000L));
    }

    @Test
    public void ignoresNormalShutdownsAndAppRestarts() {
        assertNull(SessionJournal.rebootedDuring(
                Arrays.asList("session opening usb", SessionJournal.CLOSED, "usb attached"), 1000L, 2000L));
        assertNull(SessionJournal.rebootedDuring(
                Arrays.asList("app start", "session opening usb"), 3000L, 2000L));
        assertNull(SessionJournal.rebootedDuring(Collections.<String>emptyList(), 0L, 2000L));
    }
}
