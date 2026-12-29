package it.smg.hu.manager;

/** Decides whether a prepared phone may open Android Auto without a tap. */
public final class AutoStartPolicy {
    static final int MAX_FAILURES = 3;
    static final long STABLE_SESSION_MS = 30_000L;

    private boolean requested_;
    private boolean held_;
    private int failures_;

    /** A tap starts once regardless of the automatic setting or earlier failures. */
    public synchronized void userRequested() {
        requested_ = true;
        held_ = false;
        failures_ = 0;
    }

    /** The driver closed the session: stay out of the way until the cable is unplugged. */
    public synchronized void userExited() {
        requested_ = false;
        held_ = true;
    }

    public synchronized void unplugged() {
        requested_ = false;
        held_ = false;
        failures_ = 0;
    }

    public synchronized void sessionOpened() {
        requested_ = false;
    }

    /** A session that ran for a while proves the link works, so it earns a fresh set of retries. */
    public synchronized void sessionFailed(long durationMs) {
        failures_ = durationMs >= STABLE_SESSION_MS ? 1 : failures_ + 1;
    }

    public synchronized boolean isHeld() {
        return held_;
    }

    public synchronized boolean shouldStart(boolean automatic) {
        return requested_ || (automatic && !held_ && failures_ < MAX_FAILURES);
    }
}
