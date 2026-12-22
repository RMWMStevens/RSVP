"""Draws the widget's stretchable images: the neon glow, the pill, the header line and the soft background.

Run from the repo root: python tools/make_images.py app/src/main/res (needs Pillow). The images are for
density xxhdpi (3 px per dp), and are committed: the build does not run this.
A .9.png is a nine-patch: Android stretches only the parts marked by the black pixels on its left and top edge.
The glow images are white: the widget gives them the event's colour, so one image serves every colour.
"""
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

S = 3          # px per dp
AA = 4         # drawn this much larger, then scaled down, for smooth curves
RADIUS = 14    # card corner, dp
SIDE, EDGE = 10, 5  # room for the glow beside and above/below the card, dp


def shape(size, box, radius):
    big = Image.new('L', (size[0] * AA, size[1] * AA), 0)
    ImageDraw.Draw(big).rounded_rectangle([round(v * AA) for v in box], radius * AA, fill=255)
    return big.resize(size, Image.Resampling.LANCZOS)


def scaled(mask, factor):
    return mask.point([min(255, round(i * factor)) for i in range(256)])


def white(alpha):
    image = Image.new('RGBA', alpha.size, (255, 255, 255, 0))
    image.putalpha(alpha)
    return image


def nine_patch(image, stretch_x, stretch_y):
    out = Image.new('RGBA', (image.width + 2, image.height + 2), (0, 0, 0, 0))
    out.paste(image, (1, 1))
    draw = ImageDraw.Draw(out)
    draw.line([(1 + stretch_x[0], 0), (stretch_x[1], 0)], fill=(0, 0, 0, 255))
    draw.line([(0, 1 + stretch_y[0]), (0, stretch_y[1])], fill=(0, 0, 0, 255))
    return out


def fade_to_edge(size, reach_x, reach_y):
    """1 inside, falling to 0 at the image's edge, so a glow never ends in a hard line."""
    w, h = size
    out = Image.new('L', size)
    out.putdata([round(255 * min(1, (min(x, w - 1 - x)) / reach_x) * min(1, (min(y, h - 1 - y)) / reach_y))
                 for y in range(h) for x in range(w)])
    return out


def glow(outer_blur, inner_blur, strength):
    core = 2 * RADIUS + 4
    size = ((core + 2 * SIDE) * S, (core + 2 * EDGE) * S)
    box = (SIDE * S, EDGE * S, size[0] - SIDE * S, size[1] - EDGE * S)
    card = shape(size, box, RADIUS * S)
    inside = shape(size, (box[0] + S, box[1] + S, box[2] - S, box[3] - S), (RADIUS - 1) * S)
    border = ImageChops.subtract(card, inside)
    outer = card.filter(ImageFilter.GaussianBlur(outer_blur * S / 2))
    outer = ImageChops.multiply(scaled(outer, strength), ImageChops.invert(card))
    outer = ImageChops.multiply(outer, fade_to_edge(size, SIDE * S * 0.6, EDGE * S * 0.6))
    inner = ImageChops.invert(inside).filter(ImageFilter.GaussianBlur(inner_blur * S / 2))
    inner = ImageChops.multiply(scaled(inner, strength), inside)
    alpha = ImageChops.lighter(ImageChops.lighter(outer, inner), border)
    mid_x, mid_y = size[0] // 2, size[1] // 2
    return nine_patch(white(alpha), (mid_x - 2, mid_x + 2), (mid_y - 2, mid_y + 2))


def pill():
    size = (16 * S, 24 * S)
    bar = shape(size, (6 * S, 6 * S, 10 * S, 18 * S), 2 * S)
    halo = scaled(bar.filter(ImageFilter.GaussianBlur(3 * S)), 0.9)
    return nine_patch(white(ImageChops.lighter(bar, halo)), (7 * S, 9 * S), (11 * S, 13 * S))


def soft_background():
    inset, radius, blur = 6, 28, 6
    side = 2 * (inset + radius + blur) + 8
    size = (side * S, side * S)
    box = (inset * S, inset * S, size[0] - inset * S, size[1] - inset * S)
    alpha = shape(size, box, radius * S).filter(ImageFilter.GaussianBlur(blur * S / 2))
    # The colour is BACKGROUND_COLOUR in WidgetStyle.kt
    image = Image.new('RGBA', size, (10, 8, 24, 0))
    image.putalpha(alpha)
    mid = size[0] // 2
    return nine_patch(image, (mid - 3, mid + 3), (mid - 3, mid + 3))


def header_line():
    w, h = 128 * S, 17 * S
    glow_row = Image.new('L', (w, h), 0)
    ImageDraw.Draw(glow_row).rectangle([0, 8 * S, w, 9 * S - 1], fill=255)
    halo = scaled(glow_row.filter(ImageFilter.GaussianBlur(4 * S)), 4.0)
    out = Image.new('RGBA', (w, h))
    pixels = []
    for y in range(h):
        for x in range(w):
            t = x / (w - 1)
            colour = tuple(round(a + (b - a) * t) for a, b in zip((255, 79, 216), (0, 229, 255)))
            alpha = 230 if 8 * S <= y < 9 * S else halo.getpixel((x, y)) * 0.6
            ends = min(1, x / (w * 0.06), (w - 1 - x) / (w * 0.06))
            pixels.append((*colour, round(alpha * ends)))
    out.putdata(pixels)
    return out


if __name__ == '__main__':
    folder = Path(sys.argv[1]) / 'drawable-xxhdpi'
    folder.mkdir(parents=True, exist_ok=True)
    images = {
        'glow_today.9': glow(14, 7, 0.6), 'glow_other.9': glow(10, 3, 0.33), 'pill_glow.9': pill(),
        'soft_background.9': soft_background(), 'header_line': header_line(),
    }
    for name, image in images.items():
        image.save(folder / f'{name}.png', optimize=True)
        print(f'{name}.png', image.size, (folder / f'{name}.png').stat().st_size, 'bytes')
