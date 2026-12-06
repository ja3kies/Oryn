"""Protect the identical silhouette across the two Android launcher layers."""
from pathlib import Path
from struct import unpack
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"
SVG = "{http://www.w3.org/2000/svg}"


def main():
    master = ET.parse(ROOT / "docs/ux/oryn-bookfold.svg").getroot()
    paths = [item.attrib["d"] for item in master.findall(SVG + "path")]
    assert len(paths) == 3, "The two page faces and paper return require three contours"
    for layer in ("foreground", "monochrome"):
        vector = ET.parse(RES / f"drawable/ic_launcher_{layer}.xml").getroot()
        assert vector.attrib[ANDROID + "viewportWidth"] == vector.attrib[ANDROID + "viewportHeight"] == "108"
        assert [p.attrib[ANDROID + "pathData"] for p in vector.findall("path")] == paths, layer
        if layer == "monochrome":
            themed = vector.findall("path")
            assert [p.get(ANDROID + "fillAlpha", "1") for p in themed] == ["0.62", "1", "1"]
    for name in ("ic_launcher", "ic_launcher_round"):
        adaptive = ET.parse(RES / f"mipmap-anydpi-v26/{name}.xml").getroot()
        assert adaptive.tag == "adaptive-icon"
        for layer in ("background", "foreground", "monochrome"):
            assert adaptive.find(layer).attrib[ANDROID + "drawable"] == f"@drawable/ic_launcher_{layer}"
        for density, size in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
            with (RES / f"mipmap-{density}/{name}.png").open("rb") as png:
                assert png.read(8) == b"\x89PNG\r\n\x1a\n"
                assert png.read(8)[4:] == b"IHDR"
                assert unpack(">IIBB", png.read(10)) == (size, size, 8, 6), (name, density)
    print("Oryn launcher: 3 matching contours, 2 adaptive icons, 10 RGBA legacy exports.")


if __name__ == "__main__":
    main()
