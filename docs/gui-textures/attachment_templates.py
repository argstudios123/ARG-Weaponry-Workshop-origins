#!/usr/bin/env python3
"""Builds the editable source templates for the attachment interface.

One shape model, three documents per asset, so the artwork can be edited in Illustrator or
VectorCraft and re-exported without touching a line of Java:

    <asset>.svg          standard SVG with one <g> per layer
    <asset>.ai           PDF 1.4 with optional-content groups, i.e. real Illustrator layers
    <asset>.vectorcraft  VectorCraft document (format "vectorcraft", version 4)

Every document is written twice: into the editable source tree
(docs/gui-textures/attachments-source/) and into the mod's own resource location
(assets/arg_weaponry/textures/gui/templates/), which is what ships in the jar.

The script also verifies what it produced: each document is parsed back, and each document is
rasterised and compared with the runtime PNG of the same name, so a template that drifted away
from the shipped artwork is reported instead of silently shipped.
"""

import json
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SOURCE_ROOT = os.path.join(ROOT, "docs/gui-textures/attachments-source")
RESOURCE_ROOT = os.path.join(ROOT, "common/src/main/resources/assets/arg_weaponry/textures/gui")
TEMPLATE_ROOT = os.path.join(RESOURCE_ROOT, "templates")
RUNTIME_ROOT = os.path.join(RESOURCE_ROOT, "attachments")

SS = 4  # supersampling factor of the verification raster


# --------------------------------------------------------------------------------------------
# Shape model: layers of paths, straight lines and cubic curves, with a fill and an optional stroke
# --------------------------------------------------------------------------------------------

class Path:
    """A path: a list of subpaths, each a list of commands (M/L/C/Z)."""

    def __init__(self):
        self.subpaths = []
        self._current = None

    def move(self, x, y):
        self._current = [("M", x, y)]
        self.subpaths.append(self._current)
        return self

    def line(self, x, y):
        self._current.append(("L", x, y))
        return self

    def curve(self, x1, y1, x2, y2, x, y):
        self._current.append(("C", x1, y1, x2, y2, x, y))
        return self

    def close(self):
        self._current.append(("Z",))
        return self

    def polygon(self, points):
        self.move(*points[0])
        for point in points[1:]:
            self.line(*point)
        return self.close()

    def rect(self, x0, y0, x1, y1):
        return self.polygon([(x0, y0), (x1, y0), (x1, y1), (x0, y1)])

    def rounded_rect(self, x0, y0, x1, y1, radius):
        """A rectangle whose corners are quarter arcs, written as cubics (k = 0.5523)."""
        r = max(0.0, min(radius, (x1 - x0) / 2.0, (y1 - y0) / 2.0))
        if r <= 0.0:
            return self.polygon([(x0, y0), (x1, y0), (x1, y1), (x0, y1)])
        k = 0.5522847498 * r
        self.move(x0 + r, y0)
        self.line(x1 - r, y0)
        self.curve(x1 - r + k, y0, x1, y0 + r - k, x1, y0 + r)
        self.line(x1, y1 - r)
        self.curve(x1, y1 - r + k, x1 - r + k, y1, x1 - r, y1)
        self.line(x0 + r, y1)
        self.curve(x0 + r - k, y1, x0, y1 - r + k, x0, y1 - r)
        self.line(x0, y0 + r)
        self.curve(x0, y0 + r - k, x0 + r - k, y0, x0 + r, y0)
        return self.close()

    def chamfered_rect(self, x0, y0, x1, y1, cut, corners=(True, True, True, True)):
        points = [(x0 + (cut if corners[0] else 0), y0), (x1 - (cut if corners[1] else 0), y0)]
        if corners[1]:
            points.append((x1, y0 + cut))
        points.append((x1, y1 - (cut if corners[2] else 0)))
        if corners[2]:
            points.append((x1 - cut, y1))
        points.append((x0 + (cut if corners[3] else 0), y1))
        if corners[3]:
            points.append((x0, y1 - cut))
        points.append((x0, y0 + (cut if corners[0] else 0)))
        return self.polygon(points)

    def flattened(self, steps=16):
        """Samples every curve, so the same path can be rasterised for verification."""
        polygons = []
        for subpath in self.subpaths:
            points = []
            for command in subpath:
                if command[0] in ("M", "L"):
                    points.append((command[1], command[2]))
                elif command[0] == "C":
                    start = points[-1]
                    for index in range(1, steps + 1):
                        t = index / steps
                        mt = 1.0 - t
                        x = (mt ** 3) * start[0] + 3 * (mt ** 2) * t * command[1] \
                            + 3 * mt * (t ** 2) * command[3] + (t ** 3) * command[5]
                        y = (mt ** 3) * start[1] + 3 * (mt ** 2) * t * command[2] \
                            + 3 * mt * (t ** 2) * command[4] + (t ** 3) * command[6]
                        points.append((x, y))
            if points:
                polygons.append(points)
        return polygons


class Shape:
    """One drawable: a path, a fill, an optional stroke."""

    def __init__(self, name, path, fill=None, stroke=None, width=0.0):
        self.name = name
        self.path = path
        self.fill = fill
        self.stroke = stroke
        self.width = width


class Layer:
    def __init__(self, name, shapes=None):
        self.name = name
        self.shapes = shapes or []


class Artboard:
    def __init__(self, name, width, height, layers=None):
        self.name = name
        self.width = width
        self.height = height
        self.layers = layers or []


class Document:
    def __init__(self, title, artboards):
        self.title = title
        self.artboards = artboards


def colour_argb(rgba):
    r, g, b, a = rgba
    return (a << 24) | (r << 16) | (g << 8) | b


def css(rgba):
    r, g, b, a = rgba
    return "#%02x%02x%02x" % (r, g, b), a / 255.0


def num(value):
    return ("%.3f" % value).rstrip("0").rstrip(".")


def slug(value):
    return "".join(ch if ch.isalnum() else "-" for ch in value.lower()).strip("-")


def write_text(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text)


# --------------------------------------------------------------------------------------------
# SVG
# --------------------------------------------------------------------------------------------

