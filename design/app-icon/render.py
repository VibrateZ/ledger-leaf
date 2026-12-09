"""用 Edge 无头模式把 SVG 栅格化为 PNG，再用 Pillow 导出各尺寸。"""
import subprocess
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
TMP = OUT / ".render-profile"


def shot(svg: Path, png: Path, size=1024, transparent=False):
    # 用 HTML 包一层，保证 0 边距、透明背景
    html = png.with_suffix(".tmp.html")
    html.write_text(
        f"<!doctype html><html><head><style>html,body{{margin:0;padding:0;background:transparent;overflow:hidden}}"
        f"img{{display:block;width:{size}px;height:{size}px}}</style></head>"
        f"<body><img src='{svg.as_uri()}'></body></html>",
        encoding="utf-8",
    )
    args = [
        EDGE, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
        f"--user-data-dir={TMP}", f"--window-size={size},{size}",
        f"--screenshot={png}", "--force-device-scale-factor=1",
    ]
    if transparent:
        args.append("--default-background-color=00000000")
    args.append(html.as_uri())
    subprocess.run(args, check=True, capture_output=True, timeout=60)
    html.unlink(missing_ok=True)


def main():
    subprocess.run([sys.executable, str(OUT / "generate_icon.py")], check=True)
    png = OUT / "png"
    png.mkdir(exist_ok=True)
    svg = OUT / "svg"
    jobs = [
        ("icon_full_108", False),
        ("icon_store_square", False),
        ("icon_squircle", True),
        ("icon_foreground", True),
        ("icon_monochrome", True),
    ]
    for name, tr in jobs:
        shot(svg / f"{name}.svg", png / f"{name}_1024.png", 1024, tr)
        print("rendered", name)

    # Google Play 商店图标 512×512（全幅方形，Play 自动加圆角）
    Image.open(png / "icon_store_square_1024.png").convert("RGB").resize((512, 512), Image.LANCZOS).save(
        png / "play_store_512.png"
    )
    # 传统 mipmap（minSdk 26 实际走自适应图标，这里仅作备用 / 外部展示）
    sq = Image.open(png / "icon_squircle_1024.png").convert("RGBA")
    for dpi, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = png / "legacy"
        d.mkdir(parents=True, exist_ok=True)
        sq.resize((px, px), Image.LANCZOS).save(d / f"ic_launcher_{dpi}_{px}.png")
    print("done")


if __name__ == "__main__":
    main()
