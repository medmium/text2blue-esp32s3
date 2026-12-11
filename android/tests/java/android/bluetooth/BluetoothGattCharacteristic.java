package android.bluetooth;
import java.util.UUID;
public class BluetoothGattCharacteristic {
  UUID id;public BluetoothGattCharacteristic(UUID u){id=u;}public UUID getUuid(){return id;}
}
