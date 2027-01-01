package br.foco.usage;

final class ReleaseWindow {
    static final long WAIT = 5 * 60_000L;
    static final long CONFIRM = 5 * 60_000L;
    static final long RELEASE = 10 * 60_000L;

    enum State { WAITING, READY, EXPIRED }

    static State state(long now, long readyAt) {
        if (now < readyAt) return State.WAITING;
        if (now - readyAt < CONFIRM) return State.READY;
        return State.EXPIRED;
    }
}