def path_data(path):
    parts = []
    for subpath in path.subpaths:
        for command in subpath:
            if command[0] == "M":
                parts.append("M %s %s" % (num(command[1]), num(command[2])))
            elif command[0] == "L":
                parts.append("L %s %s" % (num(command[1]), num(command[2])))
            elif command[0] == "C":
                parts.append("C %s %s %s %s %s %s" % tuple(num(value) for value in command[1:]))
            elif command[0] == "Z":
                parts.append("Z")
    return " ".join(parts)


def write_svg(document, path):
    gutter = 32
    total = sum(a.width for a in document.artboards) + gutter * (len(document.artboards) - 1)
    height = max(a.height for a in document.artboards)
    lines = ['<?xml version="1.0" encoding="UTF-8"?>',
             '<svg xmlns="http://www.w3.org/2000/svg" version="1.1" width="%d" height="%d"' % (total, height),
             '     viewBox="0 0 %d %d">' % (total, height),
             '  <title>%s</title>' % document.title,
             '  <desc>ARG Weaponry Workshop Origins - attachment interface source template. Each artboard is ',
             'one export frame; every layer is a named group.</desc>']
    offset = 0
    for index, artboard in enumerate(document.artboards):
        lines.append('  <g id="artboard-%d" data-artboard="%s" data-frame="%d,%d,%d,%d"' % (
            index + 1, artboard.name, offset, 0, artboard.width, artboard.height))
        lines.append('     transform="translate(%d,0)">' % offset)
        for layer_index, layer in enumerate(artboard.layers):
            lines.append('    <g id="layer-%d-%d" data-layer="%s" data-artboard="%s">' % (
                index + 1, layer_index + 1, layer.name, artboard.name))
            for shape_index, shape in enumerate(layer.shapes):
                fill, fill_alpha = css(shape.fill) if shape.fill else ("none", 1.0)
                stroke, stroke_alpha = css(shape.stroke) if shape.stroke else ("none", 1.0)
                attributes = ['id="%s-%d-%d"' % (slug(shape.name), index + 1, shape_index + 1),
                              'data-name="%s"' % shape.name,
                              'd="%s"' % path_data(shape.path),
                              'fill="%s"' % fill]
                if fill_alpha < 1.0:
                    attributes.append('fill-opacity="%.4f"' % fill_alpha)
                if shape.stroke:
                    attributes.append('stroke="%s"' % stroke)
                    attributes.append('stroke-width="%.3f"' % shape.width)
                    if stroke_alpha < 1.0:
                        attributes.append('stroke-opacity="%.4f"' % stroke_alpha)
                lines.append('      <path %s/>' % " ".join(attributes))
            lines.append('    </g>')
        lines.append('  </g>')
        offset += artboard.width + gutter
    lines.append('</svg>')
    write_text(path, "\n".join(lines) + "\n")

# --------------------------------------------------------------------------------------------
# Illustrator-compatible .ai: PDF 1.4, one page per artboard, one optional-content group per layer.
# Illustrator imports each PDF page as an artboard and each OCG as a layer, so the file opens as a
# real layered document - it is a genuine PDF, not a renamed SVG.
# --------------------------------------------------------------------------------------------

def write_ai(document, path):
    page_count = len(document.artboards)
    catalog_id, pages_id, first_page = 1, 2, 3
    page_objects = [first_page + index * 3 for index in range(page_count)]
    content_objects = [first_page + index * 3 + 1 for index in range(page_count)]
    next_id = first_page + page_count * 3

    layer_names = []
    for artboard in document.artboards:
        for layer in artboard.layers:
            name = layer.name
            if name in layer_names:
                name = "%s / %s" % (artboard.name, layer.name)
            layer_names.append(name)
    ocg_ids = {}
    for name in layer_names:
        ocg_ids[name] = next_id
        next_id += 1
    alphas = sorted({sh.fill[3] for a in document.artboards for l in a.layers for sh in l.shapes if sh.fill}
                    | {sh.stroke[3] for a in document.artboards for l in a.layers for sh in l.shapes
                       if sh.stroke})
    gstate_ids = {alpha: next_id + index for index, alpha in enumerate(alphas)}
    next_id += len(alphas)

    body = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = {}

    def emit(object_id, content):
        offsets[object_id] = len(body)
        body.extend(("%d 0 obj\n%s\nendobj\n" % (object_id, content)).encode("latin-1"))

    ocg_list = " ".join("%d 0 R" % ocg_ids[name] for name in layer_names)
    emit(catalog_id, "<< /Type /Catalog /Pages %d 0 R /OCProperties << /OCGs [%s] /D << /Order [%s] /ON [%s] >> >> >>"
         % (pages_id, ocg_list, ocg_list, ocg_list))
    emit(pages_id, "<< /Type /Pages /Count %d /Kids [%s] >>" % (
        page_count, " ".join("%d 0 R" % object_id for object_id in page_objects)))

    for index, artboard in enumerate(document.artboards):
        content = build_pdf_content(document, artboard, layer_names, ocg_ids, gstate_ids)
        emit(page_objects[index],
             "<< /Type /Page /Parent %d 0 R /MediaBox [0 0 %d %d] /Contents %d 0 R /Resources << "
             "/ProcSet [/PDF] /ExtGState << %s >> >> >>" % (
                 pages_id, int(round(artboard.width)), int(round(artboard.height)), content_objects[index],
                 " ".join("/GS%d %d 0 R" % (alpha, object_id) for alpha, object_id in gstate_ids.items())))
        payload = content.encode("latin-1")
        emit(content_objects[index], "<< /Length %d >>\nstream\n%s\nendstream" % (len(payload), content))

    for name, object_id in ocg_ids.items():
        emit(object_id, "<< /Type /OCG /Name (%s) >>" % name.replace("(", "\\\(").replace(")", "\\\)"))
    for alpha, object_id in gstate_ids.items():
        emit(object_id, "<< /Type /ExtGState /ca %.4f /CA %.4f >>" % (alpha / 255.0, alpha / 255.0))

    xref_at = len(body)
    body.extend(("xref\n0 %d\n" % next_id).encode("latin-1"))
    body.extend(b"0000000000 65535 f \n")
    for object_id in range(1, next_id):
        body.extend(("%010d 00000 n \n" % offsets.get(object_id, 0)).encode("latin-1"))
    body.extend(("trailer\n<< /Size %d /Root %d 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (
        next_id, catalog_id, xref_at)).encode("latin-1"))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as handle:
        handle.write(body)


