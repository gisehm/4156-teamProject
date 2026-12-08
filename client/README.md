# fitmeals — Fitness Meal Planner CLI

A command-line client for the [Meal Planning Service](../README.md)
that helps athletes plan meals around their workout goals.  Users pick a fitness
goal — **bulk**, **cut**, or **maintain** — and the client automatically selects
the right diet tags and calorie limits before querying the service.

The client is fully independent of the service implementation: it only uses the
service's public REST API and would work unchanged against any other service that
implements the same endpoints.

---

## What the client does

| Command | Description |
|---|---|
| `fitmeals register <name>` | Create a fitness profile on the service |
| `fitmeals find-meal --goal <bulk\|cut\|maintain>` | Find a meal for your training goal |
| `fitmeals library list` | View your saved meals |
| `fitmeals library save <id>` | Save a meal to your library |
| `fitmeals library remove <id>` | Remove a meal from your library |
| `fitmeals plan create --goal <goal> --time-frame <day\|week>` | Build a training meal plan |
| `fitmeals plan get <id>` | View a saved plan |
| `fitmeals plan swap <id> --day DAY --meal-type TYPE --recipe-id <id>` | Swap one meal in a plan |
| `fitmeals plan delete <id>` | Delete a plan |

### Fitness goal presets

| Goal | Diet tags | Calories/day | Max prep |
|---|---|---|---|
| `bulk` | `high_protein` | 3200 kcal | 90 min |
| `cut` | `low_fat` | 1600 kcal | 45 min |
| `maintain` | *(none)* | 2200 kcal | 60 min |

All presets can be overridden with `--max-calories`, `--max-prep`, or `--diet`.

> **Note:** `--goal bulk --time-frame week` returns a 422 error because the recipe catalog does not have enough `high_protein` recipes to fill all 7 days. Use `--time-frame day` for the bulk goal, or override the diet with `--diet high_protein` and a higher calorie cap.

---

## Requirements

- Python 3.9 or later
- pip

---

## Installation

```bash
cd client
pip install -r requirements.txt
```

Then run commands with:

```bash
python -m mealplanner <command>
```

Or install as an editable package for the `fitmeals` shortcut:

```bash
pip install -e .
fitmeals <command>
```

---

## Connecting to the service

### Cloud (default)

The client points at the deployed GCP Cloud Run instance by default — no
configuration needed:

```bash
python -m mealplanner register alice
```

### Override the URL

Set `MEAL_PLANNER_URL` to target a different instance (local or another cloud):

```bash
export MEAL_PLANNER_URL=http://localhost:8080
python -m mealplanner register alice
```

The URL is remembered in `~/.mealplanner/credentials.json` after `register`, so
you only need the env var once per machine.

---

## Quick-start demo

```bash
# 1. Create your fitness profile (run once per machine)
python -m mealplanner register alice

# 2. Find a high-protein breakfast for bulking
python -m mealplanner find-meal --goal bulk --meal-type breakfast

# 3. Save that meal to your library
python -m mealplanner library save <recipe_id from step 2>

# 4. Build a full week of meals for cutting
python -m mealplanner plan create --goal cut --time-frame week

# 5. View the plan
python -m mealplanner plan get <plan_id from step 4>

# 6. Swap Monday's lunch if you don't like it
python -m mealplanner find-meal --goal cut --meal-type lunch
python -m mealplanner plan swap <plan_id> --day MONDAY --meal-type LUNCH --recipe-id <new_id>

# 7. Delete the plan when done
python -m mealplanner plan delete <plan_id>
```

---

## How the service tells apart multiple client instances

Each machine runs `fitmeals register <name>` once.  The service assigns a unique
`client_id` and `api_key` to that registration and stores them in
`~/.mealplanner/credentials.json` on that machine.

Every subsequent request sends the `X-API-Key` header.  The service uses it to:

1. **Authenticate** the caller (401 if the key is missing or unknown).
2. **Identify the client** — the key maps to exactly one `client_id`, so the
   service knows which recipe library and meal plans belong to which instance.
3. **Authorise access** — a key from machine A cannot read or modify data owned
   by machine B (403 if the key/client_id pair doesn't match).

Ten teammates can run `fitmeals` simultaneously against the same cloud URL; each
has their own private library and meal plans because each registered separately
and holds a different `client_id`.

---

## End-to-end tests

The test suite in `tests/test_e2e.py` exercises every API endpoint through the
`MealPlanningAPI` class using a live service instance.  Each test run registers
its own throwaway client (randomised name) so parallel runs never collide.

### Run against the cloud service

```bash
cd client
pytest tests/test_e2e.py -v
```

### Run against a local instance

```bash
MEAL_PLANNER_URL=http://localhost:8080 pytest tests/test_e2e.py -v
```

### Test coverage checklist

| # | Area | What is tested |
|---|---|---|
| 1 | Registration | Successful registration returns `client_id` + `api_key` |
| 2 | Registration | Duplicate name returns 409 |
| 3 | Registration | Blank name returns 400 |
| 4 | Find meal | Breakfast / lunch / dinner each return a recipe |
| 5 | Find meal | `high_protein` diet tag (bulk goal) is accepted |
| 6 | Find meal | `low_fat` diet tag (cut goal) is accepted |
| 7 | Find meal | Prep-time constraint is respected |
| 8 | Find meal | Missing API key returns 401 |
| 9 | Find meal | Wrong client's key returns 403 |
| 10 | Find meal | Invalid meal type returns 400 |
| 11 | Find meal | Zero calories returns 400 |
| 12 | Find meal | Zero prep time returns 400 |
| 13 | Library | List returns a list |
| 14 | Library | Save then list contains the recipe |
| 15 | Library | Remove then list does not contain the recipe |
| 16 | Library | Saving a duplicate returns 409 |
| 17 | Library | Removing a non-existent recipe returns 404 |
| 18 | Meal plans | Create day plan returns 1-day schedule |
| 19 | Meal plans | Create week plan returns 7-day schedule |
| 20 | Meal plans | Bulk-goal plan (high_protein, 3200 kcal) is created |
| 21 | Meal plans | Cut-goal plan (low_fat, 1600 kcal) is created |
| 22 | Meal plans | Get plan by ID returns the same plan |
| 23 | Meal plans | Delete plan then get returns 404 |
| 24 | Meal plans | Get non-existent plan returns 404 |
| 25 | Meal plans | Invalid time frame returns 400 |
| 26 | Meal plans | Swap meal updates the correct slot |
| 27 | Meal plans | Swap with invalid recipe ID returns an error |
