import argparse
import re
import shutil
import subprocess
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Inches, Pt

DRAWIO_REF_RE = re.compile(
    r"(?:!\[([^\]]*)\]\(([^)\s]+\.drawio)\)|`?([^`\s()\[\]]+\.drawio)`?)"
)


def find_drawio_cli() -> str | None:
    for name in ("drawio", "draw.io"):
        found = shutil.which(name)
        if found:
            return found
    candidates = [
        Path(r"C:\Program Files\draw.io\draw.io.exe"),
        Path(r"C:\Program Files (x86)\draw.io\draw.io.exe"),
    ]
    for path in candidates:
        if path.exists():
            return str(path)
    return None


def strip_leading_dots(rel_path: str) -> str:
    cleaned = rel_path.strip().strip("`").replace("\\", "/")
    while cleaned.startswith("./"):
        cleaned = cleaned[2:]
    while cleaned.startswith("../"):
        cleaned = cleaned[3:]
    return cleaned


def resolve_drawio_source(rel_drawio: str, md_path: Path, project_root: Path) -> Path | None:
    raw = rel_drawio.strip().strip("`")
    cleaned = strip_leading_dots(raw)
    candidates = [
        (md_path.parent / raw).resolve(),
        (project_root / raw.lstrip("./")).resolve(),
        (project_root / cleaned).resolve(),
        (project_root / "diagrams" / Path(cleaned).name).resolve(),
    ]
    for p in candidates:
        if p.exists() and p.is_file():
            return p
    for match in project_root.rglob(Path(cleaned).name):
        if match.is_file() and "diagrams" in match.parts:
            return match
    return None


def find_existing_png(
    rel_drawio: str,
    drawio_abs: Path | None,
    project_root: Path,
    build_dir: Path,
) -> Path | None:
    cleaned = strip_leading_dots(rel_drawio)
    stem = (drawio_abs.stem if drawio_abs else Path(cleaned).stem)
    rel_png = Path(cleaned).with_suffix(".png")

    search_roots = [
        build_dir,
        build_dir / "diagrams",
        project_root / "build" / "diagrams",
        project_root / "build",
        project_root / "assets" / "diagrams",
        project_root / "diagrams",
    ]
    for root in search_roots:
        for cand in (
            root / f"{stem}.png",
            root / rel_png,
            root / rel_png.name,
        ):
            if cand.exists() and cand.is_file():
                return cand

    for match in project_root.rglob(f"{stem}.png"):
        if match.is_file() and any(part in ("build", "assets", "diagrams") for part in match.parts):
            return match
    return None


def export_drawio_to_png(
    drawio_path: Path,
    out_png: Path,
    cli_path: str | None,
    scale: float = 2.0,
) -> tuple[bool, str]:
    out_png.parent.mkdir(parents=True, exist_ok=True)
    if out_png.exists() and out_png.stat().st_mtime >= drawio_path.stat().st_mtime:
        return True, "cached"
    if not cli_path:
        return False, "no_cli"
    cmd = [
        cli_path,
        "-x",
        "-f",
        "png",
        "-s",
        str(scale),
        "-o",
        str(out_png),
        str(drawio_path),
    ]
    try:
        res = subprocess.run(cmd, capture_output=True, text=True, timeout=90)
        if res.returncode == 0 and out_png.exists() and out_png.stat().st_size > 0:
            return True, "exported"
        err = (res.stderr or res.stdout or f"exit={res.returncode}").strip()
        return False, err[:200]
    except Exception as exc:
        return False, str(exc)[:200]


def set_run_font(
    run,
    font_name: str = "Times New Roman",
    size_pt: float = 13,
    bold: bool = False,
    italic: bool = False,
):
    run.font.name = font_name
    run.font.size = Pt(size_pt)
    run.bold = bold
    run.italic = italic
    rPr = run._r.get_or_add_rPr()
    rFonts = rPr.find(qn("w:rFonts"))
    if rFonts is None:
        rFonts = OxmlElement("w:rFonts")
        rPr.insert(0, rFonts)
    rFonts.set(qn("w:ascii"), font_name)
    rFonts.set(qn("w:hAnsi"), font_name)
    rFonts.set(qn("w:cs"), font_name)


