package io.github.medmium.text2blue;
import android.bluetooth.*;
import java.util.*;
import java.io.IOException;
import b.a.a.a;
import com.lvgg.text2blue.MainActivity;
public class Check {
  public static void main(String[] ignored)throws Exception{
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
    LiveScreenCheck.run();
    System.out.println("Android screen link and live synchronization tests passed");
  }
}
