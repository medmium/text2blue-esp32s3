package io.github.medmium.text2blue;

import android.bluetooth.BluetoothGattCharacteristic;
import java.io.IOException;

final class TypingDelay {
    static final int MIN=2, MAX=30, FAST=4, LEGACY=20;
    static int value(byte[] report) {
        int n=(report[4]&0xff)>>>3;
        return n>=MIN && n<=MAX ? n : 0;
    }
    static byte[] apply(BluetoothGattCharacteristic c,int ms) throws Exception {
        if (ms<MIN || ms>MAX) throw new IllegalArgumentException();
        byte[] bytes={0x54,1,(byte)ms};
        if (b.a.a.a.d().i(c,bytes,bytes.length)!=bytes.length)
            throw new IOException("发送失败，请重新连接。");
        for (int i=0;i<12;i++) {
            Thread.sleep(90);
            byte[] report=ScreenLink.report(c);
            if (value(report)==ms) return report;
            if (value(report)==0) break;
        }
        throw new IOException("接收器未确认等待时间，请核对连接和固件版本。");
    }
    // Used on the UI thread. Preserve a newer selection across an older reply.
    int actual, wanted;
    boolean saved;
    void reset(){ actual=wanted=0; saved=false; }
    boolean pending(){return wanted!=0 && wanted!=actual;}
    boolean select(int ms){
        if(actual==0 || ms<MIN || ms>MAX || ms==wanted)return false;
        wanted=ms;return true;
    }
    void accept(byte[] report,int selectionAtStart){
        int n=value(report);
        if(n==0){reset();return;}
        actual=n;saved=(report[4]&4)!=0;
        if(wanted==selectionAtStart)wanted=n;
    }
}
