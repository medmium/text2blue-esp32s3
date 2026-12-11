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
 x1,x2,duration={'long':(.5,.5,800),'left':(.8,.22,280),'right':(.2,.8,280)}[event]
 adb('shell','input','swipe',str(int(left+width*x1)),str(y),str(int(left+width*x2)),str(y),str(duration))
 time.sleep(.25)
def inline(label,field,ns=None):
 gesture(label,'long',ns);n=ui();f=item(n,field)
 assert f and f['class']=='android.widget.EditText' and f['focused']=='true' and f['text']==label.split('：',1)[1]
 assert item(n,'收起病历模板') and item(n,'保存名称') and item(n,'取消改名')
 assert not item(n,'重命名'+field[:-2]) and not item(n,'模板正文')
 return n
def type_(word):adb('shell','input','text',word);time.sleep(.1)
def back():adb('shell','input','keyevent','4');time.sleep(.2)
def editor(ns):return next(n for n in ns if n['resource-id'].endswith(':id/et_message'))
def app_start():
 adb('shell','am','start','-W','-n',pkg+'/io.github.medmium.text2blue.ScreenActivity')
 time.sleep(.7)
 for _ in range(5):
  n=ui()
  if item(n,'同意'):tap('同意',n);continue
  if item(n,'关闭') and (item(n,'正在扫描') or not item(n,'展开病历模板')):tap('关闭',n);continue
  if item(n,'展开病历模板'):return n
  time.sleep(.5)
 raise AssertionError('Could not enter mock chat')
def findbody(ns):
 return next(n['text'] for n in ns if n['class']=='android.widget.TextView' and '主诉：' in n['text'] and '现病史：' in n['text'])
def form_new(start,title,namefield):
 tap(start);tap(namefield);type_(title);tap('保存')
def log(s):print(s,flush=True)
def savepng(name):
 if screenshots is not None:(screenshots/name).write_bytes(adb('exec-out','screencap','-p'))
