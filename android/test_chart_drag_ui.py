"""Drag the seeded templates in a fresh emulator and check their order after restart."""
import argparse
import re
import subprocess
import time
import test_chart_ui as t


def item_rows():
    return [a['content-desc'][3:] for a in t.ui() if a['content-desc'].startswith('条目：')]


def point(node, fraction=.5):
    left, top, right, bottom = map(int, re.findall(r'\d+', node['bounds']))
    return (left + right) // 2, round(top + (bottom - top) * fraction)


def drag(source, target=None, fraction=.5, dx=0, zone=None, hold=.15):
    nodes = t.ui()
    start = point(t.item(nodes, '拖动排序：'+source))
    if zone=='outside':
        end_node=t.editor(nodes)
    elif zone=='root':
        end_node=t.item(nodes,'新建顶层条目')  # Same bounds vertically as the drag hint.
    elif zone=='edge':
        end_node=t.item(nodes,'病历模板目录树')
    else:
        end_node=t.item(nodes,'拖动排序：'+target)
    x, y = point(end_node, fraction)
    if zone=='edge':
        x=start[0]
    density = int(re.findall(r'(?:Physical|Override) density: (\d+)', t.adb('shell','wm','density').decode())[-1])/160
    end = (x+round(dx*density), y)
    # One continuous pointer stream, with the long press before its first move.
    commands = [f'input motionevent DOWN {start[0]} {start[1]}', 'sleep 0.85']
    for step in range(1,7):
        x = round(start[0]+(end[0]-start[0])*step/6)
        y = round(start[1]+(end[1]-start[1])*step/6)
        commands.append(f'input motionevent MOVE {x} {y}')
    commands += [f'sleep {hold}', f'input motionevent UP {end[0]} {end[1]}']
    subprocess.run(['adb','-s',t.dev,'shell','sh','-s'],input=('\n'.join(commands)+'\n').encode(),check=True)
    time.sleep(.4)


def check_rename_gesture(source, other):
    nodes=t.ui()
    # A real press over the title glyphs, just to the right of the expand button.
    left,top,right,bottom=map(int,re.findall(r'\d+',t.item(nodes,'展开子项：'+source)['bounds']))
    x=right+(right-left)//2
    y=(top+bottom)//2
    end_y=point(t.item(nodes,'条目：'+other))[1]
    def touch(action,cy):
        t.adb('shell','input','motionevent',action,str(x),str(cy))
    touch('DOWN',y)
    try:
        time.sleep(.85)
        field=t.item(t.ui(),'条目名称')
        assert field and field['focused']=='true' and field['text']==source
        touch('MOVE',end_y)
    finally:
        touch('UP',end_y)
    assert t.item(t.ui(),'保存名称')
    t.tap('取消改名')
    assert item_rows()==[source,other]
    drag(source,source)  # Holding the grip still and releasing leaves editing closed.
    assert not t.item(t.ui(),'条目名称') and item_rows()==[source,other]


def run():
    t.app_start();t.tap('展开病历模板')
    a,b='呼吸内科','心血管内科'
    assert item_rows()==[a,b]
    field=t.editor(t.ui())
    t.tap(field['resource-id']);t.type_('KEEP');t.back()
    check_rename_gesture(a,b)
    print('PASS title enters rename before release, finger movement leaves order intact, holding the grip still leaves editing closed',flush=True)
    drag(b,a,.12)
    assert item_rows()==[b,a],item_rows()
    drag(b,a,dx=44)
    assert item_rows()==[a,'肺炎',b],item_rows()
    t.pick('展开子项：'+b)
    assert '高血压' in item_rows()
    drag(a,b) # A branch cannot be moved into any of its descendants.
    assert item_rows()==[a,'肺炎',b,'高血压']
    drag(b,b,dx=-44)
    assert item_rows()==[a,'肺炎',b,'高血压']
    t.pick('收起子项：'+a);assert item_rows()==[a,b,'高血压']
    drag(a,zone='outside');assert item_rows()==[a,b,'高血压']
    drag(a,b,.90);assert item_rows()==[b,'高血压',a]
    assert t.editor(t.ui())['text']=='KEEP'
    drag('高血压',zone='root');assert item_rows()==[b,a,'高血压']
    t.adb('shell','am','force-stop',t.pkg);t.app_start();t.tap('展开病历模板')
    assert item_rows()==[b,a,'高血压']
    t.pick('展开子项：'+a);assert '肺炎' in item_rows()
    for name in ('肺炎','高血压'):
        t.pick('展开子项：'+name)
    t.seek('条目：'+b)
    assert item_rows()[0]==b
    drag(b,zone='edge',fraction=.997,hold=1.2)
    assert b in item_rows() and a not in item_rows(),item_rows()
    t.pick('收起子项：高血压')
    assert b not in item_rows()
    print('PASS title-only rename while held, independent drag handle, reorder, nest, outdent, subtree, cancel, unchanged draft, restart, root drop and edge scrolling',flush=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial',required=True)
    t.dev=parser.parse_args().serial
    if not re.fullmatch(r'emulator-\d+',t.dev) or t.adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
        parser.error('Use a fresh dedicated emulator.')
    run()
