#!/usr/bin/env python3
"""Generates the high-definition artwork of the ARG attachment screen.

Every file is written into this mod's own resource namespace:

    common/src/main/resources/assets/arg_weaponry/textures/gui/attachments/
        panels/       the connected interface: outer panel, header, footer, inner cards
        slots/        the three row states of the slot list and the attachment list
        attachments/  the "equipped" badge of an installed attachment
        decorations/  wordmark, slashes, title accent, hairline, keycap, preview frame
        icons/        256x256 category icons and the small check mark

The artwork is authored at a high resolution and downsampled with Lanczos, so it stays crisp
when the GUI scales the nine-slice frames down to a handful of screen pixels. Nothing here is
loaded at runtime: the script is a development tool, the PNGs it produces are what ships.
"""

import os

from PIL import Image, ImageDraw, ImageFilter

# Supersampling factor: every coordinate below is written in final-texture pixels and
# multiplied by this, so curves and hairlines are anti-aliased after the Lanczos downscale.
S = 4

ROOT = ("common/src/main/resources/assets/arg_weaponry/textures/gui/attachments/")

# The ARG palette, in 0-255 RGBA.
NEAR_BLACK = (9, 7, 13, 236)
CHARCOAL = (22, 18, 31, 214)
CHARCOAL_DEEP = (15, 12, 21, 226)
BORDER_PURPLE = (176, 120, 244)
BORDER_FAINT = (255, 255, 255)
ACCENT = (176, 108, 240)
ACCENT_BRIGHT = (214, 156, 255)
ICON_LIGHT = (232, 226, 244, 255)
ICON_SHADE = (150, 141, 172, 255)


def px(value):
    return int(round(value * S))


def blank(width, height):
    return Image.new("RGBA", (width * S, height * S), (0, 0, 0, 0))


def finished(image, width, height):
    return image.resize((width, height), Image.LANCZOS)


def save(image, name):
    path = ROOT + name + ".png"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path, optimize=True)
    print("wrote", path, image.size)


def vertical_gradient(width, height, top, bottom):
    """A vertical RGBA gradient at the supersampled canvas size."""
    image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    for y in range(height):
        t = y / max(1, height - 1)
        colour = tuple(int(round(top[i] + (bottom[i] - top[i]) * t)) for i in range(4))
        draw.line([(0, y), (width, y)], fill=colour)
    return image


def rounded_mask(width, height, radius, inset=0, corners=(True, True, True, True)):
    mask = Image.new("L", (width, height), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        (inset, inset, width - 1 - inset, height - 1 - inset),
        radius=radius, fill=255, corners=corners)
    return mask


def rounded_outline(width, height, radius, inset, thickness):
    """A rounded rectangle outline as an alpha mask, drawn as the difference of two masks."""
    outer = rounded_mask(width, height, radius, inset)
    inner = rounded_mask(width, height, max(0, radius - thickness), inset + thickness)
    outside_inner = inner.point(lambda v: 255 - v)
    return Image.composite(outer, Image.new("L", (width, height), 0), outside_inner)


def glow(width, height, radius, inset, blur, colour):
    """A soft, blurred rounded rectangle used for the selection halo."""
    mask = rounded_mask(width, height, radius, inset).filter(ImageFilter.GaussianBlur(blur))
    layer = Image.new("RGBA", (width, height), colour[:3] + (255,))
    layer.putalpha(mask.point(lambda v: int(v * colour[3] / 255)))
    return layer


def tinted(mask, colour):
    layer = Image.new("RGBA", mask.size, colour[:3] + (255,))
    layer.putalpha(mask.point(lambda v: int(v * colour[3] / 255)))
    return layer


def over(base, layer):
    return Image.alpha_composite(base, layer)


def with_alpha(colour, alpha):
    return colour[:3] + (alpha,)


# --------------------------------------------------------------------------------------------
# Panels: the outer surface, the header and footer bands and the inner cards.
#
# The geometry is square on purpose: straight 90-degree corners, one hairline frame drawn from the
# sheet's four texels and a second, quieter inset line that reads as a machined edge. No corner
# radius is authored anywhere, so a nine-slice can never round a panel off.
# --------------------------------------------------------------------------------------------

