package io.github.medmium.text2blue;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import com.lvgg.text2blue.MainActivity;
import java.io.IOException;
import java.nio.charset.Charset;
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
    static byte[] nameFrame(String name){
        Charset gbk=Charset.forName("GBK");
        byte[] text=name.trim().replaceAll("\\p{Cntrl}", " ").getBytes(gbk);
        int length=text.length;
        if(length>18){
            // Leave room for the GBK ellipsis, ending on a complete character.
            length=0;
            while(length<16){
                int next=length+((text[length]&255)>=0x81?2:1);
                if(next>16)break;
                length=next;
            }
            byte[] dots="…".getBytes(gbk);
            System.arraycopy(dots,0,text,length,dots.length);length+=dots.length;
        }
        byte[] frame=new byte[2+length];frame[0]=0x4e;frame[1]=1;
        System.arraycopy(text,0,frame,2,length);return frame;
    }
    static void publishName(BluetoothGattCharacteristic c,String name) throws Exception {
        byte[] frame=nameFrame(name);
        if(connection().i(c,frame,frame.length)!=frame.length)throw new IOException("设备名写入失败");
    }
    static byte[] report(BluetoothGattCharacteristic c) throws Exception {
        byte[] b=connection().g(c,true);
        if (b==null || (b.length!=5 && b.length!=6) || (b.length==6 && (b[5]<0 || b[5]>63)) || b[0]!=0x53 || b[1]!=1 || b[2]<0 || b[2]>1 || b[3]<1 || b[3]>100)
            throw new IOException("无法读取屏幕状态，请重连后再试。");
        return b;
    }
    static byte[] read(BluetoothGattCharacteristic c) throws Exception {
        byte[] b=report(c);
        if ((b[4]&2)==0) throw new IOException("接收器报告屏幕未就绪。");
        return b;
    }
    static byte[] readControls(BluetoothGattCharacteristic c) throws Exception {
        byte[] query={0x53,2};
        if(connection().i(c,query,query.length)!=query.length)throw new IOException("显示项目读取失败");
        return read(c); // Older boards ignore the query and return their five-byte status.
    }
    static byte[] apply(BluetoothGattCharacteristic c,boolean on,int percent) throws Exception {
        return apply(c,on,percent,-1);
    }
    static byte[] apply(BluetoothGattCharacteristic c,boolean on,int percent,int modules) throws Exception {
        byte[] frame=modules<0?new byte[]{0x53,1,(byte)(on?1:0),(byte)percent}
            :new byte[]{0x53,2,(byte)(on?1:0),(byte)percent,(byte)modules};
        if (b.a.a.a.d().i(c,frame,frame.length)!=frame.length) throw new IOException("设置未发出，请重新连接。");
        byte[] last=null;
        for (int i=0;i<12;i++) {
            Thread.sleep(100);
            last=modules<0?read(c):readControls(c);
            if(modules>=0 && (last.length!=6 || last[5]!=modules)){last=null;continue;}
            if (last[2]==frame[2] && last[3]==frame[3] && (last[4]&1)!=0) return last;
        }
        if(last!=null && last[2]==frame[2] && last[3]==frame[3])return last;
        throw new IOException("接收器尚未确认设置，请重新打开核对。");
    }
}
