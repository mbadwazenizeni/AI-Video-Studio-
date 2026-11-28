#!/usr/bin/env python3
"""Syntax validation for the repo's Kotlin, TypeScript, XML, TOML and JSON sources.
Uses tree-sitter grammars (no JVM/Android SDK required). Run:
    python3 -m venv .venv && .venv/bin/pip install tree-sitter tree-sitter-kotlin tree-sitter-typescript
    .venv/bin/python tools/validate_syntax.py
"""
import json
import sys
import tomllib
import xml.etree.ElementTree as ET
from pathlib import Path

import tree_sitter_kotlin as tsk
import tree_sitter_typescript as tst
from tree_sitter import Language, Parser

ROOT = Path(__file__).resolve().parent.parent
KOTLIN = Language(tsk.language())
TS = Language(tst.language_typescript())

errors: list[str] = []
counts = {"kotlin": 0, "typescript": 0, "xml": 0, "toml": 0, "json": 0}


def find_errors(node, source: bytes, path: Path):
    stack = [node]
    while stack:
        n = stack.pop()
        if n.type == "ERROR" or n.is_missing:
            line = n.start_point[0] + 1
            snippet = source[n.start_byte : n.end_byte][:80].decode("utf-8", "replace")
            errors.append(f"{path.relative_to(ROOT)}:{line}: syntax error near {snippet!r}")
            if len(errors) > 40:
                return
        stack.extend(n.children)


def parse(path: Path, language: Language, kind: str):
    counts[kind] += 1
    source = path.read_bytes()
    parser = Parser(language)
    tree = parser.parse(source)
    find_errors(tree.root_node, source, path)


for path in sorted(ROOT.rglob("*.kt")):
    if "build/" in str(path) or "node_modules" in str(path):
        continue
    parse(path, KOTLIN, "kotlin")

for path in sorted(ROOT.rglob("*.ts")):
    if "node_modules" in str(path):
        continue
    parse(path, TS, "typescript")

for path in sorted(ROOT.rglob("*.xml")):
    if "build/" in str(path) or "node_modules" in str(path):
        continue
    counts["xml"] += 1
    try:
        ET.parse(path)
    except ET.ParseError as e:
        errors.append(f"{path.relative_to(ROOT)}: XML error: {e}")

for path in sorted(ROOT.rglob("*.toml")):
    counts["toml"] += 1
    try:
        tomllib.loads(path.read_text())
    except Exception as e:
        errors.append(f"{path.relative_to(ROOT)}: TOML error: {e}")

for path in sorted(ROOT.rglob("*.json")):
    if "node_modules" in str(path) or ".gradle" in str(path):
        continue
    counts["json"] += 1
    try:
        json.loads(path.read_text())
    except Exception as e:
        errors.append(f"{path.relative_to(ROOT)}: JSON error: {e}")

print(f"Parsed: {counts}")
if errors:
    print(f"\n{len(errors)} ERROR(S):")
    for e in errors:
        print("  " + e)
    sys.exit(1)
print("All sources parse cleanly ✓")
