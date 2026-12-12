package io.github.medmium.text2blue;

/** UI-thread state shared by the controls and serialized BLE operations. */
final class LiveScreen {
    static final class Request {
        final boolean write, on;
        final int percent, modules;
        Request(boolean write, boolean on, int percent, int modules) {
            this.write = write; this.on = on; this.percent = percent; this.modules = modules;
        }
    }
    boolean ready, pending, on, saved;
    int percent, modules=-1;
    private Request current;

    void reset() {
        current = null; modules=-1;
        ready = pending = saved = false;
    }

    boolean select(boolean enabled, int value) {
        if (!ready || value < 1 || value > 100 || (on == enabled && percent == value)) return false;
        pending = true; on = enabled; percent = value;
        return true;
    }

    boolean selectModules(int mask) {
        if (!ready || modules<0 || mask<0 || mask>63 || modules==mask) return false;
        modules=mask;pending=true;return true;
    }

    Request start(boolean allowRead) {
        if (current != null || (!pending && !allowRead)) return null;
        return current = new Request(pending, on, percent, modules);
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
        int actualModules = report.length==6 ? report[5] : -1;
        // A newer edit may have arrived during either a read or a write.
        if (!pending || (on == actualOn && percent == actualPercent && modules == actualModules)) {
            pending = false; on = actualOn; percent = actualPercent; modules=actualModules;
        }
        ready = true; saved = (report[4] & 1) != 0;
        return true;
    }
}
