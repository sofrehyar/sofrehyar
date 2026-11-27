#!/usr/bin/env python3
"""Prints how many tests ran per module, so a green build cannot hide skipped suites."""
import pathlib, xml.etree.ElementTree as ET
from collections import defaultdict
root = pathlib.Path(__file__).resolve().parent.parent
totals = defaultdict(lambda: [0, 0, 0])
for f in root.glob("**/build/test-results/**/*.xml"):
    s = ET.parse(f).getroot()
    module = str(f.relative_to(root)).split("/build/")[0]
    t = totals[module]
    t[0] += int(s.get("tests", 0)); t[1] += int(s.get("failures", 0)) + int(s.get("errors", 0)); t[2] += int(s.get("skipped", 0))
for m, (n, fail, skip) in sorted(totals.items()):
    print(f"{m}: {n} tests, {fail} failed, {skip} skipped")
