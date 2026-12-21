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
    tree=ET.fromstring(adb('shell','cat '+path))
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
    time.sleep(8)

restarts=0
def initialized():
    path='/data/data/'+pkg+'/shared_prefs/morphe_prefs.xml'
    data=adb('shell','cat '+path)
    if not data.startswith('<'):return False
    return ET.fromstring(data).find('./boolean[@name="morphe_settings_initialized"][@value="true"]') is not None
def start():
    adb('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',pkg)
start()
observed=False
for i in range(42):
    t=screen()
    if not len(t):
        time.sleep(1)
        continue
    ns=list(t.iter('node'))
    if any(n.get('text')=='Restart to finish setting up' for n in ns):
        print('FIRST RUN',len(ns),[n.get('class','')[-20:] for n in ns],[n.get('text') for n in ns if n.get('text')],initialized())
        assert initialized()
        assert tap(['restart'])
        time.sleep(8)
        observed=True
        break
    if list(controls(t,['i want experimental','cancel','not now','no thanks','dismiss','skip','got it','later','close dialog','continue without signing in','maybe later','remind me later','no, thanks','continue as guest','don’t allow',"don't allow"])):
        tap(['i want experimental','cancel','not now','no thanks','dismiss','skip','got it','later','close dialog','continue without signing in','maybe later','remind me later','no, thanks','continue as guest','don’t allow',"don't allow"])
    if i%5==0:print('waiting',i,initialized(),len(ns))
    time.sleep(1)
print('observed',observed,'initialized',initialized())
start()
time.sleep(5)
dismiss()
print('recovered',list(controls(screen(),['home','you','search'])))
for move,hide in [(False,False),(False,True),(True,True),(True,False),(False,False)]:
    restart(dict(move_you_button_to_toolbar=move,hide_you_button=hide),True)
    t=screen()
    assert len(t)
    labels=set(controls(t,['you','home','notifications','search','restart']))
    print('placement',move,hide,initialized(),sorted(labels))
    assert any(l=='home' and y>1450 for l,x,y in labels)
    assert not any(l=='restart' for l,x,y in labels)
    assert {'top' if y<350 else 'bottom' for l,x,y in labels if l=='you'}==(set() if hide else {'top' if move else 'bottom'})
    if not hide:assert tap(['you'])
    assert 'FATAL EXCEPTION' not in adb('logcat','-d','AndroidRuntime:E','*:S')
assert observed
