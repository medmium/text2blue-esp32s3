package io.github.medmium.text2blue;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import com.lvgg.text2blue.MainActivity;
import java.io.IOException;
import java.util.UUID;

final class ScreenLink {
    private static final UUID SERVICE=UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb");
    private static final UUID CONTROL=UUID.fromString("db6494f1-1a9d-4d42-a9f7-98b173dd5261");
    static BluetoothGattCharacteristic find(MainActivity owner) {
        if (!owner.y || owner.x==null) return null;
        for (BluetoothGattService s:owner.x) if (SERVICE.equals(s.getUuid())) return s.getCharacteristic(CONTROL);
        return null;
    }
    private static b.a.a.a connection(){return b.a.a.a.d();}
    static byte[] report(BluetoothGattCharacteristic c) throws Exception {
        byte[] b=connection().g(c,true);
        if (b==null || b.length!=5 || b[0]!=0x53 || b[1]!=1 || b[2]<0 || b[2]>1 || b[3]<1 || b[3]>100)
            throw new IOException("无法读取屏幕状态，请重连后再试。");
        return b;
    }
    static byte[] read(BluetoothGattCharacteristic c) throws Exception {
        byte[] b=report(c);
        if ((b[4]&2)==0) throw new IOException("接收器报告屏幕未就绪。");
        return b;
    }
    static byte[] apply(BluetoothGattCharacteristic c,boolean on,int percent) throws Exception {
        byte[] frame={0x53,1,(byte)(on?1:0),(byte)percent};
        if (b.a.a.a.d().i(c,frame,frame.length)!=frame.length) throw new IOException("设置未发出，请重新连接。");
        byte[] last=null;
        for (int i=0;i<12;i++) {
            Thread.sleep(100);
            last=read(c);
            if (last[2]==frame[2] && last[3]==frame[3] && (last[4]&1)!=0) return last;
        }
        if(last!=null && last[2]==frame[2] && last[3]==frame[3])return last;
        throw new IOException("接收器尚未确认设置，请重新打开核对。");
    }
}
