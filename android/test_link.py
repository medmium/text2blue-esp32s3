"""Compile the Android BLE transport against the local test peer and run its checks."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parent


def main():
    sources = sorted((ROOT / "tests/java").rglob("*.java"))
    sources += [
        ROOT / "stubs/com/lvgg/text2blue/MainActivity.java",
        ROOT / "src/io/github/medmium/text2blue/ScreenLink.java",
        ROOT / "src/io/github/medmium/text2blue/LiveScreen.java",
        ROOT / "src/io/github/medmium/text2blue/TypingDelay.java",
    ]
    with TemporaryDirectory() as classes:
        run(["javac", "-encoding", "UTF-8", "-d", classes, *map(str, sources)], check=True)
        run(["java", "-ea", "-cp", classes, "io.github.medmium.text2blue.Check"], check=True)


if __name__ == "__main__":
    main()
