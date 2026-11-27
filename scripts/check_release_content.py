#!/usr/bin/env python3
"""Release gate (council, phase 5). Fails if any recipe is DRAFT or lacks a review-log entry.

Run in CI only for release tags (v*). Debug builds may contain DRAFT recipes for testing.
"""
import json, sys

recipes = json.load(open("content/recipes.json", encoding="utf-8"))["recipes"]
log = {e["recipeId"]: e for e in json.load(open("content/review-log.json", encoding="utf-8"))["entries"]}
errors = []
for r in recipes:
    level = r.get("reviewLevel", "DRAFT")
    if level == "DRAFT":
        errors.append(f"{r['id']}: DRAFT recipes never ship")
    elif r["id"] not in log or log[r["id"]].get("level") != level:
        errors.append(f"{r['id']}: {level} needs a matching entry in content/review-log.json")
if len(recipes) < 120:
    errors.append(f"only {len(recipes)} recipes; the council floor for v1 is 120")
for e in errors:
    print("::error::" + e)
print(f"{len(recipes)} recipes checked, {len(errors)} problems")
sys.exit(1 if errors else 0)
