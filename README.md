# 跨屏通 ESP32-S3 接收器

手机在「跨屏通」中发送文字后，ESP32-S3 会通过 USB 键盘将文字直接输入 Windows 或 Ubuntu 当前有光标的窗口。日常发送无须按 BOOT。项目适配跨屏通 Android 版 1.8.1。默认固件适用于微雪 ESP32-S3-GEEK，支持板载屏显示正文与收发日志；另保留通用无屏 ESP32-S3 构建。

手机端的 [APK 源码、构建方法和测试](android/README.md) 位于 `android/`。微雪接收器的固件位于 [src/](src/)。

## 开始使用

1. 用可传输数据的 USB 线将开发板的原生 USB 口连接到电脑。首次使用先按下文烧录固件。
2. 在支持 Web Serial 的桌面版 Edge 或 Chrome 中打开项目里的 [串口预览页](windows/receiver.html)（先下载到本地），选择开发板串口并点「查看本板蓝牙配对码」。口令在这块板上生成并保存在 NVS，每块板单独读取。
3. 手机配对蓝牙设备 `CH9141ESP32-S3`，输入六位口令，再到「跨屏通」连接。若手机在 App 第一次发送时才提示配对，配对完成后重新发送一次。
4. 打开 Windows 记事本或 Ubuntu 的文本编辑器，将光标放在空白文档。确认板上模式符合接收电脑，先发送 `ABC123`，再发 `双系统中文，ABC123`。输入期间保持目标窗口在前台。

## 调节中文输入速度

GEEK 连接手机后，打开右上角 **⋮ → 中文输入速度**。滑块每格 1 毫秒，可选 **2–30 毫秒**。默认 **快速 4 毫秒**，点 **原速 20 毫秒** 可恢复旧固件的按键时序。数值是两次十六进制按键状态变化之间的基础等待时间。每个汉字需要多次按键，整字耗时会更长。若某台电脑漏字或出现错字，将滑块往右调。

设置从下一个字开始生效。等手机显示 **已生效 · 已保存到接收器** 后即可拔电。Windows 和 Ubuntu 共用板上的设置，ASCII 字母和数字保持原速。无需按 BOOT，也不会改变屏幕亮度。

## 聊天页上的病历模板