FRAME = 4          # texels of the outer hairline in a 256-pixel sheet
INSET_LINE = 12    # texels from the edge to the inner hairline


def rect_mask(width, height, inset=0, chamfer=0, corners=(True, True, True, True)):
    """A rectangle mask with optional 45-degree corner cuts: the angled alternative to a radius."""
    mask = Image.new("L", (width, height), 0)
    left, top = inset, inset
    right, bottom = width - 1 - inset, height - 1 - inset
    if chamfer <= 0 or not any(corners):
        ImageDraw.Draw(mask).rectangle([left, top, right, bottom], fill=255)
        return mask
    cut = chamfer
    points = []
    # top-left
    points += [(left + (cut if corners[0] else 0), top)]
    # top-right
    points += [(right - (cut if corners[1] else 0), top)]
    if corners[1]:
        points += [(right, top + cut)]
    points += [(right, bottom - (cut if corners[2] else 0))]
    if corners[2]:
        points += [(right - cut, bottom)]
    points += [(left + (cut if corners[3] else 0), bottom)]
    if corners[3]:
        points += [(left, bottom - cut)]
    points += [(left, top + (cut if corners[0] else 0))]
    ImageDraw.Draw(mask).polygon(points, fill=255)
    return mask


def rect_outline(width, height, inset, thickness, chamfer=0, corners=(True, True, True, True)):
    outer = rect_mask(width, height, inset, chamfer, corners)
    inner = rect_mask(width, height, inset + thickness, max(0, chamfer - thickness), corners)
    return Image.composite(outer, Image.new("L", (width, height), 0),
                           inner.point(lambda v: 255 - v))


def panel_texture(width, height, top, bottom, border, border_alpha, frame=FRAME,
                  inset_line=True, chamfer=0, corners=(True, True, True, True), inset_alpha=44):
    """One flat, square-cornered surface: a hairline frame, an inset hairline and a whisper of depth."""
    canvas = blank(width, height)
    w, h = canvas.size
    fill = vertical_gradient(w, h, top, bottom)
    canvas = Image.composite(fill, canvas, rect_mask(w, h, 0, px(chamfer), corners))
    if inset_line:
        edge = rect_outline(w, h, px(INSET_LINE), px(1), px(chamfer), corners)
        canvas = over(canvas, tinted(edge, (255, 255, 255, inset_alpha)))
    canvas = over(canvas, tinted(rect_outline(w, h, 0, px(frame), px(chamfer), corners),
                                 with_alpha(border, border_alpha)))
    return canvas


def build_panels():
    # The reference is a near-flat charcoal: the panel is barely lighter than the void behind it, its frame
    # is one very quiet light hairline, and the inner cards are a touch lighter than the panel they sit on.
    # The fills carry a strong alpha because the artwork must not let the world read through the text.
    #
    # Exactly ONE line per surface: the old artwork also carried an inset "machined" hairline a few texels inside
    # the frame, which read as a second border once a card was drawn inside a panel. Boundary ownership is the
    # screen's job (AttachmentGuiRenderer.Edge), so the sheets stay single-edged and the draw calls decide which
    # edge each surface owns.
    save(finished(panel_texture(256, 256, (25, 25, 33, 250), (21, 21, 28, 252), BORDER_FAINT, 46,
                                inset_line=False), 256, 256), "panels/panel")
    save(finished(panel_texture(256, 128, (26, 26, 35, 250), (21, 21, 29, 252), BORDER_FAINT, 34,
                                corners=(True, True, False, False), inset_line=False), 256, 128),
         "panels/header")
    save(finished(panel_texture(256, 128, (28, 29, 32, 250), (25, 26, 29, 252), BORDER_FAINT, 30,
                                corners=(False, False, True, True), inset_line=False), 256, 128),
         "panels/footer")
    save(finished(panel_texture(256, 256, (28, 27, 37, 250), (23, 23, 31, 252), BORDER_FAINT, 30,
                                inset_line=False), 256, 256), "panels/card")


