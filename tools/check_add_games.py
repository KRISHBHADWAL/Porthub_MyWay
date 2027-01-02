"""Smoke test a freshly installed preview in a portrait Android emulator. Needs only adb."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "dev.porthub.arcshift.preview3"


def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=30)


def find(label, tap=False):
    deadline = time.monotonic() + 55
    visible = []
    while time.monotonic() < deadline:
        time.sleep(1)
        try:
            path = "/data/local/tmp/arcshift-ui.xml"
            shell("rm", "-f", path)
            shell("uiautomator", "dump", path)
            root = ET.fromstring(shell("cat", path).strip())
        except (ValueError, ET.ParseError, subprocess.CalledProcessError):
            continue
        visible = []
        for node in root.iter("node"):
            if node.get("package") != PKG:
                continue
            text = node.get("text") or node.get("content-desc")
            if text:
                visible.append(text)
            if text != label:
                continue
            print("Found", label, flush=True)
            if tap:
                x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
                shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
            return
    raise AssertionError(f"Missing {label!r}. Preview showed {visible}")


if __name__ == "__main__":
    shell("am", "start", "-W", "-n", PKG + "/dev.porthub.MainActivity")
    find("Skip", tap=True)
    find("Add games", tap=True)
    find("Where are your games?")
    find("Connect a storefront")
    find("Import PC games", tap=True)
    find("Find games on this device")
    shell("input", "keyevent", "KEYCODE_BACK")
    find("Import console games", tap=True)
    find("Your files stay on your device")
    shell("input", "keyevent", "KEYCODE_BACK")
    find("Where are your games?")
