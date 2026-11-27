#!/usr/bin/env python3
"""Fails if the merged manifest asks for INTERNET or any permission not on the allow-list."""
import pathlib, sys, xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
root = pathlib.Path(__file__).resolve().parent.parent
allowed = {l.strip() for l in (root / "scripts/allowed-permissions.txt").read_text().splitlines()
           if l.strip() and not l.startswith("#")}
manifests = [p for p in (root / "app/build").rglob("AndroidManifest.xml")
             if "merged_manifest" in str(p) and "release" in str(p)]
if not manifests:
    sys.exit("merged release manifest not found; run ./gradlew :app:processReleaseMainManifest first")
bad = False
for m in manifests:
    perms = {e.get(ANDROID + "name") for e in ET.parse(m).getroot().iter("uses-permission")}
    print(f"{m.relative_to(root)}: {sorted(perms) or 'no permissions'}")
    if "android.permission.INTERNET" in perms:
        print("  ERROR: INTERNET permission present"); bad = True
    for p in sorted(perms - allowed):
        print(f"  ERROR: permission not on allow-list: {p}"); bad = True
sys.exit(1 if bad else 0)