# --------------------------------------------------------------------------------------------
# Row states: the slot list and the attachment list share them.
# --------------------------------------------------------------------------------------------

ROW_SIZE = (256, 128)
ROW_FRAME = 4
ROW_RADIUS = 16


def row_texture(fill, border, border_alpha, glow_colour=None, radius=ROW_RADIUS, inset_alpha=30):
    canvas = blank(*ROW_SIZE)
    w, h = canvas.size
    if glow_colour is not None:
        # A soft halo outside the frame: the reference's selected row glows rather than switching colour.
        canvas = over(canvas, glow(w, h, px(radius + 4), px(ROW_FRAME), px(4), glow_colour))
    body = rounded_mask(w, h, px(radius), px(ROW_FRAME))
    canvas = Image.composite(Image.new("RGBA", (w, h), fill), canvas, body)
    # One faint highlight along the top edge: the surface reads as a face, not a flat swatch.
    top = rounded_outline(w, h, px(radius), px(ROW_FRAME), px(1))
    canvas = over(canvas, tinted(top, (255, 255, 255, inset_alpha)))
    canvas = over(canvas, tinted(rounded_outline(w, h, px(radius), px(ROW_FRAME), px(4)),
                                 with_alpha(border, border_alpha)))
    return canvas


def build_rows():
    save(finished(row_texture((28, 28, 34, 255), BORDER_FAINT, 26), *ROW_SIZE), "slots/slot_normal")
    save(finished(row_texture((38, 34, 48, 255), (198, 148, 250), 120), *ROW_SIZE),
         "slots/slot_hover")
    save(finished(row_texture((108, 58, 168, 255), ACCENT_BRIGHT, 245, radius=ROW_RADIUS,
                              glow_colour=(150, 84, 226, 130)), *ROW_SIZE), "slots/slot_selected")
    # The equipped badge: a rounded chip, so it reads as a tag rather than a button.
    badge = blank(128, 64)
    w, h = badge.size
    badge = Image.composite(vertical_gradient(w, h, (104, 54, 166, 255), (72, 36, 118, 255)),
                            badge, rounded_mask(w, h, px(18), px(6)))
    badge = over(badge, tinted(rounded_outline(w, h, px(18), px(6), px(3)),
                               with_alpha(ACCENT_BRIGHT, 220)))
    save(finished(badge, 128, 64), "attachments/badge")


# --------------------------------------------------------------------------------------------
# Decorations: the wordmark, the title accent, hairlines, keycaps and the preview frame.
# --------------------------------------------------------------------------------------------

