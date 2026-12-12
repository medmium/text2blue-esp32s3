#!/usr/bin/env python3
"""Build a separately signed screen extension around the user's own 1.8.1 APK."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED
from manifest import edit
from colors import apply_palette
from remove_legacy_pages import rebuild_dex, remove_resources, removed_file

BASE_HASH="0ab5d70e6226887fc57fb33bb0eb02c4c1d23c408293725ff017de5cdd4c022a"
SIGNATURE=re.compile(r"META-INF/(MANIFEST\.MF|[^/]+\.(SF|RSA|DSA|EC))",re.I)
ROOT=Path(__file__).resolve().parent
def run(*args):
    subprocess.run(list(map(str,args)),check=True)
def main():
    ap=argparse.ArgumentParser(description=__doc__)
    for option in ("original","out","android-jar","zipalign","apksigner","keystore","password-file"):
        ap.add_argument("--"+option,type=Path,required=True)
    g=ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--d8",type=Path);g.add_argument("--dx-jar",type=Path)
    ap.add_argument("--alias",default="screen");a=ap.parse_args()
    if hashlib.sha256(a.original.read_bytes()).hexdigest()!=BASE_HASH:ap.error("The original APK does not match version 1.8.1.")
    if a.original.resolve()==a.out.resolve():ap.error("The output must be a separate APK.")
    with tempfile.TemporaryDirectory() as tmp:
        t=Path(tmp);stubs=t/"stubs";extension=t/"extension";stubs.mkdir();extension.mkdir()
        javac=os.getenv("JAVAC","javac")
        for src,dest,cp in (("stubs",stubs,str(a.android_jar)),("src",extension,os.pathsep.join(map(str,[a.android_jar,stubs])))):
            run(javac,"-encoding","UTF-8","--release","8","-classpath",cp,"-d",dest,*sorted((ROOT/src).rglob("*.java")))
        dex=t/"classes.dex"
        if a.d8:
            run(a.d8,"--release","--min-api","21","--lib",a.android_jar,"--classpath",stubs,"--output",t,*sorted(extension.rglob("*.class")))
        else:
            run("java","-cp",a.dx_jar,"com.android.dx.command.Main","--dex","--min-sdk-version=21","--output="+str(dex),extension)
        with ZipFile(a.original) as old, ZipFile(t/"unsigned.apk","w") as z:
            assert "classes2.dex" not in old.namelist()
            replacements={"classes.dex":rebuild_dex(old.read("classes.dex"),t),
                          "AndroidManifest.xml":edit(old.read("AndroidManifest.xml")),
                          "resources.arsc":remove_resources(apply_palette(old.read("resources.arsc")))}
            for item in old.infolist():
                if SIGNATURE.fullmatch(item.filename) or removed_file(item.filename):continue
                payload=replacements[item.filename] if item.filename in replacements else old.read(item)
                z.writestr(item,payload)
            z.writestr("classes2.dex",dex.read_bytes(),compress_type=ZIP_DEFLATED)
        run(a.zipalign,"-f","4",t/"unsigned.apk",t/"aligned.apk")
        signer=[str(a.apksigner)] if a.apksigner.suffix!=".jar" else ["java","-jar",str(a.apksigner)]
        run(*signer,"sign","--ks",a.keystore,"--ks-key-alias",a.alias,"--ks-pass","file:"+str(a.password_file),
            "--v1-signing-enabled","true","--v2-signing-enabled","true","--v3-signing-enabled","true","--v4-signing-enabled","false",
            "--out",t/"release.apk",t/"aligned.apk")
        run(*signer,"verify","--verbose",t/"release.apk")
        run(a.zipalign,"-c","4",t/"release.apk")
        with ZipFile(a.original) as old,ZipFile(t/"release.apk") as new:
            assert len(set(new.namelist()))==len(new.namelist())
            assert {n for n in new.namelist() if not SIGNATURE.fullmatch(n)}=={n for n in old.namelist() if not SIGNATURE.fullmatch(n) and not removed_file(n)}|{"classes2.dex"}
            for n in old.namelist():
                if SIGNATURE.fullmatch(n) or removed_file(n):continue
                expected=replacements[n] if n in replacements else old.read(n)
                assert new.read(n)==expected,n
        a.out.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(t/"release.apk",a.out)
        print(a.out)
if __name__=="__main__": main()