聊天页的 **病历模板** 是一棵可同时展开多支的树。所有条目都能写正文，也都能添加子条目。点行末 **＋** 添加子项，点左侧箭头展开或收起。点有正文的名称会把文字插入待发送框，点 **发送** 才传给接收器。右滑露出 **编辑**，左滑露出 **删除**，两边滑动距离相同。点按钮才会打开正文编辑或删除确认。长按名称可以改名。详见[手机端操作说明](android/README.md#病历模板)。

## 换电脑时切换系统

| 屏幕顶部 | 接收端 | 中文输入方式 |
| --- | --- | --- |
| **WIN** | Windows | 左 Alt、小键盘加号、十六进制码，松开 Alt。首次使用见下方设置 |
| **Ubuntu** | Ubuntu 桌面上支持 Unicode 码点输入的程序 | Ctrl + Shift + U，松开，输入十六进制码，再按空格确认 |

未保存过系统模式的板子默认为 WIN。**在板子已通电时按住 BOOT 约两秒，看到模式改变后再松开。** 选择存在板子的 NVS 中，重新上电继续使用。短按仍只翻页，长按一次只切换一次。正在发送长文本时，模式在已排队的字符发完后切换。日常使用不需要串口、后台服务或电脑端安装程序。

Ubuntu 模式可在英文状态下输入中文。手动检验某个应用时，按 Ctrl + Shift + U，松开，输入 `4e2d`，再按空格；出现“中”就可使用。建议采用美式英文键盘布局。某些程序、远程会话、独占快捷键的应用或其他输入法可能不支持这组按键。详见 [GNOME 的 Unicode 输入说明](https://help.gnome.org/gnome-help/tips-specialchars.html)。

如果 Ubuntu 的智能拼音把十六进制字母当成拼音，可以只为一个 GNOME 文本编辑器窗口选用 GTK 的基本输入方式。下面的命令不会改动系统的输入源列表，也不需要安装助手；该窗口仍可接收板子发出的中文。

```sh
GDK_BACKEND=x11 GTK_IM_MODULE=gtk-im-context-simple gnome-text-editor --standalone
```

上述启动方式使用 X11 或 XWayland。它仅作用于这次打开的编辑器，不会改变其他应用对快捷键的处理。

使用 Windows 虚拟机时，板子同时只能连接一个系统。要输入到 Ubuntu 宿主机，先释放 USB 直通（或正常关闭虚拟机）；要输入到 Windows，将板子直通给虚拟机。切换板上模式不会改变 USB 的归属。

## 板载屏幕

使用「跨屏通·屏控版」连接后，打开右上角菜单的 **接收器屏幕**。可将背光调至 1% 至 100%，也可关闭整个屏幕。拨动开关或拖动滑块即可实时调节，手机收到板子的确认后会显示 **已同步**。熄屏时正文和日志不再显示，手机发来的文字仍会自动输入电脑。原版 App 仍可发文字。详见[屏控扩展与构建方法](android/README.md)。

手机发送后，屏幕上方直接显示收到的中文、英文、数字和标点。汉字跨蓝牙包时，收齐后才显示。正文下方显示最近两条收发事件和开机后累计的收包字节数、已发键字符数。顶部显示当前系统模式，以及 USB 和蓝牙连接状态。

- 正文每行可容纳 14 个汉字或 28 个半角字符，每屏三行，长消息自动换行并跟随到末尾。短按 BOOT 可查看上一页，翻过第一页会回到末页。翻页不会向电脑发键。两次写入间隔达到 2.2 秒时，新的有效数据开始一批正文。
- 正文只保存在 RAM 中，最多保留最近 96 行。断开蓝牙后上一批仍留在屏上，新一批会替换它，断电会清空。配对码不会作为系统日志显示。内置字库覆盖常用汉字、英文和 GBK 标点；无字形显示为空方框标记。发送端无法用 GBK 表示的字符取决于发送端如何转换。
- 屏幕保留原文换行。USB 键盘继续将换行和制表符转为空格，避免意外提交。USB 离线时仍可读到蓝牙正文，电脑不会在重连后补打。
- 使用 1.14 英寸、240 × 135 的 ST7789 屏。接线依据[微雪开发板资料](https://www.waveshare.com/wiki/ESP32-S3-GEEK)。

![接收正文和日志的屏幕渲染示例](docs/screen-preview.png)

## Windows 中文输入

在当前 Windows 用户下，将注册表项 `HKEY_CURRENT_USER\Control Panel\Input Method` 中的字符串值 `EnableHexNumpad` 设为 `1`，注销并重新登录。也可在该用户的 PowerShell 中执行：

```powershell
reg.exe add "HKCU\Control Panel\Input Method" /v EnableHexNumpad /t REG_SZ /d 1 /f
```

使用美式键盘布局，关闭 Caps Lock，打开 Num Lock。将记事本切到英文输入状态，试发 `免按键中文测试ABC123`。固件通过 Windows 的 Alt 加十六进制码输入中文，不同应用的支持程度可能不同。输入法或其他窗口获得焦点时，文字会发到当时有焦点的位置。

## 从源码构建和烧录

安装 PlatformIO Core，或使用 VS Code 的 PlatformIO 扩展。在包含 `platformio.ini` 的目录中执行：

```sh
pio run -e esp32s3-geek
pio device list
pio run -e esp32s3-geek -t upload --upload-port COM5
```

将 `COM5` 换成开发板的串口。若是其他 ESP32-S3 开发板且不用该型号的屏幕，将环境名替换为 `esp32s3`，该环境不驱动屏幕 GPIO。工程针对 ESP32-S3、4 MB Flash、DIO 和原生 USB OTG。上传会改写板上固件，请先备份需要保留的数据。若没有 RESET/EN 键且无法自动进入烧录模式，可拔掉 USB、按住 BOOT 插回，等两秒后松开。上传结束后，如仍停留在烧录模式，松开 BOOT 再拔插一次。此次操作仅用于烧录。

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
| [include/message_view.hpp](include/message_view.hpp) 与 [src/geek_panel.hpp](src/geek_panel.hpp) | 正文换行、翻页及板载屏 SPI 驱动 |
| [tools/make_text_font.py](tools/make_text_font.py) | 从 Noto Sans CJK SC 生成正文位图字库，见[字体许可](licenses/display-font.txt) |
| [tools/MakeGbkTable.java](tools/MakeGbkTable.java) | 重新生成已随源码提交的 GBK 映射表 |
| [tests](tests) | 协议、队列、屏幕、长按切换、两套 Unicode 键盘报告及预览页测试 |
| [docs/protocol.md](docs/protocol.md) | BLE 接口、USB 串口和实机验证范围 |

安装 C++17 编译器（命令 `c++`）、Python 3 和 Node.js 后，在 Linux 或 macOS 执行 `sh tools/test.sh`。这组测试不需要开发板。固件构建单独使用上面的 PlatformIO 命令。
