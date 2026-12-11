# 跨屏通 Android 扩展

在自己的「跨屏通 V1.8.1」APK 上增加聊天页病历模板和接收器屏幕设置。原版的 DEX、资源表和布局保持原样，新增界面放在第二个 DEX。扩展复用当前蓝牙连接。仓库只包含扩展、编译用的接口声明、构建工具及测试。原 APK、签名密钥和构建产物由使用者在本地保管。

## 源码导航

| 位置 | 内容 |
| --- | --- |
| [ChartPanel.java](src/io/github/medmium/text2blue/ChartPanel.java) | 聊天页内的目录浏览、模板编辑、预览和插入 |
| [ChartStore.java](src/io/github/medmium/text2blue/ChartStore.java) | SQLite 目录树、病种默认模板、唯一名称和级联删除 |
| [ScreenActivity.java](src/io/github/medmium/text2blue/ScreenActivity.java) | 原主界面新增的菜单、屏幕开关、亮度滑块和确认状态 |
| [LiveScreen.java](src/io/github/medmium/text2blue/LiveScreen.java) | 合并连续操作，区分手机选中的值和板子已确认的状态 |
| [ScreenLink.java](src/io/github/medmium/text2blue/ScreenLink.java) | 在已连接的接收器上查找屏控特征、写入设置、读回确认 |
| [stubs/](stubs/) | 编译扩展时使用的原版接口声明，不会打入 APK |
| [manifest.py](manifest.py) 与 [build.py](build.py) | 设置独立包名、合并扩展 DEX、签名并校验安装包 |
| [tests/java/](tests/java/) 与 [test_link.py](test_link.py) | 运行在本机 JVM 的蓝牙接口模拟及协议测试 |

本项目以原 APK 为构建输入。原版的连接、发送与历史记录功能随原有 DEX 保留。这里只有屏控版新增代码的源码，仓库没有原作者的原始 Android 工程。构建和测试示例均在仓库根目录执行。

## 手机操作

1. 安装「跨屏通·屏控版」。它可与原版共存，应用内历史及偏好各自独立。一次只能有一个客户端连接接收器，请先在旧版中断开连接。
2. 打开屏控版，按原流程连接 GEEK。在右上角菜单选择 **接收器屏幕**。面板会读取板子的实际设置，打开面板不会写入。
3. 开启 **显示屏幕**，滑动选择 **1% 至 100%** 的背光亮度，也可以直接关屏。拨动开关立即发送，拖动滑块时背光跟随变化，松手会发送最终亮度。板子确认后，面板会显示 **已亮屏 · 已同步** 或 **已关屏 · 已同步**。**完成** 只关闭面板。
4. 关屏时背光和显示同时关闭。收发文字、USB 键盘和长按 BOOT 切换电脑模式都照常工作。重新开启后显示最新一页和日志。

面板在前台且空闲时约每 1.2 秒读一次接收器。连续拖动时合并中间值，约每 0.3 秒最多发送一次，避免对每个触摸事件都写入板上存储。读回旧值不会覆盖用户刚做的新选择。面板关闭后停止轮询。

## 病历模板

在聊天页标题栏下方点 **病历模板** 展开。默认附有「呼吸内科 → 肺炎」与「心血管内科 → 高血压」两条示例路径，里面都是空白文书。

1. 在 **全部科室** 点 **＋ 科室**。进入科室后点 **＋ 病种**，输入名称并保存。每个新病种分别拥有「入院记录」和「首次病程记录」，编辑某个病种的文书不会改动其他病种。
2. 在病种或任意子目录点 **＋ 新建**，可以继续添加子目录，也可以创建其他名称的模板。用路径栏或向左箭头回到上一级。
3. 点模板名称预览全文，点 **插入聊天** 把正文插入光标处。如有选中文字，会替换选区并保留草稿其余部分。可以继续编辑，点聊天页的 **发送** 才会经蓝牙发送。
4. 每一行的 **⋯** 可重命名目录或编辑文书，也可删除条目。删除非空目录会一并删除其中所有子项，操作前会要求确认。

