"""Check the chat workspace, its reduced menu, and its history state on a dedicated emulator."""
import argparse
import re
import time
import test_chart_ui as t


def menu():
    n=t.ui()
    key=next(label for label in ('更多选项','More options') if t.item(n,label))
    t.tap(key,n)
    return t.ui()


def run():
    n=t.app_start()
    assert t.item(n,'暂无发送记录') and t.item(n,'连接蓝牙')
    n=menu()
    assert all(not t.item(n,k) for k in ('关于','分享','断开连接','重命名接收器'))
    for k in ('接收器屏幕','中文输入速度','协议与隐私','清除记录'):
        assert t.item(n,k),k
    t.tap('协议与隐私',n)
    t.tap('隐私政策')
    assert b'com.lvgg.text2blue.WebViewActivity' in t.adb('shell','dumpsys','activity','activities')
    t.back()
    for k in ('接收器屏幕','中文输入速度'):
        t.tap(k,menu());assert t.item(t.ui(),'完成')
        t.tap('完成')
    t.tap('展开病历模板')
    t.pick('条目：呼吸内科');t.pick('条目：肺炎');t.pick('条目：首次病程记录')
    n=t.ui();draft=t.editor(n)['text'];assert '诊疗计划' in draft and t.item(n,'导出模板条目')
    t.tap('发送',n);n=t.ui()
    assert not t.item(n,'暂无发送记录') and t.item(n,draft)
    if t.screenshots is not None:
        time.sleep(3)
        t.savepng('聊天与模板.png')
    t.tap('清除记录',menu())
    n=t.ui();assert t.item(n,'暂无发送记录') and not t.item(n,draft)
    print('PASS template insertion, send and clear history, empty-state visibility, screen and timing dialogs, privacy navigation, removed promotional menu entries',flush=True)


if __name__=='__main__':
    from pathlib import Path
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--serial',required=True);p.add_argument('--screenshots',type=Path)
    a=p.parse_args();t.dev=a.serial;t.screenshots=a.screenshots
    if not re.fullmatch(r'emulator-\d+',t.dev) or t.adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
        p.error('Use a fresh, dedicated emulator.')
    if t.screenshots is not None:t.screenshots.mkdir(parents=True,exist_ok=True)
    run()
