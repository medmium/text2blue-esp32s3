# 跨屏通 ESP32-S3 接收器

手机在「跨屏通」中发送文字后，ESP32-S3 会通过 USB 键盘将文字直接输入 Windows 当前有光标的窗口。日常发送无须按 BOOT。项目适配跨屏通 Android 版 1.8.1，使用 ESP32-S3 原生 USB 口。

## 开始使用

1. 用可传输数据的 USB 线将开发板的原生 USB 口连接到电脑。首次使用先按下文烧录固件。
2. 在 Windows 桌面版 Edge 或 Chrome 中打开项目里的 [串口预览页](windows/receiver.html)（先下载到本地），选择开发板串口并点「查看本板蓝牙配对码」。口令在这块板上生成并保存在 NVS，每块板单独读取。
3. 手机配对蓝牙设备 `CH9141ESP32-S3`，输入六位口令，再到「跨屏通」连接。若手机在 App 第一次发送时才提示配对，配对完成后重新发送一次。
4. 在 Windows 打开记事本，把光标放在空白文档中。先发送 `ABC123` 检查连接，再按下节配置中文。之后只需在手机发送，文字会按顺序出现。输入期间请保持目标窗口在前台。

## Windows 中文输入

在当前 Windows 用户下，将注册表项 `HKEY_CURRENT_USER\Control Panel\Input Method` 中的字符串值 `EnableHexNumpad` 设为 `1`，注销并重新登录。也可在该用户的 PowerShell 中执行：

```powershell
reg.exe add "HKCU\Control Panel\Input Method" /v EnableHexNumpad /t REG_SZ /d 1 /f
```

使用美式键盘布局，关闭 Caps Lock，打开 Num Lock。将记事本切到英文输入状态，试发 `免按键中文测试ABC123`。固件通过 Windows 的 Alt 加十六进制码输入中文，不同应用的支持程度可能不同。输入法或其他窗口获得焦点时，文字会发到当时有焦点的位置。

## 从源码构建和烧录

安装 PlatformIO Core，或使用 VS Code 的 PlatformIO 扩展。在包含 `platformio.ini` 的目录中执行：

```sh
pio run -e esp32s3
pio device list
pio run -e esp32s3 -t upload --upload-port COM5
```

将 `COM5` 换成开发板的串口。工程针对 ESP32-S3、4 MB Flash、DIO 和原生 USB OTG。上传会改写板上固件，请先备份需要保留的数据。若没有 RESET/EN 键且无法自动进入烧录模式，可拔掉 USB、按住 BOOT 插回，等两秒后松开。上传结束后，如仍停留在烧录模式，松开 BOOT 再拔插一次。此次操作仅用于烧录。

## 接收行为与限制

- 固件仅接受已通过口令认证并加密的蓝牙写入，同时服务一个连接。协议文本编码为 GBK。汉字可以跨两个蓝牙包，收全后立即排队。
- 回车、换行和制表符各转为空格。含其他不支持的控制字符或非法编码的写入会被拒绝。固件不提供从手机执行快捷键或命令的接口。
- 最多排队 8192 个字符。队列满时状态为 `QUEUE_FULL`，稍停后可分段重发。断开蓝牙会丢弃尚未开始输入的字符；USB 离线时不会积攒输入供重连后补打。
- [串口预览页](windows/receiver.html)可在最后一次写入约 2.2 秒后读取这批文字（最多 8192 字节）。预览不影响自动输入，也不会重复输入。

## 开发与验证

| 位置 | 内容 |
| --- | --- |
| [src/main.cpp](src/main.cpp) | 蓝牙连接、认证、USB HID 键盘和串口 |
| [include/auto_text.hpp](include/auto_text.hpp) | 跨包 GBK 解码和自动输入队列 |
| [include/receiver.hpp](include/receiver.hpp) | 配置、预览缓冲、字符映射 |
| [tools/MakeGbkTable.java](tools/MakeGbkTable.java) | 重新生成已随源码提交的 GBK 映射表 |
| [tests](tests) | 协议、队列、Unicode 键盘报告及预览页测试 |
| [docs/protocol.md](docs/protocol.md) | BLE 接口、USB 串口和实机验证范围 |

安装 C++17 编译器（命令 `c++`）、Python 3 和 Node.js 后，在 Linux 或 macOS 执行 `sh tools/test.sh`。这组测试不需要开发板。固件构建单独使用上面的 PlatformIO 命令。