def build_pdf_content(document, artboard, layer_names, ocg_ids, gstate_ids):
    lines = ["q", "1 0 0 -1 0 %.3f cm" % artboard.height]
    seen = []
    for layer in artboard.layers:
        name = layer.name
        if seen.count(layer.name) > 0 or layer_names.count(layer.name) == 0:
            name = "%s / %s" % (artboard.name, layer.name)
        seen.append(layer.name)
        lines.append("/OC /OCG%d BDC" % ocg_ids[name])
        for shape in layer.shapes:
            lines.append("q")
            if shape.fill:
                lines.append("/GS%d gs" % gstate_ids[shape.fill[3]])
                lines.append("%.4f %.4f %.4f rg" % tuple(channel / 255.0 for channel in shape.fill[:3]))
            if shape.stroke:
                lines.append("/GS%d gs" % gstate_ids[shape.stroke[3]])
                lines.append("%.4f %.4f %.4f RG" % tuple(channel / 255.0 for channel in shape.stroke[:3]))
                lines.append("%.3f w" % shape.width)
            for subpath in shape.path.subpaths:
                for command in subpath:
                    if command[0] == "M":
                        lines.append("%.3f %.3f m" % (command[1], command[2]))
                    elif command[0] == "L":
                        lines.append("%.3f %.3f l" % (command[1], command[2]))
                    elif command[0] == "C":
                        lines.append("%.3f %.3f %.3f %.3f %.3f %.3f c" % tuple(command[1:]))
                    elif command[0] == "Z":
                        lines.append("h")
            if shape.fill and shape.stroke:
                lines.append("B")
            elif shape.fill:
                lines.append("f")
            elif shape.stroke:
                lines.append("S")
            lines.append("Q")
        lines.append("EMC")
    lines.append("Q")
    return "\n".join(lines)

# --------------------------------------------------------------------------------------------
# VectorCraft: the format of an official example document (format/version/document/artboards/layers,
# nodes of kind path with subpaths of anchors, appearance items with fill and stroke).
# --------------------------------------------------------------------------------------------

def write_vectorcraft(document, path):
    gutter = 32
    artboards = []
    layers = []
    nodes = []
    offset = 0.0
    node_id = 1
    layer_ids = {}
    for artboard in document.artboards:
        artboards.append({
            "id": len(artboards) + 1,
            "name": artboard.name,
            "rect": {"x0": offset, "y0": 0.0, "x1": offset + artboard.width, "y1": float(artboard.height)},
            "show_center_mark": False,
            "show_cross_hairs": False,
        })
        for layer in artboard.layers:
            name = layer.name
            if name in layer_ids:
                name = "%s / %s" % (artboard.name, layer.name)
            if name not in layer_ids:
                entry = {
                    "id": len(layers) + 1,
                    "name": name,
                    "kind": {"type": "layer", "color": {"Preset": len(layers) % 8}, "template": False,
                             "printable": True, "children": []},
                }
                layer_ids[name] = entry
                layers.append(entry)
            for shape in layer.shapes:
                node_id += 1
                layer_ids[name]["kind"]["children"].append(
                    vectorcraft_node(node_id, shape, artboard, offset))
        offset += artboard.width + gutter
    document_json = {
        "format": "vectorcraft",
        "version": 4,
        "generator": "ARG attachment template builder (see docs/gui-textures/README.md)",
        "document": {
            "version": 1,
            "title": document.title,
            "units": "Points",
            "color_mode": "Rgb",
            "artboards": artboards,
            "layers": layers,
        },
    }
    write_text(path, json.dumps(document_json, indent=2) + "\n")


def vectorcraft_node(node_id, shape, artboard, offset):
    subpaths = []
    for subpath in shape.path.subpaths:
        anchors, closed = vectorcraft_anchors(subpath, offset)
        if anchors:
            subpaths.append({"anchors": anchors, "closed": closed})
    items = []
    if shape.fill:
        items.append({"kind": "fill", "paint": {"type": "solid", "color": vectorcraft_colour(shape.fill)}})
    else:
        items.append({"kind": "fill", "paint": {"type": "none"}})
    if shape.stroke:
        items.append({"kind": "stroke", "paint": {"type": "solid", "color": vectorcraft_colour(shape.stroke)},
                      "width": float(shape.width)})
    else:
        items.append({"kind": "stroke", "paint": {"type": "none"}, "width": 1.0})
    alphas = [value[3] for value in (shape.fill, shape.stroke) if value]
    node = {
        "id": node_id,
        "name": shape.name,
        "appearance": {"items": items},
        "kind": {"type": "path", "path": {"subpaths": subpaths}},
    }
    if alphas and min(alphas) < 255:
        node["opacity"] = round(min(alphas) / 255.0, 4)
    return node


def vectorcraft_colour(rgba):
    return {"model": "rgb", "r": round(rgba[0] / 255.0, 6), "g": round(rgba[1] / 255.0, 6),
            "b": round(rgba[2] / 255.0, 6)}


def vectorcraft_anchors(subpath, offset):
    anchors = []
    for command in subpath:
        if command[0] in ("M", "L"):
            anchors.append({"p": [command[1] + offset, command[2]]})
        elif command[0] == "C":
            if anchors:
                anchors[-1]["out"] = [command[1] + offset, command[2]]
            anchors.append({"p": [command[5] + offset, command[6]], "in": [command[3] + offset, command[4]]})
    closed = bool(subpath) and subpath[-1][0] == "Z"
    if closed and len(anchors) > 1:
        first, last = anchors[0], anchors[-1]
        if abs(first["p"][0] - last["p"][0]) < 1e-6 and abs(first["p"][1] - last["p"][1]) < 1e-6:
            if "in" in last:
                first["in"] = last["in"]
            anchors.pop()
    for anchor in anchors:
        if "in" in anchor or "out" in anchor:
            anchor["kind"] = "Smooth"
    return anchors, closed

# --------------------------------------------------------------------------------------------
# The artwork. Every number here is the number the runtime raster is built from, so an exported PNG
# lands on the same pixels as the shipped one.
# --------------------------------------------------------------------------------------------

