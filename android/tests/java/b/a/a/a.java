package b.a.a;
import android.bluetooth.BluetoothGattCharacteristic;
public class a {
  public static final a peer=new a(); public byte[] state={0x53,1,1,100,3},pending;
  public int modules=-1; public boolean queried;
  public int reads,writes; public boolean drop;
  public static a d(){return peer;}
  public byte[] g(BluetoothGattCharacteristic c,boolean once){
    if(!once)throw new AssertionError();
    if(pending!=null && ++reads>=2){state=pending;pending=null;}
    if(queried && modules>=0){queried=false;byte[] result=java.util.Arrays.copyOf(state,6);result[5]=(byte)modules;return result;}
    queried=false;return state.clone();
  }
  public int i(BluetoothGattCharacteristic c,byte[] value,int n){
    if(n==2 && value[0]==0x53 && value[1]==2){queried=true;return 2;}
    if(n==5 && value[0]==0x53 && value[1]==2 && modules>=0){
      writes++;if(drop)return 0;modules=value[4];reads=0;pending=new byte[]{0x53,1,value[2],value[3],state[4]};return n;
    }
    if(n==3 && value.length==3 && value[0]==0x54 && value[1]==1){
      if(value[2]<2 || value[2]>30)throw new AssertionError();
      writes++;if(drop)return 0;reads=0;pending=state.clone();
      pending[4]=(byte)((value[2]<<3)|4|(state[4]&3));return n;
    }
    if(n!=4||value.length!=4||value[0]!=0x53||value[1]!=1)throw new AssertionError();
    writes++; if(drop)return 0;reads=0;pending=new byte[]{0x53,1,value[2],value[3],state[4]};return 4;
  }
}
