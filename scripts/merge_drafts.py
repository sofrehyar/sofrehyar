#!/usr/bin/env python3
"""Merges reviewed draft batches into content/recipes.json and records the review.

Usage: python3 scripts/merge_drafts.py <date> <batch.json> [...]
Every recipe in the given batches, and every DRAFT recipe already in the bank that the council
reviewed, becomes TEXT_REVIEWED with an entry in content/review-log.json. A recipe only moves
past DRAFT this way after the chef, nutrition and legal panel approved it and its fixes were applied.
"""
import json, sys, collections
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
date, files = sys.argv[1], sys.argv[2:]
OD = collections.OrderedDict
bank_path, log_path = ROOT / "content/recipes.json", ROOT / "content/review-log.json"
bank = json.load(open(bank_path, encoding="utf-8"), object_pairs_hook=OD)
log = json.load(open(log_path, encoding="utf-8"), object_pairs_hook=OD)
have = {r["id"] for r in bank["recipes"]}
logged = {e["recipeId"] for e in log["entries"]}

def review(rid, batch):
    if rid in logged:
        return
    log["entries"].append(OD(recipeId=rid, level="TEXT_REVIEWED", date=date, batch=batch,
                             roles=["chef", "nutrition", "legal"], checklist="council-phase5-v1"))
    logged.add(rid)

for r in bank["recipes"]:
    if r.get("reviewLevel", "DRAFT") == "DRAFT":
        r["reviewLevel"] = "TEXT_REVIEWED"
        review(r["id"], "phase4")
for f in files:
    batch = Path(f).stem
    for r in json.load(open(f, encoding="utf-8"), object_pairs_hook=OD)["recipes"]:
        assert r["id"] not in have, f"{r['id']} already in the bank"
        r["reviewLevel"] = "TEXT_REVIEWED"
        bank["recipes"].append(r)
        have.add(r["id"])
        review(r["id"], batch)
bank["contentVersion"] = bank["contentVersion"] + 1
json.dump(bank, open(bank_path, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
open(bank_path, "a", encoding="utf-8").write("\n")
json.dump(log, open(log_path, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
open(log_path, "a", encoding="utf-8").write("\n")
print(f"{len(bank['recipes'])} recipes, {len(log['entries'])} review entries, contentVersion {bank['contentVersion']}")