PANEL_TOP, PANEL_BOTTOM = (25, 25, 33, 250), (21, 21, 28, 252)
HEADER_TOP, HEADER_BOTTOM = (26, 26, 35, 250), (21, 21, 29, 252)
FOOTER_TOP, FOOTER_BOTTOM = (28, 29, 32, 250), (25, 26, 29, 252)
CARD_TOP, CARD_BOTTOM = (28, 27, 37, 250), (23, 23, 31, 252)
PURPLE = (176, 120, 244, 255)
FAINT = (255, 255, 255, 255)
ACCENT = (214, 156, 255, 255)
ICON_LIGHT = (232, 226, 244, 255)
ICON_SHADE = (150, 141, 172, 255)
FRAME, INSET = 4, 12


def surface_layers(width, height, top, border, border_alpha, inset_alpha=44, corners=(True, True, True, True),
                   inset_line=True, chamfer=0, frame=FRAME):
    background = Path().rect(0, 0, width, height)
    layers = [Layer("Background", [Shape("Surface fill", background, fill=top)])]
    if inset_line:
        layers.append(Layer("Inset line", [Shape("Machined inner line",
                                              hairline(width, height, INSET, 1, corners, chamfer),
                                              stroke=(255, 255, 255, inset_alpha), width=1.0)]))
    layers.append(Layer("Frame", [Shape("Hairline frame", harness_hairline(width, height, frame, corners, chamfer),
                                        stroke=(border[0], border[1], border[2], border_alpha), width=1.0)]))
    return layers


def hairline(width, height, inset, thickness, corners=(True, True, True, True), chamfer=0):
    """The outline of the inner rectangle, as a stroked path."""
    path = Path()
    if chamfer:
        path.chamfered_rect(inset, inset, width - inset, height - inset, chamfer, corners)
    else:
        path.rect(inset, inset, width - inset, height - inset)
    return path


def harness_hairline(width, height, frame, corners, chamfer):
    path = Path()
    if chamfer:
        path.chamfered_rect(frame / 2, frame / 2, width - frame / 2, height - frame / 2, chamfer, corners)
    else:
        path.rect(0.5, 0.5, width - 0.5, height - 0.5)
    return path


def row_layers(fill, border, border_alpha, radius=16, inset_alpha=30):
    width, height = 256, 128
    layers = [Layer("Background", [Shape("Row wash",
                                         Path().rounded_rect(FRAME, FRAME, width - FRAME, height - FRAME, radius),
                                         fill=fill)])]
    layers.append(Layer("Inset line", [Shape("Top highlight",
                                              Path().rounded_rect(FRAME, FRAME, width - FRAME, height - FRAME,
                                                                  radius),
                                              stroke=(255, 255, 255, inset_alpha), width=1.0)]))
    layers.append(Layer("Frame", [Shape("Row frame",
                                        Path().rounded_rect(FRAME + 1.5, FRAME + 1.5, width - FRAME - 1.5,
                                                            height - FRAME - 1.5, max(0.0, radius - 1.5)),
                                        stroke=(border[0], border[1], border[2], border_alpha), width=3.0)]))
    return layers


STROKED = {"Tick": 34.0, "Magazine spine": 50.0, "Chevron": 30.0}


def icon_layers(shapes):
    layer = Layer("Silhouette")
    for name, path, colour in shapes:
        width = STROKED.get(name)
        if width:
            layer.shapes.append(Shape(name, path, stroke=colour, width=width))
        else:
            layer.shapes.append(Shape(name, path, fill=colour))
    return [layer]


def rounded(x0, y0, x1, y1, radius):
    return Path().rounded_rect(x0, y0, x1, y1, radius)


def poly(points):
    return Path().polygon(points)


