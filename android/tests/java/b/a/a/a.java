package b.a.a;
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
}
