"""Verify actual Oryn reader data on one disposable emulator across an update."""

import argparse
import json
import re
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.example.oryn.reader"
ACTIVITY = f"{PACKAGE}/{PACKAGE}.MainActivity"
# Use a title the TXT importer does not transform when deriving it from the filename.
TITLE = "Carnet du soir Preview QA"
BOOK = (TITLE, "Open " + TITLE, "Ouvrir " + TITLE)
BOOKMARK = ("Marquer le livre", "Bookmark book")
BOOKMARKED = ("Retirer le marque-page du livre", "Remove book bookmark")
XML_PATH = "/sdcard/oryn-preview-qa.xml"
PASSAGE = re.compile(r"Passage (\d{3})\.")


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=30)


def find(match):
    deadline = time.monotonic() + 40
    while time.monotonic() < deadline:
        adb("shell", "uiautomator", "dump", XML_PATH)
        xml = adb("shell", "cat", XML_PATH)
        for node in ET.fromstring(xml).iter("node"):
            result = match(node)
            if result is not None:
                return result
    Path("oryn-preview-ui-failure.xml").write_bytes(xml)
    Path("oryn-preview-ui-failure.png").write_bytes(adb("exec-out", "screencap", "-p"))
    raise RuntimeError("The expected Oryn control or reading passage was not visible")


def label(*names):
    try:
        return find(lambda node: node if any(
            node.get(key) in names for key in ("text", "content-desc", "resource-id")
        ) else None)
    except RuntimeError as err:
        raise RuntimeError(f"Missing Oryn label: {names}") from err


def tap(*names):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", label(*names).attrib["bounds"]))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def passage(after=0):
    def match(node):
        passages = PASSAGE.findall(node.get("text", ""))
        return int(passages[0]) if passages and int(passages[0]) > after else None
    return find(match)


def display():
    sizes = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size").decode())
    return tuple(map(int, sizes[-1]))


def center():
    w, h = display()
    adb("shell", "input", "tap", str(w // 2), str(h // 2))


def launch():
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)


def open_retained_book():
    library = ("Bibliothèque", "Library")
    history = ("Historique des versions", "Version history")
    close = ("Fermer", "Close", "Fermer le panneau", "Close sheet")
    deadline = time.monotonic() + 55
    while time.monotonic() < deadline:
        adb("shell", "uiautomator", "dump", XML_PATH)
        xml = adb("shell", "cat", XML_PATH)
        nodes = list(ET.fromstring(xml).iter("node"))

        def labeled(node, names):
            return any(node.get(key, "") in names for key in ("text", "content-desc"))

        # A first-launch release sheet can arrive after the Home or Library
        # first frame. Inspect one snapshot, prioritize the actual sheet header,
        # and tap from that same snapshot instead of racing a second dump.
        release = any(
            node.get("text", "").startswith(("What’s new in Oryn ", "What's new in Oryn ", "Nouveautés d’Oryn ", "Nouveautés d'Oryn "))
            for node in nodes
        )
        history_open = any(
            labeled(node, history) and node.get("clickable") == "false" for node in nodes
        )
        if release or history_open:
            candidates = [node for node in nodes if labeled(node, close)]
            node = next((node for node in candidates if node.get("content-desc") in ("Close", "Fermer")), candidates[0] if candidates else None)
        elif any(PASSAGE.search(node.get("text", "")) for node in nodes):
            return
        else:
            node = next((node for node in nodes if labeled(node, BOOK)), None)
            if node is None:
                node = next((node for node in nodes if labeled(node, library) and node.get("clickable") == "true"), None)
                if node is None:
                    node = next((node for node in nodes if labeled(node, library) and node.get("content-desc") in library), None)
        if node is not None:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.attrib["bounds"]))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        time.sleep(.35)
    Path("oryn-preview-ui-failure.xml").write_bytes(xml)
    Path("oryn-preview-ui-failure.png").write_bytes(adb("exec-out", "screencap", "-p"))
    raise RuntimeError("The retained book did not reopen")


def verify_library(expected):
    adb("shell", "am", "force-stop", PACKAGE)
    launch()
    open_retained_book()
    assert passage() == expected, "The reading position changed across the restart"
    center()
    label(*BOOKMARKED)


def seed():
    launch()
    tap("Passer", "Skip")  # Require a fresh install for this fixture.
    name = TITLE + ".txt"
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory) / name
        path.write_text("\n\n".join(
            f"Passage {i:03}. Sous le pont, le reflet des fenêtres tremble sur la rivière. "
            "Le dernier train traverse la ville et le quai retrouve son silence."
            for i in range(1, 181)
        ), encoding="utf-8")
        adb("push", str(path), "/sdcard/Download/" + name)

    tap("Bibliothèque", "Library")
    tap("Importer un livre", "Import a book", "Ajouter un document", "Add a document")
    tap("Show roots", "com.google.android.documentsui:id/roots_toolbar", "Afficher les racines", "Afficher les emplacements")
    tap("Downloads", "Téléchargements")
    tap(name)
    tap(*BOOK)
    original = passage()
    w, h = display()
    adb("shell", "input", "swipe", str(w * 4 // 5), str(h // 2), str(w // 5), str(h // 2), "350")
    later = passage(after=original)
    center()
    tap(*BOOKMARK)
    label(*BOOKMARKED)
    adb("shell", "input", "keyevent", "BACK")
    verify_library(later)
    return later


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("step", choices=("seed", "verify"))
    parser.add_argument("--state", required=True, type=Path)
    args = parser.parse_args()
    serial = adb("get-serialno").decode().strip()
    if not re.fullmatch(r"emulator-\d+", serial):
        parser.error("Use a disposable emulator")
    if args.step == "seed":
        with args.state.open("x", encoding="utf-8") as file:
            json.dump({"serial": serial, "passage": seed()}, file)
        print("Previous Preview holds the imported book, passage and bookmark.")
    else:
        state = json.loads(args.state.read_text(encoding="utf-8"))
        assert state["serial"] == serial, "Verification must use the seeded emulator"
        verify_library(state["passage"])
        print("Signed upgrade retained the book, reading position and bookmark.")


if __name__ == "__main__":
    main()
