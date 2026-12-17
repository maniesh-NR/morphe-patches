import subprocess as s,time,re
pkg='com.google.android.youtube'
def adb(*a):return s.run(['adb',*a],capture_output=True,text=True).stdout.strip()
def ui():
    adb('shell','uiautomator dump /sdcard/view.xml')
    x=adb('shell','cat /sdcard/view.xml')
    print('UI:',[w for w in ['History','Downloads','Play','Pause','Miniplayer','Comments','Search','Google Play services','Update','Sign in','Try again','offline','Close','Home','Skip','network','error','Morphe'] if w.lower() in x.lower()])
    print('Focus',adb('shell','dumpsys window | grep mCurrentFocus')[:160])
def launch():
    adb('logcat','-c')
    adb('shell','monkey','-p',pkg,'1')
    time.sleep(16)
    ui()
    log=adb('logcat','-d','AndroidRuntime:E','*:S')
    print('Errors',re.findall(r'[\w.]+(?:Exception|Error)\b',log)[:8])
    return bool(adb('shell','pidof',pkg)) and 'FATAL EXCEPTION' not in log
ok=launch()
if ok:
    root='/data/data/'+pkg+'/shared_prefs/'
    files=adb('shell','ls',root).splitlines()
    prefs=[f for f in files if re.fullmatch(r'[\w.-]*morphe[\w.-]*\.xml',f,re.I)]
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
        tree.write('settings.xml')
        adb('push','settings.xml','/data/local/tmp/settings.xml')
        adb('shell','cat /data/local/tmp/settings.xml > '+file)
    ok=launch()
    adb('shell','am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v=jNQXAC9IVRw '+pkg)
    time.sleep(12)
    ui()
    adb('shell','input keyevent BACK')
    time.sleep(3)
    ui()
    ok=ok and bool(adb('shell','pidof',pkg))
exit(0 if ok else 1)
