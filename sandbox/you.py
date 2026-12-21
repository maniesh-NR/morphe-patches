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
    time.sleep(9)
    dismiss()

restarts=0
if not launch():assert launch()
adb('logcat','-c')
def inspect_page():
    for i in range(4):
        time.sleep(3)
        t=screen()
        if not len(t):continue
        labels=[(n.get('text') or n.get('content-desc'))[:60] for n in t.iter('node') if n.get('text') or n.get('content-desc')]
        print('Destination',labels[:16], 'selected',[n.get('content-desc') for n in t.iter('node') if n.get('selected')=='true'])
        if {'Accounts','Settings','Sign in'} <= set(labels):return True
    return False
def focus():
    return adb('shell','dumpsys window | grep mCurrentFocus')[:190]
def run(move,hide,order='',shortcut=False,monkey=False):
    adb('logcat','-c')
    restart(dict(move_you_button_to_toolbar=move,hide_you_button=hide,toolbar_buttons_order=order,you_button_account_switcher=shortcut),monkey)
    for attempt in range(4):
        t=screen()
        labels=set(controls(t,['home','you','notifications','search','settings','shorts','subscriptions','accounts','sign in','try again']))
        if any(l=='home' and y>1450 for l,x,y in labels):break
        print('MISSING',attempt,focus(),adb('shell','pidof',pkg),len(list(t.iter('node'))) if len(t) else 0,sorted(labels))
        if len(t):print('nodes',[(n.get('resource-id','')[-48:],n.get('class','')[-20:]) for n in t.iter('node')][:22])
        print('launch',adb('shell',"logcat -d -s ActivityTaskManager:I | grep 'START u' | cut -c1-195 | tail -5"))
        time.sleep(3)
    assert 'FATAL EXCEPTION' not in adb('logcat','-d','AndroidRuntime:E','*:S')
    top=sorted((x,l) for l,x,y in labels if y<350)
    print('RESULT',move,hide,order,monkey,top,sorted((x,l) for l,x,y in labels if y>1450))
    return [l for x,l in top],labels
errors=[]
for move,shortcut in [(True,True),(True,False),(False,True)]:
    top,labels=run(move,False,'FElibrary,SEARCH_CAIRO,FEnotifications_inbox',shortcut)
    if not any(l=='you' for l,x,y in labels):
        print('blocking dialog',[(n.get('text') or '')[:240] for n in nodes() if n.get('text')][:4])
        adb('shell','input keyevent BACK')
        time.sleep(3)
        labels=set(controls(screen(),['you']))
        if not labels:top,labels=run(move,False,'FElibrary,SEARCH_CAIRO,FEnotifications_inbox',shortcut)
    _,x,y=next(item for item in labels if item[0]=='you')
    print('CHECK',move,shortcut,x,y)
    def describe(t):
        print('focus',focus())
        if not len(t):return
        print('controls',[(n.get('class','').split('.')[-1],n.get('text') or n.get('content-desc'),n.get('clickable'),n.get('long-clickable'),n.get('bounds')) for n in t.iter('node') if (n.get('text') or n.get('content-desc')) in ['You','Accounts','Sign in','Add account','Use YouTube signed out','Switch account','Cancel','Settings','Google','Next','Home','Search','Notifications','Account','Manage accounts','Sign in to YouTube']])
    describe(screen())
    adb('shell',f'input swipe {x} {y} {x} {y} 1100')
    time.sleep(3)
    describe(screen())
    print('dialog labels',[(n.get('text') or n.get('content-desc') or '')[:100] for n in nodes() if n.get('text') or n.get('content-desc')][:8])
    print('trace',adb('logcat','-d','-v','raw','YouTrace:I','*:S')[-500:])
    print('windows',adb('shell',"dumpsys window windows | grep -E 'Window #[0-9]+ Window.*(youtube|Dialog|Popup)' | head -8"))
    assert 'FATAL EXCEPTION' not in adb('logcat','-d','AndroidRuntime:E','*:S')
    count=adb('logcat','-d','-v','raw','YouTrace:I','*:S').count('routed=true')
    adb('shell','input keyevent BACK')
    time.sleep(2)
    if count!=int(shortcut):errors.append((move,shortcut,count))
assert not errors,errors
