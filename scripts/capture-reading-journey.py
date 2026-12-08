"""Exercise the installed app on the clean CI emulator and retain actual screen captures."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from tempfile import TemporaryDirectory

PACKAGE = os.environ.get("ORYN_TEST_PACKAGE", "com.example.oryn.reader")
ACTIVITY = f"{PACKAGE}/com.example.oryn.reader.MainActivity"
OUT = Path("build/device-captures")
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=30)


def wait_for(*labels):
    deadline = time.monotonic() + 40
    while time.monotonic() < deadline:
        adb("shell", "uiautomator", "dump", "/sdcard/oryn-window.xml")
        tree = ET.fromstring(adb("shell", "cat", "/sdcard/oryn-window.xml"))
        for node in tree.iter("node"):
            if any(node.get(key) in labels for key in ("text", "content-desc", "resource-id")):
                return node
    (OUT / "missing-control.xml").write_bytes(ET.tostring(tree))
    capture("missing-control")
    raise RuntimeError(f"Missing control: {labels}")


def tap(*labels):
    node = wait_for(*labels)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.attrib["bounds"]))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def capture(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def capture_discover_themes():
    """Capture both Discover surfaces on the same emulator and restore its theme."""
    night_setting = adb("shell", "cmd", "uimode", "night").decode().strip().split()[-1]
    if night_setting not in {"yes", "no", "auto", "custom"}:
        raise RuntimeError(f"Unknown emulator theme mode: {night_setting}")
    try:
        for mode, name, config in (("no", "light", "notnight"), ("yes", "dark", "night")):
            adb("shell", "cmd", "uimode", "night", mode)
            deadline = time.monotonic() + 15
            while time.monotonic() < deadline:
                config_line = adb("shell", "am", "get-config").decode().splitlines()[0]
                if config in re.split(r"[-\s]", config_line):
                    break
                time.sleep(0.25)
            else:
                raise RuntimeError(f"Emulator did not switch to {name} mode")
            tap("Catalogues", "Catalogs")
            wait_for("À découvrir", "Featured reads")
            cover_row = wait_for("Le Tour du monde en quatre-vingts jours")
            capture(f"05-catalog-{name}")
            if name == "light":
                width = int(re.findall(r"(\d+)x\d+", adb("shell", "wm", "size").decode())[-1])
                _, y1, _, y2 = map(int, re.findall(r"\d+", cover_row.attrib["bounds"]))
                y = str((y1 + y2) // 2)
                adb("shell", "input", "swipe", str(round(width * .70)), y, str(round(width * .16)), y, "350")
                wait_for("2 / 3")
                wait_for("Alice’s Adventures in Wonderland")
                capture("05-catalog-second-light")
                tap("Livre précédent", "Previous book")
                wait_for("1 / 3")
            tap("Rechercher un livre", "Find a book")
            wait_for("Titre ou auteur…", "Title or author…")
            capture(f"05-explore-{name}")
    finally:
        adb("shell", "cmd", "uimode", "night", night_setting)


adb("shell", "am", "start", "-W", "-n", ACTIVITY)
wait_for("Passer", "Skip")
capture("01-onboarding")
tap("Passer", "Skip")
wait_for("Conseil de lecture", "Reading tip")
capture("02-home")
tap("Conseil de lecture", "Reading tip")
wait_for("Ajoute ton premier livre avec le bouton +", "Add your first book with the + button")
capture("03-reading-tip")
tap("Bibliothèque", "Library")
wait_for("Bibliothèque", "Library")
capture("04-library")
tap("Découvrir", "Discover")
wait_for("Découvrir", "Discover")
capture_discover_themes()

# Use Android's real document picker and a uniquely numbered local text.
# The same visible passage after a cold start checks restoration independently of Room.
title = "Carnet du soir"
filename = title + ".txt"
with TemporaryDirectory() as directory:
    source = Path(directory) / filename
    source.write_text("\n\n".join(
        f"Passage {number:03}. Sous le pont, le reflet des fenêtres tremble sur la rivière. "
        "Le dernier train traverse la ville et le quai retrouve son silence."
        for number in range(1, 181)
    ), encoding="utf-8")
    adb("push", str(source), "/sdcard/Download/" + filename)

tap("Bibliothèque", "Library")
tap("Importer un livre", "Import a book", "Ajouter un document", "Add a document")
tap("Show roots", "com.google.android.documentsui:id/roots_toolbar", "Afficher les racines", "Afficher les emplacements")
tap("Downloads", "Téléchargements")
tap(filename)
wait_for(title, "Open " + title, "Ouvrir " + title)
capture("06-imported-book")
wait_for("Affichage : tous les livres", "Showing all books")
capture("06-library-search")
tap("Filtrer et trier les livres", "Filter and sort books")
wait_for("Statut de lecture", "Reading status")
capture("06-library-search-filters")
adb("shell", "input", "keyevent", "4")
tap(title, "Open " + title, "Ouvrir " + title)


def visible_passage(previous=None):
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        adb("shell", "uiautomator", "dump", "/sdcard/oryn-window.xml")
        nodes = ET.fromstring(adb("shell", "cat", "/sdcard/oryn-window.xml")).iter("node")
        for node in nodes:
            text = node.get("text", "")
            if re.search(r"Passage \d{3}", text) and text != previous:
                return text
    capture("reader-stalled")
    (OUT / "reader-stalled.xml").write_bytes(adb("shell", "cat", "/sdcard/oryn-window.xml"))
    raise RuntimeError("Reader did not show the expected passage")


opening = visible_passage()
display = adb("shell", "wm", "size").decode()
w, h = map(int, re.findall(r"(\d+)x(\d+)", display)[-1])
adb("shell", "input", "swipe", str(w * 4 // 5), str(h // 2),
    str(w // 5), str(h // 2), "350")
later = visible_passage(previous=opening)
capture("07-reading")
adb("shell", "input", "keyevent", "BACK")
wait_for(title, "Open " + title, "Ouvrir " + title)
adb("shell", "am", "force-stop", PACKAGE)
adb("shell", "am", "start", "-W", "-n", ACTIVITY)
tap("Bibliothèque", "Library")
tap(title, "Open " + title, "Ouvrir " + title)
assert visible_passage() == later, "Reader reopened at a different passage"
capture("08-restored-passage")

adb("shell", "input", "tap", str(w // 2), str(h // 2))
tap("Typographie", "Typography")
wait_for("Police", "Font")
capture("09-reader-typography")
# On a compact display the live sample is below the last font choice.
adb("shell", "input", "swipe", str(w // 2), str(h * 4 // 5), str(w // 2), str(h // 2), "600")
wait_for("La lumière traverse les pages du livre ouvert.", "Light falls across the pages of the open book.")
capture("10-live-sample")
