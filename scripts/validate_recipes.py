#!/usr/bin/env python3
"""Checks recipe JSON files against content/ingredients.json with the same rules as
RecipeRules.validate (domain). The Kotlin test in CI stays the authority; this lets recipe
writers check a draft batch quickly.

Usage: python3 scripts/validate_recipes.py [file.json ...]   (default: content/recipes.json)
Each file is {"recipes": [...]} in the content/recipes.json schema.
"""
import json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
cat = json.load(open(ROOT / "content/ingredients.json", encoding="utf-8"))
ING = {i["id"]: i for i in cat["ingredients"]}

DISH_TYPES = ["خورش", "پلو", "خوراک", "آش", "سوپ", "سالاد", "پیش‌غذا", "غذای تخم‌مرغی",
              "کتلت و کوفته", "کوکو", "دمی", "ماکارونی", "صبحانه و شام سبک"]
BANNED = ["رژیمی", "لاغری", "لاغر کننده", "کم‌کالری", "چربی‌سوز", "سم‌زدایی", "درمان", "شفا", "دیابت", "فشار خون", "کاهش وزن"]
COMPUTED = {"سریع", "اقتصادی", "گیاهی", "بدون منشأ حیوانی"}
RECIPE_FIELDS = {"id", "nameFa", "summary", "servings", "prepMinutes", "cookMinutes", "passiveMinutes", "advancePrepMinutes",
                 "difficulty", "dishType", "tags", "ingredients", "steps", "tips", "reviewLevel", "image", "imageIllustrative"}
LINE_FIELDS = {"id", "q", "qMax", "unit", "scaling", "optional", "role", "section", "note"}
STEP_FIELDS = {"text", "timerMinutes"}
UNITS = {"g": "MASS", "kg": "MASS", "ml": "VOLUME", "l": "VOLUME", "tsp": "VOLUME", "tbsp": "VOLUME", "cup": "VOLUME", "pc": "COUNT"}
DONENESS = re.compile(r"کاملاً (بپز|پخت|ببند|سفید)|مغز[^.؛]{0,20}(بپزد|پخته)|صورتی")
DRIED_BEANS = {"ing.red_bean", "ing.pinto_bean", "ing.white_bean", "ing.fava_dried", "ing.chickpea", "grp.beans"}
ARABIC = re.compile("[يكىة]")


def convertible(unit, ing):
    have = UNITS[unit]
    want = ing["dimension"]
    gpp, gpm = ing.get("gramsPerPiece"), ing.get("gramsPerMl")
    if have == want:
        return True
    pair = {have, want}
    if pair == {"MASS", "VOLUME"}:
        return gpm is not None
    if pair == {"MASS", "COUNT"}:
        return gpp is not None
    if pair == {"VOLUME", "COUNT"}:
        return gpp is not None and gpm is not None
    return False


