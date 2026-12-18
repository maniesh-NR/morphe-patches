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
                time.sleep(6)
                adb('shell','monkey','-p',pkg,'1')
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
    print('Screen labels', [n.get('text','')[:110] for n in ET.fromstring(x).iter('node') if n.get('text') and not re.search(r'https?://|@',n.get('text'))][:8] if '<hierarchy' in x else [])
    return pkg+'/' in focus and pkg in x
def launch():
    adb('logcat','-c')
    adb('shell','monkey','-p',pkg,'1')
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

def restart(options):
    path='/data/data/'+pkg+'/shared_prefs/morphe_prefs.xml'
    adb('shell','am','force-stop',pkg)
    adb('shell','cat '+path)
    tree=ET.fromstring(adb('shell','cat '+path))
    for key,value in options.items():
        name='morphe_'+key
        for old in tree.findall('./*[@name="'+name+'"]'):tree.remove(old)
        if isinstance(value,bool):ET.SubElement(tree,'boolean',name=name,value=str(value).lower())
        else:ET.SubElement(tree,'string',name=name).text=value
    ET.ElementTree(tree).write('settings.xml')
    adb('push','settings.xml','/data/local/tmp/settings.xml')
    adb('shell','cat /data/local/tmp/settings.xml > '+path)
    adb('shell','monkey','-p',pkg,'1')
    time.sleep(9)
    dismiss()
def nav():
    items={label:x for label,x,y in controls(screen(),['history','downloads','home','shorts','you','series']) if y>1400}
    print('Bar',items)
    return items
def test():
    assert launch()
    dismiss()
    base=nav()
    assert 'home' in base and 'downloads' not in base and 'history' not in base
    for hist,down in [(True,False),(False,True),(True,True)]:
        restart(dict(show_history_button=hist,show_downloads_button=down,navigation_buttons_order='morphe_downloads,morphe_history',hide_navigation_button_labels=hist and down,navigation_bar_glass=hist and down))
        bar=nav()
        if not bar:
            dismiss()
            bar=nav()
        assert 'home' in bar and ('history' in bar)==hist and ('downloads' in bar)==down
        print('Visibility passed',hist,down)
    assert bar['downloads']<bar['history']
    print('Text labels', [n.get('text') for n in nodes() if n.get('text','').lower() in ['downloads','history']])
    for target in ['downloads','history']:
        for attempt in range(3):
            dismiss()
            if not tap([target]):
                adb('shell','monkey','-p',pkg,'1')
                time.sleep(6)
                continue
            dismiss()
            if any(n.get('selected')=='true' and target in (n.get('text','')+n.get('content-desc','')).lower() for n in nodes()):break
        else:raise AssertionError('selection '+target)
        print('Selection passed',target)
        adb('shell','input keyevent BACK')
        time.sleep(3)
        print('Back',target,'in app',pkg+'/' in adb('shell','dumpsys window | grep mCurrentFocus'))
        if not tap(['home']):
            adb('shell','monkey','-p',pkg,'1')
            time.sleep(5)
    adb('shell','svc wifi disable; svc data disable; cmd connectivity airplane-mode enable')
    time.sleep(4)
    print('Network validated', 'VALIDATED' in adb('shell','dumpsys connectivity | grep NetworkAgentInfo'))
    for target in ['history','downloads']:
        if tap([target]):
            print('Offline attempt',target, bool(adb('shell','pidof',pkg)))
            tap(['home'])
    assert 'FATAL EXCEPTION' not in adb('logcat','-d','AndroidRuntime:E','*:S')
try:test()
finally:adb('shell','cmd connectivity airplane-mode disable; svc wifi enable; svc data enable')
