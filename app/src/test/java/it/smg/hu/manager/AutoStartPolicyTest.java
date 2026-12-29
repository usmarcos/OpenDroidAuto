package it.smg.hu.manager;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AutoStartPolicyTest {
    private final AutoStartPolicy policy = new AutoStartPolicy();

    @Test
    public void startsOnItsOwnOnlyWhenTheSettingIsOn() {
        assertTrue(policy.shouldStart(true));
        assertFalse(policy.shouldStart(false));
    }

    @Test
    public void aTapStartsOnceEvenWithTheSettingOff() {
        policy.userRequested();
        assertTrue(policy.shouldStart(false));
        policy.sessionOpened();
        assertFalse(policy.shouldStart(false));
    }

    @Test
    public void closingTheSessionHoldsUntilTheCableIsUnplugged() {
        policy.userExited();
        assertTrue(policy.isHeld());
        assertFalse(policy.shouldStart(true));
        policy.unplugged();
        assertTrue(policy.shouldStart(true));
    }

    @Test
    public void repeatedQuickFailuresStopTheLoop() {
        for (int i = 0; i < AutoStartPolicy.MAX_FAILURES; i++) {
            assertTrue(policy.shouldStart(true));
            policy.sessionFailed(1000L);
        }
        assertFalse(policy.shouldStart(true));
        policy.userRequested();
        assertTrue(policy.shouldStart(true));
    }

    @Test
    public void aLongSessionEarnsNewRetries() {
        policy.sessionFailed(1000L);
        policy.sessionFailed(1000L);
        policy.sessionFailed(AutoStartPolicy.STABLE_SESSION_MS);
        assertTrue(policy.shouldStart(true));
    }
}
