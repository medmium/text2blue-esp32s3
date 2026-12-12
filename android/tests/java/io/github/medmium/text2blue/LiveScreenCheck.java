package io.github.medmium.text2blue;

final class LiveScreenCheck {
    static byte[] report(boolean on, int pct) { return new byte[]{0x53,1,(byte)(on?1:0),(byte)pct,3}; }
    static byte[] report(int modules){
        return new byte[]{0x53,1,1,21,3,(byte)modules};
    }
    static void run() {
        LiveScreen s = new LiveScreen();
        assert s.start(false) == null && !s.select(true, 75);
        LiveScreen.Request read = s.start(true);
        assert !read.write && s.start(true)==null;
        assert s.complete(read, report(true, 21)) && s.ready && !s.pending && s.percent==21;

        // A poll that finishes during a drag cannot move the slider backwards.
        read = s.start(true); assert s.select(true, 35) && s.select(true, 40);
        s.complete(read, report(true, 21)); assert s.percent==40 && s.pending;
        LiveScreen.Request first = s.start(false);
        assert first.write && first.percent==40 && s.start(true)==null;
        assert s.select(true, 56) && s.select(false, 56);
        s.complete(first, report(true, 40)); assert !s.on && s.percent==56 && s.pending;
        LiveScreen.Request last = s.start(false);
        assert last.write && !last.on && last.percent==56;
        s.complete(last, report(false, 56)); assert !s.pending && s.start(false)==null;

        // Idle polls reflect a change on the receiver without generating a write.
        s.complete(s.start(true), report(true, 75)); assert s.on && s.percent==75 && !s.pending;
        assert !s.select(true, 75);
        assert s.select(false,75); LiveScreen.Request off=s.start(false); assert s.select(true,75);
        s.complete(off,report(false,75)); assert s.pending && s.on;
        s.complete(s.start(false),report(true,75)); assert !s.pending;

        // A new connection cannot inherit a reply or an edit from the previous link.
        s.select(false,75); first=s.start(false); s.reset();
        assert !s.complete(first, report(false,75)) && !s.ready && s.start(false)==null;
        read=s.start(true); s.complete(read, null);
        assert !s.ready && !s.pending && !s.select(true,50);
        s.complete(s.start(true),report(true,21)); assert s.ready && s.percent==21;
        assert !s.selectModules(4);
        s.complete(s.start(true),report(63));assert s.selectModules(4);
        first=s.start(false);assert s.selectModules(20);
        s.complete(first,report(4));assert s.pending && s.modules==20;
        s.complete(s.start(false),report(20));assert !s.pending && s.modules==20;
    }
}