def validate(recipes, existing_names=(), draft_ids=None):
    errors = []
    seen_ids, seen_names = set(), set(existing_names)
    for r in recipes:
        p = r.get("id", "?")
        extra = set(r) - RECIPE_FIELDS
        if extra: errors.append(f"{p}: unknown fields {extra}")
        if not re.fullmatch(r"rec\.[a-z0-9_]+", p): errors.append(f"{p}: id must look like rec.name")
        if p in seen_ids: errors.append(f"{p}: duplicate id")
        seen_ids.add(p)
        if r.get("nameFa") in seen_names: errors.append(f"{p}: duplicate name {r.get('nameFa')}")
        seen_names.add(r.get("nameFa"))
        if r.get("dishType") not in DISH_TYPES: errors.append(f"{p}: dishType {r.get('dishType')} not allowed")
        if not 1 <= r.get("servings", 0) <= 12: errors.append(f"{p}: servings 1..12")
        if not 5 <= r.get("prepMinutes", 0) + r.get("cookMinutes", 0) <= 240: errors.append(f"{p}: prep+cook 5..240")
        if r.get("difficulty", "EASY") not in ("EASY", "MEDIUM", "HARD"): errors.append(f"{p}: difficulty")
        if draft_ids is not None and p in draft_ids and r.get("reviewLevel", "DRAFT") != "DRAFT": errors.append(f"{p}: new recipes start as DRAFT")
        if set(r.get("tags", [])) & COMPUTED: errors.append(f"{p}: computed tags written by hand")
        steps = r.get("steps", [])
        if not 3 <= len(steps) <= 12: errors.append(f"{p}: 3..12 steps")
        for s in steps:
            if set(s) - STEP_FIELDS: errors.append(f"{p}: unknown step fields {set(s) - STEP_FIELDS}")
        lines = r.get("ingredients", [])
        if not any(l.get("role") == "MAIN" and not l.get("optional") for l in lines): errors.append(f"{p}: no required MAIN")
        texts = [r.get("nameFa", ""), r.get("summary", ""), r.get("tips") or ""] + [s.get("text", "") for s in steps] + [l.get("note") or "" for l in lines]
        for t in texts:
            if ARABIC.search(t): errors.append(f"{p}: Arabic letter in «{t[:30]}»")
            for b in BANNED:
                if re.search(r"(?<![\u0600-\u06FF\u200c])" + re.escape(b) + r"(?![\u0600-\u06FF])", t): errors.append(f"{p}: banned word «{b}»")
            if t != t.strip() or "  " in t: errors.append(f"{p}: stray spaces in «{t[:30]}»")
        allt = " ".join([s.get("text", "") for s in steps] + [r.get("tips") or ""])
        used = []
        for l in lines:
            if set(l) - LINE_FIELDS: errors.append(f"{p}: unknown line fields {set(l) - LINE_FIELDS}")
            ing = ING.get(l.get("id"))
            if ing is None:
                errors.append(f"{p}: unknown ingredient {l.get('id')}"); continue
            used.append(ing)
            q, unit = l.get("q"), l.get("unit")
            if q is None:
                if unit: errors.append(f"{p}/{ing['id']}: unit without amount")
                continue
            if unit not in UNITS: errors.append(f"{p}/{ing['id']}: unit {unit}"); continue
            if q <= 0: errors.append(f"{p}/{ing['id']}: amount must be positive")
            if l.get("qMax") is not None and l["qMax"] <= q: errors.append(f"{p}/{ing['id']}: qMax must exceed q")
            if not convertible(unit, ing): errors.append(f"{p}/{ing['id']}: unit {unit} not comparable with {ing['dimension']} (no bridge; use another unit)")
            if ing["dimension"] == "COUNT" and unit == "pc" and (q * 2) % 1 != 0: errors.append(f"{p}/{ing['id']}: pieces in halves")
            if l.get("scaling", "LINEAR") not in ("LINEAR", "SUBLINEAR", "FIXED", "NONE"): errors.append(f"{p}: scaling")
            if l.get("role", "SUPPORTING") not in ("MAIN", "SUPPORTING"): errors.append(f"{p}: role")
        if any(i["category"] == "cat.meat" and i["id"] not in ("ing.tuna_can", "ing.sausage") for i in used) and not DONENESS.search(allt):
            errors.append(f"{p}: meat/chicken/fish needs a doneness cue (e.g. «تا کاملاً بپزد»)")
        if any(i["id"] in DRIED_BEANS or i.get("parent") == "grp.beans" for i in used) and "خیس" not in allt:
            errors.append(f"{p}: dried beans need soaking («خیس») and a full boil")
        if any(i["id"] in ("ing.kashk", "ing.qurut") for i in used) and not re.search("بجوش|جوشانده|بجوشد", allt):
            errors.append(f"{p}: kashk must be boiled")
        if "زودپز" in allt and "فشار" not in allt:
            errors.append(f"{p}: pressure cooker needs a pressure safety note")
    # near duplicates within the same dish type
    def key(r):
        return {l["id"] for l in r.get("ingredients", []) if not l.get("optional") and l.get("q") is not None}
    for i, a in enumerate(recipes):
        for b in recipes[i + 1:]:
            if a.get("dishType") != b.get("dishType"): continue
            x, y = key(a), key(b)
            if x and y and len(x & y) / len(x | y) >= 0.8:
                errors.append(f"{a['id']} and {b['id']} look like the same dish")
    return errors


if __name__ == "__main__":
    files = sys.argv[1:] or [str(ROOT / "content/recipes.json")]
    base = json.load(open(ROOT / "content/recipes.json", encoding="utf-8"))["recipes"]
    allr, drafts = [], set()
    for f in files:
        rs = json.load(open(f, encoding="utf-8"))["recipes"]
        allr += rs
        if Path(f).resolve() != (ROOT / "content/recipes.json").resolve():
            drafts |= {r["id"] for r in rs}
    if drafts:
        allr = base + allr  # also checks duplicates against the bank
    errs = validate(allr, draft_ids=drafts)
    for e in errs:
        print(e)
    print(f"{len(allr)} recipes, {len(errs)} problems")
    sys.exit(1 if errs else 0)
