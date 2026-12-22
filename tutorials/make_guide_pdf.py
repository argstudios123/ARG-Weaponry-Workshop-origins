#!/usr/bin/env python3
"""Turns one of the tutorial Markdown files into a small, readable PDF.

No third-party packages: it writes a plain PDF 1.4 file with the two standard Type 1 fonts (Helvetica and
Courier) that every PDF reader already has, so nothing is embedded and nothing has to be installed.

    python3 tutorials/make_guide_pdf.py tutorials/sound_feature_guide.md tutorials/sound_feature_guide.pdf

Supported Markdown: # ## ### #### headings, paragraphs, - bullets, 1. numbered items, > quotes, --- rules,
fenced ``` code blocks and | pipe | tables (rendered monospaced so the columns line up).
"""

import re
import sys
import zlib

PAGE_W, PAGE_H = 595.28, 841.89
MARGIN_L = 46.0
MARGIN_R = 46.0
MARGIN_TOP = 56.0
MARGIN_BOTTOM = 48.0
CONTENT_W = PAGE_W - MARGIN_L - MARGIN_R

# Helvetica advance widths (thousandths of an em) for ASCII 32..126; bold is scaled by BOLD_SCALE below.
_HELV = [278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
         556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
         1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
         667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
         333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
         556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584]
BOLD_SCALE = 1.07
COURIER_WIDTH = 600.0

_TRANSLIT = {
    "\u2014": "-", "\u2013": "-", "\u2018": "'", "\u2019": "'", "\u201c": '"', "\u201d": '"',
    "\u2026": "...", "\u2022": "*", "\u2192": "->", "\u2194": "<->", "\u00b1": "+-", "\u2264": "<=",
    "\u2265": ">=", "\u00d7": "x", "\u00b7": "-", "\u00a0": " ",
}


def ascii_text(value):
    out = []
    for ch in value:
        if ord(ch) < 128:
            out.append(ch)
        else:
            out.append(_TRANSLIT.get(ch, "?"))
    return "".join(out)


def text_width(text, size, bold=False):
    total = 0.0
    for ch in text:
        index = ord(ch) - 32
        width = _HELV[index] if 0 <= index < len(_HELV) else 556
        total += width
    return total * size / 1000.0 * (BOLD_SCALE if bold else 1.0)


def courier_width(text, size):
    return len(text) * COURIER_WIDTH * size / 1000.0


def escape(text):
    return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")


class Page:
    """Content stream of one page plus its cursor."""

    def __init__(self):
        self.ops = []
        self.y = PAGE_H - MARGIN_TOP

    def text(self, x, y, font, size, text):
        if not text:
            return
        # A line break inside a PDF string would end the text object early and garble the page, so it can never reach one.
        flat = text.replace("\r", " ").replace("\n", " ").replace("\t", " ")
        self.ops.append("BT /%s %.2f Tf 1 0 0 1 %.2f %.2f Tm (%s) Tj ET"
                        % (font, size, x, y, escape(flat)))

    def rect(self, x, y, w, h, gray):
        self.ops.append("%.3f g %.2f %.2f %.2f %.2f re f 0 g" % (gray, x, y, w, h))

    def line(self, x1, y1, x2, y2, gray, width=0.6):
        self.ops.append("%.2f w %.3f G %.2f %.2f m %.2f %.2f l S 0 G 1 w"
                        % (width, gray, x1, y1, x2, y2))

    def stream(self):
        return "\n".join(self.ops)


class Builder:
    def __init__(self):
        self.pages = [Page()]
        self.title = "ARG Weaponry guide"

    @property
    def page(self):
        return self.pages[-1]

    def new_page(self):
        self.pages.append(Page())

    def need(self, height):
        if self.page.y - height < MARGIN_BOTTOM:
            self.new_page()
            return True
        return False

    def space(self, amount):
        self.page.y -= amount

    def write(self, text, font, size, bold=False, indent=0.0, gray=0.0, leading=None, gap=0.0):
        lead = leading if leading is not None else size * 1.32
        self.need(lead + gap)
        self.page.y -= gap
        self.need(lead)
        self.page.text(MARGIN_L + indent, self.page.y + lead * 0.22, font, size, text)
        self.page.y -= lead


def wrap(text, size, bold, width):
    """Wraps text on spaces so every returned line fits in {@code width} points (never a newline inside a line)."""
    words = text.split()
    lines, current = [], ""
    for word in words:
        candidate = word if not current else current + " " + word
        if not current or text_width(candidate, size, bold) <= width:
            current = candidate
        else:
            lines.append(current)
            current = word
    if current:
        lines.append(current)
    return lines or [""]


CODE_BG = 0.955
CODE_SIZE = 7.8
QUOTE_BG = 0.75
RULE_GRAY = 0.78


def strip_inline(text):
    text = text.replace("`", "")
    text = re.sub(r"\*\*(.+?)\*\*", r"\1", text)
    # Only a real _italic_ pair: underscores that belong to an identifier (arg_suppressors_default) stay untouched.
    text = re.sub(r"(?<![A-Za-z0-9_])_(?!_)(.+?)(?<!_)_(?![A-Za-z0-9_])", r"\1", text)
    return ascii_text(text).strip()