模板库只写入这台手机的应用私有 SQLite 数据库，并排除 Android 自动备份。关闭应用、重启手机和同签名覆盖升级会保留模板；卸载或清除应用数据会删除模板。内置内容仅提供空白字段，不包含患者资料或预先填写的诊断结论。

## 手机提示「未发现屏控服务」

先确认接收器使用带屏控的 GEEK 固件。无屏固件和普通 CH9141 没有此功能。如果同一部手机在固件升级前就配对过，普通重连可能仍会取到旧服务列表。

1. 在屏控版右上角 **⋮ → 断开连接**。重新连接一次，再打开 **接收器屏幕**。
2. 若提示依旧，在手机的 **设置 → 蓝牙 → 已配对设备** 中，打开这块接收器的详情，核对设备名和地址后，**仅取消这块板的配对**。默认设备名为 `CH9141ESP32-S3`。
3. 返回屏控版并点 **连接蓝牙**。列表中可能显示简称 `ESP32-S3`，可按蓝牙地址核对。点击该行的 **连接**，在系统配对框中输入本板原来的六位配对码。无需授予联系人或通话记录权限。
4. 打开 **⋮ → 接收器屏幕**。显示「已亮屏 · 已同步」或「已关屏 · 已同步」后即可操作。这个过程不需要卸载应用、清空蓝牙数据或重新烧录开发板。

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

模板数据库测试已在 Android 11 模拟器验证。它用独立的临时目录运行 Android SQLite，不会读写应用里的模板。部分实机会限制 shell 中运行测试程序，界面测试应在专用模拟器执行。

```sh
python3 android/test_chart_store.py --serial "$ANDROID_SERIAL" --android-jar "$ANDROID_JAR" --d8 "$BUILD_TOOLS/d8"
# 在已安装新版 APK、初始草稿为空的专用模拟器上测试真实界面
python3 android/test_chart_ui.py --serial emulator-5554
```

## 核对已交付的版本

| 项目 | 值 |
| --- | --- |
| 包名 / 版本 | `io.github.medmium.text2blue.screen` / `1.8.1-screen.3`（versionCode 4） |
| 原版 1.8.1 APK SHA-256 | `0ab5d70e6226887fc57fb33bb0eb02c4c1d23c408293725ff017de5cdd4c022a` |
| 已交付屏控版 APK SHA-256 | `47b95907ca8d8d57f801e73eb90b569f908994e49aede814d70bca1877e6be36` |

重建该版本时使用了 JDK 21、Android API 23 的 android.jar 和 DX 1.16。不同的 DEX 工具、ZIP 时间戳或签名密钥都可能改变整包摘要。使用不同签名的 APK 无法覆盖已安装的屏控版。

### 真机验证

在一加 PKG110（Android 16）上复现了升级前已配对、升级后仍提示未发现屏控服务的情况。单独重新配对接收器后，同一个 APK 读到了已保存的亮度。手机上依次应用 51% 亮度、关屏和恢复 100%，板上 USB 诊断读到的 PWM 计数分别为 522、0 和 1024，每次均报告已保存。此次验证沿用原固件和原安装包。

实时屏控版已在同一部一加手机与 GEEK 板上验证。手机从 21% 连续拖向 86% 的过程中，USB 端依次采集到 25%、33%、41%、49%、57%、65%、74%、82% 等中间亮度。点一次开关后，板上 PWM 变为零，手机显示已关屏；再次拨动后恢复亮度。测试结束恢复了用户原来的 21%。

病历模板版已在一加 PKG110（Android 16）覆盖安装，实机打开了聊天页的两种默认文书和多行预览，验证时未改动手机草稿。Android 11 模拟器端完整测试了新建科室、病种和嵌套目录，编辑正文、重启恢复、取消与确认删除，以及预览后插入已有草稿。数据库单独测试了 12 层嵌套和各病种模板的独立性。

## 接口

详见[蓝牙与 USB 接口](../docs/protocol.md)。面板只有在收到板上返回的实际设置后才会显示成功，读取失败、未配对或不支持屏控时不会把控制字节发到文字通道。
