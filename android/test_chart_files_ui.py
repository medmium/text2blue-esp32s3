"""Round trip through Android DocumentsUI on a fresh dedicated API 30 emulator."""
import argparse
import json
import re
import time
import test_chart_ui as t


def press(node):
    x, y, r, b = map(int, re.findall(r'\d+', node['bounds']))
    t.adb('shell', 'input', 'tap', str((x+r)//2), str((y+b)//2))
    time.sleep(.3)


def choice(title, occurrence=0):
    nodes = [n for n in t.ui() if n['text'].strip() == title and n['checkable'] == 'true']
    return nodes[occurrence]


def file_button():
    nodes = t.ui()
    name = next(n for n in nodes if n['class']=='android.widget.EditText')
    press(name)
    t.adb('shell','input','keyevent','123',*(['67']*len(name['text'])))
    filename = 'TemplateRoundTrip-'+str(time.time_ns())+'.json'
    t.type_(filename)
    nodes = t.ui()
    assert any(n['class']=='android.widget.EditText' and n['text']==filename for n in nodes)
    save = next(n for n in nodes if n['resource-id'].endswith(':id/button1')
                or (n['class'].endswith('Button') and n['text'].lower() in ('save','保存')))
    press(save)
    return filename


def run():
    n = t.app_start()
    assert t.editor(n)['text'] in ('','轻触这里开始输入...')
    t.tap(t.editor(n)['resource-id'], n)
    t.type_('KEEP')
    t.back()
    t.tap('展开病历模板')
    t.tap('导出模板条目')
    assert t.item(t.ui(), '保存到文件')['enabled'] == 'false'
    t.tap('全选')
    assert choice('首次病程记录', 1)['checked'] == 'true'
    t.tap('清空选择')
    assert t.item(t.ui(), '保存到文件')['enabled'] == 'false'
    press(choice('呼吸内科'))
    assert choice('入院记录')['checked'] == 'true'
    press(choice('首次病程记录'))
    press(choice('首次病程记录', 1))
    t.tap('保存到文件')
    filename = file_button()
    n = t.ui()
    assert t.editor(n)['text'] == 'KEEP'
    payload = json.loads(t.adb('exec-out','cat','/sdcard/Download/'+filename))
    rows = [(row['depth'],row['title']) for row in payload['items']]
    assert rows == [(0,'呼吸内科'),(1,'肺炎'),(2,'入院记录'),(0,'首次病程记录')],rows
    assert '主诉：\n' in payload['items'][2]['body']
    print('PASS exported file contains only four checked entries, correct depths and multiline text',flush=True)
    t.tap('导入模板条目',n)
    n=t.ui()
    if not t.item(n,filename):
        drawer=next(x for x in n if x['content-desc'] in ('Show roots','显示根目录','Open navigation drawer'))
        press(drawer)
        n=t.ui()
        label=next(label for label in ('Downloads','下载','下载内容') if t.item(n,label))
        t.tap(label,n)
    file = t.item(t.ui(),filename)
    x,y,r,b=map(int,re.findall(r'\d+',file['bounds']))
    # DocumentsUI uses the hardware pointer tool type to activate a file row on API 30.
    for pressed in ('1','0'):
        t.adb('emu','event','mouse',str((x+r)//2),str((y+b)//2),'0',pressed)
        time.sleep(.1)
    press(choice('肺炎'))
    assert choice('入院记录')['checked']=='true' and choice('呼吸内科')['checked']=='false'
    t.tap('选择导入位置')
    press(choice('呼吸内科'))
    t.tap('导入 2 项')
    n=t.seek('条目：肺炎（2）')
    assert t.item(n,'条目：肺炎') and t.item(n,'收起子项：呼吸内科') and t.editor(n)['text']=='KEEP'
    t.tap('展开子项：肺炎（2）',n)
    n=t.seek('条目：入院记录')
    t.tap('条目：入院记录',n)
    assert t.editor(t.ui())['text']=='KEEP'+payload['items'][2]['body']
    print('PASS imported only the chosen subtree into its named destination; existing sibling, text and draft verified',flush=True)


if __name__ == '__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--serial',required=True)
    t.dev=p.parse_args().serial
    if not re.fullmatch(r'emulator-\d+',t.dev) or t.adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
        p.error('Use a fresh, dedicated emulator.')
    run()
