package io.github.medmium.text2blue;

/** UI-thread state shared by the controls and serialized BLE operations. */
final class LiveScreen {
    static final class Request {
        final boolean write, on;
        final int percent;
        Request(boolean write, boolean on, int percent) {
            this.write = write; this.on = on; this.percent = percent;
        }
    }
    boolean ready, pending, on, saved;
    int percent;
    private Request current;

    void reset() {
        current = null;
        ready = pending = saved = false;
    }

    boolean select(boolean enabled, int value) {
        if (!ready || value < 1 || value > 100 || (on == enabled && percent == value)) return false;
        pending = true; on = enabled; percent = value;
        return true;
    }

    Request start(boolean allowRead) {
        if (current != null || (!pending && !allowRead)) return null;
        return current = new Request(pending, on, percent);
    }

    boolean complete(Request request, byte[] report) {
        if (request != current) return false;
        current = null;
        if (report == null) {
            reset(); // Recover by reading. Never replay failed settings after reconnect.
            return true;
        }
        boolean actualOn = report[2] != 0;
        int actualPercent = report[3];
        // A newer edit may have arrived during either a read or a write.
        if (!pending || (on == actualOn && percent == actualPercent)) {
            pending = false; on = actualOn; percent = actualPercent;
        }
        ready = true; saved = (report[4] & 1) != 0;
        return true;
    }
}