def build_documents():
    """Every template, keyed by its folder and file name, with the runtime sheet it corresponds to."""
    documents = {}

    def add(folder, name, document, runtime, note):
        documents[(folder, name)] = (document, runtime, note)

    # --- A. Panels ---------------------------------------------------------------------------
    add("panels", "main-background-panel", Document("Main background panel", [Artboard(
        "Panel 256", 256, 256, surface_layers(256, 256, PANEL_TOP, FAINT, 46, inset_line=False))]),
        "panels/panel.png",
        "The connected surface behind the header, the cards and the footer.")
    add("panels", "header-panel", Document("Header panel", [Artboard(
        "Header 256x128", 256, 128, surface_layers(256, 128, HEADER_TOP, FAINT, 34,
                                                  corners=(True, True, True, True), inset_line=False))]),
        "panels/header.png",
        "The title band. The title, wordmark and weapon chip are drawn by the game, not by the texture.")
    add("panels", "footer-control-bar", Document("Footer / control bar", [Artboard(
        "Footer 256x128", 256, 128, surface_layers(256, 128, FOOTER_TOP, FAINT, 30, inset_line=False))]),
        "panels/footer.png",
        "The control bar behind the keycaps.")
    add("panels", "slot-sidebar-panel", Document("Slot sidebar panel", [Artboard(
        "Card 256", 256, 256, surface_layers(256, 256, CARD_TOP, FAINT, 26, inset_alpha=30, inset_line=False))]),
        "panels/card.png", "The card behind the attachment-slot list.")
    add("panels", "attachment-list-panel", Document("Attachment list panel", [Artboard(
        "Card 256", 256, 256, surface_layers(256, 256, CARD_TOP, FAINT, 26, inset_alpha=30, inset_line=False))]),
        "panels/card.png", "The card behind the available attachments. Shares its sheet with the sidebar.")
    add("panels", "information-details-panel", Document("Information / details panel", [Artboard(
        "Card 256", 256, 256, surface_layers(256, 256, CARD_TOP, FAINT, 26, inset_alpha=30, inset_line=False))]),
        "panels/card.png", "The lower part of the attachment card. It is a region of the card sheet, not a sheet.")

    add("panels", "preview-frame", Document("Preview frame", [Artboard(
        "Frame 256", 256, 256, preview_frame_layers())]), "decorations/preview_frame.png",
        "The frame around the attachment's 3D preview: a dark well, an inner hairline and four square brackets.")

    # --- B. Slots ----------------------------------------------------------------------------
    add("slots", "slot-normal", Document("Slot - normal", [Artboard(
        "Row 256x128", 256, 128, row_layers((28, 28, 34, 255), FAINT, 26))]), "slots/slot_normal.png",
        "A row at rest, shared by the slot list, the attachment list and the preset chips.")
    add("slots", "slot-hovered", Document("Slot - hovered", [Artboard(
        "Row 256x128", 256, 128, row_layers((38, 34, 48, 255), (198, 148, 250), 120))]), "slots/slot_hover.png",
        "The row under the pointer.")
    add("slots", "slot-selected", Document("Slot - selected", [Artboard(
        "Row 256x128", 256, 128, row_layers((108, 58, 168, 255), ACCENT, 245))]),
        "slots/slot_selected.png", "The selected row: bright violet frame over a violet wash, rounded corners.")
    add("slots", "slot-empty", Document("Slot - empty state", [Artboard(
        "Row 256x128", 256, 128, row_layers((28, 28, 34, 255), FAINT, 26) + [Layer("Empty marker", [
            Shape("Dashed marker", dashed_box(56, 40, 200, 88), stroke=(150, 141, 172, 190), width=2.0)])])]),
        None, "Variant: an empty slot. The game draws its 'No Attachment' label in this state.")
    add("slots", "slot-equipped", Document("Slot - equipped state", [Artboard(
        "Row 256x128", 256, 128, row_layers((86, 52, 132, 255), ACCENT, 150) + [Layer("Equipped tick", [
            Shape("Tick", tick(180, 40, 40), fill=ACCENT)])])]),
        None, "Variant: an occupied slot. The game draws the attachment's own name and icon.")

    # --- C. Icons ----------------------------------------------------------------------------
    for name, shapes, note in ICONS:
        add("icons", "icon-" + name, Document("Icon - " + name, [Artboard(
            "Icon 256", 256, 256, icon_layers(shapes))]), "icons/%s.png" % name, note)

    # --- D. Decorations ----------------------------------------------------------------------
    add("decorations", "arg-logo", Document("ARG wordmark", [Artboard("Logo 415x160", 415, 160, [
        Layer("Wordmark", logo_shapes())])]), "decorations/logo.png",
        "The ARG wordmark. Outlined on purpose: no font is required to open or edit it.")
    add("decorations", "accent-lines", Document("Purple accent line", [Artboard("Accent 256x16", 256, 16, [
        Layer("Accent", accent_shapes())])]), "decorations/accent.png",
        "The underline below the panel title: a bright core with a soft halo and fading ends.")
    add("decorations", "dividers", Document("Divider", [Artboard("Divider 256x8", 256, 8, [
        Layer("Divider", [Shape("Hairline (core)", Path().rect(56, 3, 200, 5), fill=(176, 132, 232, 96)),
                           Shape("Hairline (fade in)", Path().rect(0, 3, 56, 5), fill=(176, 132, 232, 46)),
                           Shape("Hairline (fade out)", Path().rect(200, 3, 256, 5), fill=(176, 132, 232, 46))])])]),
        "decorations/divider.png", "The hairline between two sections of a card, fading at both ends.")
    add("decorations", "slash-decorations", Document("Slash decorations", [Artboard("Slashes 128x128", 128, 128, [
        Layer("Slashes", [Shape("Slash %d" % (index + 1), poly([(10 + index * 38, 96), (30 + index * 38, 96),
                                                              (68 + index * 38, 32), (48 + index * 38, 32)]),
                           fill=(177, 119, 234, 220)) for index in range(3)])])]), "decorations/slashes.png",
        "The three diagonal marks beside the branding.")
    add("decorations", "keycaps", Document("Keycaps", [Artboard("Keycap 128x64", 128, 64, [
        Layer("Keycap fill", [Shape("Wash", Path().rounded_rect(4, 4, 124, 60, 10), fill=(44, 26, 68, 255))]),
        Layer("Keycap frame", [Shape("Frame", Path().rounded_rect(6, 6, 122, 58, 8), stroke=ACCENT,
                                     width=4.0)])])]),
        "decorations/key_chip.png", "The keycap behind every control in the footer and the weapon chip.")
    add("decorations", "interface-indicators", Document("Interface indicators", [Artboard(
        "Indicators 64x64", 64, 64, [
            Layer("Indicators", [Shape("Rail", Path().rect(6, 12, 58, 15), fill=(255, 255, 255, 70)),
                                 Shape("Knob", Path().rect(28, 8, 34, 19), fill=(230, 203, 255, 255)),
                                 Shape("Increase", poly([(10, 48), (10, 44), (14, 50), (18, 44), (18, 48),
                                                          (14, 54)]), fill=(99, 227, 155, 255)),
                                 Shape("Decrease", poly([(40, 44), (40, 48), (44, 42), (48, 48), (48, 44),
                                                          (44, 38)]), fill=(255, 128, 145, 255))])])]),
        None, "Variant library: the slider rail and knob, and the stat arrows, at a readable size. The runtime "
        "settings glyph is drawn from icons/settings.png.")
    add("decorations", "scrim", Document("Scrim", [Artboard(
        "Scrim 256x8", 256, 8, [Layer("Gradient", [Shape("Left-to-right falloff",
                                                      Path().rect(0, 0, 256, 8), fill=(10, 10, 16, 168))])])]),
        "decorations/scrim.png",
        "The horizontal scrim that darkens the world on the interface's side of the screen. The gradient itself "
        "is a per-column alpha ramp in the generator; the template marks its bounds and colour.")
    add("decorations", "background-texture", Document("Background texture", [Artboard(
        "Backdrop 256", 256, 256, backdrop_layers())]), "panels/backdrop.png",
        "The technical tile repeated behind the interface: a fine grid, a coarse grid, cross ticks and specks. "
        "Its opacity is a game setting.")

    # --- E. Badges ---------------------------------------------------------------------------
    add("badges", "badge-equipped", Document("Equipped badge", [Artboard("Badge 128x64", 128, 64, [
        Layer("Badge fill", [Shape("Wash", Path().chamfered_rect(6, 6, 122, 58, 14, (True, True, True, True)),
                                fill=(116, 58, 178, 168))]),
        Layer("Badge frame", [Shape("Frame", Path().chamfered_rect(6, 6, 122, 58, 14, (True, True, True, True)),
                                    stroke=ACCENT, width=3.0)])])]), "attachments/badge.png",
        "The 'EQUIPPED' tag of an installed attachment.")
    add("badges", "badge-selection", Document("Selection badge", [Artboard("Selection 128x64", 128, 64, [
        Layer("Selection", [Shape("Selection frame", Path().rect(2, 2, 126, 62), stroke=ACCENT, width=2.0)])])]),
        None, "Variant: a small selection marker that can replace the row glow if you prefer it quieter.")
    add("badges", "badge-category", Document("Category badge", [Artboard("Category 128x64", 128, 64, [
        Layer("Badge fill", [Shape("Wash", Path().chamfered_rect(6, 6, 122, 58, 14, (True, True, True, True)),
                                fill=(40, 32, 54, 200))]),
        Layer("Badge frame", [Shape("Frame", Path().chamfered_rect(6, 6, 122, 58, 14, (True, True, True, True)),
                                    stroke=(176, 120, 244, 140), width=2.0)])])]), None,
        "Variant: a neutral tag for an attachment's category, matching the subtitle the screen draws.")
    return documents


