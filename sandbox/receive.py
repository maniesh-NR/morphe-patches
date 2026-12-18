import sys,os,hashlib,zipfile,re,shutil
from playwright.sync_api import sync_playwright
keys={'f331af60a19bdb7004c9a5b875142378c1fdeef64ba8f7cb039ed387d22efdb5':'20.26.46','1c186be5074d4f027d2cf8cb1beb4fc8964782e196037b6ebf2eee44b03ba6d1':'21.28.208','dbdb8a70339c61490d52aed4ac55912377cb7f05fb8f7bd50fcaee62be8999ac':'21.49.128'}
def check(path,depth=0):
    with open(path,'rb') as f: v=keys.get(hashlib.file_digest(f,'sha256').hexdigest())
    if v:
        os.replace(path,v+'.apk')
        print('Verified',v)
    elif depth and os.path.getsize(path)>100000000:
        import subprocess as sp
        cert=sp.run(['apksigner','verify','--print-certs',path],capture_output=True,text=True)
        if cert.returncode==0 and 'Signer #1 certificate SHA-256 digest: 5aad2bee6db95d17e05a08d7d1e64c10a1511879154483916b6ae6c7fd9cb0c6' in cert.stdout:
            desc=sp.check_output(['aapt','dump','badging',path],text=True).splitlines()[0]
            if desc.startswith("package: name='com.google.android.youtube' "):
                v=re.search("versionName='([0-9.]+)'",desc)
                if v and v[1] in ['21.35.448','21.49.128']:
                    os.replace(path,'stock-'+v[1]+'.apk')
                    print('Google signed stock version',v[1])
    elif depth<2 and zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            for e in z.infolist()[:12]:
                if e.filename.lower().endswith(('.zip','.apk')) and e.file_size<800000000:
                    p='part'+str(depth)
                    with z.open(e) as f,open(p,'wb') as out: shutil.copyfileobj(f,out)
                    check(p,depth+1)
try:
    url=open('/tmp/link').read().strip()
    os.unlink('/tmp/link')
    assert re.fullmatch('https://wormhole[.]app/[A-Za-z0-9_-]+#[A-Za-z0-9_-]+',url)
    with sync_playwright() as pw:
        b=pw.chromium.launch(channel='chrome')
        p=b.new_page(accept_downloads=True)
        p.goto(url,wait_until='domcontentloaded')
        for i in range(45):
            p.wait_for_timeout(1000)
            body=p.locator('body').inner_text().lower()
            if 'download' in body and ('.apk' in body or '.zip' in body): break
        print('Transfer status', [x for x in ['download','expired','not found','deleted','error','connecting','unavailable','.zip','.apk','offline','password','verify','limit','blocked'] if x in body])
        for pattern in [r'^download all',r'^download',r'download']:
            controls=p.get_by_text(re.compile(pattern,re.I)).filter(visible=True)
            if controls.count():
                print('Controls',controls.count())
                try:
                    with p.expect_download(timeout=45000) as event: controls.first.click(timeout=5000)
                    event.value.save_as('transfer')
                    print('Received',os.stat('transfer').st_size)
                    check('transfer')
                    if any(os.path.exists(v+'.apk') for v in keys.values()): break
                except Exception as exc: print(type(exc).__name__)
        b.close()
except Exception as exc: print('Transfer failure',type(exc).__name__)
sys.exit(0 if any(os.path.exists(v+'.apk') for v in keys.values()) else 1)
