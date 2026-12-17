"""Run the offline Android 16/17 UI tests on Windows, optionally populating the cache."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import urllib.request
import zipfile

root = Path(__file__).resolve().parents[1]
tests = root / "tests"
parser = argparse.ArgumentParser()
parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME", root.parent / "sdk"))
parser.add_argument("--cache", type=Path, default=root / "build/ui-libs")
parser.add_argument("--screens", type=Path, default=root / "build/screens")
parser.add_argument("--download", action="store_true", help="download missing test dependencies")
args = parser.parse_args()
sdk, cache, screens = (v.resolve() for v in (args.sdk, args.cache, args.screens))
android = sdk / "platforms/android-37.2/android.jar"
tool = sdk / "build-tools/37.0.0/aapt2.exe"
if not android.exists():
    android = sdk / "android-37.2/android.jar"
if not tool.exists():
    tool = sdk / "bt37/aapt2.exe"
if not android.is_file() or not tool.is_file():
    parser.error("Expected Android SDK Platform 37.2 and Build Tools 37.0.0")
cache.mkdir(parents=True, exist_ok=True)
screens.mkdir(parents=True, exist_ok=True)

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def library(spec):
    # The lockfile covers exactly what will be executed (classes.jar for AARs).
    expected, coordinate = spec.split()
    group, artifact, version, ext = coordinate.split(":")
    name = f"{artifact}-{version}"
    jar = cache / (name + ".jar")
    if not jar.is_file():
        if not args.download:
            parser.error(f"Missing {name}. Use --download to fetch from Google Maven and Maven Central.")
        base = ("https://dl.google.com/dl/android/maven2/" if group.startswith("androidx.")
                else "https://repo.maven.apache.org/maven2/")
        url = base + group.replace(".", "/") + f"/{artifact}/{version}/{name}.{ext}"
        print("Downloading", name, flush=True)
        with tempfile.TemporaryDirectory(dir=cache) as tmp:
            part = Path(tmp) / "archive"
            with urllib.request.urlopen(url, timeout=180) as resp, part.open("wb") as out:
                shutil.copyfileobj(resp, out)
            if ext == "aar":
                with zipfile.ZipFile(part) as z:
                    part = Path(tmp) / "classes.jar"
                    part.write_bytes(z.read("classes.jar"))
            if digest(part) != expected:
                raise ValueError(f"Checksum mismatch for {name}")
            part.replace(jar)
    if digest(jar) != expected:
        raise ValueError(f"Checksum mismatch for {name}")
    return jar

def run(*argv):
    subprocess.run(list(map(str, argv)), check=True)

jars = [library(spec) for spec in (tests / "ui-dependencies.txt").read_text("ascii").splitlines() if spec]
classpath = os.pathsep.join(str(j) for j in [android, *jars] if not j.name.startswith("android-all-"))
src = root / "app/src/main"
with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    resources, apk = work / "res.zip", work / "res.apk"
    manifest = src / "AndroidManifest.xml"
    run(tool, "compile", "--dir", src / "res", "-o", resources)
    run(tool, "link", "-o", apk, "--manifest", manifest, "-I", android, "--java", work,
        "--min-sdk-version", "30", "--target-sdk-version", "37", resources)
    props = work / "com/android/tools/test_config.properties"
    props.parent.mkdir(parents=True)
    props.write_text(f"android_resource_apk={apk.as_posix()}\nandroid_merged_manifest={manifest.as_posix()}\n"
                     "android_custom_package=cn.wanyu.watch\n", encoding="ascii", errors="backslashreplace")
    sources = sorted(f for f in (src / "java").rglob("*.java") if f.name != "Vault.java")
    run("javac", "-encoding", "UTF-8", "--release", "17", "-cp", classpath, "-d", work,
        work / "cn/wanyu/watch/R.java", *sources, *sorted((tests / "robo").glob("*.java")))
    run("java", "--enable-native-access=ALL-UNNAMED", "-Xmx1600m", "-Dfile.encoding=UTF-8",
        "-Drobolectric.offline=true", f"-Drobolectric.dependency.dir={cache}", f"-Dwanyu.snapshots={screens}",
        *[f"--add-opens=java.base/java.{k}=ALL-UNNAMED" for k in ["lang", "lang.reflect", "util", "io"]],
        "-cp", str(work) + os.pathsep + classpath, "org.junit.runner.JUnitCore", "cn.wanyu.watch.DialTest")
