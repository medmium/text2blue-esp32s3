"""Exercise the exact Android screen transport using a deterministic in-memory GATT peer."""
from pathlib import Path
from tempfile import TemporaryDirectory
from subprocess import run
R=Path(__file__).resolve().parent
FILES={
"android/bluetooth/BluetoothGattService.java":"""package android.bluetooth;
import java.util.UUID;
public class BluetoothGattService {
  UUID id; BluetoothGattCharacteristic c;
  public BluetoothGattService(UUID id,BluetoothGattCharacteristic c){this.id=id;this.c=c;}
  public UUID getUuid(){return id;}
  public BluetoothGattCharacteristic getCharacteristic(UUID uuid){return c.getUuid().equals(uuid)?c:null;}
}""",
"android/bluetooth/BluetoothGattCharacteristic.java":"""package android.bluetooth;
import java.util.UUID;
public class BluetoothGattCharacteristic {
  UUID id;public BluetoothGattCharacteristic(UUID u){id=u;}public UUID getUuid(){return id;}
}""",
"android/app/Activity.java":"package android.app; public class Activity {}",
"b/a/a/a.java":"""package b.a.a;
import android.bluetooth.BluetoothGattCharacteristic;
public class a {
  public static final a peer=new a(); public byte[] state={0x53,1,1,100,3},pending;
  public int reads,writes; public boolean drop;
  public static a d(){return peer;}
  public byte[] g(BluetoothGattCharacteristic c,boolean once){
    if(!once)throw new AssertionError();
    if(pending!=null && ++reads>=2){state=pending;pending=null;}
    return state.clone();
  }
  public int i(BluetoothGattCharacteristic c,byte[] value,int n){
    if(n!=4||value.length!=4||value[0]!=0x53||value[1]!=1)throw new AssertionError();
    writes++; if(drop)return 0;reads=0;pending=new byte[]{0x53,1,value[2],value[3],3};return 4;
  }
}""",
"io/github/medmium/text2blue/Check.java":"""package io.github.medmium.text2blue;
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
    System.out.println("Android screen link tests passed");
  }
}"""
}
with TemporaryDirectory() as t:
    d=Path(t)
    for name,source in FILES.items():
        f=d/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(source)
    run(["javac","-encoding","UTF-8","-d",t,*map(str,d.rglob("*.java")),str(R/"stubs/com/lvgg/text2blue/MainActivity.java"),str(R/"src/io/github/medmium/text2blue/ScreenLink.java")],check=True)
    run(["java","-ea","-cp",t,"io.github.medmium.text2blue.Check"],check=True)