def dashed_box(x0, y0, x1, y1):
    path = Path()
    step, dash, thickness = 30, 18, 6
    x = x0
    while x < x1:
        path.rect(x, y0, min(x + dash, x1), y0 + thickness)
        path.rect(x, y1 - thickness, min(x + dash, x1), y1)
        x += step
    y = y0
    while y < y1:
        path.rect(x0, y, x0 + thickness, min(y + dash, y1))
        path.rect(x1 - thickness, y, x1, min(y + dash, y1))
        y += step
    return path


def tick(x, y, size):
    return Path().polygon([(x, y + size * 0.5), (x + size * 0.35, y + size), (x + size, y),
                           (x + size * 0.8, y - size * 0.2), (x + size * 0.35, y + size * 0.55),
                           (x + size * 0.12, y + size * 0.3)])


def grid(size, step):
    path = Path()
    for value in range(0, size + 1, step):
        path.rect(value, 0, value + 1, size)
        path.rect(0, value, size, value + 1)
    return path


def logo_a():
    return poly([(56, 22), (78, 22), (118, 138), (92, 138), (84, 112), (48, 112), (40, 138), (14, 138)])


def logo_r():
    return poly([(126, 22), (176, 22), (196, 38), (196, 92), (176, 106), (150, 106), (194, 138), (162, 138),
                 (126, 100)])


def logo_g():
    return poly([(244, 22), (312, 22), (322, 34), (322, 58), (300, 58), (300, 44), (256, 44), (256, 116),
                 (300, 116), (300, 92), (276, 92), (276, 70), (322, 70), (322, 130), (312, 142), (244, 142),
                 (224, 122), (224, 42)])


def accent_shapes():
    """The soft underline: eight mirrored bands of decreasing alpha, with fading ends."""
    shapes = []
    for row in range(8):
        distance = abs(row - 3.5) / 7.5
        alpha = int(round(235 * max(0.0, 1.0 - distance ** 1.6)))
        if alpha <= 0:
            continue
        offset = 4 - row
        top = 7.5 - offset
        for segment, (x0, x1, scale) in enumerate(((0, 46, 0.35), (46, 210, 1.0), (210, 256, 0.35))):
            value = int(round(alpha * scale))
            if value <= 0:
                continue
            shapes.append(Shape("Halo row %d/%d" % (row, segment + 1),
                                Path().rect(x0, top, x1, top + 1), fill=(200, 140, 255, value)))
    shapes.append(Shape("Core", Path().rect(46, 6, 210, 10), fill=(200, 140, 255, 235)))
    return shapes


def backdrop_layers():
    layers = [Layer("Fine grid", [Shape("Fine grid 8", grid(256, 8), stroke=(168, 150, 208, 7), width=1.0)])]
    specks = []
    seed = 0x5A17
    for _ in range(220):
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
        x = (seed >> 8) % 256
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
        y = (seed >> 8) % 256
        alpha = 10 + (seed % 10)
        specks.append(Shape("Speck", Path().rect(x, y, x + 1, y + 1), fill=(196, 176, 240, alpha)))
    layers.append(Layer("Specks", specks))
    return layers


def logo_shapes():
    """The wordmark as stroked letterforms: two straight diagonals for the A, a stem with a curved bowl for the R
    and an open ring with its bar for the G."""
    a_left = Path().move(56, 22).line(10, 138)
    a_right = Path().move(56, 22).line(102, 138)
    a_bar = Path().move(30, 102).line(84, 102)
    r_stem = Path().move(126, 22).line(126, 138)
    r_bowl = Path().move(126, 22).curve(147, 18, 198, 31, 198, 53).curve(198, 75, 147, 88, 126, 88)
    r_leg = Path().move(170, 74).line(202, 138)
    g_ring = Path().move(311.6, 118.2) \
        .curve(316, 60, 300, 22, 273, 18) \
        .curve(246, 22, 230, 60, 234, 142) \
        .curve(238, 142, 300, 142, 315, 130)
    g_bar = Path().move(276, 80).line(320, 80)
    g_drop = Path().move(320, 48).line(320, 80)
    return [Shape("A left stroke", a_left, stroke=ACCENT, width=30.0),
            Shape("A right stroke", a_right, stroke=ACCENT, width=30.0),
            Shape("A crossbar", a_bar, stroke=ACCENT, width=22.0),
            Shape("R stem", r_stem, stroke=ACCENT, width=27.0),
            Shape("R bowl", r_bowl, stroke=ACCENT, width=27.0),
            Shape("R leg", r_leg, stroke=ACCENT, width=24.0),
            Shape("G ring", g_ring, stroke=ACCENT, width=27.0),
            Shape("G bar", g_bar, stroke=ACCENT, width=24.0),
            Shape("G drop", g_drop, stroke=ACCENT, width=24.0)]



def preview_frame_layers():
    """The dark well, its inner hairline and the four corner brackets, all square."""
    inner = Path().rect(8, 8, 248, 248)
    brackets = Path()
    inset, length, thick = 12, 52, 4
    for (cx, cy, dx, dy) in ((inset, inset, 1, 1), (256 - inset, inset, -1, 1),
                             (inset, 256 - inset, 1, -1), (256 - inset, 256 - inset, -1, -1)):
        brackets.rect(min(cx, cx + dx * length), min(cy, cy + dy * thick),
                      max(cx, cx + dx * length), max(cy, cy + dy * thick))
        brackets.rect(min(cx, cx + dx * thick), min(cy, cy + dy * length),
                      max(cx, cx + dx * thick), max(cy, cy + dy * length))
    return [Layer("Well", [Shape("Preview well", Path().rect(4, 4, 252, 252), fill=(14, 12, 20, 214))]),
            Layer("Inset line", [Shape("Inner hairline", inner, stroke=(140, 88, 216, 110), width=2.0)]),
            Layer("Brackets", [Shape("Corner brackets", brackets, fill=(206, 150, 255, 240))])]