def build_decorations():
    # The ARG wordmark: three geometric letters cut out of a light-to-violet gradient.
    tall = 160
    canvas = Image.new("L", (600 * S, tall * S), 0)
    draw = ImageDraw.Draw(canvas)
    stroke = px(27)
    # A
    draw.line([(px(56), px(22)), (px(10), px(138))], fill=255, width=stroke, joint="curve")
    draw.line([(px(56), px(22)), (px(102), px(138))], fill=255, width=stroke, joint="curve")
    draw.line([(px(30), px(102)), (px(84), px(102))], fill=255, width=px(21))
    # R
    draw.line([(px(126), px(22)), (px(126), px(138))], fill=255, width=stroke)
    draw.arc([px(120), px(18), px(198), px(88)], start=-94, end=92, fill=255, width=stroke)
    draw.line([(px(170), px(74)), (px(202), px(138))], fill=255, width=px(24), joint="curve")
    # G
    draw.arc([px(224), px(18), px(322), px(142)], start=38, end=330, fill=255, width=stroke)
    draw.line([(px(276), px(80)), (px(320), px(80))], fill=255, width=px(24))
    draw.line([(px(320), px(48)), (px(320), px(80))], fill=255, width=px(24))
    # A slight forward lean, so the mark reads as a logotype rather than three letters.
    canvas = canvas.transform(canvas.size, Image.AFFINE, (1, -0.05, 8 * S, 0, 1, 0),
                              resample=Image.BICUBIC)
    box = canvas.getbbox()
    letters = canvas.crop(box)
    scale = (tall * S) / letters.height
    letters = letters.resize((max(1, int(letters.width * scale)), tall * S), Image.LANCZOS)
    width = max(1, letters.width // S)
    logo = Image.new("RGBA", letters.size, (0, 0, 0, 0))
    logo = over(logo, tinted(letters.filter(ImageFilter.GaussianBlur(px(6))), (146, 78, 222, 130)))
    gradient = vertical_gradient(letters.width, letters.height, (252, 246, 255, 255),
                                 (160, 96, 230, 255))
    logo = Image.composite(gradient, logo, letters)
    save(finished(logo, width, tall), "decorations/logo")

    # The three diagonal marks beside the branding.
    slashes = blank(128, 128)
    w, h = slashes.size
    smask = Image.new("L", (w, h), 0)
    sdraw = ImageDraw.Draw(smask)
    for index in range(3):
        x = px(10 + index * 38)
        sdraw.polygon([(x, px(96)), (x + px(20), px(96)), (x + px(58), px(32)), (x + px(38), px(32))],
                      fill=255)
    sgradient = vertical_gradient(w, h, (214, 156, 255, 240), (140, 82, 214, 200))
    slashes = Image.composite(sgradient, slashes, smask)
    save(finished(slashes, 128, 128), "decorations/slashes")

    # The underline below the panel title: bright core, soft halo, fading ends.
    accent = blank(256, 16)
    w, h = accent.size
    adraw = ImageDraw.Draw(accent)
    for y in range(h):
        distance = abs(y - (h - 1) / 2) / ((h - 1) / 2)
        alpha = int(255 * max(0.0, 1.0 - distance ** 2.2))
        adraw.line([(0, y), (w, y)], fill=(206, 146, 255, alpha))
    fade = Image.new("L", (w, h), 0)
    fdraw = ImageDraw.Draw(fade)
    for x in range(w):
        edge = min(x, w - 1 - x) / (w * 0.12)
        fdraw.line([(x, 0), (x, h)], fill=int(255 * min(1.0, edge)))
    accent.putalpha(Image.composite(accent.getchannel("A"), Image.new("L", (w, h), 0), fade))
    save(finished(accent, 256, 16), "decorations/accent")

    # A hairline that separates the sections of a card.
    divider = blank(256, 8)
    w, h = divider.size
    ddraw = ImageDraw.Draw(divider)
    for x in range(w):
        edge = min(x, w - 1 - x) / (w * 0.22)
        alpha = int(120 * min(1.0, edge))
        ddraw.line([(x, h // 2 - 2), (x, h // 2 + 2)], fill=(176, 132, 232, alpha))
    save(finished(divider, 256, 8), "decorations/divider")

    # A keycap for the control bar. The sheet is drawn through a 2-pixel destination cap taken from 8 authored texels, so a
    # 4-texel stroke lands as exactly one crisp pixel at every GUI scale - a 3-texel stroke would land on three quarters of a
    # pixel and read as a soft, uneven edge, which is what made the old keycaps look rough next to the rest of the interface.
    # One frame, one quiet violet wash inside it, no glow and no second line.
    chip = blank(128, 64)
    cw, ch = chip.size
    chip = Image.composite(vertical_gradient(cw, ch, (44, 26, 68, 255), (26, 20, 36, 255)),
                           chip, rounded_mask(cw, ch, px(10), px(4)))
    chip = over(chip, tinted(rounded_outline(cw, ch, px(10), px(4), px(4)),
                             with_alpha(ACCENT_BRIGHT, 235)))
    save(finished(chip, 128, 64), "decorations/key_chip")

    # The scrim: the reference darkens the world under and around the interface with a wide horizontal
    # gradient that is strongest at the left edge and gone by two thirds of the composition. It is drawn as
    # one stretched strip, so the falloff is smooth at every GUI scale instead of banding per column.
    scrim = blank(256, 8)
    sw, sh = scrim.size
    sdraw = ImageDraw.Draw(scrim)
    for x in range(sw):
        t = x / (sw - 1)
        alpha = int(168 * max(0.0, 1.0 - t) ** 1.5)
        sdraw.line([(x, 0), (x, sh)], fill=(10, 10, 16, alpha))
    save(finished(scrim, 256, 8), "decorations/scrim")

    # The preview frame: a dark square well with four bright corner brackets.
    frame = blank(256, 256)
    w, h = frame.size
    frame = Image.composite(vertical_gradient(w, h, (14, 12, 20, 214), (9, 8, 14, 220)), frame,
                            rect_mask(w, h, px(4)))
    frame = over(frame, tinted(rect_outline(w, h, px(8), px(2)), (140, 88, 216, 110)))
    brackets = Image.new("L", (w, h), 0)
    bdraw = ImageDraw.Draw(brackets)
    inset = px(12)
    length = px(52)
    thick = px(4)
    for (cx, cy, dx, dy) in ((inset, inset, 1, 1),
                             (w - 1 - inset, inset, -1, 1),
                             (inset, h - 1 - inset, 1, -1),
                             (w - 1 - inset, h - 1 - inset, -1, -1)):
        bdraw.rectangle([min(cx, cx + dx * length), min(cy, cy + dy * thick),
                         max(cx, cx + dx * length), max(cy, cy + dy * thick)], fill=255)
        bdraw.rectangle([min(cx, cx + dx * thick), min(cy, cy + dy * length),
                         max(cx, cx + dx * thick), max(cy, cy + dy * length)], fill=255)
    brackets = brackets.filter(ImageFilter.GaussianBlur(px(0.3)))
    frame = over(frame, tinted(brackets, (206, 150, 255, 240)))
    save(finished(frame, 256, 256), "decorations/preview_frame")


def build_backdrop():
    """A seamless technical tile: a very fine grid and a scatter of specks.

    Everything is drawn modulo the tile, so the pattern repeats without a seam. The reference's surface is
    almost flat, so the tile is deliberately close to invisible: the screen multiplies it by a configurable
    opacity and draws it under all content, where it only breaks up the flat fill.
    """
    tile = 256
    canvas = blank(tile, tile)
    w, h = canvas.size
    draw = ImageDraw.Draw(canvas)
    fine = px(8)
    for x in range(0, w, fine):
        draw.line([(x, 0), (x, h)], fill=(168, 150, 208, 7), width=px(1))
    for y in range(0, h, fine):
        draw.line([(0, y), (w, y)], fill=(168, 150, 208, 7), width=px(1))
    # Deterministic specks: the same tile every time, so a diff of the artwork is meaningful.
    seed = 0x5A17
    for _ in range(220):
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
        sx = (seed >> 8) % tile
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
        sy = (seed >> 8) % tile
        alpha = 10 + (seed % 10)
        draw.rectangle([px(sx), px(sy), px(sx + 1) - 1, px(sy + 1) - 1],
                       fill=(196, 176, 240, alpha))
    save(finished(canvas, tile, tile), "panels/backdrop")


def build_settings_icon():
    """Three sliders: the scale/settings control in the slot card's title band."""
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    for index, (y, knob) in enumerate(((70, 0.30), (128, 0.66), (186, 0.44))):
        d.rectangle([px(36), px(y - 4), px(220), px(y + 4)], fill=255)
        knob_x = int(36 + (220 - 36) * knob)
        d.rectangle([px(knob_x - 12), px(y - 18), px(knob_x + 12), px(y + 18)], fill=0)
        d.rectangle([px(knob_x - 16), px(y - 22), px(knob_x + 16), px(y + 22)], fill=255)
        d.rectangle([px(knob_x - 8), px(y - 14), px(knob_x + 8), px(y + 14)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/settings")


# --------------------------------------------------------------------------------------------
# Icons: 256x256 silhouettes, drawn as thick strokes so every corner stays round and crisp.
# --------------------------------------------------------------------------------------------

ICON_SIZE = 256
ICON_MARGIN = 22


def icon_canvas():
    return Image.new("L", (ICON_SIZE * S, ICON_SIZE * S), 0)


def fit_mask(mask, angle=0.0):
    """Crops, optionally rotates and re-centres a mask inside the icon canvas."""
    box = mask.getbbox()
    if box is None:
        return mask
    mask = mask.crop(box)
    if angle:
        mask = mask.rotate(angle, resample=Image.BICUBIC, expand=True)
        box = mask.getbbox()
        if box is not None:
            mask = mask.crop(box)
    limit = (ICON_SIZE - 2 * ICON_MARGIN) * S
    scale = min(limit / mask.width, limit / mask.height)
    if scale < 1.0:
        mask = mask.resize((max(1, int(mask.width * scale)), max(1, int(mask.height * scale))),
                           Image.LANCZOS)
    canvas = icon_canvas()
    canvas.paste(mask, ((canvas.width - mask.width) // 2, (canvas.height - mask.height) // 2))
    return canvas


def icon_image(mask, top=ICON_LIGHT, bottom=ICON_SHADE):
    image = Image.new("RGBA", mask.size, (0, 0, 0, 0))
    gradient = vertical_gradient(mask.width, mask.height, top, bottom)
    return Image.composite(gradient, image, mask)


def rounded(draw, box, radius, fill=255):
    draw.rounded_rectangle([px(box[0]), px(box[1]), px(box[2]), px(box[3])], radius=px(radius),
                           fill=fill)


def build_weapon_icons():
    # Suppressor: a tube with ring grooves and a hollow end, presented at a slight angle.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    rounded(d, (26, 100, 226, 158), 29)
    for x in (76, 118, 160):
        d.rectangle([px(x), px(100), px(x + 6), px(158)], fill=0)
    d.ellipse([px(196), px(96), px(238), px(162)], outline=0, width=px(7))
    d.ellipse([px(206), px(112), px(228), px(146)], fill=0)
    save(finished(icon_image(fit_mask(mask, 16)), ICON_SIZE, ICON_SIZE), "icons/muzzle")

    # Barrel: a slim tube with a gas block and a threaded tip.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    rounded(d, (18, 116, 238, 142), 13)
    rounded(d, (146, 84, 196, 116), 9)
    rounded(d, (214, 106, 240, 152), 9)
    d.ellipse([px(224), px(118), px(236), px(140)], fill=0)
    d.rectangle([px(60), px(102), px(120), px(116)], fill=0)
    d.rectangle([px(60), px(142), px(120), px(156)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/barrel")

    # Stock: a butt plate, a comb and a brace, the profile of a shoulder stock.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    rounded(d, (170, 78, 214, 200), 16)
    rounded(d, (44, 100, 196, 138), 18)
    d.polygon([(px(60), px(126)), (px(116), px(126)), (px(96), px(196)), (px(40), px(196))], fill=255)
    d.rectangle([px(126), px(106), px(150), px(132)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/stock")

    # Scope: a tube with two bells, mounts and an elevation turret.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    rounded(d, (44, 116, 212, 146), 15)
    rounded(d, (26, 100, 68, 162), 17)
    rounded(d, (188, 100, 230, 162), 17)
    rounded(d, (108, 82, 148, 116), 9)
    rounded(d, (84, 146, 106, 192), 7)
    rounded(d, (152, 146, 174, 192), 7)
    d.ellipse([px(34), px(112), px(58), px(150)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/scope")

    # Grip: a tapered vertical grip with finger ridges.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    d.polygon([(px(108), px(52)), (px(150), px(52)), (px(164), px(84)), (px(150), px(116)),
               (px(150), px(198)), (px(104), px(198)), (px(104), px(116)), (px(92), px(84))], fill=255)
    for y in (140, 158, 176):
        d.rectangle([px(110), px(y), px(146), px(y + 5)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/grip")

    # Magazine: a curved box magazine with a floor plate.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    d.line([(px(124), px(72)), (px(134), px(112)), (px(150), px(154)), (px(168), px(188))],
           fill=255, width=px(50), joint="curve")
    rounded(d, (96, 46, 162, 80), 12)
    rounded(d, (132, 178, 196, 200), 8)
    for y in (104, 132, 160):
        d.rectangle([px(140), px(y), px(172), px(y + 6)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/magazine")

    # Accessory: a rail segment with a small device bolted on top.
    mask = icon_canvas()
    d = ImageDraw.Draw(mask)
    rounded(d, (36, 150, 220, 178), 9)
    for index in range(6):
        x = 46 + index * 30
        rounded(d, (x, 132, x + 18, 150), 3)
    rounded(d, (146, 92, 206, 132), 8)
    d.rectangle([px(196), px(112), px(220), px(132)], fill=0)
    save(finished(icon_image(fit_mask(mask)), ICON_SIZE, ICON_SIZE), "icons/accessory")


def build_marker_icons():
    # The fallback icon: a dashed frame, deliberately quiet.
    empty = icon_canvas()
    d = ImageDraw.Draw(empty)
    dash = 18
    gap = 12
    for x in range(px(28), px(228), px(dash + gap)):
        d.rectangle([x, px(28), min(x + px(dash), px(228)), px(34)], fill=170)
        d.rectangle([x, px(222), min(x + px(dash), px(228)), px(228)], fill=170)
    for y in range(px(28), px(228), px(dash + gap)):
        d.rectangle([px(28), y, px(34), min(y + px(dash), px(228))], fill=170)
        d.rectangle([px(222), y, px(228), min(y + px(dash), px(228))], fill=170)
    save(finished(icon_image(fit_mask(empty), (196, 190, 210, 200), (140, 132, 160, 150)),
                  ICON_SIZE, ICON_SIZE), "icons/empty")

    # A bookmark, used beside the preset strip.
    preset = icon_canvas()
    d = ImageDraw.Draw(preset)
    d.polygon([(px(92), px(44)), (px(164), px(44)), (px(164), px(212)), (px(128), px(176)),
               (px(92), px(212))], fill=255)
    d.polygon([(px(112), px(64)), (px(144), px(64)), (px(144), px(170)), (px(128), px(154)),
               (px(112), px(170))], fill=0)
    save(finished(icon_image(fit_mask(preset)), ICON_SIZE, ICON_SIZE), "icons/preset")


    # A right-pointing chevron: the row affordance and, mirrored, the left-pointing arrow of the back controls.
    chevron = icon_canvas()
    d = ImageDraw.Draw(chevron)
    d.line([(px(96), px(52)), (px(168), px(128)), (px(96), px(204))], fill=255, width=px(30), joint="curve")
    save(finished(icon_image(fit_mask(chevron)), ICON_SIZE, ICON_SIZE), "icons/chevron")

    # The tick of the "equipped" badge.
    check = icon_canvas()
    d = ImageDraw.Draw(check)
    d.line([(px(52), px(130)), (px(104), px(184)), (px(204), px(70))], fill=255, width=px(34),
           joint="curve")
    save(finished(icon_image(check, (255, 255, 255, 255), (226, 210, 255, 255)),
                  ICON_SIZE, ICON_SIZE), "icons/check")

    # A padlock: locked attachment rows that the weapon supports but the player does not own.
    lock = icon_canvas()
    d = ImageDraw.Draw(lock)
    d.ellipse([px(78), px(36), px(178), px(136)], fill=255)
    d.ellipse([px(104), px(62), px(152), px(110)], fill=0)
    d.rectangle([px(78), px(100), px(178), px(140)], fill=0)
    d.rounded_rectangle([px(68), px(108), px(188), px(214)], radius=px(18), fill=255)
    d.ellipse([px(114), px(140), px(142), px(168)], fill=0)
    d.rectangle([px(122), px(156), px(134), px(190)], fill=0)
    save(finished(icon_image(fit_mask(lock), (255, 255, 255, 255), (226, 210, 255, 255)),
                  ICON_SIZE, ICON_SIZE), "icons/lock")


def main():
    build_panels()
    build_rows()
    build_backdrop()
    build_decorations()
    build_weapon_icons()
    build_marker_icons()
    build_settings_icon()


if __name__ == "__main__":
    main()
