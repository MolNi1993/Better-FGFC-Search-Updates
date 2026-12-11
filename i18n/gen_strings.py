"""Builds res/values*/strings.xml from compact key=value files.

Usage (from the project folder):  python3 i18n/gen_strings.py i18n app/src/main/res

i18n/de.txt        German (default, values/)
i18n/<lang>.txt    translations (values-<lang>/)
i18n/fixed.txt     FGFC field names, identical in all languages (values/, translatable=false)
i18n/filekinds.txt file-name parts: German for de, English for every other language
"""
import re, sys, pathlib

I18N = pathlib.Path(sys.argv[1])
RES = pathlib.Path(sys.argv[2])
LANGS = ["en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"]
lenient = "--lenient" in sys.argv

def load(path):
    out = {}
    for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.startswith("#"):
            continue
        if "=" not in line:
            sys.exit(f"{path}:{n}: no '='")
        k, v = line.split("=", 1)
        k = k.strip()
        if k in out:
            sys.exit(f"{path}:{n}: duplicate key {k}")
        out[k] = v.strip()
    return out

def esc(v):
    v = v.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    v = v.replace("'", "\\'").replace('"', '\\"').replace("\\\\n", "\\n")
    if v[:1] in ("@", "?"):
        v = "\\" + v
    return v

PH = re.compile(r"%(\d+)\$[sd]|%%")
def placeholders(v):
    return sorted(m.group(0) for m in PH.finditer(v))

def write(lang_dir, items, fixed=None):
    d = RES / lang_dir
    d.mkdir(parents=True, exist_ok=True)
    lines = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Generated from i18n/*.txt – edit those files, not this one. -->", "<resources>"]
    for k, v in items.items():
        lines.append(f'    <string name="{k}">{esc(v)}</string>')
    for k, v in (fixed or {}).items():
        lines.append(f'    <string name="{k}" translatable="false">{esc(v)}</string>')
    lines.append("</resources>")
    (d / "strings.xml").write_text("\n".join(lines) + "\n", encoding="utf-8")

de = load(I18N / "de.txt")
fixed = load(I18N / "fixed.txt")
kinds = {}
for line in (I18N / "filekinds.txt").read_text(encoding="utf-8").splitlines():
    if not line.strip():
        continue
    lang, *pairs = line.split("|")
    for p in pairs:
        k, v = p.split("=", 1)
        kinds.setdefault(lang, {})[k] = v
for k, v in kinds["de"].items():
    if not re.fullmatch(r"[A-Za-z]+", v):
        sys.exit(f"file kind {k} must be letters only")

write("values", {**de, **kinds["de"]}, fixed)
problems = []
for lang in LANGS:
    path = I18N / f"{lang}.txt"
    tr = load(path) if path.exists() else {}
    for k in tr:
        if k not in de:
            problems.append(f"{lang}: unknown key {k}")
    out = {}
    for k, v in de.items():
        if k not in tr:
            problems.append(f"{lang}: missing {k}")
            out[k] = load(I18N / "en.txt").get(k, v) if (I18N / "en.txt").exists() and lang != "en" else v
            continue
        if placeholders(tr[k]) != placeholders(v):
            problems.append(f"{lang}: placeholders differ in {k}: {placeholders(tr[k])} vs {placeholders(v)}")
        out[k] = tr[k]
    write(f"values-{lang}", {**out, **kinds["en"]})
print(f"{len(de)} texts, {len(fixed)} fixed, {len(LANGS)} translations")
if problems:
    print("\n".join(problems[:40]) + (f"\n… {len(problems)} problems" if len(problems) > 40 else ""))
    if not lenient:
        sys.exit(1)
