from pathlib import Path
import hashlib,os,subprocess,sys,tempfile
root=Path(__file__).resolve().parents[1]
jsonlib=Path(sys.argv[1]).resolve()
assert hashlib.sha256(jsonlib.read_bytes()).hexdigest()=='3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796'
def run(*args,timeout=60):
    subprocess.run([str(x) for x in args],check=True,timeout=timeout)
java=root/'app'/'src'/'main'/'java'/'cn'/'wanyu'/'watch'
tests=root/'tests'
compiler=Path(os.environ['SystemRoot'])/'Microsoft.NET'/'Framework64'/'v4.0.30319'/'csc.exe'
with tempfile.TemporaryDirectory() as tmp:
    d=Path(tmp)
    cp=str(d)+os.pathsep+str(jsonlib)
    run('javac','--release','11','-encoding','UTF-8','-cp',jsonlib,'-d',d,java/'Plan.java',java/'ArtRequest.java',java/'Command.java',java/'Live.java',tests/'Checks.java',tests/'AssistantChecks.java')
    run('java','-cp',cp,'cn.wanyu.watch.Checks')
    run('java','-cp',cp,'cn.wanyu.watch.AssistantChecks')
    run(compiler,'/nologo','/target:exe','/codepage:65001','/r:System.IO.Compression.dll',
        '/r:System.IO.Compression.FileSystem.dll','/r:System.Web.dll','/main:WanYu.ConnectionTest',
        '/out:'+str(d/'checks.exe'),*sorted((root/'desktop').glob('*.cs')),tests/'Connection.cs')
    run(d/'checks.exe',cp)
