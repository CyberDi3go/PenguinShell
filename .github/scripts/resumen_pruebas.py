#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Resume los XML de JUnit en la página de la ejecución y anota cada fallo."""
import os
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def escape(text, prop=False):
    text = text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    return text.replace(":", "%3A").replace(",", "%2C") if prop else text


def main(root):
    lines = ["## Pruebas unitarias", "", "| Variante | Total | Fallidas | Omitidas |", "|---|--:|--:|--:|"]
    skipped = []
    folders = sorted({p.parent for p in root.rglob("TEST-*.xml")})
    if not folders:
        print("::error title=Sin resultados::No se ejecutó ninguna prueba. Revisa el paso de Gradle.")
        return 1
    for folder in folders:
        total = failed = omitted = 0
        for file in sorted(folder.glob("TEST-*.xml")):
            for case in ET.parse(file).getroot().iter("testcase"):
                total += 1
                name = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
                problem = case.find("failure")
                if problem is None:
                    problem = case.find("error")
                if problem is not None:
                    failed += 1
                    message = (problem.get("message") or problem.text or "Sin mensaje")[:1000]
                    print(f"::error title={escape(name, True)}::{escape(f'{folder.name}: {message}')}")
                elif case.find("skipped") is not None:
                    omitted += 1
                    skipped.append(f"- `{folder.name}` · `{name}`")
        lines.append(f"| {folder.name} | {total} | {failed} | {omitted} |")
        print(f"::notice title={folder.name}::{total} pruebas, {failed} fallidas, {omitted} omitidas")
    if skipped:
        lines += ["", "<details><summary>Pruebas omitidas</summary>", "", *skipped, "", "</details>"]
    text = "\n".join(lines) + "\n"
    print(text)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as out:
            out.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(Path(sys.argv[1])))