def set_cell_shading(cell, fill_hex: str = "DCE6F1"):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill_hex)
    tcPr.append(shd)


def style_paragraph(
    p,
    *,
    first_line_indent_cm: float = 0.0,
    line_spacing: float = 1.5,
    space_before_pt: float = 0.0,
    space_after_pt: float = 6.0,
    align=WD_ALIGN_PARAGRAPH.JUSTIFY,
):
    pf = p.paragraph_format
    pf.first_line_indent = Cm(first_line_indent_cm)
    pf.line_spacing = line_spacing
    pf.space_before = Pt(space_before_pt)
    pf.space_after = Pt(space_after_pt)
    p.alignment = align


def add_formatted_runs(p, text: str, base_size: float = 13, italic_default: bool = False):
    token_re = re.compile(r"(\*\*[^*]+\*\*|\*[^*\n]+\*|`[^`]+`)")
    pos = 0
    for m in token_re.finditer(text):
        if m.start() > pos:
            r = p.add_run(text[pos : m.start()])
            set_run_font(r, size_pt=base_size, italic=italic_default)
        tok = m.group(0)
        if tok.startswith("**") and tok.endswith("**"):
            r = p.add_run(tok[2:-2])
            set_run_font(r, size_pt=base_size, bold=True, italic=italic_default)
        elif tok.startswith("*") and tok.endswith("*"):
            r = p.add_run(tok[1:-1])
            set_run_font(r, size_pt=base_size, italic=True)
        elif tok.startswith("`") and tok.endswith("`"):
            r = p.add_run(tok[1:-1])
            set_run_font(r, font_name="Consolas", size_pt=max(10.5, base_size - 2), italic=italic_default)
        pos = m.end()
    if pos < len(text):
        r = p.add_run(text[pos:])
        set_run_font(r, size_pt=base_size, italic=italic_default)


def is_table_separator(line: str) -> bool:
    cells = [c.strip() for c in line.strip().strip("|").split("|")]
    return len(cells) > 0 and all(re.fullmatch(r":?-{3,}:?", c) for c in cells)


def parse_table_row(line: str) -> list[str]:
    return [c.strip() for c in line.strip().strip("|").split("|")]


def init_document() -> Document:
    doc = Document()
    normal = doc.styles["Normal"]
    normal.font.name = "Times New Roman"
    normal.font.size = Pt(13)
    normal.paragraph_format.line_spacing = 1.5
    normal.paragraph_format.first_line_indent = Cm(1.27)
    for section in doc.sections:
        section.page_width = Cm(21.0)
        section.page_height = Cm(29.7)
        section.top_margin = Cm(2.5)
        section.bottom_margin = Cm(2.5)
        section.left_margin = Cm(3.0)
        section.right_margin = Cm(2.0)
    return doc


