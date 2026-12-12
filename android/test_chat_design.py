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


def has_body_mark(nodes, row):
    def bounds(n):
        return tuple(map(int, re.findall(r'\d+', n['bounds'])))
    left, top, right, bottom = bounds(t.item(nodes, row))
    for n in nodes:
        if n['text'] == '≡' and n['content-desc'] == '有正文':
            x, y, r, b = bounds(n)
            if left <= x < r <= right and top <= y < b <= bottom:
                return True
    return False


def run():
    n=t.app_start()
    assert t.item(n,'暂无发送记录') and t.item(n,'连接蓝牙')
    n=menu()
    assert all(not t.item(n,k) for k in ('关于','分享','协议与隐私','用户许可协议','隐私政策','断开连接','重命名接收器'))
    for k in ('接收器屏幕','中文输入速度','清除记录'):
        assert t.item(n,k),k
    t.back()
    for k in ('接收器屏幕','中文输入速度'):
        t.tap(k,menu());assert t.item(t.ui(),'完成')
        t.tap('完成')
    t.tap('展开病历模板')
    t.pick('展开子项：呼吸内科');t.pick('展开子项：肺炎')
    n=t.ui()
    assert t.item(n,'收起子项：肺炎') and not t.item(n,'展开子项：首次病程记录')
    assert not has_body_mark(n,'条目：肺炎') and has_body_mark(n,'条目：入院记录')
    assert has_body_mark(n,'条目：首次病程记录')
    t.pick('收起子项：肺炎');t.pick('展开子项：肺炎');t.pick('条目：首次病程记录')
    n=t.ui();draft=t.editor(n)['text'];assert '诊疗计划' in draft and t.item(n,'导出模板条目')
    t.tap('发送',n);n=t.ui()
    assert not t.item(n,'暂无发送记录') and t.item(n,draft)
    if t.screenshots is not None:
        time.sleep(3)
        t.savepng('聊天与模板.png')
    t.tap('清除记录',menu())
    n=t.ui();assert t.item(n,'暂无发送记录') and not t.item(n,draft)
    n=t.inline('条目：入院记录','条目名称',n)
    assert not has_body_mark(n,'条目名称')
    t.tap('取消改名',n)
    t.right('条目：肺炎');t.type_('body');t.tap('保存')
    n=t.seek('条目：肺炎')
    assert has_body_mark(n,'条目：肺炎') and t.item(n,'收起子项：肺炎')
    t.right('条目：肺炎')
    t.adb('shell','input','keyevent','123','67','67','67','67');t.tap('保存')
    assert not has_body_mark(t.seek('条目：肺炎'),'条目：肺炎')
    print('PASS body markers, inline rename, template expand/collapse, insertion, chat history, screen/timing dialogs and removal of the agreement UI',flush=True)


if __name__=='__main__':
    from pathlib import Path
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--serial',required=True);p.add_argument('--screenshots',type=Path)
    a=p.parse_args();t.dev=a.serial;t.screenshots=a.screenshots
    if not re.fullmatch(r'emulator-\d+',t.dev) or t.adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
        p.error('Use a fresh, dedicated emulator.')
    if t.screenshots is not None:t.screenshots.mkdir(parents=True,exist_ok=True)
    run()
