# سفره‌یار (Sofrehyar)

Offline Persian Android app that suggests meals from what is already at home. No server,
no account, no ads, and no `INTERNET` permission.

## Modules

| Module | Kind | Contents |
|---|---|---|
| `core:common` | Kotlin/JVM | `JalaliDate` (epochDay ↔ Solar Hijri), `PersianText` (search keys), `PersianCollation` (sort keys), `Quantity`/`MeasureUnit`, a small strict JSON reader |
| `domain` | Kotlin/JVM | Models, repository interfaces, inventory rules (`InventoryRules`, `InventoryManager`, `InventoryOverview`, `IngredientSearch`), catalog content sync |
| `core:data` | Android library | Room schema v1, DAOs, repositories, DataStore settings, bundled-content installer, Hilt module |
| `app` | Android app | Application, placeholder activity, inventory ViewModels |
| `content/` | data | `ingredients.json` – starter catalog (102 items). Numbers with `reviewNote` are approximate and need the chef's sign-off |

## Rules the code enforces

- Quantity is optional; unknown is never zero. An item not confirmed for N days (default 14) counts as unknown.
- The app never computes an expiry date. Moving between fridge and freezer asks the user for a new one.
- Expired items are never usable (`InventoryRules.availability`); items expiring today are.
- A content update never deletes user data: ingredients still referenced are retired, not deleted.
- An inventory item references exactly one of a catalog or a custom ingredient (repository + SQL triggers).

## Building and testing

```
./gradlew :core:common:test :domain:test          # pure Kotlin, fast
./gradlew :core:data:testDebugUnitTest            # Room on Robolectric
./gradlew :app:assembleRelease && python3 scripts/check_manifest.py
```

CI (`.github/workflows/ci.yml`) runs all of the above, lint, and the 15 MB APK size limit.

`testing/` holds a sandbox-only harness (`run-tests.sh`, `compile-data.sh`, compile-only
Android stubs) used where Google Maven is unreachable. It is not part of the Gradle build.
