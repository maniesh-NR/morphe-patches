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
ok=launch()
def order():
    result={}
    for key,x,y in controls(screen(),['home','history','downloads','you']):
        if y>1450:result[key]=x
    print('Nav',result)
    return result
initial=order()
if adb('shell','pidof',pkg) or adb('shell','ls','/data/data/'+pkg+'/shared_prefs/morphe_prefs.xml'):
    root='/data/data/'+pkg+'/shared_prefs/'
    files=adb('shell','ls',root).splitlines()
    prefs=[f for f in files if f=='morphe_prefs.xml']
    print('Preferences',prefs)
    adb('shell','am','force-stop',pkg)
    if len(prefs)==1:
        file=root+prefs[0]
        adb('pull',file,'settings.xml')
        import xml.etree.ElementTree as ET
        tree=ET.parse('settings.xml')
        for opt in ['morphe_show_history_button','morphe_show_downloads_button']:
            for item in tree.findall('./*[@name="'+opt+'"]'):tree.getroot().remove(item)
            ET.SubElement(tree.getroot(),'boolean',name=opt,value='true')
        if sys.argv[2].startswith('21.49'):
            for opt,kind,value in [('morphe_miniplayer_type','string','MINIMAL_BAR_2'),('morphe_miniplayer_footer','boolean','true'),('morphe_miniplayer_footer_width','int','300')]:
                for item in tree.findall('./*[@name="'+opt+'"]'):tree.getroot().remove(item)
                item=ET.SubElement(tree.getroot(),kind,name=opt)
                if kind=='string':item.text=value
                else:item.set('value',value)
        for old in tree.findall('./*[@name="morphe_navigation_buttons_order"]'):tree.getroot().remove(old)
        ET.SubElement(tree.getroot(),'string',name='morphe_navigation_buttons_order').text='morphe_history,morphe_downloads'
        tree.write('settings.xml')
        adb('push','settings.xml','/data/local/tmp/settings.xml')
        adb('shell','cat /data/local/tmp/settings.xml > '+file)
    ok=launch() and ok
    dismiss()
    changed=order()
    result=( 'history' not in initial and 'downloads' not in initial and 'home' in initial and 0<changed.get('history',0)<changed.get('downloads',0))
    print('Opt-in and reversed order',result)
    ok=ok and result
    for target in ['history','downloads']:
        dismiss()
        if tap([target]):
            time.sleep(3)
            ui()
            dismiss()
            print("Selected",target,[(n.get('content-desc','')[:20],n.get('text','')[:20]) for n in nodes() if n.get('selected')=='true'][:5])
            if not tap(['home']):adb('shell','input keyevent BACK')
            time.sleep(2)
            if pkg+'/' not in adb('shell','dumpsys window | grep mCurrentFocus'):launch()
    dismiss()
    tap(['home'])
    adb('shell','am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v=jNQXAC9IVRw '+pkg)
    time.sleep(15)
    dismiss()
    video=ui()
    if not any('player' in n.get('resource-id','') for n in nodes()):
        adb('shell','am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v=jNQXAC9IVRw '+pkg)
        time.sleep(10)
        dismiss()
        ui()
    if tap(['comments','view comments','show comments']):
        ui()
        adb('shell','input keyevent BACK')
        time.sleep(2)
    print('Video views',[(n.get('resource-id','').split('/')[-1],n.get('bounds')) for n in nodes() if re.search('mini_player|miniplayer|player_overlays|play_pause|close_button|video_title|channel_name',n.get('resource-id',''))][:15])
    if not tap(['minimize','minimize video','collapse player']):adb('shell','input keyevent BACK')
    time.sleep(4)
    ui()
    print('Player controls',list(controls(screen(),['play','pause','close','close player','minimize','expand','search comments'])))
    player=screen()
    if len(player):
        print('Player views',[(n.get('resource-id','').split('/')[-1],n.get('bounds')) for n in player.iter('node') if re.search('mini_player|miniplayer|player_overlays|play_pause|close_button|video_title|channel_name',n.get('resource-id',''))][:20])
        if any('player' in n.get('resource-id','') for n in player.iter('node')):
            if tap(['pause']):tap(['play'])
            tap(['close player','close miniplayer'])
    print('Fatal after interaction','FATAL EXCEPTION' in adb('logcat','-d','AndroidRuntime:E','*:S'))
    ok=ok and 'FATAL EXCEPTION' not in adb('logcat','-d','AndroidRuntime:E','*:S') and bool(adb('shell','pidof',pkg))
exit(0 if ok else 1)
