# POST using the real catalog and shared storage

POST is available in ordinary local and cloud startup. It reads the real
`food_recipes.json`, uses the shared `nutritionFor(recipe)` estimates and
saves the team's `MealPlan` through `StorageService`. Local startup selects
files; `prod` and `cloud` select GCS. Only explicit `local,mealplan-demo` uses
fixtures.

The shared nutrition implementation and real-catalog POST integration are
included in `main`; no separate nutrition branch is required. POST and the
recipe endpoint use the same `nutritionFor(recipe)` calculation. For Cloud Run
deployment settings, see the [cloud setup guide](../../README.md#running-a-cloud-based-instance).

## Contract

`POST /v1/clients/{client_id}/mealplan`, with the registered client's
`X-API-Key` and `Content-Type: application/json`:

```json
{
  "time_frame": "week",
  "max_calories": 1600,
  "diet_type": ["low_fat"],
  "allergens": [],
  "max_prep_time_mins": 45
}
```

The time frame must be `day` or `week`. Both numeric limits must be positive
32-bit integers; strings, decimals, and overflowing numbers are rejected.
Restrictions may be omitted or null, meaning empty lists. Duplicate tags are
deduplicated. Unknown fields, duplicate JSON keys, trailing JSON, and unsupported
restriction tags return 400.

Diet tags: `low_fat`, `high_protein`, `low_carb`, `vegetarian`, `vegan`.
Allergen tags: `peanuts`, `dairy`, `eggs`, `soy`, `wheat`, `tree_nuts`, `fish`,
`shellfish`, `sesame`. Tags are case-sensitive.

Diet tags are combined with AND: every selected recipe must satisfy every
requested tag. A valid request can still return 422 if a meal type has no
eligible recipe or no three-meal combination reaches the daily calorie band.

Success returns **201** with the shared model's fields: `id`, `clientId`,
`timeFrame`, `diet`, `allergens`, `maxCalories`, `maxPrepTimeMins`, `schedule`.
These are also the stored and GET response fields. `schedule` is the existing
`List<PlannedDay>`, preserving compatibility with the existing GET controller.
Each meal retains its real catalog `sourceRecipeId`, supported meal type,
estimated calories and total preparation time, plus the recipe's `name`,
`url`, `ingredients` and estimated `nutrients`. Synthetic
`mealplan-demo` fixtures have no catalog details, so they leave those out.

## Candidates, nutrition and scheduling

The real provider supplies all eligible Breakfast, Lunch and Dinner recipes,
not just one result per meal type. It skips missing IDs, unsupported courses,
nonpositive preparation times and nonpositive estimated calories. Recipes
must satisfy every requested allergen, preparation-time and diet restriction.
Diet filtering uses the shared nutrition-aware `DietChecker` overload.

The scheduler still sorts by preparation time and source ID, chooses the first
feasible combination for each day, uses an inclusive 80–100% daily calorie
band, and excludes recipes used on either of the preceding two days. It does
not backtrack earlier days. A bounds check rejects obviously impossible
calorie targets before enumerating a large catalog.

The shared nutrition service uses USDA values and an assumed standard portion
of each listed ingredient. The catalog lacks actual ingredient quantities
and servings. Missing ingredient values contribute nothing when the optional
USDA lookup is unavailable. Therefore these are estimates, including for
`low_fat`, `low_carb` and `high_protein`; they are not verified complete
nutritional measurements. POST and the recipe endpoint use the same method.

Client libraries currently hold catalog IDs. Their recipes are already in
the catalog candidate pool, without any special library-first priority.

## Persistence and failures

Only after the entire schedule succeeds does the service construct a UUID
and validate the existing **bare JSON array** in `mealplans.json`. It then
adds selected catalog IDs to the owning client's `libraries.json` entry,
without duplicate IDs or replacing other clients' libraries, and appends
the plan once. Existing plans are retained. GET uses that UUID and `clientId`.

A 422 leaves both files unchanged. These are two separate JSON-object writes,
not a transaction: if the final plan write fails, valid IDs may remain in the
client's recipe cache, but no 201 is reported. Single-instance POST appends
are synchronized; updates from other instances or endpoints can still race.
GCS initialization uses a create-only precondition to preserve existing data,
but subsequent read/modify/write operations have no distributed lock.

Local storage writes the complete content to a temporary file in the same
directory, then atomically replaces the destination. Concurrent readers see
either complete version. If atomic replacement is unsupported or fails, the
write reports an error rather than falling back to an in-place overwrite.

| Status | Meaning | Plan write |
| --- | --- | --- |
| 201 | Complete plan saved | One append |
| 400 | Invalid JSON or constraints | None |
| 401 | Missing or unknown API key | None |
| 403 | Key belongs to another client | None |
| 415 | Content-Type is not application/json | None |
| 422 | First unfillable day, included as `failed_day` | None |
| 500 | Existing data cannot be read or save fails | No success reported |

Invalid existing JSON is not replaced with an empty list. Authentication and
client ownership are checked before request parsing and generation.

## Ordinary local startup

Use JDK 25 and run `sh mvnw clean verify` in `MealPlanningService`.
From the project root, prepare a private directory once:

```bash
python3 - <<'PY'
from pathlib import Path
import shutil

data = Path('.local/mealplan-real-data')
data.mkdir(parents=True, exist_ok=True)
for name in ('clients.json', 'mealplans.json', 'libraries.json'):
    path = data / name
    if not path.exists():
        path.write_text('[]\n')
catalog = data / 'food_recipes.json'
if not catalog.exists():
    shutil.copyfile('MealPlanningService/src/main/resources/data/food_recipes.json', catalog)
PY
```

From that same root, start the built jar:

```bash
java -jar MealPlanningService/target/MealPlanningService-0.0.1-SNAPSHOT.jar \
  --spring.profiles.active=local \
  --storage.local-directory="$PWD/.local/mealplan-real-data" \
  --usda.api-key= \
  --server.address=127.0.0.1 --server.port=8082
```

The empty USDA key keeps this demonstration offline using the saved table.
Register through `POST /v1/clients`, use the returned
`client_id` and `api_key` for POST, then GET
`/v1/clients/{client_id}/mealplan/{id}` using the plan's returned `id`.
The optional `storage.local-directory` retains the existing default directory
when omitted. `.local/` is ignored so generated clients and keys are not staged.

## GCS startup and verification scope

GCS uses application-default credentials (ADC). On a developer machine,
`gcloud auth application-default login` establishes ADC interactively. The
account needs read/create/update access to the intended project bucket.
On Cloud Run, use its configured runtime identity. Never commit credentials.

The `cloud` profile below selects the same GCS adapter as the hosted deployment's
reported `prod` profile. This local run uses a separate test bucket.

From the project root, after selecting a test bucket and setting its name:

```bash
export GCS_BUCKET_NAME='your-test-bucket'
java -jar MealPlanningService/target/MealPlanningService-0.0.1-SNAPSHOT.jar \
  --spring.profiles.active=cloud \
  --usda.api-key= \
  --server.address=127.0.0.1 --server.port=8082
```

This mode initializes missing `clients.json`, `food_recipes.json`,
`mealplans.json` and `libraries.json`, then uses that bucket for the same
registration, POST and GET flow. Existing objects are preserved at startup.
`storage.local-directory` has no effect on GCS. Do not enable the fixture
profile for cloud startup.

Tests exercise the production GCS adapter and actual Google Storage SDK
against an in-process local JSON API server, including real HTTP POST/GET
through Spring and SDK error mapping. That local stand-in cannot establish
actual cloud IAM, deployment success or multi-instance consistency.

## Fixture limitations

Each meal type has three synthetic plant-based choices (500 kcal each, 10,
11, or 12 minutes) and one synthetic dairy choice (500 kcal, 1 minute).
Plant fixtures have preset `vegetarian`, `vegan`, `low_fat`, `high_protein`
tags and no allergens; dairy fixtures have only `vegetarian` and contain dairy.
These tags and calories are test metadata, not nutritional verification.
With a calorie cap of 1800, every selected day totals 1500, within 1440–1800.
No fixture satisfies `low_carb`, so that request returns 422 on Monday.

This explicit mode does not use the real catalog or nutrition calculation.
It saves only plans; synthetic source IDs are never cached in client libraries.
For real catalog and GCS behavior, use ordinary startup above.

## Historical fixture verification (October 26, 2026)

JDK 25 `clean verify`: 131 tests, zero failures, errors, or skips; the project's
configured Checkstyle passes. A separate check of the ten changed Java classes,
including the five new test classes, also reports zero violations. JaCoCo branch
coverage is 151/170 (88.82%), retaining the existing GCS exclusion.
Live localhost calls verified 201 creation followed by 200 GET with equal data,
retention of an earlier plan, ownership rejection, 400/401/403/422 failures
without plan changes, and corrupt-storage 500 without overwriting the bad data.
The concurrent-read regression reproduced partial JSON with the former in-place
write and passes with atomic replacement. Storage tests also cover creating and
replacing files, and temporary-file cleanup after a rejected replacement.

## Real catalog and SDK verification (December 5, 2026)

JDK 25 `sh mvnw --batch-mode clean verify` passes 237 tests with zero
failures, errors or skips, zero Checkstyle findings and passing PMD.
JaCoCo covers 373 of 407 branches (91.65%); GCS is included rather than
excluded from that report.

The unchanged saved Postman collection passes all 18 requests and 33
assertions against a packaged ordinary-local instance, without the demo
profile. A real-catalog week returned 201, then GET returned the identical
saved plan; all selected IDs resolved to the 6278-row catalog and were cached
without duplicates. An impossible calorie target returned 422 without
changing either plans or libraries.

SDK-backed tests cover the complete real HTTP registration/POST/GET flow,
GCS initialization and errors, and the documented partial-cache state when
the library write succeeds but the final plan write fails. These use a local
GCS JSON API stand-in. At the time of this local run, live bucket IAM and
deployment had not been verified.

## Hosted HTTP verification (December 7, 2026)

Against the [hosted service](https://meal-planning-service-441033941199.us-east1.run.app),
fresh client registration and week plans using the low-fat request above
returned 201. A separate 2200-kcal week request with no diet or allergen
restrictions and a 60-minute preparation limit also returned 201; GET returned
the same plan as POST.

With the 1600-kcal and 45-minute limits, requesting both `low_fat` and
`low_carb` returned 422 with `failed_day: "monday"`. Separate recipe searches
with those constraints returned 404 for breakfast and dinner. This result
depends on the available catalog and nutrition estimates.

The independent `4. POST mealplan boundaries` Postman folder passed all
19 requests and 47 assertions against the hosted URL. These HTTP checks do
not directly inspect the deployed bucket, runtime identity or IAM, and do
not establish multi-instance consistency.
