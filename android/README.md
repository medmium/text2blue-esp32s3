# 跨屏通 1.8.1 屏控扩展

在自己的「跨屏通 V1.8.1」APK 上增加接收器屏幕设置。原版的 DEX、资源表和布局保持原样，新增界面放在第二个 DEX。扩展复用当前蓝牙连接。仓库只包含扩展、编译签名声明、构建工具及测试。原 APK、签名密钥和构建产物由使用者在本地保管。

## 手机操作

1. 安装「跨屏通·屏控版」。它可与原版共存，应用内历史及偏好各自独立。一次只能有一个客户端连接接收器，请先在旧版中断开连接。
2. 打开屏控版，按原流程连接 GEEK。在右上角菜单选择 **接收器屏幕**。面板会读取板子的实际设置，打开面板不会写入。
3. 开启 **显示屏幕**，滑动选择 **1% 至 100%** 的背光亮度，也可以直接关屏。点击 **应用**，等待接收器确认。开关和亮度保存在接收器上。
4. 关屏时背光和显示同时关闭。收发文字、USB 键盘和长按 BOOT 切换电脑模式都照常工作。重新开启后显示最新一页和日志。

旧固件、无屏构建和普通 CH9141 都没有屏控特征。刚升级的已配对设备可能沿用手机中的旧蓝牙服务缓存。先断开并重新连接，再尝试关闭并开启手机蓝牙。如果仍然找不到服务，可在系统蓝牙中仅取消这块板的配对，再用原配对码连接。升级固件不需要擦除配对信息。

## 本地构建

准备 Python 3、JDK 17 或 21、Android SDK 的 android.jar、D8、zipalign 和 apksigner。签名证书由构建者自行生成，保持同一把密钥可覆盖升级屏控版。首次构建可以执行下列命令创建一把私有密钥，命令会交互式询问密码。

```sh
umask 077
keytool -genkeypair -storetype PKCS12 -keystore screen.p12 -alias screen -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Text2Blue Screen Local'
```

将同一密码保存在仅自己可读的文件，将密钥及密码文件都放在仓库外。传入已有 Android SDK Build Tools 的路径。

```sh
python3 android/build.py \
  --original "$HOME/Downloads/跨屏通V1.8.1.apk" --out ./dist/跨屏通-屏控版.apk \
  --android-jar "$ANDROID_JAR" --d8 "$BUILD_TOOLS/d8" \
  --zipalign "$BUILD_TOOLS/zipalign" --apksigner "$BUILD_TOOLS/apksigner" \
  --keystore "$KEYSTORE" --password-file "$KEYSTORE_PASSWORD_FILE"
python3 android/test_link.py
```

也可将 `--d8` 改为 `--dx-jar /path/to/com.android.dx.jar`，适用于提供 DX 1.16 的 Android 工具链。本次交付使用该方式。构建脚本会核对原 APK 的 SHA-256，编译时使用的原版 API 声明不会进入新 APK。输出保留 API 21 最低版本及原有权限。脚本会检查签名、对齐和原有条目内容。

## 接口

详见[蓝牙与 USB 接口](../docs/protocol.md)。面板只有在收到板上返回的实际设置后才会显示成功，读取失败、未配对或不支持屏控时不会把控制字节发到文字通道。
