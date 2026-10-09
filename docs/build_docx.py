# -*- coding: utf-8 -*-
from pathlib import Path
import sys
import shutil

try:
    from docx import Document
    from docx.shared import Pt, Cm, RGBColor
    from docx.enum.text import WD_ALIGN_PARAGRAPH
    from docx.oxml.ns import qn
except ImportError:
    import subprocess
    subprocess.check_call([sys.executable, "-m", "pip", "install", "python-docx", "-q"])
    from docx import Document
    from docx.shared import Pt, Cm, RGBColor
    from docx.enum.text import WD_ALIGN_PARAGRAPH
    from docx.oxml.ns import qn

DOCS = Path(__file__).resolve().parent
FIG_MARK = "\u3010\u63d2\u56fe"  # ����ͼ


def read_md():
    cands = [p for p in DOCS.glob("*.md") if "iCAN" in p.name]
    if not cands:
        raise FileNotFoundError("md not found")
    p = cands[0]
    for enc in ("utf-8", "utf-8-sig", "gbk"):
        try:
            return p, p.read_text(encoding=enc)
        except UnicodeDecodeError:
            continue
    raise UnicodeDecodeError("cannot decode md", b"", 0, 1, "fail")


def font(run, size=11, bold=False, name="SimSun", color=None):
    run.bold = bold
    run.font.size = Pt(size)
    run.font.name = name
    run._element.rPr.rFonts.set(qn("w:eastAsia"), name)
    if color is not None:
        run.font.color.rgb = color


def para(doc, text, size=11, bold=False, center=False, after=6, color=None):
    p = doc.add_paragraph()
    if center:
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = p.add_run(text)
    font(r, size=size, bold=bold, color=color)
    p.paragraph_format.space_after = Pt(after)
    p.paragraph_format.line_spacing = 1.3
    return p


def main():
    md_path, text = read_md()
    out = DOCS / "iCAN-product-manual.docx"

    doc = Document()
    for s in doc.sections:
        s.top_margin = Cm(2.0)
        s.bottom_margin = Cm(2.0)
        s.left_margin = Cm(2.2)
        s.right_margin = Cm(2.2)

    para(doc, "iCAN " + "\u5927\u5b66\u751f\u521b\u65b0\u521b\u4e1a\u5927\u8d5b", 14, True, True, 8)
    para(doc, "\u521b\u65b0\u8d5b\u9053 \u00b7 \u4ea7\u54c1\u8bf4\u660e\u4e66", 16, True, True, 24)
    para(doc, "\u805a\u80fd\u4e91\u67a2", 28, True, True, 10)
    para(doc, "\u8d1f\u8377\u7c7b\u865a\u62df\u7535\u5382\u667a\u80fd\u4eff\u771f\u8fd0\u8425\u5e73\u53f0", 14, False, True, 28)
    para(doc, "\uff08\u76f2\u5ba1\u7248\uff09  V4.0", 11, False, True, 6)
    doc.add_page_break()

    lines = text.splitlines()
    i = 0
    while i < len(lines):
        if lines[i].startswith("## "):
            break
        i += 1

    while i < len(lines):
        line = lines[i].rstrip()
        if not line or line.strip() == "---":
            i += 1
            continue

        if line.startswith("```"):
            buf = []
            i += 1
            while i < len(lines) and not lines[i].startswith("```"):
                buf.append(lines[i])
                i += 1
            i += 1
            p = doc.add_paragraph()
            r = p.add_run("\n".join(buf))
            font(r, size=9, name="Consolas")
            continue

        if line.startswith("|"):
            rows = []
            while i < len(lines) and lines[i].startswith("|"):
                cells = [c.strip() for c in lines[i].strip().strip("|").split("|")]
                if not all(set(c) <= set("-: ") for c in cells):
                    rows.append(cells)
                i += 1
            if rows:
                cols = max(len(r) for r in rows)
                t = doc.add_table(rows=len(rows), cols=cols)
                t.style = "Table Grid"
                for ri, row in enumerate(rows):
                    for ci in range(cols):
                        cell = t.cell(ri, ci)
                        cell.text = row[ci] if ci < len(row) else ""
                        for p in cell.paragraphs:
                            for r in p.runs:
                                font(r, size=9, bold=(ri == 0))
                doc.add_paragraph()
            continue

        if line.startswith(">") and FIG_MARK in line:
            para(doc, line.lstrip("> ").strip(), 10, True, False, 10, RGBColor(0x1F, 0x6F, 0xB5))
            i += 1
            continue

        if line.startswith("> "):
            para(doc, line[2:].replace("**", ""), 11, False, False, 8)
            i += 1
            continue

        raw = line.replace("**", "")
        if line.startswith("# "):
            para(doc, raw[2:], 18, True, False, 12)
        elif line.startswith("## "):
            para(doc, raw[3:], 14, True, False, 10)
        elif line.startswith("### "):
            para(doc, raw[4:], 12, True, False, 8)
        elif line.startswith("#### "):
            para(doc, raw[5:], 11, True, False, 6)
        elif line.startswith("- ") or line.startswith("* "):
            para(doc, "\u2022 " + raw[2:], 11, False, False, 3)
        else:
            para(doc, raw, 11, False, False, 6)
        i += 1

    doc.save(str(out))
    print("saved", out.name, out.stat().st_size)

    target = DOCS / ("iCAN-" + "\u4ea7\u54c1\u8bf4\u660e\u4e66-" + "\u805a\u80fd\u4e91\u67a2.docx")
    shutil.copyfile(out, target)
    print("saved", target.name, target.stat().st_size)
    print("md_chars", len(text))


if __name__ == "__main__":
    main()
