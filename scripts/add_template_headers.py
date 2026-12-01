#!/usr/bin/env python3
"""Inject header/footer stories into the generated template packages.

The app's DOCX/ODT package builders don't emit headers/footers, so this
post-processing step adds them:

- DOCX: word/header1.xml + word/footer1.xml parts, content-type overrides,
  document relationships, and w:headerReference/w:footerReference in sectPr.
- ODT: <style:header>/<style:footer> children on the master page in styles.xml.

Run from the repo root: python3 scripts/add_template_headers.py
"""

import re
import zipfile
from pathlib import Path

TEMPLATES_DIR = Path(__file__).resolve().parent.parent / "app/src/main/assets/templates"

W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
RELS_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
CT_NS = "http://schemas.openxmlformats.org/package/2006/content-types"
HDR_CT = "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"
FTR_CT = "application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"
HEADER_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/header"
FOOTER_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer"

# (file stem, header text, footer text)
TEMPLATES = {
    "letter": ("TDoc template — Business letter", "Created with TDoc"),
    "resume": ("TDoc template — Resume", "Created with TDoc"),
    "meeting-notes": ("TDoc template — Meeting notes", "Created with TDoc"),
}


def esc(text: str) -> str:
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def header_part_xml(text: str) -> str:
    return (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        f'<w:hdr xmlns:w="{W_NS}">'
        '<w:p><w:pPr><w:jc w:val="right"/></w:pPr>'
        '<w:r><w:rPr><w:sz w:val="18"/><w:color w:val="808080"/></w:rPr>'
        f"<w:t>{esc(text)}</w:t></w:r></w:p></w:hdr>"
    )


def footer_part_xml(text: str) -> str:
    return (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        f'<w:ftr xmlns:w="{W_NS}">'
        '<w:p><w:pPr><w:jc w:val="center"/></w:pPr>'
        '<w:r><w:rPr><w:sz w:val="18"/><w:color w:val="808080"/></w:rPr>'
        f"<w:t>{esc(text)}</w:t></w:r></w:p></w:ftr>"
    )


def patch_docx(path: Path, header_text: str, footer_text: str) -> None:
    with zipfile.ZipFile(path) as z:
        entries = {name: z.read(name) for name in z.namelist()}

    header_xml = header_part_xml(header_text)
    footer_xml = footer_part_xml(footer_text)

    # Content types: add overrides for the new parts.
    ct = entries["[Content_Types].xml"].decode("utf-8")
    ct = ct.replace(
        "</Types>",
        f'<Override PartName="/word/header1.xml" ContentType="{HDR_CT}"/>'
        f'<Override PartName="/word/footer1.xml" ContentType="{FTR_CT}"/></Types>',
    )
    entries["[Content_Types].xml"] = ct.encode("utf-8")

    # Document relationships: pick unused rIds.
    rels = entries["word/_rels/document.xml.rels"].decode("utf-8")
    used = {int(m) for m in re.findall(r'Id="rId(\d+)"', rels)}
    next_id = max(used) + 1 if used else 1
    header_rid, footer_rid = f"rId{next_id}", f"rId{next_id + 1}"
    rels = rels.replace(
        "</Relationships>",
        f'<Relationship Id="{header_rid}" Type="{HEADER_REL}" Target="header1.xml"/>'
        f'<Relationship Id="{footer_rid}" Type="{FOOTER_REL}" Target="footer1.xml"/>'
        "</Relationships>",
    )
    entries["word/_rels/document.xml.rels"] = rels.encode("utf-8")

    # sectPr: header/footer references must precede w:pgSz.
    doc = entries["word/document.xml"].decode("utf-8")
    refs = (
        f'<w:headerReference w:type="default" r:id="{header_rid}"/>'
        f'<w:footerReference w:type="default" r:id="{footer_rid}"/>'
    )
    if "<w:headerReference" not in doc:
        doc = doc.replace("<w:sectPr>", f"<w:sectPr>{refs}", 1)
    entries["word/document.xml"] = doc.encode("utf-8")

    entries["word/header1.xml"] = header_xml.encode("utf-8")
    entries["word/footer1.xml"] = footer_xml.encode("utf-8")

    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in entries.items():
            z.writestr(name, data)


def patch_odt(path: Path, header_text: str, footer_text: str) -> None:
    with zipfile.ZipFile(path) as z:
        infos = z.infolist()
        entries = {info.filename: z.read(info.filename) for info in infos}
        order = [info.filename for info in infos]

    styles = entries["styles.xml"].decode("utf-8")
    header_footer = (
        f'<style:header><text:p>{esc(header_text)}</text:p></style:header>'
        f'<style:footer><text:p>{esc(footer_text)}</text:p></style:footer>'
    )
    # Master pages are emitted self-closing; expand the first one.
    styles = re.sub(
        r"(<style:master-page\b[^>]*/>)",
        lambda m: m.group(1)[:-2] + ">" + header_footer + "</style:master-page>",
        styles,
        count=1,
    )
    entries["styles.xml"] = styles.encode("utf-8")

    # ODF requires the mimetype entry first and stored (uncompressed).
    with zipfile.ZipFile(path, "w") as z:
        mimetype = entries["mimetype"]
        info = zipfile.ZipInfo("mimetype")
        info.compress_type = zipfile.ZIP_STORED
        z.writestr(info, mimetype)
        for name in order:
            if name == "mimetype":
                continue
            z.writestr(name, entries[name])


def main() -> None:
    for stem, (header, footer) in TEMPLATES.items():
        docx = TEMPLATES_DIR / f"{stem}.docx"
        odt = TEMPLATES_DIR / f"{stem}.odt"
        patch_docx(docx, header, footer)
        patch_odt(odt, header, footer)
        print(f"patched {docx.name}, {odt.name}")


if __name__ == "__main__":
    main()
