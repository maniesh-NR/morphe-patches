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

restarts=0
if not launch():assert launch()
for enabled in (False,True):
    adb('logcat','-c')
    restart(dict(open_post_images_fullscreen=enabled))
    lines=set(adb('logcat','-d','-v','raw','PostCheck:I','*:S').splitlines())
    for line in sorted(lines):
        if line.startswith(('PASS ','FAIL ')):print(line)
    assert not any(l.startswith('FAIL ') for l in lines)
    for field in [2,2120]:
        assert 'PASS two members field=%d enabled=%s'%(field,str(enabled).lower()) in lines
    assert len([l for l in lines if l.startswith('PASS ')])==(18 if enabled else 2)

# Exercise the actual Home feed on this disposable, signed-out emulator.
import io,base64,hashlib
from PIL import Image
def snap(label):
    raw=s.check_output(['adb','exec-out','screencap','-p'])
    im=Image.open(io.BytesIO(raw)).convert("RGB")
    im.thumbnail((315,560))
    buf=io.BytesIO()
    im.save(buf,'JPEG',quality=79)
    print('FRAME',label,base64.b64encode(buf.getvalue()).decode())
def desc(n):
    return (n.get('text','')+' '+n.get('content-desc','')).strip()
def bounds(n):
    return tuple(map(int,re.findall(r'\d+',n.get('bounds'))))
def home():
    return pkg in adb('shell','dumpsys window | grep mCurrentFocus')
def inspect_shelf(ns,header):
    x,y,r,b=bounds(header)
    print('SHELF',x,y,r,b)
    snap('shelf')
    if b>1040:
        adb('shell','input swipe 520 1490 520 %d 650'%max(270,1490-(y-340)))
        time.sleep(2)
        ns=list(nodes())
        header=next((n for n in ns if match(desc(n))),None)
        if header is None:return False
        x,y,r,b=bounds(header)
    for pos in range(2):
        ns=list(nodes())
        candidates=[]
        for n in ns:
            left,top,right,bot=bounds(n)
            tag=desc(n).lower()
            if n.get('clickable')!='true' or top<b-10 or bot>1760 or right-left<340 or right-left>1030 or bot-top<200:continue
            if re.search('sponsored|install|advert|shop|subscribe|sign in|play video|views|comment|share|like button|vote',tag):continue
            if 'image' in tag or 'photo' in tag or 'ImageView' in n.get('class','') or (not tag and right-left>440):
                candidates.append((left,top,right,bot))
        print('PHOTO_CANDIDATES',candidates)
        snap('before'+str(pos))
        if not candidates:return False
        left,top,right,bot=sorted(candidates,key=lambda box:(box[0],box[1]))[0]
        adb('shell','input tap %d %d'%((left+right)//2,(top+bot)//2))
        time.sleep(4)
        tap(['got it'])
        snap('after'+str(pos))
        panel=list(nodes())
        print('AFTER_TAP',pos,'close',any(desc(n).lower() in ['close','close image','close dialog'] for n in panel),'community',any(match(desc(n)) for n in panel))
        adb('shell','input keyevent 4')
        time.sleep(2)
        snap('back'+str(pos))
        if not any(match(desc(n)) for n in nodes()):return False
        if not pos:
            adb('shell','input swipe 885 %d 100 %d 470'%((top+bot)//2,(top+bot)//2))
            time.sleep(2)
    return True
def match(label):
    return re.search(r"(?:['’]s community\b|posts from .{1,60} community\b)",label,re.I)

seen=set()
traced=set()
frames=0
def trace(tag):
    lines=adb('logcat','-d','-v','raw','PostCheck:I','*:S').splitlines()
    for line in lines:
        if line.startswith(('LIVE ','MODIFIED ')) and line not in traced:
            print('ENDPOINT',tag,line[:150])
            traced.add(line)
def scan(count,phase):
    global frames
    stagnant=0
    prev=None
    for i in range(count):
        if not home():break
        ns=list(nodes())
        if not ns:continue
        labels=' '.join(desc(n) for n in ns).lower()
        tag=phase+str(i)
        trace(tag)
        if i==0 or (frames<16 and (i in (3,9,18) or 'community' in labels or ('likes' in labels and 'comments' in labels))):
            snap(tag)
            frames+=1
        if 'community' in labels or ('likes' in labels and 'comments' in labels):
            print('GEOMETRY',tag,[(n.get('class').split('.')[-1],bounds(n),[s for s in ['community','likes','image','photo','comments','post','views','sponsored'] if s in desc(n).lower()]) for n in ns if n.get('clickable')=='true'][:27])
        for n in ns:
            if match(desc(n)) and len(desc(n))<120 and 'views' not in desc(n).lower():
                if inspect_shelf(ns,n):return True
                break
        key=hashlib.sha256(labels.encode()).digest()
        stagnant=stagnant+1 if key==prev else 0
        seen.add(key)
        prev=key
        print('HOME',phase,i,len(ns),labels.count('views'),labels.count('community'),labels.count('comments'))
        if stagnant>=3 or 'try searching to get started' in labels or 'watch history is off' in labels:break
        adb('shell','input swipe 501 1590 501 890 480')
        time.sleep(.7)
    return False
done=scan(3,'initial')
for k,video in enumerate(['jNQXAC9IVRw','aqz-KE-bpKQ']):
    if done:break
    adb('shell','am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v='+video+' -p '+pkg)
    time.sleep(13)
    dismiss()
    done=scan(20,'watch'+str(k)+'_')
    if done:break
    adb('shell','am force-stop '+pkg)
    adb('shell','monkey','-p',pkg,'1')
    time.sleep(13)
    dismiss()
    adb('shell','input swipe 510 360 510 1530 710')
    time.sleep(5)
    done=scan(38,'feed'+str(k)+'_')
print('LIVE_RESULT',len(seen),'distinct screens','review frames' if done else 'no confirmed two-member tap')
print('CRASHES',adb('logcat','-b','crash','-d').count('FATAL EXCEPTION'))
