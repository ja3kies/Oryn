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


def visible_state(groups):
    def match(node):
        for state, labels in groups:
            if any(node.get(key) in labels for key in ("text", "content-desc")):
                return state
        return None
    return find(match)


def open_retained_book():
    library = ("Bibliothèque", "Library")
    history = ("Historique des versions", "Version history")
    # An installed Preview may show release history on the first cold launch.
    # Dismiss only that known sheet, and still require the real book, bookmark
    # and exact reading passage. The second branch also covers an async opening.
    for _ in range(3):
        state = visible_state((("book", BOOK), ("history", history), ("library", library)))
        if state == "library":
            tap(*library)
            state = visible_state((("book", BOOK), ("history", history)))
        if state == "book":
            tap(*BOOK)
            return
        tap("Fermer", "Close")
    raise RuntimeError("The installed Preview history sheet could not be dismissed")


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
