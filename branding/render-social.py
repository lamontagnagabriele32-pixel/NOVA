"""Render the versioned 1200×630 social card with Pillow and an installed sans serif."""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("font", type=Path, help="Path to a bold TrueType font")
args = parser.parse_args()

image = Image.new("RGB", (1200, 630), "#101222")
draw = ImageDraw.Draw(image)
for radius in range(275, 44, -1):
    level = (275 - radius) / 230
    draw.ellipse((928 - radius, 315 - radius, 928 + radius, 315 + radius),
                 fill=(int(16 + 24 * level), int(18 + 14 * level), int(34 + 42 * level)))
for radius in (170, 202):
    draw.ellipse((928-radius, 315-radius, 928+radius, 315+radius), outline="#4c4175", width=2)
draw.line([(928, 173), (1052, 244), (1052, 386), (928, 457), (804, 386), (804, 244), (928, 173)],
          fill="#a48aff", width=4)
draw.line([(857, 385), (857, 246), (998, 385), (998, 246)], fill="#b7a1ff", width=20)
draw.line((1055, 169, 1091, 169), fill="#c6b7ff", width=4)
draw.line((1073, 151, 1073, 187), fill="#c6b7ff", width=4)
for position, label, size, color in (
    ((72, 145), "NOVA", 75, "#bdadff"),
    ((72, 260), "Independent Minecraft", 49, "#f3f1ff"),
    ((72, 322), "Mod Loader", 49, "#f3f1ff"),
    ((72, 443), "JAVA EDITION  /  IN DEVELOPMENT", 22, "#bfc4df"),
):
    draw.text(position, label, fill=color, font=ImageFont.truetype(str(args.font), size))
image.save(Path(__file__).parent / "assets" / "nova-social.png", optimize=True)
