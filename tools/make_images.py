"""Draws the widget's images: the neon glow (today's with a line of 2 dp), today's line on its own, and with
the bar against the card's start side for an event that is on now (mirrored for a right-to-left language),
the pill, the header line (also in the logo's colours) and the soft background, Sunset's edge and sun, and
Ticket's stub, paper, date plate and dotted line.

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


def nine_patch(image, stretch_x, *stretch_y, padding=True):
    """Stretches [stretch_x] and each of [stretch_y]. Without [padding] the image gives its view none."""
    out = Image.new('RGBA', (image.width + 2, image.height + 2), (0, 0, 0, 0))
    out.paste(image, (1, 1))
    draw = ImageDraw.Draw(out)
    draw.line([(1 + stretch_x[0], 0), (stretch_x[1], 0)], fill=(0, 0, 0, 255))
    for start, end in stretch_y:
        draw.line([(0, 1 + start), (0, end)], fill=(0, 0, 0, 255))
    if not padding:
        draw.line([(1, out.height - 1), (image.width, out.height - 1)], fill=(0, 0, 0, 255))
        draw.line([(out.width - 1, 1), (out.width - 1, image.height)], fill=(0, 0, 0, 255))
    return out


def fade_to_edge(size, reach_x, reach_y, inset_y=0):
    """1 inside, falling to 0 at the image's edge, so a glow never ends in a hard line. [inset_y] moves the
    vertical zero that many pixels inside the edge: a small space setting cuts the image off there."""
    w, h = size
    out = Image.new('L', size)
    out.putdata([round(255 * min(1, (min(x, w - 1 - x)) / reach_x)
                      * min(1, max(0, min(y, h - 1 - y) - inset_y) / reach_y))
                 for y in range(h) for x in range(w)])
    return out


def glow(outer_blur, inner_blur, strength, line=1, outer_strength=None, bar=0, mirror=False, fade_inset=0,
         light=True):
    """The glowing border around a card, white so that the widget can tint it with the event's colour.
    [line] is the border's width in dp, [strength] the inner light's and [outer_strength] the outer
    light's ([strength] when None). [bar] is the width in dp of a solid bar against the card's start
    side, as high as the card and cut by its round corners; [mirror] puts it on the other side.
    [fade_inset] is how far inside the top and bottom edge the outer light fades to 0, in dp: at the
    default space the view cuts the image there, so the light must be gone by then. Without [light]
    the image holds the border and the bar alone."""
    core = 2 * RADIUS + 4
    size = ((core + 2 * SIDE) * S, (core + 2 * EDGE) * S)
    box = (SIDE * S, EDGE * S, size[0] - SIDE * S, size[1] - EDGE * S)
    card = shape(size, box, RADIUS * S)
    inside = shape(size, (box[0] + line * S, box[1] + line * S, box[2] - line * S, box[3] - line * S),
                   (RADIUS - line) * S)
    border = ImageChops.subtract(card, inside)
    outer = card.filter(ImageFilter.GaussianBlur(outer_blur * S / 2))
    outer = ImageChops.multiply(scaled(outer, outer_strength if outer_strength is not None else strength),
                                ImageChops.invert(card))
    outer = ImageChops.multiply(outer, fade_to_edge(size, SIDE * S * 0.6, EDGE * S * 0.6, fade_inset * S))
    inner = ImageChops.invert(inside).filter(ImageFilter.GaussianBlur(inner_blur * S / 2))
    inner = ImageChops.multiply(scaled(inner, strength), inside)
    alpha = ImageChops.lighter(ImageChops.lighter(outer, inner), border) if light else border
    if bar:
        strip = Image.new('L', size, 0)
        ImageDraw.Draw(strip).rectangle([box[0], box[1], box[0] + bar * S - 1, box[3]], fill=255)
        alpha = ImageChops.lighter(alpha, ImageChops.multiply(strip, card))
    content = white(alpha)
    if mirror:
        content = content.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    mid_x, mid_y = size[0] // 2, size[1] // 2
    return nine_patch(content, (mid_x - 2, mid_x + 2), (mid_y - 2, mid_y + 2))


def pill():
    size = (16 * S, 24 * S)
    bar = shape(size, (6 * S, 6 * S, 10 * S, 18 * S), 2 * S)
    halo = scaled(bar.filter(ImageFilter.GaussianBlur(3 * S)), 0.9)
    return nine_patch(white(ImageChops.lighter(bar, halo)), (7 * S, 9 * S), (11 * S, 13 * S))


def soft_background():
    # Soft over the last 4 dp of the widget: the blur reaches 2 dp to each side of the box, 2 dp in
    inset, radius, blur = 2, 24, 2
    side = 2 * (inset + radius + blur) + 8
    size = (side * S, side * S)
    box = (inset * S, inset * S, size[0] - inset * S, size[1] - inset * S)
    alpha = shape(size, box, radius * S).filter(ImageFilter.GaussianBlur(blur * S / 2))
    # The colour is BACKGROUND_COLOR in WidgetStyle.kt
    image = Image.new('RGBA', size, (10, 8, 24, 0))
    image.putalpha(alpha)
    mid = size[0] // 2
    return nine_patch(image, (mid - 3, mid + 3), (mid - 3, mid + 3))


def header_line(stops=((255, 79, 216), (0, 229, 255))):
    """The line under the top bar: a 1 dp row with a glow, fading out at both ends. [stops] are the
    gradient's colours, evenly spaced: pink to cyan for Synth, the logo's orange to red for RSVP."""
    w, h = 128 * S, 17 * S
    glow_row = Image.new('L', (w, h), 0)
    ImageDraw.Draw(glow_row).rectangle([0, 8 * S, w, 9 * S - 1], fill=255)
    halo = scaled(glow_row.filter(ImageFilter.GaussianBlur(4 * S)), 4.0)
    out = Image.new('RGBA', (w, h))
    pixels = []
    for y in range(h):
        for x in range(w):
            t = x / (w - 1) * (len(stops) - 1)
            i = min(int(t), len(stops) - 2)
            colour = tuple(round(a + (b - a) * (t - i)) for a, b in zip(stops[i], stops[i + 1]))
            alpha = 230 if 8 * S <= y < 9 * S else halo.getpixel((x, y)) * 0.6
            ends = min(1, x / (w * 0.06), (w - 1 - x) / (w * 0.06))
            pixels.append((*colour, round(alpha * ends)))
    out.putdata(pixels)
    return out


def sunset_edge():
    """Sunset's edge of today's card: 1.5 dp, yellow over orange to pink. The whole middle stretches, so the
    colours span the card."""
    size = (128 * S, 40 * S)
    card = shape(size, (0, 0, size[0], size[1]), 14 * S)
    inset = round(1.5 * S)
    inside = shape(size, (inset, inset, size[0] - inset, size[1] - inset), (14 - 1.5) * S)
    image = blend(size, ((0, (255, 211, 92)), (0.5, (255, 138, 92)), (1, (255, 95, 168))), across=True)
    image.putalpha(ImageChops.subtract(card, inside))
    return nine_patch(image, (15 * S, size[0] - 15 * S), (18 * S, size[1] - 18 * S), padding=False)


def blend(size, stops, across):
    """Returns an image of a gradient through [stops] of (place from 0 to 1, colour)."""
    w, h = size
    length = w if across else h

    def at(t):
        for (start, a), (end, b) in zip(stops, stops[1:]):
            if t <= end:
                part = max(0, t - start) / (end - start)
                return tuple(round(x + (y - x) * part) for x, y in zip(a, b))
        return stops[-1][1]

    line = Image.new('RGBA', (length, 1))
    line.putdata([(*at(i / (length - 1)), 255) for i in range(length)])
    if not across:
        line = line.transpose(Image.Transpose.ROTATE_270)
    return line.resize(size)


def sunset_sun():
    """Sunset's refresh button: a sun of 48 dp with two cuts low in it."""
    side = 48 * S
    mask = shape((side, side), (0, 0, side, side), side / 2)
    draw = ImageDraw.Draw(mask)
    for top, bottom in ((0.68, 0.72), (0.80, 0.85), (0.91, 1.0)):
        draw.rectangle([0, round(top * side), side, round(bottom * side)], fill=0)
    image = blend((side, side), ((0, (255, 211, 92)), (0.55, (255, 138, 92)), (1, (255, 95, 168))), across=False)
    image.putalpha(mask)
    return image


