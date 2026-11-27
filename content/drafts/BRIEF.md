# Recipe writing brief (dev team, council phase 5)

You write Iranian home recipes for «سفره‌یار», an offline app that suggests dishes from what is at home.

## Output
- One file: `content/drafts/<your batch name>.json` with `{"recipes": [ ... ]}`. Touch no other file.
- Schema = `content/recipes.json` (read 2–3 recipes there first, e.g. `rec.kuku_sibzamini`, `rec.gheymeh`, `rec.kashk_bademjan`).
- Fields: id (`rec.snake_case_latin`), nameFa, summary (one short sentence), servings (4 unless the dish is naturally 2), prepMinutes, cookMinutes, passiveMinutes (unattended simmering/resting), advancePrepMinutes (ONLY for things that must be done hours before, e.g. overnight soaking; leave out otherwise), difficulty EASY|MEDIUM|HARD, dishType (exactly one of: خورش، پلو، خوراک، آش، سوپ، سالاد، پیش‌غذا، غذای تخم‌مرغی، کتلت و کوفته، کوکو، دمی، ماکارونی، صبحانه و شام سبک), tags (optional; only for regional dishes: e.g. `["محلی: گیلان"]`), ingredients, steps (3–12, each `{"text", "timerMinutes"?}`), tips (optional, one or two sentences), reviewLevel "DRAFT".
- Ingredient line: `{"id", "q"?, "qMax"?, "unit"?, "scaling"?, "optional"?, "role"?, "section"?, "note"?}`. Units: g, kg, ml, l, tsp, tbsp, cup, pc. Only units the validator accepts for that ingredient (see `content/drafts/INGREDIENTS.txt`: dimension and bridges). Grams are always safe for MASS items; `pc` for COUNT items.
- Use ONLY ingredient ids in `content/drafts/INGREDIENTS.txt`. Prefer a specific id (ing.chicken_thigh) or a group (grp.chicken, grp.stew_meat, grp.ground_meat, grp.fish, grp.beans) when any kind works.
- Spices, salt, pepper, saffron, water, oil for frying: usually no amount (`"note": "به میزان لازم"` or a guide like «نصف قاشق چای‌خوری»). Frying oil with an amount: `"scaling": "SUBLINEAR"`. Bay leaves, a pinch of saffron: `FIXED`.
- role MAIN only for the 1–3 ingredients that define the dish (no MAIN = invalid). Garnish or nice-to-have: `"optional": true`.
- Steps get `timerMinutes` when there is waiting (simmering, frying, resting, baking).

## Writing rules (non-negotiable)
1. **Own words only.** Write from common traditional knowledge of how the dish is made. Do not look anything up, do not reproduce or closely paraphrase any book, site or app (e.g. چی بخوریم، چی بپزم، Rosa Montazemi). No distinctive names, anecdotes or brand names.
2. **Natural Tehran-standard Persian**, short clear imperative sentences, correct half-spaces (ZWNJ: می‌شود، گوجه‌فرنگی، سیب‌زمینی), Persian ی and ک only (never ي ك ى ة), no double spaces, no leading/trailing spaces, Persian digits in text (۲، ۱۰).
3. **No health, diet or medical claims** (no سبک/رژیمی/کم‌کالری/مقوی/خنک/گرم as temperament, no درمان/مفید برای ...). Describe taste and use, not health.
4. **Food safety (validator enforces some):** meat, chicken, fish, ground meat → a step says it must cook through (e.g. «تا کاملاً بپزد»، «مغزش پخته باشد»، «هیچ قسمتش صورتی نماند»). Dried beans/chickpeas → soak («خیس») and boil fully. Kashk and قره‌قوروت → always boiled. Eggs → set fully. No raw-egg sauces. Pressure cooker → mention releasing pressure before opening. Rice/leftovers → if a tip mentions storage, say refrigerate within two hours.
5. **Realistic** home amounts for the servings, realistic times, home equipment only.
6. Variety: aim for many dishes that are vegetarian (no cat.meat), quick (prep+cook+passive ≤ 30 min), and budget (main ingredients not expensive meat) wherever the dish naturally allows. Do not distort a traditional dish to hit a tag.
7. A dish name must not already exist in `content/recipes.json` or your list's other dishes.

## Check
Run `python3 scripts/validate_recipes.py content/drafts/<your file>.json` until it prints `0 problems`. Fix the recipe, never the validator.

## Report back (short)
- ids written, and any dish from your list you replaced (and why).
- Ingredients you needed but had to work around (name + what you used instead).
