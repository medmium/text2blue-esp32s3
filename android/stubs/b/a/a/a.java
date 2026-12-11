package b.a.a;
import android.bluetooth.BluetoothGattCharacteristic;
// Compile-time signatures only. The original DEX supplies the BLE implementation.
public abstract class a {
    public static native a d();
    public abstract byte[] g(BluetoothGattCharacteristic c, boolean once) throws Exception;
    public abstract int i(BluetoothGattCharacteristic c, byte[] bytes, int length) throws Exception;
}
