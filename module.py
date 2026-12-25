"""Build the experimental module in an isolated directory using local stock files."""
import hashlib, json, os, shutil, subprocess, sys, tempfile, zipfile
from pathlib import Path
src = Path(__file__).resolve().parent
stock, android, d8jar, dest = [Path(p).resolve() for p in sys.argv[1:]]
def run(*args):
    subprocess.run(args, check=True)
def d8(out, *args):
    run("java","-cp",d8jar,"com.android.tools.r8.D8","--min-api","30",
        "--lib",android,"--output",out,*args)
def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()
files = json.loads((src/"stock.json").read_text())
for name, expected in files.items():
    if digest(stock/name) != expected:
        sys.exit("Wrong firmware input: "+name)
if dest.exists():
    sys.exit("Use a new output filename")
with tempfile.TemporaryDirectory() as tmp:
    prior = Path.cwd()
    os.chdir(tmp)
    try:
        Path("fwk").mkdir()
        for jar in ("services.jar","framework.jar"):
            shutil.copyfile(stock/"system/framework"/jar,Path("fwk")/jar)
        run(sys.executable,src/"subset.py")
        Path("dex").mkdir()
        d8("dex","--file-per-class","fwk/framework.dex","fwk/services.dex")
        pieces = sorted(Path("dex/com/android/server/lepton").glob("LeptonService*.dex"))
        pieces += sorted(Path("dex/com/flir/sdk/internal").glob("*.dex"))
        if len(pieces)!=8:
            raise RuntimeError("Unexpected number of Lepton classes")
        run("javac","-source","8","-target","8","-cp",android,"-d",".",src/"Bridge.java",src/"NvRAMAgentHelper.java")
        d8("rawbridge.jar",*sorted(Path(".").rglob("*.class")),*pieces)
        run(sys.executable,src/"adapt.py")
        with zipfile.ZipFile(dest,"x",zipfile.ZIP_DEFLATED) as z:
            for n in files:
                if not n.startswith("system/framework/"):
                    z.write(stock/n,n)
            for n in ("module.prop","customize.sh","service.sh"):
                z.writestr(n,(src/n).read_text().encode())
            z.write(src/"libflrprint.so","system/lib64/libflrprint.so")
            z.write("bridge16.jar","system/etc/lepton/bridge.jar")
    finally:
        os.chdir(prior)
print(dest,digest(dest))