def append_markdown_file(
    doc: Document,
    md_path: Path,
    project_root: Path,
    build_dir: Path,
    drawio_cli: str | None,
    stats: dict,
):
    lines = md_path.read_text(encoding="utf-8").splitlines()
    i = 0
    in_code = False
    code_lines: list[str] = []
    prose_buf: list[str] = []

    def flush_prose():
        nonlocal prose_buf
        if not prose_buf:
            return
        text = " ".join(x.strip() for x in prose_buf if x.strip())
        prose_buf = []
        if not text:
            return
        p = doc.add_paragraph()
        style_paragraph(p, first_line_indent_cm=1.27, line_spacing=1.5, space_after_pt=6)
        add_formatted_runs(p, text, base_size=13)

    def flush_code():
        nonlocal code_lines
        if not code_lines:
            return
        p = doc.add_paragraph()
        style_paragraph(
            p,
            first_line_indent_cm=0.0,
            line_spacing=1.15,
            space_before_pt=4,
            space_after_pt=6,
            align=WD_ALIGN_PARAGRAPH.LEFT,
        )
        r = p.add_run("\n".join(code_lines))
        set_run_font(r, font_name="Consolas", size_pt=10)
        code_lines = []

    while i < len(lines):
        raw = lines[i]
        stripped = raw.strip()

        if stripped.startswith("```"):
            flush_prose()
            if in_code:
                flush_code()
                in_code = False
            else:
                in_code = True
                code_lines = []
            i += 1
            continue

        if in_code:
            code_lines.append(raw)
            i += 1
            continue

        if not stripped:
            flush_prose()
            i += 1
            continue

        if "|" in stripped and i + 1 < len(lines) and is_table_separator(lines[i + 1]):
            flush_prose()
            headers = parse_table_row(stripped)
            i += 2
            rows = []
            while i < len(lines) and "|" in lines[i] and lines[i].strip():
                rows.append(parse_table_row(lines[i]))
                i += 1
            col_count = len(headers)
            table = doc.add_table(rows=1 + len(rows), cols=col_count)
            table.style = "Table Grid"
            col_width_cm = 16.0 / max(1, col_count)
            for c_idx, h in enumerate(headers):
                cell = table.rows[0].cells[c_idx]
                cell.width = Cm(col_width_cm)
                set_cell_shading(cell, "DCE6F1")
                p = cell.paragraphs[0]
                style_paragraph(p, first_line_indent_cm=0.0, line_spacing=1.15, space_after_pt=2, align=WD_ALIGN_PARAGRAPH.LEFT)
                r = p.add_run(h)
                set_run_font(r, size_pt=11.5, bold=True)
            for r_idx, row in enumerate(rows, start=1):
                for c_idx in range(col_count):
                    val = row[c_idx] if c_idx < len(row) else ""
                    cell = table.rows[r_idx].cells[c_idx]
                    cell.width = Cm(col_width_cm)
                    p = cell.paragraphs[0]
                    style_paragraph(p, first_line_indent_cm=0.0, line_spacing=1.15, space_after_pt=2, align=WD_ALIGN_PARAGRAPH.LEFT)
                    add_formatted_runs(p, val, base_size=11.5)
            doc.add_paragraph().paragraph_format.space_after = Pt(4)
            continue

        hm = re.match(r"^(#{1,4})\s+(.+)$", stripped)
        if hm:
            flush_prose()
            level = len(hm.group(1))
            title = hm.group(2).strip()
            p = doc.add_paragraph()
            sizes = {1: 16, 2: 14, 3: 13, 4: 13}
            style_paragraph(
                p,
                first_line_indent_cm=0.0,
                line_spacing=1.3,
                space_before_pt=12 if level <= 2 else 8,
                space_after_pt=6,
                align=WD_ALIGN_PARAGRAPH.LEFT,
            )
            r = p.add_run(title)
            set_run_font(r, size_pt=sizes.get(level, 13), bold=(level <= 3), italic=(level == 4))
            i += 1
            continue

        dm = DRAWIO_REF_RE.search(stripped)
        if dm and ".drawio" in stripped:
            flush_prose()
            alt_text = (dm.group(1) or "").strip()
            rel_drawio = (dm.group(2) or dm.group(3) or "").strip()
            stats["total_refs"] += 1

            drawio_abs = resolve_drawio_source(rel_drawio, md_path, project_root)
            existing_png = find_existing_png(rel_drawio, drawio_abs, project_root, build_dir)

            if existing_png is None and drawio_abs is not None:
                out_png = build_dir / f"{drawio_abs.stem}.png"
                ok, reason = export_drawio_to_png(drawio_abs, out_png, drawio_cli)
                if ok and out_png.exists():
                    existing_png = out_png
                    stats["exported"] += 1
                else:
                    stats["missing"].append((md_path.name, rel_drawio, f"export_fail:{reason}"))
            elif existing_png is not None:
                stats["found_png"] += 1
            else:
                stats["missing"].append((md_path.name, rel_drawio, "drawio_not_found"))

            if existing_png is not None:
                p_img = doc.add_paragraph()
                style_paragraph(
                    p_img,
                    first_line_indent_cm=0.0,
                    line_spacing=1.15,
                    space_before_pt=4,
                    space_after_pt=2,
                    align=WD_ALIGN_PARAGRAPH.CENTER,
                )
                p_img.add_run().add_picture(str(existing_png), width=Inches(6.0))
                caption = alt_text or f"Sơ đồ: {Path(rel_drawio).stem}"
                p_cap = doc.add_paragraph()
                style_paragraph(p_cap, first_line_indent_cm=0.0, line_spacing=1.15, space_after_pt=8, align=WD_ALIGN_PARAGRAPH.CENTER)
                add_formatted_runs(p_cap, f"*{caption}*", base_size=12, italic_default=True)
            else:
                p_fb = doc.add_paragraph()
                style_paragraph(p_fb, first_line_indent_cm=0.0, line_spacing=1.2, space_after_pt=6, align=WD_ALIGN_PARAGRAPH.LEFT)
                add_formatted_runs(p_fb, f"[Sơ đồ .drawio chưa xuất ảnh: `{rel_drawio}`]", base_size=12, italic_default=True)
            i += 1
            continue

        lm = re.match(r"^(\s*)(?:[-*+]|\d+\.)\s+(.+)$", raw)
        if lm:
            flush_prose()
            indent_level = len(lm.group(1)) // 2
            content = lm.group(2).strip()
            p = doc.add_paragraph()
            style_paragraph(
                p,
                first_line_indent_cm=0.0,
                line_spacing=1.5,
                space_after_pt=4,
                align=WD_ALIGN_PARAGRAPH.JUSTIFY,
            )
            p.paragraph_format.left_indent = Cm(0.63 + indent_level * 0.63)
            prefix = "• " if not re.match(r"^\s*\d+\.", raw) else ""
            add_formatted_runs(p, prefix + content, base_size=13)
            i += 1
            continue

        prose_buf.append(stripped)
        i += 1

    flush_prose()
    flush_code()
    doc.add_page_break()


