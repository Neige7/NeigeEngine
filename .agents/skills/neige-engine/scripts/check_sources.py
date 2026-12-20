"""Check a source checkout's skill links, Java symbols and documentation coverage."""
from pathlib import Path
import re
import sys

SKILL = Path(__file__).resolve().parents[1]
ROOT = SKILL.parents[2]
DOCS = ROOT / "docs"
PACKAGE = "pers/neige/engine"
SYMBOL = re.compile(r"`([a-z0-9-]+):([A-Za-z][\w.]*)(?:#(\w+))?`")
SOURCES = ("src/main/java", "src/modern/java")


def read(file: Path) -> str:
    return file.read_text(encoding="utf-8")


def main() -> int:
    errors = []
    links, symbols = set(), set()
    references = [SKILL / "SKILL.md", *sorted((SKILL / "references").glob("*.md"))]
    content = ""
    for page in references:
        body = read(page)
        content += body
        for link in re.findall(r"\]\(([^)#]+)(?:#[^)]*)?\)", body):
            if "://" in link:
                continue
            path = (page.parent / link).resolve()
            if not path.is_relative_to(ROOT) or not path.is_file():
                errors.append(f"Broken link in {page.name}: {link}")
            links.add(path)
        symbols.update(item for item in SYMBOL.findall(body) if item[0] != "neigeengine")
    for page in references[1:]:
        if page not in links:
            errors.append(f"Unlinked skill reference: {page.name}")
    for module, name, member in sorted(symbols):
        if module not in {"common", "server-plugin", "client-mod", "server-1201", "client-1201",
                          "minecraft-shared", "legacy-shared", "proxy-plugin"}:
            errors.append(f"Unknown source root: {module}")
            continue
        target = name.replace(".", "/")
        for source in SOURCES:
            path = ROOT / module / source / PACKAGE / target
            if not member and path.is_dir():
                break
            java = path.with_suffix(".java")
            if java.is_file() and (not member or re.search(rf"(?m)^    [\w@<>,.? \[\]]+\b{member}\s*(?:\(|=|;)", read(java))):
                break
        else:
            errors.append(f"Missing source symbol: {module}:{name}#{member}")
    config = ROOT / "server-plugin/src/main/java" / PACKAGE / "config/ConfigFolder.java"
    folders = set(re.findall(r'\b[A-Z][A-Z_0-9]*\("([a-z0-9-]+)"', read(config))) | {"gui", "resources", "migrations"}
    for folder in sorted(folders):
        if f"`{folder}/`" not in content:
            errors.append(f"Missing config directory: {folder}/")
    pages = {DOCS / (slug + ".md") for slug in re.findall(r"'([a-z][\w-]*)'", read(DOCS / "sidebars.js"))
             if (DOCS / (slug + ".md")).exists()}
    for page in sorted(pages - links):
        errors.append(f"Missing manual page: {page.name}")
    english = DOCS / "i18n/en/docusaurus-plugin-content-docs/current"
    for page in sorted(pages):
        translation = english / page.name
        body = read(translation).strip() if translation.is_file() else ""
        if not body or body == read(page).strip():
            errors.append(f"Missing English translation: {page.name}")
    if not pages or not symbols:
        errors.append("No manual pages or symbols were found")
    print(f"{len(symbols)} symbols, {len(folders)} directories, {len(pages)} manual page pairs, {len(errors)} errors")
    for error in errors:
        print(error)
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
