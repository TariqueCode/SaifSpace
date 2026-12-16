import os,re,glob,json,csv,hashlib
import xml.etree.ElementTree as ET
from PIL import Image
root='/home/hatch/workspace/saifspace'; results=[]
def check(name,ok,detail=''):
    results.append((name,bool(ok),detail)); print(('PASS' if ok else 'FAIL'),name,detail)
# XML
bad=[]
for f in glob.glob(root+'/app/src/main/res/**/*.xml',recursive=True)+[root+'/app/src/main/AndroidManifest.xml']:
    try: ET.parse(f)
    except Exception as e: bad.append(f)
check('XML well-formed',not bad,str(bad))
man=open(root+'/app/src/main/AndroidManifest.xml').read()
check('package bd.info.saif.space','bd.info.saif.space' in man or 'namespace' in open(root+'/app/build.gradle').read())
check('debuggable=false explicit','android:debuggable="false"' in man)
check('allowBackup=false','android:allowBackup="false"' in man)
check('cleartext off','usesCleartextTraffic="false"' in man)
# logo
logo=Image.open(root+'/logo.png').convert('RGBA')
check('logo transparent corners',logo.getpixel((0,0))[3]==0)
check('logo byte-for-byte sha',hashlib.sha256(open(root+'/logo.png','rb').read()).hexdigest()=='9a17698e6f0d12adfec74f0cc120dd49ce6c51127c108bcd98a4644ae7cb8377')
icons=glob.glob(root+'/app/src/main/res/mipmap-*/ic_launcher*.webp')
check('launcher icons transparent',len(icons)==10 and all(Image.open(i).convert('RGBA').getpixel((0,0))[3]==0 for i in icons),f'{len(icons)} icons')
# vector
vec=open(root+'/app/src/main/res/drawable/developer_vector.xml').read()
check('developer vector no background','<vector' in vec and vec.count('<path')==1)
# host code
kt=''.join(open(f).read() for f in glob.glob(root+'/app/src/main/java/**/*.kt',recursive=True))
check('no ad/analytics SDK refs',not re.search(r'admob|firebase|com\.google\.android\.gms\.ads',kt,re.I))
check('animation only portrait entrance',kt.count('.animate()')==1 and 'ObjectAnimator' not in kt)
check('theme modes dark/light/device',all(x in kt for x in ['"dark"','"light"','"device"']))
main_kt=open(root+'/app/src/main/java/bd/info/saif/space/MainActivity.kt').read()
about=main_kt[main_kt.index('private fun showAbout()'):main_kt.index('override fun onBackPressed')]
check('host app English only (zero Bengali chars)',len(re.findall(r'[\u0980-\u09FF]',kt))==0)
check('no language setting/pref', 'Prefs.language' not in kt and 'isBengali' not in kt)
check('backup excludes PIN','pin' not in kt[kt.index('val backup ='):kt.index('val backup =')+600].lower())
# engine strip
eng=''
for f in glob.glob(root+'/Bcore/src/main/java/**/*.java',recursive=True):
    try: eng+=open(f,errors='ignore').read()
    except: pass
for bad_word in ['LogSender','logs-sender-api','AntiDetection','hideXposed']:
    check(f'stripped: {bad_word}',bad_word not in eng)
# resources referenced exist
refs=set(re.findall(r'(?<!android\.)R\.drawable\.(\w+)',kt))
have={os.path.splitext(os.path.basename(f))[0] for f in glob.glob(root+'/app/src/main/res/drawable*/**',recursive=True) if os.path.isfile(f)}
check('drawable refs exist',refs<=have,f'{refs} vs {have}')
# features
rows=list(csv.DictReader(open(root+'/docs/features.csv')))
check('features matrix complete',len(rows)>=36,f'{len(rows)} rows')
# secrets scan (host+docs, excluding engine-audit)
hits=[]
for f in glob.glob(root+'/app/**/*',recursive=True)+glob.glob(root+'/docs/**/*',recursive=True):
    if os.path.isfile(f) and os.path.getsize(f)<200000:
        try: t=open(f,errors='ignore').read()
        except: continue
        if re.search(r'(?i)(storePassword\s+["\'][^"\']+["\']|BEGIN (RSA )?PRIVATE KEY)',t): hits.append(f)
check('no secrets in source/docs',not hits,str(hits))
print(f"\n{sum(1 for _,ok,_ in results if ok)}/{len(results)} passed")
