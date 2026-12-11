"""Run template DB tests against Android SQLite in an isolated device shell directory."""
import argparse
import subprocess
import tempfile
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MAIN = "io.github.medmium.text2blue.ChartStoreCheck"

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True)
    p.add_argument("--android-jar", required=True)
    dex = p.add_mutually_exclusive_group(required=True)
    dex.add_argument("--dx-jar")
    dex.add_argument("--d8")
    a = p.parse_args()
    remote = "/data/local/tmp/text2blue-template-test-" + uuid.uuid4().hex
    adb = ["adb", "-s", a.serial]
    def run(*cmd):
        subprocess.run(cmd, check=True)
    with tempfile.TemporaryDirectory() as scratch:
        t = Path(scratch)
        classes = t / "classes"
        classes.mkdir()
        run("javac", "--release", "8", "-encoding", "UTF-8", "-cp", a.android_jar, "-d", classes,
            ROOT / "src/io/github/medmium/text2blue/ChartStore.java",
            ROOT / "src/io/github/medmium/text2blue/ChartArchive.java",
            ROOT / "src/io/github/medmium/text2blue/ChartTree.java",
            ROOT / "tests/device/io/github/medmium/text2blue/ChartStoreCheck.java")
        if a.dx_jar:
            run("java", "-cp", a.dx_jar, "com.android.dx.command.Main", "--dex", "--min-sdk-version=21",
                "--output=" + str(t / "checks.jar"), classes)
        else:
            run(a.d8, "--min-api", "21", "--lib", a.android_jar, "--output", t / "checks.jar",
                *classes.rglob("*.class"))
        run(*adb, "shell", "mkdir", remote)
        try:
            run(*adb, "push", t / "checks.jar", remote + "/checks.jar")
            run(*adb, "shell", "chmod", "444", remote + "/checks.jar")
            run(*adb, "shell", "CLASSPATH=" + remote + "/checks.jar", "app_process", "/", MAIN, remote)
        finally:
            for name in subprocess.check_output([*adb, "shell", "ls", "-1", remote], text=True).splitlines():
                if name in ("checks.jar", "chart-templates.db", "chart-templates.db-journal",
                            "chart-templates.db-wal", "chart-templates.db-shm"):
                    run(*adb, "shell", "rm", remote + "/" + name)
            run(*adb, "shell", "rmdir", remote)
if __name__ == "__main__":
    main()