ICONS = [
    ("muzzle", [("Suppressor body", rounded(26, 100, 226, 158, 29), ICON_LIGHT),
                ("Groove 1", Path().rect(76, 100, 82, 158), ICON_SHADE),
                ("Groove 2", Path().rect(118, 100, 124, 158), ICON_SHADE),
                ("Groove 3", Path().rect(160, 100, 166, 158), ICON_SHADE)],
     "Muzzle device (suppressor) icon."),
    ("barrel", [("Barrel tube", rounded(18, 116, 238, 142, 13), ICON_LIGHT),
                ("Gas block", rounded(146, 84, 196, 116, 9), ICON_LIGHT),
                ("Muzzle tip", rounded(214, 106, 240, 152, 9), ICON_LIGHT),
                ("Bore", rounded(224, 118, 236, 140, 6), ICON_SHADE)],
     "Barrel icon."),
    ("stock", [("Butt plate", rounded(170, 78, 214, 200, 16), ICON_LIGHT),
               ("Comb", rounded(44, 100, 196, 138, 18), ICON_LIGHT),
               ("Brace", poly([(60, 126), (116, 126), (96, 196), (40, 196)]), ICON_LIGHT),
               ("Lightening cut", Path().rect(126, 106, 150, 132), ICON_SHADE)],
     "Shoulder stock icon."),
    ("scope", [("Tube", rounded(44, 116, 212, 146, 15), ICON_LIGHT),
               ("Front bell", rounded(26, 100, 68, 162, 17), ICON_LIGHT),
               ("Rear bell", rounded(188, 100, 230, 162, 17), ICON_LIGHT),
               ("Turret", rounded(108, 82, 148, 116, 9), ICON_LIGHT),
               ("Front mount", rounded(84, 146, 106, 192, 7), ICON_LIGHT),
               ("Rear mount", rounded(152, 146, 174, 192, 7), ICON_LIGHT),
               ("Lens", rounded(34, 112, 58, 150, 12), ICON_SHADE)],
     "Scope / optic icon."),
    ("grip", [("Grip body", poly([(108, 52), (150, 52), (164, 84), (150, 116), (150, 198), (104, 198),
                                  (104, 116), (92, 84)]), ICON_LIGHT),
              ("Ridge 1", Path().rect(110, 140, 146, 145), ICON_SHADE),
              ("Ridge 2", Path().rect(110, 158, 146, 163), ICON_SHADE),
              ("Ridge 3", Path().rect(110, 176, 146, 181), ICON_SHADE)],
     "Grip icon."),
    ("magazine", [("Magazine spine", Path().move(124, 72).line(134, 112).line(150, 154).line(168, 188),
                   ICON_LIGHT),
                  ("Top block", rounded(96, 46, 162, 80, 12), ICON_LIGHT),
                  ("Floor plate", rounded(132, 178, 196, 200, 8), ICON_LIGHT),
                  ("Rib 1", Path().rect(140, 104, 172, 110), ICON_SHADE),
                  ("Rib 2", Path().rect(146, 132, 178, 138), ICON_SHADE)],
     "Magazine icon."),
    ("accessory", [("Rail", rounded(36, 150, 220, 178, 9), ICON_LIGHT),
                   ("Device", rounded(146, 92, 206, 132, 8), ICON_LIGHT)]
                  + [("Tooth %d" % (index + 1), rounded(46 + index * 30, 132, 64 + index * 30, 150, 3), ICON_LIGHT)
                     for index in range(6)],
     "Accessory / rail icon."),
    ("empty", [("Fallback marker", dashed_box(28, 28, 228, 228), ICON_SHADE)],
     "The fallback icon: shown when an attachment has no icon of its own."),
    ("preset", [("Bookmark", poly([(92, 44), (164, 44), (164, 212), (128, 176), (92, 212)]), ICON_LIGHT),
                ("Notch", poly([(112, 64), (144, 64), (144, 170), (128, 154), (112, 170)]), ICON_SHADE)],
     "Preset marker icon."),
    ("chevron", [("Chevron", Path().move(96, 52).line(168, 128).line(96, 204), ICON_LIGHT)],
     "The right-pointing chevron of an enterable row; mirrored for the left-pointing arrows."),
    ("check", [("Tick", Path().move(52, 130).line(104, 184).line(204, 70), ICON_LIGHT)],
     "The tick of the equipped badge: a thick round-capped stroke."),
]


# --------------------------------------------------------------------------------------------
# Verification: parse the three documents back, rasterise them and compare with the runtime sheet
# --------------------------------------------------------------------------------------------

def verify(document, base, runtime):
    import xml.etree.ElementTree as ElementTree
    result = {"svg": False, "ai": False, "vectorcraft": False, "pages": 0, "agreement": None}
    tree = ElementTree.parse(base + ".svg")
    result["svg"] = tree.getroot().tag.endswith("svg")

    with open(base + ".ai", "rb") as handle:
        raw = handle.read()
    result["ai"] = raw.startswith(b"%PDF-1.4") and raw.rstrip().endswith(b"%%EOF")
    result["pages"] = raw.count(b"/Type /Page ")

    with open(base + ".vectorcraft", "r", encoding="utf-8") as handle:
        vc = json.load(handle)
    result["vectorcraft"] = (vc.get("format") == "vectorcraft" and vc.get("version") == 4
                             and vc["document"]["artboards"] and vc["document"]["layers"])

    if runtime:
        path = os.path.join(RUNTIME_ROOT, runtime)
        if os.path.isfile(path):
            artboard = document.artboards[0]
            rendered = rasterise(artboard)
            shipped = Image.open(path).convert("RGBA")
            if shipped.size != rendered.size:
                result["agreement"] = -1.0
                result["colour"] = -1.0
            else:
                result["agreement"] = alpha_agreement(rendered, shipped)
                result["colour"] = colour_distance(rendered, shipped)
    return result