def notched(size, box, radius, holes, hole):
    """A rounded card with round holes of radius [hole] at [holes], all in pixels: half a ticket's notch each."""
    big = Image.new('L', (size[0] * AA, size[1] * AA), 0)
    draw = ImageDraw.Draw(big)
    draw.rounded_rectangle([v * AA for v in box], radius * AA, fill=255)
    for x, y in holes:
        r = hole * AA
        draw.ellipse([x * AA - r, y * AA - r, x * AA + r, y * AA + r], fill=0)
    return big.resize(size, Image.Resampling.LANCZOS)


def ticket_half(left):
    """The stub (left) or the paper of a ticket: round outer corners, and half a notch at each inner corner."""
    w, h, r = 40 * S, 40 * S, 8 * S
    # The inner side is square: the card runs on past the image
    box = (0, 0, w + r, h) if left else (-r, 0, w, h)
    x = w if left else 0
    mask = notched((w, h), box, r, ((x, 0), (x, h)), 5.5 * S)
    return nine_patch(white(mask), (18 * S, 22 * S), (18 * S, 22 * S), padding=False)


def ticket_stub_bare():
    """The stub without a time: the same band, narrow, so that it leaves the title its room. Only the flat
    middle stretches: of the 18 dp the corner takes 8 and the notch 5.5."""
    w, h, r = 18 * S, 40 * S, 8 * S
    mask = notched((w, h), (0, 0, w + r, h), r, ((w, 0), (w, h)), 5.5 * S)
    return nine_patch(white(mask), (9 * S, 11 * S), (18 * S, 22 * S), padding=False)


