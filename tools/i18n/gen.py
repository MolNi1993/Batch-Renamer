"""Erzeugt res/values*/strings.xml aus den Übersetzungstabellen.
Aufruf: python3 -I gen.py <res-Ordner>
Spalte 0 (Deutsch) landet in values/ (Standard), die übrigen in values-<code>/.
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from t1 import T1  # noqa: E402
from t2 import T2  # noqa: E402
from t3 import T3  # noqa: E402

LANGS = ["de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"]
ROWS = T1 + T2 + T3
ARRAY = ("sort_options", ["sort_name", "sort_date_asc", "sort_date_desc"])


def esc(s):
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"')
    s = s.replace("\n", "\\n")
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s


def check():
    keys = set()
    for r in ROWS:
        assert len(r) == 1 + len(LANGS), ("Spaltenzahl", r[0], len(r))
        assert r[0] not in keys, ("doppelt", r[0])
        keys.add(r[0])
        ref = sorted(re.findall(r"%\d\$[sd]|%%", r[1]))
        for i, t in enumerate(r[1:]):
            assert t.strip(), ("leer", r[0], LANGS[i])
            got = sorted(re.findall(r"%\d\$[sd]|%%", t))
            assert got == ref, ("Platzhalter", r[0], LANGS[i], got, ref)
            assert "%" not in re.sub(r"%\d\$[sd]|%%", "", t), ("loses %", r[0], LANGS[i])
    return keys


def main(res):
    check()
    for i, lang in enumerate(LANGS):
        d = os.path.join(res, "values" if lang == "de" else "values-" + lang)
        os.makedirs(d, exist_ok=True)
        out = ['<?xml version="1.0" encoding="utf-8"?>',
               "<!-- Automatisch erzeugt (gen.py) – Sprache: %s -->" % lang, "<resources>"]
        for r in ROWS:
            out.append('    <string name="%s">%s</string>' % (r[0], esc(r[1 + i])))
        if lang == "de":
            out.append('    <string-array name="%s">' % ARRAY[0])
            for k in ARRAY[1]:
                out.append("        <item>@string/%s</item>" % k)
            out.append("    </string-array>")
        out.append("</resources>")
        with open(os.path.join(d, "strings.xml"), "w", encoding="utf-8") as f:
            f.write("\n".join(out) + "\n")
    print("OK:", len(ROWS), "Texte x", len(LANGS), "Sprachen")


if __name__ == "__main__":
    main(sys.argv[1])
