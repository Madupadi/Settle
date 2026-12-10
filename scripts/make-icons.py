"""Generate Nudge's pixel-art Pip app icons (run: python3 scripts/make-icons.py)."""
from pathlib import Path

from PIL import Image, ImageDraw

PIP = [
    "................",
    ".........SS.....",
    "........S.......",
    ".....PPPPPP.....",
    "...PPPPPPPPPP...",
    "..PPHHPPPPPPPP..",
    "..PHHPPPPPPPPP..",
    ".PPWWWPPPPWWWPP.",
    ".PPWKKPPPPWKKPP.",
    ".PPWKKPPPPWKKPP.",
    ".PCCPPPPPPPPCCP.",
    ".PPPPMPPPPMPPPP.",
    "..PPPPMMMMPPPP..",
    "..SPPPPPPPPPPS..",
    "...SSPPPPPPSS...",
    ".....SSSSSS.....",
]
COLORS = {
    "P": (255, 159, 184),
    "S": (232, 116, 150),
    "H": (255, 214, 226),
    "W": (255, 255, 255),
    "K": (43, 34, 56),
    "C": (255, 122, 147),
    "M": (43, 34, 56),
}
BG = (255, 232, 214)

OUT = Path(__file__).resolve().parent.parent / "public" / "icons"


def make(size: int, art_fraction: float) -> Image.Image:
    img = Image.new("RGB", (size, size), BG)
    draw = ImageDraw.Draw(img)
    grid = len(PIP)
    px = int(size * art_fraction) // grid
    offset = (size - px * grid) // 2
    for y, row in enumerate(PIP):
        for x, ch in enumerate(row):
            if ch in COLORS:
                x0, y0 = offset + x * px, offset + y * px
                draw.rectangle([x0, y0, x0 + px - 1, y0 + px - 1], fill=COLORS[ch])
    return img


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for size in (192, 512):
        make(size, 0.84).save(OUT / f"icon-{size}.png")
        make(size, 0.66).save(OUT / f"icon-maskable-{size}.png")
    make(180, 0.80).save(OUT / "apple-touch-icon.png")
    print("wrote", sorted(p.name for p in OUT.iterdir()))
