import subprocess as s,time,re
import sys
pkg=sys.argv[1]
def adb(*a):return s.run(['adb',*a],capture_output=True,text=True).stdout.strip()
import xml.etree.ElementTree as ET
def screen():
    adb('shell','rm -f /sdcard/view.xml; uiautomator dump /sdcard/view.xml')
    x=adb('shell','cat /sdcard/view.xml')
    return ET.fromstring(x) if '<hierarchy' in x else []
def nodes():
    tree=screen()
    return tree.iter('node') if len(tree) else []
def controls(tree,labels):
    for n in tree.iter('node') if len(tree) else []:
        for attr in ['text','content-desc']:
            label=n.get(attr,'').strip().lower()
            if label.endswith('i want experimental'):label='i want experimental'
            if label in labels:
                a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
                yield label,(a+c)//2,(b+d)//2
def tap(labels):
    for label,x,y in controls(screen(),labels):
        print('Tap',label,x,y)
        adb('shell','input tap %d %d'%(x,y))
        time.sleep(3)
        return True
    return False
def dismiss():
    for i in range(6):
        tree=screen()
        if len(tree) and any('restart to finish' in n.get('text','').lower() for n in tree.iter('node')):
            if tap(['restart']):
                global restarts
                restarts+=1
                time.sleep(6)
                print(adb('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',pkg)[:200])
                time.sleep(6)
                continue
        if not len(tree):break
        if not list(controls(tree,['i want experimental','cancel','not now','no thanks','dismiss','skip','got it','later','close dialog','continue without signing in','maybe later','remind me later','no, thanks','continue as guest','don’t allow',"don't allow"])):break
        if not tap(['i want experimental','cancel','not now','no thanks','dismiss','skip','got it','later','close dialog','continue without signing in','maybe later','remind me later','no, thanks','continue as guest','don’t allow',"don't allow"]):break
def ui():
    adb('shell','uiautomator dump /sdcard/view.xml')
    x=adb('shell','cat /sdcard/view.xml')
    print('UI:',[w for w in ['History','Downloads','Play','Pause','Miniplayer','Comments','Search','Google Play services','Update','Sign in','Try again','offline','Close','Home','Skip','network','error','Morphe'] if w.lower() in x.lower()])
    focus=adb('shell','dumpsys window | grep mCurrentFocus')[:160]
    print('Focus',focus)
    print('State', [w for w in ['sign in','not responding','welcome','allow','requires','not supported','check your','connection','unable','problem','failed','unavailable','cannot','GmsCore','microG','Something went wrong','account','notifications','More options','player','Shorts','YouTube','dismiss','cancel','OK'] if w.lower() in x.lower()])

    return pkg+'/' in focus and pkg in x
def launch():
    adb('logcat','-c')
    print(adb('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',pkg)[:200])
    time.sleep(10)
    dismiss()
    time.sleep(7)
    dismiss()
    focused=ui()
    print('Buttons',list(controls(screen(),['history','downloads','shorts','home','subscriptions','you','play','pause','close','search comments'])))
    log=adb('logcat','-d','AndroidRuntime:E','*:S')
    print('Errors',re.findall(r'[\w.]+(?:Exception|Error)\b',log)[:8])
    for line in log.splitlines():
        if 'Exception:' in line or 'Error:' in line: print(re.sub(r'https?://\S+', 'URL',line)[:320])
    return focused and bool(adb('shell','pidof',pkg)) and 'FATAL EXCEPTION' not in log

def restart(options,monkey=False):
    path='/data/data/'+pkg+'/shared_prefs/morphe_prefs.xml'
    adb('shell','am','force-stop',pkg)
    raw=adb('shell','cat '+path)
    if '<map' not in raw: raise RuntimeError('Missing Morphe preferences')
    tree=ET.fromstring(raw)
    for key,value in options.items():
        name='morphe_'+key
        for old in tree.findall('./*[@name="'+name+'"]'):tree.remove(old)
        if isinstance(value,bool):ET.SubElement(tree,'boolean',name=name,value=str(value).lower())
        else:ET.SubElement(tree,'string',name=name).text=value
    ET.ElementTree(tree).write('settings.xml')
    adb('push','settings.xml','/data/local/tmp/settings.xml')
    adb('shell','cat /data/local/tmp/settings.xml > '+path)
    if monkey:
        print('monkey',adb('shell','monkey','-v','-p',pkg,'1')[-500:])
    else:
        print(adb('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',pkg)[:200])
    time.sleep(9)
    dismiss()

restarts=0
launch()
adb('logcat','-c')
from pathlib import Path
import json
folder=Path('evidence')
def snapshot(label):
    data=s.check_output(['adb','exec-out','screencap','-p'])
    assert data.startswith(b'\x89PNG')
    (folder/(label+'.png')).write_bytes(data)
def watch(case, vid):
    print(adb('shell','am','start','-W','-a','android.intent.action.VIEW','-d','https://www.youtube.com/watch?v='+vid,'-p',pkg)[:350])
    time.sleep(11)
    dismiss()
    time.sleep(3)
    t=screen()
    snapshot(case)
    info=[(n.get('bounds'),(n.get('text') or n.get('content-desc') or '')[:95]) for n in t.iter('node') if n.get('text') or n.get('content-desc')] if len(t) else []
    info=[(bounds,label) for bounds,label in info if re.search(r'like|share|report|download|subscribe|notifications|save|comment|clip|remix|sign in|unable|offline|error|problem|retry',label,re.I)]
    print(case,info[:24])
    (folder/(case+'.json')).write_text(json.dumps(info))
    fatal='FATAL EXCEPTION' in adb('logcat','-d','AndroidRuntime:E','*:S')
    print('crash',fatal,'alive',bool(adb('shell','pidof',pkg)))
    return not fatal and any('share' in label.lower() or 'dislike' in label.lower() for _,label in info)
snapshot('initial')
seen=0
for case,master,subs,gaps,labels in [
        ('baseline',False,True,True,True),('subscribers',True,True,False,False),
        ('spacing',True,False,True,False),('icons',True,False,False,True),
        ('combined',True,True,True,True)]:
    adb('logcat','-c')
    restart(dict(customize_portrait_buttons=master,show_action_bar_subscribers=subs,
        compact_action_button_spacing=gaps,hide_action_button_labels=labels))
    ok=watch(case,'aqz-KE-bpKQ')
    if not ok:ok=watch(case+'-alternate','jNQXAC9IVRw')
    seen+=int(ok)
    if case=='combined':
        adb('shell','settings put system font_scale 1.4')
        time.sleep(7)
        snapshot('large-text')
print('Cases with action controls detected:',seen,'/ 5')
assert seen==5
