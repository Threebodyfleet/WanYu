"""Build on Windows with JDK 17+, Android SDK Platform 37.2 and Build Tools 37.0.0."""
from pathlib import Path
import argparse,subprocess,tempfile,shutil,os,zipfile,secrets,sys
root=Path(__file__).resolve().parent
p=argparse.ArgumentParser()
p.add_argument('--sdk',type=Path,default=os.environ.get('ANDROID_HOME',root.parent/'sdk'))
p.add_argument('--out',type=Path,default=root/'build')
p.add_argument('--desktop',action='store_true')
a=p.parse_args()
sdk=a.sdk.resolve()
android=sdk/'platforms'/'android-37.2'/'android.jar'
bt=sdk/'build-tools'/'37.0.0'
if not android.exists(): android=sdk/'android-37.2'/'android.jar'
if not bt.exists():bt=sdk/'bt37'
if not android.is_file() or not (bt/'aapt2.exe').is_file():
    p.error('Install Android SDK Platform 37.2 and Build Tools 37.0.0, then pass --sdk pointing to the SDK root.')
out=a.out.resolve()
out.mkdir(exist_ok=True,parents=True)
def run(*args,**kw):
    subprocess.run([str(x) for x in args],check=True,**kw)
s=root/'app'/'src'/'main'
keys=out/'keys'
keys.mkdir(exist_ok=True)
keystore=keys/'release.p12'
password=keys/'password'
if not keystore.exists():
    password.write_text(secrets.token_hex(32),encoding='ascii')
    run('keytool','-genkeypair','-keystore',keystore,'-storepass:file',password,
        '-storetype','PKCS12','-alias','wanyu','-keyalg','RSA','-keysize',3072,
        '-dname','CN=WanYu personal build','-validity',10000,'-noprompt')
apk=out/'WanYu.apk'
with tempfile.TemporaryDirectory(dir=out) as tmp:
    t=Path(tmp);gen=t/'gen';classes=t/'classes';dex=t/'dex'
    for d in [gen,classes,dex]:d.mkdir()
    run(bt/'aapt2.exe','compile','--dir',s/'res','-o',t/'res.zip')
    run(bt/'aapt2.exe','link','-o',t/'base.apk','--manifest',s/'AndroidManifest.xml',
        '-I',android,'--java',gen,'--min-sdk-version','30','--target-sdk-version','37',t/'res.zip')
    run('javac','-encoding','UTF-8','--release','11','-classpath',android,'-d',classes,
        *sorted((s/'java').rglob('*.java')),*gen.rglob('*.java'))
    run('jar','cf',t/'classes.jar','-C',classes,'.')
    run('java','-cp',bt/'lib'/'d8.jar','com.android.tools.r8.D8','--release','--lib',android,
        '--min-api','30','--output',dex,t/'classes.jar')
    with zipfile.ZipFile(t/'base.apk','a',zipfile.ZIP_DEFLATED) as z:
        for d in dex.glob('*.dex'):z.write(d,d.name)
    run(bt/'zipalign.exe','-f','4',t/'base.apk',t/'aligned.apk')
    signer=['java','-jar',bt/'lib'/'apksigner.jar']
    run(*signer,'sign','--ks',keystore,'--ks-pass','file:'+str(password),'--v4-signing-enabled','false',
        '--out',apk,t/'aligned.apk')
    run(*signer,'verify','--verbose','--print-certs',apk)
    run(bt/'zipalign.exe','-c','4',apk)
if a.desktop:
    csc=Path(os.environ['SystemRoot'])/'Microsoft.NET'/'Framework64'/'v4.0.30319'/'csc.exe'
    run(csc,'/nologo','/target:winexe','/optimize+','/utf8output','/codepage:65001',
        '/r:System.IO.Compression.dll','/r:System.IO.Compression.FileSystem.dll','/r:System.Web.dll',
        '/resource:'+str(apk)+',WanYu.apk','/out:'+str(out/'WanYu-Setup.exe'),
        '/win32icon:'+str(root/'desktop'/'WanYu.ico'),*sorted((root/'desktop').glob('*.cs')))
print(apk,apk.stat().st_size,'bytes')