def run():
 n=app_start();assert not editor(n)['text'] or editor(n)['text']== '轻触这里开始输入...', 'Use an empty test emulator'
 assert item(n,'发送') or item(n,'com.lvgg.text2blue:id/bt_send')
 tap(editor(n)['resource-id'],n);type_('DRAFT_');back()
 n=ui();assert editor(n)['text']=='DRAFT_',editor(n)
 tap('展开病历模板',n);tap('科室：呼吸内科');tap('病种：肺炎');n=ui()
 assert item(n,'模板：入院记录') and item(n,'模板：首次病程记录') and editor(n)['text']=='DRAFT_';savepng('chat-templates.png')
 n=inline('模板：入院记录','模板名称',n);savepng('inline-rename.png')
 tap('取消改名',n);n=ui();assert item(n,'模板：入院记录') and editor(n)['text']=='DRAFT_'
 tap('模板：入院记录',n);n=ui();body=findbody(n);tap('插入聊天',n);n=ui()
 assert editor(n)['text']=='DRAFT_'+body,(editor(n)['text'],body)
 assert item(n,'收起病历模板') and item(n,'肺炎') and item(n,'模板：首次病程记录')
 tap('模板：首次病程记录',n);n=ui()
 second=next(t['text'] for t in n if t['text'].startswith('病例特点：'))
 tap('插入聊天',n);n=ui()
 assert editor(n)['text']=='DRAFT_'+body+second and item(n,'收起病历模板') and item(n,'模板：入院记录')
 log('PASS consecutive multiline inserts at the cursor keep panel, directory and draft intact')
 # Extend this disposable list beyond the four visible rows.
 for title in ('Scroll1','Scroll2','Scroll3'):
  tap('新建目录或模板');tap('新建模板');tap('模板名称');type_(title);tap('模板正文');type_('S');tap('保存')
 tap('返回上一级目录');tap('病种：肺炎');n=ui()
 assert item(n,'模板：入院记录') and not item(n,'模板：Scroll3')
 lv=next(i for i in n if i['class']=='android.widget.ListView' and i['scrollable']=='true')
 x,y,x1,y1=map(int,re.findall(r'\d+',lv['bounds']));cx=str((x+x1)//2)
 adb('shell','input','swipe',cx,str(y1-10),cx,str(y+10),'330');n=ui()
 assert item(n,'模板：Scroll3') and not item(n,'模板：入院记录') and not any(i['content-desc'].startswith('删除：') for i in n)
 pos=item(n,'模板：Scroll3')['bounds'];tap('模板：Scroll3',n);tap('插入聊天');n=ui()
 assert item(n,'模板：Scroll3')['bounds']==pos and editor(n)['text']=='DRAFT_'+body+second+'S'
 n=inline('模板：Scroll3','模板名称',n);type_('ScrollEnd');tap('保存名称');n=ui()
 assert item(n,'模板：ScrollEnd')['bounds']==pos and not item(n,'模板：入院记录')
 assert editor(n)['text']=='DRAFT_'+body+second+'S'
 log('PASS scrolling, insertion and inline rename at the bottom keep the same visible position')
 # Fresh process and root to build a user-owned example.
 adb('shell','am','force-stop',pkg);app_start();tap('展开病历模板')
 form_new('新建科室','QAdept','科室名称')
 form_new('新建病种','QAdisease','病种名称')
 n=ui();assert item(n,'模板：入院记录') and item(n,'模板：首次病程记录')
 tap('新建目录或模板',n);form_new('新建目录','StageA','目录名称')
 tap('新建目录或模板');form_new('新建目录','StageB','目录名称')
 tap('新建目录或模板');tap('新建模板');tap('模板名称');type_('Notes');tap('模板正文');type_('DraftBody1');tap('保存');n=ui();assert item(n,'模板：Notes')
 assert not item(n,'管理：Notes') and not item(n,'删除：Notes')
 assert not item(n,'模板名称') and not item(n,'保存名称')
 inline('模板：Notes','模板名称',n);type_('Discard');n=ui()
 assert item(n,'模板名称')['text']=='Discard'
 tap('取消改名',n);n=ui();assert item(n,'模板：Notes') and not item(n,'模板名称')
 inline('模板：Notes','模板名称',n);adb('shell','input','keyevent','67');tap('保存名称');n=ui()
 assert item(n,'模板名称') and not item(n,'模板名称')['text'] and item(n,'保存名称')
 type_('Renamed');adb('shell','input','keyevent','66');n=ui()
 assert item(n,'模板：Renamed') and not item(n,'模板名称') and not item(n,'保存名称')
 tap('模板：Renamed',n);n=ui()
 assert item(n,'DraftBody1');tap('编辑',n);n=ui()
 assert not item(n,'模板名称') and item(n,'模板正文')
 tap('模板正文',n);adb('shell','input','keyevent','123');type_('EDIT');tap('保存')
 log('PASS inline select-all, cancel, empty-name rejection and keyboard Enter save; body and draft unaffected')
 adb('shell','am','force-stop',pkg);app_start();tap('展开病历模板')
 for label in ['科室：QAdept','病种：QAdisease','目录：StageA','目录：StageB','模板：Renamed']:tap(label)
 n=ui();assert item(n,'DraftBody1EDIT');tap('插入聊天',n);n=ui()
 assert editor(n)['text']=='DraftBody1EDIT' and item(n,'收起病历模板') and item(n,'StageB')
 # Delete a single document; the surrounding directory survives.
 gesture('模板：Renamed','left',n);tap('删除：Renamed');tap('删除');n=ui()
 assert not item(n,'模板：Renamed') and item(n,'StageB')
 for _ in range(4):tap('返回上一级目录')
 inline('科室：QAdept','科室名称');type_('QArenamed');tap('保存名称');n=ui()
 assert item(n,'科室：QArenamed') and not item(n,'科室：QAdept')
 inline('科室：呼吸内科','科室名称',n);type_('QArenamed');tap('保存名称');n=ui()
 assert item(n,'科室名称')['text']=='QArenamed' and item(n,'科室：QArenamed')
 tap('取消改名',n);n=ui();assert item(n,'科室：呼吸内科') and not item(n,'科室名称')
 gesture('科室：QArenamed','right',n);n=ui()
 assert item(n,'科室：QArenamed') and not item(n,'删除：QArenamed')
 gesture('科室：QArenamed','left',n);n=ui();assert item(n,'删除：QArenamed')
 gesture('科室：QArenamed','right',n);n=ui()
 assert not item(n,'删除：QArenamed') and item(n,'科室：QArenamed')
 gesture('科室：呼吸内科','left',n);n=ui();assert item(n,'删除：呼吸内科')
 savepng('swipe-delete.png');tap('科室：呼吸内科',n);n=ui()
 assert item(n,'科室：呼吸内科') and not item(n,'删除：呼吸内科')
 gesture('科室：呼吸内科','left',n);gesture('科室：QArenamed','left');n=ui()
 assert item(n,'删除：QArenamed') and not item(n,'删除：呼吸内科')
 tap('删除：QArenamed',n);n=ui();assert item(n,'删除“QArenamed”？') and item(n,'其中的全部子目录和模板也会删除。')
 tap('取消',n);n=ui();assert item(n,'科室：QArenamed') and not item(n,'删除：QArenamed')
 gesture('科室：QArenamed','left',n);tap('删除：QArenamed');tap('删除');n=ui()
 assert not item(n,'科室：QArenamed') and item(n,'科室：呼吸内科') and item(n,'科室：心血管内科')
 log('PASS cancel deletion and confirm removal, sibling departments retained')
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__)
 p.add_argument('--serial',required=True)
 p.add_argument('--screenshots',type=Path)
 a=p.parse_args();dev=a.serial;screenshots=a.screenshots
 if not re.fullmatch(r'emulator-\d+',dev) or adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
  p.error('This test interacts with the chat draft. Use a fresh emulator.')
 if screenshots is not None:screenshots.mkdir(parents=True,exist_ok=True)
 run()
