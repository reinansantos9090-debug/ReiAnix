"""Create the developer-mode Roku ZIP using the existing ReiAnix brand artwork."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import io
import argparse
from PIL import Image, ImageOps
from locales import dictionaries

ROOT = Path(__file__).resolve().parents[2]
CHANNEL = ROOT / "roku/channel"
ART = ROOT / "android/app/src/main/res/drawable-nodpi/reianix_launcher_art.webp"

def build(output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    art = Image.open(ART).convert("RGBA")
    sizes = {
        "icon-fhd.png": (540, 405), "icon-hd.png": (290, 218),
        "splash-hd.png": (1280, 720), "splash-sd.png": (720, 480),
        "splash-fhd.png": (1920, 1080),
    }
    with ZipFile(output, "w", ZIP_DEFLATED) as archive:
        for code, data in dictionaries():
            archive.writestr(f"locales/{code}.json", data)
        placeholder = Image.new("RGB", (228, 342), "#252e40")
        logo = ImageOps.contain(art, (180, 180))
        placeholder.paste(logo, ((228 - logo.width) // 2, (342 - logo.height) // 2), logo)
        data = io.BytesIO()
        placeholder.save(data, format="PNG")
        archive.writestr("images/poster-placeholder.png", data.getvalue())
        for path in sorted(CHANNEL.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(CHANNEL).as_posix())
        for name, (width, height) in sizes.items():
            canvas = Image.new("RGBA", (width, height), "#10131b")
            logo = ImageOps.contain(art, (int(width * .72), int(height * .78)))
            canvas.alpha_composite(logo, ((width-logo.width)//2, (height-logo.height)//2))
            data = io.BytesIO()
            canvas.convert("RGB").save(data, format="PNG")
            archive.writestr("images/" + name, data.getvalue())
    with ZipFile(output) as archive:
        assert archive.testzip() is None
        assert "manifest" in archive.namelist()
        assert "source/main.brs" in archive.namelist()
        for line in (CHANNEL / "manifest").read_text().splitlines():
            if "=pkg:/" in line:
                assert line.split("=pkg:/", 1)[1] in archive.namelist()

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=ROOT / "roku/dist/ReiAnix-TV.zip")
    build(parser.parse_args().output)
