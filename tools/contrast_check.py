"""Contrast of the built screens, calculated from pixels of the Zenfone screenshots (WCAG 2.2).

For each region: the pixels are sorted by luminance and the darkest and lightest twentieths are averaged,
which gives the cores of the text and the background with little antialiasing mixed in. Thin text has many
edge pixels, so averaging a tenth would pull the text cluster towards the background and understate the
contrast (the checked choice button in the phone's light theme measures 4.2:1 that way, 5.7:1 here).

The boxes come from a uiautomator dump of the same screen state as the picture. The panel picture is
cropped (the top 153 px are cut off), so its boxes are 153 px higher than the dump's.

Run: python tools/contrast_check.py [folder with the pictures]
The pictures are the Zenfone screenshots of the app screen, the settings panel and a dialog, kept outside
the repo. The default folder is the note's built/ folder for Roel, whose lasting copies carry date-prefixed
names (20261225-r10-*), so the checks below use those names; pass a folder to check other copies.
Exits with status 1 when any pair measures under the needed contrast, so a caller (CI, the autopilot) can
read the exit code; it prints FAIL for each such pair either way.
"""
import sys
from PIL import Image

FOLDER = sys.argv[1] if len(sys.argv) > 1 else r'C:/Dev/( local )/RSVP-mockups/20261225-pixel-findings/built'

failures = 0


def luminance(rgb):
    def linear(c):
        c = c / 255.0
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = rgb
    return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def check(image, name, box, needed):
    global failures
    im = Image.open(f'{FOLDER}/{image}').convert('RGB')
    pixels = sorted(im.crop(box).get_flattened_data(), key=luminance)
    # The darkest and lightest twentieths: the cores of the text and the background
    n = max(1, len(pixels) // 20)
    dark = tuple(sum(c[i] for c in pixels[:n]) // n for i in range(3))
    light = tuple(sum(c[i] for c in pixels[-n:]) // n for i in range(3))
    found = contrast(dark, light)
    verdict = 'pass' if found >= needed else 'FAIL'
    if found < needed:
        failures += 1
    print(f'{verdict} {name}: {found:.2f}:1 (need {needed}) dark={dark} light={light}')


# The app screen in the logo's colours, dark phone theme (boxes from a uiautomator dump)
check('20261225-r10-app-logoed-dark.png', 'app title, white on navy', (260, 200, 680, 300), 4.5)
check('20261225-r10-app-logoed-dark.png', 'app button text, navy on orange', (250, 1575, 480, 1680), 4.5)
check('20261225-r10-app-logoed-dark.png', 'app step body, white on card', (250, 1395, 960, 1520), 4.5)
check('20261225-r10-app-logoed-dark.png', 'app choice unchosen, soft white on navy', (80, 1905, 350, 2010), 4.5)
check('20261225-r10-app-logoed-dark.png', 'app choice chosen, orange on navy', (375, 1905, 590, 2010), 4.5)
# The app screen in the phone's colours: the choice buttons in both phone themes
check('20261225-r10-app-phone-dark.png', 'phone choice chosen, accent on dark', (90, 1715, 380, 1810), 4.5)
check('20261225-r10-app-phone-dark.png', 'phone choice unchosen, soft text on dark', (445, 1715, 600, 1810), 4.5)
check('20261225-r10-app-phone-light.png', 'phone choice chosen, accent on light', (90, 1715, 380, 1810), 4.5)
check('20261225-r10-app-phone-light.png', 'phone choice unchosen, soft text on light', (445, 1715, 600, 1810), 4.5)
# The settings panel in the logo's colours (cropped: the top 153 px are cut off)
check('20261225-r10-panel-logoed.png', 'panel Done, orange on navy', (865, 1130, 965, 1175), 4.5)
check('20261225-r10-panel-logoed.png', 'panel tab chosen, orange on navy', (485, 1460, 595, 1505), 4.5)
check('20261225-r10-panel-logoed.png', 'panel tab unchosen, soft white on navy', (55, 1430, 365, 1535), 4.5)
check('20261225-r10-panel-logoed.png', 'panel style chosen, orange on navy', (55, 1670, 250, 1775), 4.5)

if failures:
    print(f'{failures} pairs under the needed contrast')
    sys.exit(1)