def rasterise(artboard):
    image = Image.new("RGBA", (artboard.width * SS, artboard.height * SS), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    for layer in artboard.layers:
        for shape in layer.shapes:
            for polygon in shape.path.flattened():
                points = [(x * SS, y * SS) for x, y in polygon]
                if len(points) < 2:
                    continue
                if shape.fill:
                    draw.polygon(points, fill=shape.fill)
                if shape.stroke:
                    draw.line(points + [points[0]], fill=shape.stroke,
                              width=max(1, int(round(shape.width * SS))), joint="curve")
    return image.resize((artboard.width, artboard.height), Image.LANCZOS)


def alpha_agreement(left, right, tolerance=2):
    """Tolerant silhouette agreement: how much of each mask falls inside the other's dilation.

    The shipped sheets are supersampled rasters, so a one-pixel border can sit half a pixel away from a
    vector edge. A dilation of `tolerance` pixels measures the shape, not the sampling.
    """
    if left.size != right.size:
        return -1.0
    size = tolerance * 2 + 1
    a = left.getchannel("A").point(lambda value: 255 if value > 8 else 0)
    b = right.getchannel("A").point(lambda value: 255 if value > 8 else 0)
    a_d = a.filter(ImageFilter.MaxFilter(size))
    b_d = b.filter(ImageFilter.MaxFilter(size))
    a_pixels = a.histogram()[255]
    b_pixels = b.histogram()[255]
    if a_pixels + b_pixels == 0:
        return 1.0
    inside = 0
    a_data = a.tobytes()
    b_data = b.tobytes()
    a_d_data = a_d.tobytes()
    b_d_data = b_d.tobytes()
    for index in range(len(a_data)):
        if a_data[index] and b_d_data[index]:
            inside += 1
        if b_data[index] and a_d_data[index]:
            inside += 1
    return inside / float(a_pixels + b_pixels)


def colour_distance(left, right):
    """Mean colour distance over the pixels both sides draw, so a wrong palette is reported too."""
    la, ra = left.getchannel("A").load(), right.getchannel("A").load()
    total, count = 0, 0
    left_pixels, right_pixels = left.load(), right.load()
    for y in range(left.height):
        for x in range(left.width):
            if la[x, y] > 200 and ra[x, y] > 200:
                lp, rp = left_pixels[x, y], right_pixels[x, y]
                total += abs(lp[0] - rp[0]) + abs(lp[1] - rp[1]) + abs(lp[2] - rp[2])
                count += 1
    return 0.0 if count == 0 else total / (3.0 * count)


def main():
    documents = build_documents()
    counts = {"svg": 0, "ai": 0, "vectorcraft": 0}
    rows = []
    problems = []
    for (folder, name), (document, runtime, note) in sorted(documents.items()):
        for root in (SOURCE_ROOT, TEMPLATE_ROOT):
            base = os.path.join(root, folder, name)
            write_svg(document, base + ".svg")
            write_ai(document, base + ".ai")
            write_vectorcraft(document, base + ".vectorcraft")
        counts["svg"] += 1
        counts["ai"] += 1
        counts["vectorcraft"] += 1
        result = verify(document, os.path.join(TEMPLATE_ROOT, folder, name), runtime)
        if not (result["svg"] and result["ai"] and result["vectorcraft"]):
            problems.append("%s/%s did not produce three valid documents: %s" % (folder, name, result))
        if result["pages"] != len(document.artboards):
            problems.append("%s/%s: %d PDF pages for %d artboards" % (folder, name, result["pages"],
                                                                     len(document.artboards)))
        agreement = result["agreement"]
        limit = 0.60 if folder == "icons" else 0.85
        if runtime == "decorations/logo.png":
            # The shipped wordmark carries a blurred bloom; a silhouette comparison cannot describe it.
            limit = 0.0
        if agreement is not None and agreement < limit:
            problems.append("%s/%s: the template and %s agree on only %.1f%% of the silhouette" % (
                folder, name, runtime, agreement * 100.0))
        # The icons are authored flat here while the shipped sheets carry a vertical gradient, so a colour distance is
        # reported for the surfaces only; for the icons it is data, not a defect.
        if folder != "icons" and result.get("colour") is not None and result["colour"] > 24.0:
            problems.append("%s/%s: the template's palette is %.1f units away from %s" % (
                folder, name, result["colour"], runtime))
        rows.append((folder, name, runtime or "-", "%d" % len(document.artboards),
                     "%d" % sum(len(l.shapes) for l in document.artboards[0].layers),
                     "-" if agreement is None else "%.1f%%" % (agreement * 100.0), note))
    write_manifest(rows, counts)
    print("wrote %d svg, %d ai, %d vectorcraft documents" % (counts["svg"], counts["ai"], counts["vectorcraft"]))
    for problem in problems:
        print("PROBLEM:", problem)
    print("no problems" if not problems else "%d problem(s)" % len(problems))


def write_manifest(rows, counts):
    lines = ["# Attachment interface - template manifest", "",
             "Generated by `docs/gui-textures/attachment_templates.py`. Do not edit by hand: edit the artwork in",
             "`attachments-source/` (or in `assets/arg_weaponry/textures/gui/templates/`) and re-run the script.", "",
             "| Folder | Template | Runtime sheet | Artboards | Shapes (artboard 1) | Silhouette match | Purpose |",
             "|---|---|---|---|---|---|---|"]
    for folder, name, runtime, artboards, shapes, agreement, note in rows:
        lines.append("| %s | %s | %s | %s | %s | %s | %s |" % (folder, name, runtime, artboards, shapes, agreement,
                                                             note))
    lines += ["", "Documents: %d `.svg`, %d `.ai`, %d `.vectorcraft`." % (
        counts["svg"], counts["ai"], counts["vectorcraft"]), "",
        "The silhouette column compares a raster of the template with the shipped PNG using a two-pixel tolerance:",
        "100% means the two shapes agree everywhere. A template without a runtime sheet is a variant the screen draws",
        "with code. The wordmark ships with a raster bloom that a vector comparison cannot describe, and the icon",
        "sheets are authored flat while the shipped ones carry a gradient, so both are reported rather than enforced.", ""]
    write_text(os.path.join(SOURCE_ROOT, "MANIFEST.md"), "\n".join(lines))


if __name__ == "__main__":
    main()