def ticket_date():
    """Ticket's plate behind the date, with a notch in the middle of each side."""
    w, h = 64 * S, 48 * S
    mask = notched((w, h), (0, 0, w, h), 8 * S, ((0, h // 2), (w, h // 2)), 6.5 * S)
    image = Image.new('RGBA', (w, h), (251, 251, 254, 0))
    image.putalpha(mask)
    # Both sides of the notch stretch alike, so that it stays in the middle
    return nine_patch(image, (28 * S, 36 * S), (10 * S, 14 * S), (34 * S, 38 * S), padding=False)


def ticket_dot():
    out = Image.new('RGBA', (2 * S, 4 * S), (0, 0, 0, 0))
    ImageDraw.Draw(out).ellipse([0, 0, 2 * S - 1, 2 * S - 1], fill=(69, 64, 95, 255))
    return out


if __name__ == '__main__':
    res = Path(sys.argv[1])
    folder = res / 'drawable-xxhdpi'
    folder.mkdir(parents=True, exist_ok=True)
    # Today: a line of 2 dp, the outer light stronger than the inner. On now: also a bar of 6 dp against the
    # card's start side, mirrored for a right-to-left language. The outer light fades to 0 2 dp inside the
    # image's top and bottom edge, where the view cuts it at the default space.
    # line_today and line_now are the line and the bar alone: the widget draws them above the card's white,
    # which would pale them, and under the card, so that its focus ring stays on top
    today = dict(outer_blur=18, inner_blur=7, strength=0.6, line=2, outer_strength=0.9, fade_inset=2)
    images = {
        'glow_today.9': glow(**today), 'glow_other.9': glow(10, 3, 0.33),
        'line_today.9': glow(**today, light=False), 'line_now.9': glow(**today, bar=6, light=False),
        'pill_glow.9': pill(),
        'soft_background.9': soft_background(), 'header_line': header_line(),
        'header_line_logo': header_line(((255, 162, 74), (255, 112, 64), (255, 77, 66))),
        'sunset_edge.9': sunset_edge(), 'sunset_sun': sunset_sun(), 'ticket_stub.9': ticket_half(True),
        'ticket_stub_bare.9': ticket_stub_bare(),
        'ticket_paper.9': ticket_half(False), 'ticket_date.9': ticket_date(), 'ticket_dot': ticket_dot(),
    }
    for name, image in images.items():
        image.save(folder / f'{name}.png', optimize=True)
        print(f'{name}.png', image.size, (folder / f'{name}.png').stat().st_size, 'bytes')
    rtl = res / 'drawable-ldrtl-xxhdpi'
    rtl.mkdir(parents=True, exist_ok=True)
    mirrored = glow(**today, bar=6, mirror=True, light=False)
    mirrored.save(rtl / 'line_now.9.png', optimize=True)
    print('drawable-ldrtl-xxhdpi/line_now.9.png', mirrored.size, (rtl / 'line_now.9.png').stat().st_size, 'bytes')
