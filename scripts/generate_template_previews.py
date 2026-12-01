#!/usr/bin/env python3
"""Generate bundled template preview thumbnails (WF-A12).

Draws stylized "page" mockups — white sheet, gray text lines, per-template
layout — and writes PNGs to app/src/main/assets/templates/previews/.
Pure stdlib (zlib + struct); no Pillow required.
"""
import os
import struct
import zlib

W, H = 360, 480
OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "templates", "previews")

# Colors (RGB)
BG = (226, 230, 238)          # app-ish backdrop
PAGE = (255, 255, 255)
PAGE_EDGE = (203, 208, 220)
LINE = (176, 182, 196)
LINE_DARK = (120, 128, 146)
ACCENT = (66, 99, 235)        # indigo-ish header band


def new_canvas():
    return [[BG] * W for _ in range(H)]


def rect(px, x0, y0, x1, y1, color):
    for y in range(max(0, y0), min(H, y1)):
        row = px[y]
        for x in range(max(0, x0), min(W, x1)):
            row[x] = color


def hline(px, x, y, w, h, color):
    rect(px, x, y, x + w, y + h, color)


def write_png(path, px):
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBB", *p) for p in row) for row in px)

    def chunk(tag, data):
        c = tag + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)

    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(raw, 9))
           + chunk(b"IEND", b""))
    with open(path, "wb") as f:
        f.write(png)


def draw_page(px, x0=28, y0=24, x1=332, y1=456):
    # subtle shadow then page
    rect(px, x0 + 4, y0 + 6, x1 + 4, y1 + 6, (190, 194, 206))
    rect(px, x0, y0, x1, y1, PAGE)
    rect(px, x0, y0, x1, y0 + 3, PAGE_EDGE)
    rect(px, x0, y1 - 3, x1, y1, PAGE_EDGE)
    rect(px, x0, y0, x0 + 3, y1, PAGE_EDGE)
    rect(px, x1 - 3, y0, x1, y1, PAGE_EDGE)
    return x0 + 22, y0 + 30, x1 - 22  # content margins


def text_lines(px, cx, y, right, specs, gap=14):
    """specs: list of (width, height, color) tuples drawn left-aligned."""
    for w, h, color in specs:
        hline(px, cx, y, min(w, right - cx), h, color)
        y += h + gap
    return y


def letter(px):
    cx, y, right = draw_page(px)
    # sender block, right-aligned-ish (drawn as short lines near right)
    hline(px, right - 150, y, 150, 8, LINE_DARK); y += 18
    hline(px, right - 110, y, 110, 6, LINE); y += 16
    hline(px, right - 130, y, 130, 6, LINE); y += 30
    # date
    hline(px, cx, y, 90, 6, LINE); y += 26
    # recipient block
    y = text_lines(px, cx, y, right, [
        (170, 8, LINE_DARK), (150, 6, LINE), (160, 6, LINE), (90, 6, LINE),
    ], gap=13)
    y += 14
    # salutation + body
    hline(px, cx, y, 70, 6, LINE_DARK); y += 20
    y = text_lines(px, cx, y, right, [
        (right - cx, 6, LINE), (right - cx - 30, 6, LINE), (right - cx - 60, 6, LINE),
        (right - cx, 6, LINE), (right - cx - 45, 6, LINE),
    ], gap=13)
    y += 10
    hline(px, cx, y, 120, 6, LINE_DARK); y += 26
    # signature
    hline(px, cx, y, 110, 6, LINE); y += 18
    hline(px, cx, y, 80, 6, LINE)


def resume(px):
    cx, y, right = draw_page(px)
    # name bar + accent rule
    hline(px, cx, y, 190, 16, LINE_DARK); y += 26
    hline(px, cx, y, right - cx, 4, ACCENT); y += 18
    hline(px, cx, y, 210, 6, LINE); y += 22
    hline(px, cx, y, 160, 6, LINE); y += 34
    # sections: header + bullets
    for _ in range(3):
        hline(px, cx, y, 110, 8, LINE_DARK); y += 16
        for i in range(3):
            # bullet dot + line
            rect(px, cx, y + 2, cx + 5, y + 7, LINE)
            hline(px, cx + 14, y, (right - cx - 14) - (14 if i == 2 else 40), 6, LINE)
            y += 16
        y += 12


def meeting_notes(px):
    cx, y, right = draw_page(px)
    hline(px, cx, y, 200, 14, LINE_DARK); y += 24
    hline(px, cx, y, 130, 6, LINE); y += 28
    # agenda items
    for i in range(4):
        rect(px, cx, y + 1, cx + 6, y + 8, ACCENT)
        hline(px, cx + 16, y, (right - cx - 16) - (30 if i % 2 else 70), 7, LINE_DARK if i % 2 == 0 else LINE)
        y += 22
        hline(px, cx + 16, y, (right - cx - 16) - 50, 5, LINE)
        y += 16
    y += 12
    # action items box
    rect(px, cx, y, right, y + 4, LINE_DARK); y += 14
    for _ in range(3):
        rect(px, cx + 8, y + 2, cx + 13, y + 7, ACCENT)
        hline(px, cx + 22, y, (right - cx - 22) - 40, 6, LINE)
        y += 16


PREVIEWS = {
    "letter": letter,
    "resume": resume,
    "meeting-notes": meeting_notes,
}


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for name, draw in PREVIEWS.items():
        px = new_canvas()
        draw(px)
        path = os.path.join(OUT_DIR, f"{name}.png")
        write_png(path, px)
        print(f"wrote {path} ({os.path.getsize(path)} bytes)")


if __name__ == "__main__":
    main()
