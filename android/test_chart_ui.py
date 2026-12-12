"""UI smoke test for an empty, dedicated emulator with the release APK installed."""
import argparse,re,subprocess as sp,time
import xml.etree.ElementTree as E
from pathlib import Path
pkg='io.github.medmium.text2blue.screen'
dev=None
screenshots=None
def adb(*args,timeout=18):return sp.check_output(['adb','-s',dev,*args],timeout=timeout)
def ui():
 for _ in range(3):
  b=adb('exec-out','uiautomator','dump','/dev/tty')
  if b'<?xml' in b and b'</hierarchy>' in b:return [n.attrib for n in E.fromstring(b[b.index(b'<?xml'):b.index(b'</hierarchy>')+12]).iter('node')]
  time.sleep(.2)
 raise RuntimeError('No accessibility tree')
def item(ns,label):
 return next((n for n in ns if label in (n['text'],n['content-desc'],n['resource-id'])),None)
def tap(label,ns=None):
 ns=ns if ns is not None else ui()
 n=item(ns,label)
 if n is None: raise RuntimeError('Missing: '+label+'; visible: '+str([(i['text'],i['content-desc']) for i in ns if i['text'] or i['content-desc']])[:1700])
 x,y,x1,y1=map(int,re.findall(r'\d+',n['bounds']));adb('shell','input','tap',str((x+x1)//2),str((y+y1)//2));time.sleep(.22)
def gesture(label,event,ns=None):
 n=item(ns if ns is not None else ui(),label);assert n is not None,label
 left,top,right,bottom=map(int,re.findall(r'\d+',n['bounds']));width=right-left
 y=(bottom+top)//2
 x1,x2,duration={'long':(.5,.5,800),'left':(.8,.22,280),'right':(.22,.8,280)}[event]
 adb('shell','input','swipe',str(int(left+width*x1)),str(y),str(int(left+width*x2)),str(y),str(duration))
 time.sleep(.25)
def pull_back(label,ns):
 n=item(ns,label);l,t,r,b=map(int,re.findall(r'\d+',n['bounds']));y=(t+b)//2
 # The emulator console injects a continuous touchscreen gesture, in display pixels.
 # Launching a separate Android input process for each move can accidentally cause a long press.
 for f,pressed in ((.20,1),(.35,1),(.65,1),(.997,1),(.21,1),(.21,0)):
  assert b'OK' in adb('emu','event','mouse',str(l+int((r-l)*f)),str(y),'0',str(pressed))
  time.sleep(.05)
 time.sleep(.3)
def inline(label,field,ns=None):
 gesture(label,'long',ns);n=ui();f=item(n,field)
 assert f and f['class']=='android.widget.EditText' and f['focused']=='true' and f['text']==label.split('：',1)[1]
 assert item(n,'收起病历模板') and item(n,'保存名称') and item(n,'取消改名')
 assert not item(n,'重命名'+field[:-2]) and not item(n,'条目正文')
 return n
def type_(word):adb('shell','input','text',word);time.sleep(.1)
def back():adb('shell','input','keyevent','4');time.sleep(.2)
def editor(ns):return next(n for n in ns if n['resource-id'].endswith(':id/et_message'))
def draft_layout(ns):
 def bounds(node):return tuple(map(int,re.findall(r'\d+',node['bounds'])))
 def by_id(suffix):return next(n for n in ns if n['resource-id'].endswith(':id/'+suffix))
 tree=bounds(item(ns,'病历模板目录树'))
 page=bounds(by_id('content'));row=bounds(by_id('rl_editor'))
 field=bounds(editor(ns));send=bounds(by_id('bt_send'))
 assert tree[1]<tree[3]<=row[1]<row[3]==page[3],(tree,row,page)
 for child in (field,send):
  assert row[1]<=child[1]<child[3]<=row[3],(child,row)
 assert field[2]<=send[0] and by_id('bt_send')['clickable']=='true'
 # A second scrolling viewport around the editor can clip the insertion caret.
 for node in ns:
  if node['class']=='android.widget.ScrollView' and node['scrollable']=='true':
   x,y,r,b=bounds(node)
   assert not (x<=field[0] and field[2]<=r and y<=field[1] and field[3]<=b)
 return tree,row,send

def check_draft_viewport():
 # The draft has text and the tree is already open. Expand enough rows to scroll.
 for branch in ('呼吸内科','肺炎','心血管内科','高血压'):
  n=seek('条目：'+branch)
  if item(n,'展开子项：'+branch):tap('展开子项：'+branch,n)
 n=ui();tree,row,send=draft_layout(n)
 tap(editor(n)['resource-id'],n)
 n=ui();_,raised,button=draft_layout(n)
 assert raised[3]<row[3] and button[3]-button[1]==send[3]-send[1]
 for _ in range(4):pick('条目：入院记录')
 n=ui();shorter,composer,button=draft_layout(n)
 assert shorter[3]-shorter[1]<tree[3]-tree[1] and composer[3]==raised[3]
 assert button[3]-button[1]==send[3]-send[1] and item(n,'收起病历模板')
 draft=editor(n)['text'];assert draft.count('主诉：')>=4
 tap('收起病历模板',n);collapsed=ui()
 header=item(collapsed,'展开病历模板')
 assert header and header['bounds']==item(n,'收起病历模板')['bounds']
 tap('展开病历模板',collapsed);n=ui()
 assert editor(n)['text']==draft and draft_layout(n)[1]==composer
 # Start at the top so the next swipe must reveal a different row.
 n=seek('条目：呼吸内科')
 def visible(ns):return [i['content-desc'] for i in ns if i['content-desc'].startswith('条目：')]
 assert scroll_tree(n,True)
 after=ui();assert visible(after)!=visible(n) and editor(after)['text']==draft
 assert draft_layout(after)==draft_layout(n)
 back();reopened=ui()
 assert draft_layout(reopened)[1][3]==row[3] and editor(reopened)['text']==draft
 log('PASS keyboard, long inserted draft and tree scrolling keep the full send button above the keyboard; hiding the keyboard restores space')
def app_start():
 adb('shell','am','start','-W','-n',pkg+'/io.github.medmium.text2blue.ScreenActivity')
 time.sleep(.7)
 for _ in range(5):
  n=ui()
  assert not item(n,'同意') and not item(n,'不同意'), 'Unexpected first-run agreement prompt'
  if item(n,'关闭') and (item(n,'正在扫描') or not item(n,'展开病历模板')):tap('关闭',n);continue
  if item(n,'展开病历模板'):return n
  time.sleep(.5)
 raise AssertionError('Could not enter mock chat')
def log(s):print(s,flush=True)
def savepng(name):
 if screenshots is not None:(screenshots/name).write_bytes(adb('exec-out','screencap','-p'))
def scroll_tree(ns,down):
 lv=next((n for n in ns if n['class']=='android.widget.ListView' and n['scrollable']=='true'
          and n['content-desc']=='病历模板目录树'),None)
 if not lv:return False
 x,y,r,b=map(int,re.findall(r'\d+',lv['bounds']));cx=str((x+r)//2)
 a,z=(b-14,y+14) if down else (y+14,b-14)
 adb('shell','input','swipe',cx,str(a),cx,str(z),'400');time.sleep(.3);return True
def seek(label):
 n=ui()
 for direction in (False,True):
  previous=None
  for _ in range(18):
   if item(n,label):return n
   mark=[(i['content-desc'],i['bounds']) for i in n if i['content-desc'].startswith(('条目：','收起子项：','展开子项：'))]
   if mark==previous or not scroll_tree(n,direction):break
   previous=mark;n=ui()
 raise AssertionError('Missing tree row or action '+label)
def pick(label):tap(label,seek(label))
def right(label):
 n=seek(label);gesture(label,'right',n);n=ui()
 assert not item(n,'条目正文') and item(n,'编辑：'+label.split('：',1)[1])
 tap('编辑：'+label.split('：',1)[1],n);return ui()
def slide_dp(label,ns,delta):
 l,t,r,b=map(int,re.findall(r'\d+',item(ns,label)['bounds']))
 density=int(re.findall(r'(?:Physical|Override) density: (\d+)',adb('shell','wm','density').decode())[-1])
 x=(l+r)//2;y=(t+b)//2
 adb('shell','input','swipe',str(x),str(y),str(x+round(delta*density/160)),str(y),'220')
 time.sleep(.25)
def button_width(ns,label):
 l,t,r,b=map(int,re.findall(r'\d+',item(ns,label)['bounds']));return r-l
def add(parent,title,body):
 pick('在'+parent+'下新建' if parent else '新建顶层条目')
 tap('条目名称');type_(title)
 if body:tap('条目正文');type_(body)
 tap('保存')
def run():
 n=app_start();assert editor(n)['text'] in ('','输入待发送文字')
 tap(editor(n)['resource-id'],n);type_('PRE_END');adb('shell','input','keyevent','21','21','21');back()
 tap('展开病历模板');pick('条目：呼吸内科');pick('条目：心血管内科');n=ui()
 assert item(n,'条目：肺炎') and item(n,'条目：高血压')
 savepng('uniform-tree.png')
 pick('条目：肺炎');n=seek('条目：入院记录')
 original=item(n,'条目：入院记录')['bounds']
 for mode in (18,-18,'retreat'):
  if mode=='retreat':pull_back('条目：入院记录',n)
  else:slide_dp('条目：入院记录',n,mode)
  n=ui();assert not item(n,'条目正文') and not item(n,'保存名称')
  assert not item(n,'编辑：入院记录') and not item(n,'删除：入院记录')
  assert item(n,'条目：入院记录')['bounds']==original and editor(n)['text']=='PRE_END'
 widths=[]
 for delta,action in ((36,'编辑'),(-36,'删除')):
  slide_dp('条目：入院记录',n,delta);n=ui()
  assert item(n,action+'：入院记录') and not item(n,'条目正文') and not item(n,'删除“入院记录”？')
  assert editor(n)['text']=='PRE_END'
  widths.append(button_width(n,action+'：入院记录'))
  if delta>0:savepng('swipe-edit-confirm.png')
  slide_dp('条目：入院记录',n,-delta);n=ui()
  assert not item(n,'编辑：入院记录') and not item(n,'删除：入院记录')
 assert widths[0]==widths[1]
 gesture('条目：入院记录','right',n);n=ui();gesture('条目：首次病程记录','left',n);n=ui()
 assert not item(n,'编辑：入院记录') and item(n,'删除：首次病程记录')
 tap('条目：首次病程记录',n);assert editor(ui())['text']=='PRE_END'
 log('PASS equal +/-18dp swipes rebound, equal +/-36dp swipes reveal equal-width buttons, reversing closes, no action until tapped')
 n=right('条目：入院记录');f=item(n,'条目正文')
 assert f and f['focused']=='true' and '主诉：' in f['text'];text=f['text']
 tap('取消',n);pick('条目：入院记录');n=ui()
 draft='PRE_'+text+'END';assert editor(n)['text']==draft
 log('PASS multiple branches, tapping revealed Edit focuses body, normal item tap inserts at cursor')
 # Restore hidden descendants; never let toggling an arrow insert or edit text.
 pick('收起子项：呼吸内科');n=ui()
 assert not item(n,'条目：肺炎') and item(n,'条目：高血压')
 pick('展开子项：呼吸内科');assert item(seek('条目：入院记录'),'条目：入院记录')
 pick('收起子项：呼吸内科');pick('收起子项：心血管内科')
 add(None,'A','ParentText');add('A','B','ChildText');add('B','C','Grandchild')
 n=seek('条目：B');assert item(n,'收起子项：B') and item(n,'在B下新建') and editor(n)['text']==draft
 pick('条目：B');draft=draft[:-3]+'ChildTextEND'
 n=ui();assert editor(n)['text']==draft and item(n,'条目：C')
 pick('收起子项：B');n=ui();assert not item(n,'条目：C') and editor(n)['text']==draft
 pick('展开子项：B');pick('条目：C');draft=draft[:-3]+'GrandchildEND'
 assert editor(ui())['text']==draft
 savepng('uniform-parent-content.png')
 log('PASS an item with text can have children, its name inserts its own text, and its arrow only toggles children')
 n=right('条目：B');assert item(n,'条目正文')['text']=='ChildText';adb('shell','input','keyevent','123');type_('Discard');tap('取消')
 n=right('条目：B');assert item(n,'条目正文')['text']=='ChildText';adb('shell','input','keyevent','123');type_('Edited');tap('保存')
 n=seek('条目：B');inline('条目：B','条目名称',n);type_('Named');tap('保存名称')
 pick('条目：Named');draft=draft[:-3]+'ChildTextEditedEND'
 assert editor(ui())['text']==draft
 add('A','Empty','');add('Empty','Nested','');n=right('条目：Empty');type_('Added');tap('保存')
 pick('条目：Empty');draft=draft[:-3]+'AddedEND';assert editor(ui())['text']==draft
 n=seek('条目：Empty');gesture('条目：Empty','left',n);tap('删除：Empty');assert item(ui(),'其中的全部子条目也会删除。');tap('取消')
 # Relaunch, check updated tree then delete one synthetic subtree without disturbing its sibling.
 adb('shell','am','force-stop',pkg);app_start();tap('展开病历模板')
 pick('展开子项：A');pick('展开子项：Named');pick('条目：Named');assert editor(ui())['text']=='ChildTextEdited'
 n=seek('条目：C');assert item(n,'条目：C')
 n=seek('条目：Empty');gesture('条目：Empty','left',n);tap('删除：Empty');tap('删除')
 assert item(seek('条目：Named'),'条目：Named') and editor(ui())['text']=='ChildTextEdited'
 log('PASS any item accepts new children or a body, save/cancel are isolated, rename and deletion preserve other branches, restart retains data')
 check_draft_viewport()
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__)
 p.add_argument('--serial',required=True)
 p.add_argument('--screenshots',type=Path)
 a=p.parse_args();dev=a.serial;screenshots=a.screenshots
 if not re.fullmatch(r'emulator-\d+',dev) or adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
  p.error('This test interacts with the chat draft. Use a fresh emulator.')
 if screenshots is not None:screenshots.mkdir(parents=True,exist_ok=True)
 run()
