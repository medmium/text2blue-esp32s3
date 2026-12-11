package android.bluetooth;
import java.util.UUID;
public class BluetoothGattService {
  UUID id; BluetoothGattCharacteristic c;
  public BluetoothGattService(UUID id,BluetoothGattCharacteristic c){this.id=id;this.c=c;}
  public UUID getUuid(){return id;}
  public BluetoothGattCharacteristic getCharacteristic(UUID uuid){return c.getUuid().equals(uuid)?c:null;}
}