def build_chapter(
    chapter_num: int,
    project_root: Path,
    out_dir: Path,
    build_dir: Path,
    drawio_cli: str | None,
    stats: dict,
):
    chap_dir = project_root / "docs" / f"chuong-{chapter_num}"
    md_files = sorted(chap_dir.glob("*.md"), key=lambda p: p.name)
    if not md_files:
        print(f"[SKIP] Không tìm thấy file .md trong {chap_dir}")
        return
    doc = init_document()
    for md_file in md_files:
        print(f"  + Gộp {md_file.relative_to(project_root)}")
        append_markdown_file(doc, md_file, project_root, build_dir, drawio_cli, stats)
    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / f"chuong_{chapter_num}.docx"
    doc.save(str(out_path))
    print(f"[OK] Đã xuất {out_path}")


def main():
    parser = argparse.ArgumentParser(description="Gộp Markdown theo chương + chèn ảnh .drawio -> DOCX")
    parser.add_argument("--root", type=Path, default=Path("."), help="Thư mục gốc dự án")
    parser.add_argument("--chapters", nargs="+", type=int, default=[1, 2, 3], help="Danh sách chương cần xuất")
    parser.add_argument("--out-dir", type=Path, default=Path("output_docx"), help="Thư mục xuất .docx")
    parser.add_argument("--build-dir", type=Path, default=Path("build/diagrams"), help="Thư mục chứa ảnh PNG xuất từ .drawio")
    args = parser.parse_args()

    project_root = args.root.resolve()
    drawio_cli = find_drawio_cli()
    print(f"[INFO] draw.io CLI: {drawio_cli or 'KHÔNG TÌM THẤY'}")

    stats = {"total_refs": 0, "found_png": 0, "exported": 0, "missing": []}
    for ch in args.chapters:
        build_chapter(ch, project_root, args.out_dir.resolve(), args.build_dir.resolve(), drawio_cli, stats)

    print(
        f"\n[SUMMARY] Tổng tham chiếu: {stats['total_refs']} | "
        f"Có sẵn PNG: {stats['found_png']} | Mới xuất: {stats['exported']} | Thiếu: {len(stats['missing'])}"
    )
    for md_name, ref, reason in stats["missing"][:30]:
        print(f"  - {md_name}: {ref} ({reason})")


if __name__ == "__main__":
    main()