def render_code(builder, lines):
    size = CODE_SIZE
    per_line = max(20, int((CONTENT_W - 14.0) / (COURIER_WIDTH * size / 1000.0)))
    wrapped = []
    for raw in lines:
        line = ascii_text(raw.rstrip())
        if not line:
            wrapped.append("")
            continue
        while len(line) > per_line:
            wrapped.append(line[:per_line])
            line = line[per_line:]
        wrapped.append(line)
    if not wrapped:
        return
    lead = size * 1.28
    height = lead * len(wrapped) + 8.0
    builder.need(height + 4.0)
    top = builder.page.y
    builder.page.rect(MARGIN_L, top - height, CONTENT_W, height, CODE_BG)
    y = top - 4.0 - lead + lead * 0.22
    for line in wrapped:
        builder.page.text(MARGIN_L + 7.0, y, "F3", size, line)
        y -= lead
    builder.page.y = top - height
    builder.space(6.0)


def render_table(builder, rows):
    cells = []
    for row in rows:
        parts = [strip_inline(cell) for cell in row.strip().strip("|").split("|")]
        if all(set(p) <= set("-: ") and p for p in parts):
            continue
        cells.append(parts)
    if not cells:
        return
    columns = max(len(r) for r in cells)
    for row in cells:
        while len(row) < columns:
            row.append("")
    natural = [max(len(row[i]) for row in cells) for i in range(columns)]
    total = sum(natural) + 3 * (columns - 1)
    size = min(7.6, (CONTENT_W - 8.0) / (max(1, total) * COURIER_WIDTH / 1000.0))
    if size >= 6.0:
        widths = natural
    else:
        # Too wide for one line: keep the type at a readable size and wrap the cells to narrower columns.
        size = 6.4
        budget = int((CONTENT_W - 8.0) / (COURIER_WIDTH * size / 1000.0)) - 3 * (columns - 1)
        widths = natural[:]
        while sum(widths) > budget:
            widest = widths.index(max(widths))
            if widths[widest] <= 4:
                break
            widths[widest] -= 1
    lead = size * 1.34
    for row in cells:
        wrapped = [wrap_cell(cell, widths[i]) for i, cell in enumerate(row)]
        height = max(len(lines) for lines in wrapped)
        for line_index in range(height):
            parts = [lines[line_index].ljust(widths[i]) if line_index < len(lines) else " " * widths[i]
                     for i, lines in enumerate(wrapped)]
            line = " | ".join(parts).rstrip()
            builder.need(lead + 2.0)
            builder.page.text(MARGIN_L + 2.0, builder.page.y - lead + lead * 0.22, "F3", size, line)
            builder.page.y -= lead
        if height > 1:
            builder.space(1.5)
    builder.space(6.0)


def wrap_cell(text, width):
    """Wraps one table cell on word boundaries into lines no wider than {@code width} characters."""
    if width <= 0:
        return [text]
    lines, current = [], ""
    for word in text.split(" "):
        if not current:
            current = word
        elif len(current) + 1 + len(word) <= width:
            current += " " + word
        else:
            lines.append(current)
            current = word
        while len(current) > width:
            lines.append(current[:width])
            current = current[width:]
    lines.append(current)
    return lines or [""]


def render_quote(builder, lines):
    for line in lines:
        for wrapped in wrap(strip_inline(line), 10.0, False, CONTENT_W - 22.0):
            builder.need(13.6)
            builder.page.rect(MARGIN_L + 2.0, builder.page.y - 13.0, 2.4, 13.0, QUOTE_BG)
            builder.page.text(MARGIN_L + 12.0, builder.page.y - 12.0, "F4", 10.0, wrapped)
            builder.page.y -= 13.6
    builder.space(5.0)


