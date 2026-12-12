package io.github.medmium.text2blue;
import android.bluetooth.*;
import java.util.*;
import java.io.IOException;
import b.a.a.a;
import com.lvgg.text2blue.MainActivity;
public class Check {
  public static void main(String[] ignored)throws Exception{
    for(String[] sample:new String[][]{
        {"ACE5","ACE5"},{" 小张的手机 ","小张的手机"},
        {"123456789012345678","123456789012345678"},
        {"123456789012345手机","123456789012345…"}}){
      byte[] frame=ScreenLink.nameFrame(sample[0]);
      assert frame[0]==0x4e && frame[1]==1 && frame.length<=20;
      assert new String(frame,2,frame.length-2,"GBK").equals(sample[1]);
    }
    MainActivity owner=new MainActivity(){};
    BluetoothGattCharacteristic c=new BluetoothGattCharacteristic(UUID.fromString("db6494f1-1a9d-4d42-a9f7-98b173dd5261"));
    owner.x=Arrays.asList(new BluetoothGattService(UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb"),c));
    assert ScreenLink.find(owner)==null;owner.y=true;assert ScreenLink.find(owner)==c;
    assert ScreenLink.read(c)[3]==100 && a.peer.writes==0;
    assert Arrays.equals(ScreenLink.apply(c,false,42),new byte[]{0x53,1,0,42,3});
    assert Arrays.equals(ScreenLink.apply(c,true,1),new byte[]{0x53,1,1,1,3});
    assert a.peer.writes==2;
    a.peer.drop=true;try{ScreenLink.apply(c,true,90);throw new AssertionError();}catch(IOException ok){}
    for(byte[] invalid:new byte[][]{{0x53,1,1,0,3},{0x53,1,1,50,1},{0x53,0,1,50,3},{1,2,3}}){
      a.peer.state=invalid;try{ScreenLink.read(c);throw new AssertionError();}catch(IOException ok){}
    }
    a.peer.drop=false;a.peer.state=new byte[]{0x53,1,0,42,3};
    TypingDelay t=new TypingDelay();t.accept(ScreenLink.report(c),0);
    assert t.actual==0 && !t.select(4); // old firmware
    a.peer.state[4]=(byte)((4<<3)|7); // newly upgraded receiver
    for(int v=2;v<=30;v++){
      byte[] ack=TypingDelay.apply(c,v);
      t.accept(ack,t.wanted);
      assert t.actual==v && t.wanted==v && t.saved;
      assert ack[2]==0 && ack[3]==42;
    }
    assert !t.select(31) && !t.select(1);
    assert t.select(4);int started=t.wanted;assert t.select(10);
    t.accept(TypingDelay.apply(c,started),started);assert t.pending() && t.wanted==10;
    t.accept(TypingDelay.apply(c,10),10);assert !t.pending() && t.actual==10;
    assert t.select(20);started=t.wanted;assert t.select(10); // revert in flight
    t.accept(TypingDelay.apply(c,started),started);assert t.pending() && t.wanted==10;
    byte[] screen=ScreenLink.apply(c,true,99);assert TypingDelay.value(screen)==20;
    t.reset();assert !t.pending() && t.actual==0;
    assert ScreenLink.readControls(c).length==5; // Existing receiver.
    a.peer.modules=63;assert ScreenLink.readControls(c)[5]==63;
    assert ScreenLink.report(c).length==5; // One-shot extended read.
    byte[] selected=ScreenLink.apply(c,true,17,4);
    assert selected[5]==4 && selected[3]==17 && TypingDelay.value(selected)==20;
    LiveScreenCheck.run();
    System.out.println("Android screen and timing protocol, backward compatibility, and live synchronization tests passed");
  }
}