def render_markdown(markdown, builder):
    lines = markdown.splitlines()
    index = 0
    while index < len(lines):
        line = lines[index]
        stripped = line.strip()
        if stripped.startswith("```"):
            index += 1
            code = []
            while index < len(lines) and not lines[index].strip().startswith("```"):
                code.append(lines[index])
                index += 1
            index += 1
            render_code(builder, code)
            continue
        if stripped.startswith("|"):
            rows = []
            while index < len(lines) and lines[index].strip().startswith("|"):
                rows.append(lines[index])
                index += 1
            render_table(builder, rows)
            continue
        if stripped.startswith(">"):
            quote = []
            while index < len(lines) and lines[index].strip().startswith(">"):
                quote.append(lines[index].strip()[1:].strip())
                index += 1
            render_quote(builder, quote)
            continue
        if re.fullmatch(r"-{3,}", stripped):
            builder.need(12.0)
            builder.page.y -= 6.0
            builder.page.line(MARGIN_L, builder.page.y, PAGE_W - MARGIN_R, builder.page.y, RULE_GRAY, 0.5)
            builder.page.y -= 8.0
            index += 1
            continue
        heading = re.match(r"^(#{1,4})\s+(.*)$", stripped)
        if heading:
            level = len(heading.group(1))
            text = strip_inline(heading.group(2))
            sizes = {1: 19.0, 2: 13.6, 3: 11.4, 4: 10.4}
            leads = {1: 25.0, 2: 19.0, 3: 16.0, 4: 14.0}
            gaps = {1: 2.0, 2: 4.0, 3: 3.0, 4: 2.0}
            if level == 1:
                builder.title = text
            if level >= 2:
                builder.space(2.0)
            for position, piece in enumerate(wrap(text, sizes[level], True, CONTENT_W)):
                builder.write(piece, "F2", sizes[level], bold=True, leading=leads[level],
                              gap=(gaps[level] if position == 0 else 0.0))
            index += 1
            continue
        bullet = re.match(r"^(\s*)([-*]|\d+\.)\s+(.*)$", line)
        if bullet:
            indent = 12.0 + 8.0 * (len(bullet.group(1)) // 2)
            marker = bullet.group(2)
            marker = "\x95" if marker in ("-", "*") else marker
            text = strip_inline(bullet.group(3))
            wrapped = wrap(text, 10.4, False, CONTENT_W - indent - 12.0)
            for position, piece in enumerate(wrapped):
                builder.need(14.0)
                if position == 0:
                    builder.page.text(MARGIN_L + indent, builder.page.y - 12.2, "F1", 10.4, marker)
                builder.page.text(MARGIN_L + indent + 11.0, builder.page.y - 12.2, "F1", 10.4, piece)
                builder.page.y -= 14.0
            builder.space(1.5)
            index += 1
            continue
        if not stripped:
            builder.space(5.0)
            index += 1
            continue
        paragraph = [stripped]
        index += 1
        while index < len(lines):
            nxt = lines[index].strip()
            if (not nxt or nxt.startswith(("```", "|", ">", "#", "- ", "* ", "---"))
                    or re.match(r"^\d+\.\s", nxt)):
                break
            paragraph.append(nxt)
            index += 1
        text = strip_inline(" ".join(paragraph))
        for piece in wrap(text, 10.4, False, CONTENT_W):
            builder.need(14.0)
            builder.page.text(MARGIN_L, builder.page.y - 12.2, "F1", 10.4, piece)
            builder.page.y -= 14.0
        builder.space(4.0)


def write_pdf(builder, path):
    objects = []
    objects.append("<< /Type /Catalog /Pages 2 0 R >>")
    page_ids = []
    font_ids = {"F1": 3, "F2": 4, "F3": 5, "F4": 6}
    objects.append(None)  # pages placeholder
    objects.append("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
    objects.append("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
    objects.append("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>")
    objects.append("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Oblique /Encoding /WinAnsiEncoding >>")
    total = len(builder.pages)
    for number, page in enumerate(builder.pages, start=1):
        foot = MARGIN_BOTTOM - 14.0
        page.line(MARGIN_L, foot + 6.0, PAGE_W - MARGIN_R, foot + 6.0, RULE_GRAY, 0.4)
        page.text(MARGIN_L, foot - 4.0, "F1", 8.0, "%s  -  page %d / %d" % (builder.title, number, total))
    for page in builder.pages:
        stream = page.stream().encode("latin-1", "replace")
        packed = zlib.compress(stream, 9)
        content_id = len(objects) + 1
        objects.append(("STREAM", packed))
        page_id = len(objects) + 1
        fonts = " ".join("/%s %d 0 R" % (name, number) for name, number in font_ids.items())
        objects.append("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] /Resources << /Font << %s >> >>"
                       " /Contents %d 0 R >>" % (PAGE_W, PAGE_H, fonts, content_id))
        page_ids.append(page_id)
    objects[1] = "<< /Type /Pages /Count %d /Kids [%s] >>" % (
        len(page_ids), " ".join("%d 0 R" % pid for pid in page_ids))

    out = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = []
    for number, obj in enumerate(objects, start=1):
        offsets.append(len(out))
        out += b"%d 0 obj\n" % number
        if isinstance(obj, tuple) and obj and obj[0] == "STREAM":
            data = obj[1]
            out += b"<< /Length %d /Filter /FlateDecode >>\nstream\n" % len(data)
            out += data + b"\nendstream"
        else:
            out += obj.encode("latin-1")
        out += b"\nendobj\n"
    xref = len(out)
    out += b"xref\n0 %d\n" % (len(objects) + 1)
    out += b"0000000000 65535 f \n"
    for offset in offsets:
        out += b"%010d 00000 n \n" % offset
    out += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objects) + 1, xref)
    with open(path, "wb") as handle:
        handle.write(bytes(out))


def main(argv):
    if len(argv) != 3:
        print(__doc__)
        return 2
    source, target = argv[1], argv[2]
    with open(source, "r", encoding="utf-8") as handle:
        markdown = handle.read()
    builder = Builder()
    render_markdown(markdown, builder)
    write_pdf(builder, target)
    print("%s -> %s (%d page(s))" % (source, target, len(builder.pages)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
