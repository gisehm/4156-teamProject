"""fitmeals — Fitness Meal Planner CLI.

A workout-oriented client for the Meal Planning Service.  It maps fitness
goals (bulk / cut / maintain) to the service's diet and calorie constraints,
so athletes can plan meals around their training without thinking about raw
API parameters.
"""

import argparse
import re
import sys

import requests

from .api import MealPlanningAPI
from . import config as cfg


# ---------------------------------------------------------------------------
# Fitness goal presets
# ---------------------------------------------------------------------------

GOALS = {
    "bulk": {
        "diet_types": ["high_protein"],
        "max_calories": 3200,
        "max_prep_time_mins": 90,
        "label": "Bulk (high-protein, 3200 kcal/day)",
    },
    "cut": {
        "diet_types": ["low_fat", "low_carb"],
        "max_calories": 1600,
        "max_prep_time_mins": 45,
        "label": "Cut (low-fat + low-carb, 1600 kcal/day)",
    },
    "maintain": {
        "diet_types": [],
        "max_calories": 2200,
        "max_prep_time_mins": 60,
        "label": "Maintain (balanced, 2200 kcal/day)",
    },
}

ALLERGEN_CHOICES = [
    "peanuts", "dairy", "eggs", "soy", "wheat",
    "tree_nuts", "fish", "shellfish", "sesame",
]

DIET_CHOICES = ["low_fat", "high_protein", "low_carb", "vegetarian", "vegan"]


# ---------------------------------------------------------------------------
# Display helpers
# ---------------------------------------------------------------------------

_TRAILING_PREP = re.compile(
    r"\b(with|and|or|to|of|in|at|by|for|on|from|along)\s*$", re.IGNORECASE
)


def _parse_ingredients(raw) -> list:
    if not raw:
        return []
    if isinstance(raw, list):
        return [s for s in raw if s]
    return [s.strip() for s in str(raw).split("|") if s.strip()]


def _parse_instructions(raw) -> list:
    if not raw:
        return []
    steps = [s.strip() for s in str(raw).split("|")]
    return [
        s for s in steps
        if len(s) >= 15 and s[0].isupper() and not _TRAILING_PREP.search(s)
    ]


def _fmt_nutrients(nutrients: dict) -> str:
    if not nutrients:
        return ""
    parts = []
    if nutrients.get("kcal") is not None:
        parts.append(f"{nutrients['kcal']} kcal")
    if nutrients.get("protein") is not None:
        parts.append(f"protein {nutrients['protein']}g")
    if nutrients.get("fat") is not None:
        parts.append(f"fat {nutrients['fat']}g")
    if nutrients.get("carbs") is not None:
        parts.append(f"carbs {nutrients['carbs']}g")
    return "  |  ".join(parts)


def _fmt_recipe(r: dict) -> str:
    recipe_id = r.get("recipe_id") or r.get("id") or "—"
    name = r.get("name") or "—"
    meal_type = r.get("meal_type") or r.get("course") or "—"
    prep = (
        r.get("total_time_mins")
        or r.get("totalTimeMins")
        or r.get("total_time")
        or "?"
    )
    lines = [
        f"  Name:      {name}",
        f"  ID:        {recipe_id}",
        f"  Type:      {meal_type}",
        f"  Prep:      {prep} min",
    ]
    nutrients = r.get("nutrients")
    if nutrients:
        lines.append(f"  Macros:    {_fmt_nutrients(nutrients)}")
    desc = r.get("description") or ""
    if desc:
        lines.append(f"  Info:      {desc[:120]}{'…' if len(desc) > 120 else ''}")
    ingredients = _parse_ingredients(r.get("ingredients"))
    if ingredients:
        lines.append(f"  Ingredients ({len(ingredients)}):")
        for ing in ingredients:
            lines.append(f"    • {ing}")
    steps = _parse_instructions(r.get("instructions"))
    if steps:
        lines.append("  Instructions:")
        for i, step in enumerate(steps, 1):
            wrapped = step if len(step) <= 90 else step[:87] + "…"
            lines.append(f"    {i}. {wrapped}")
    return "\n".join(lines)


def _fmt_meal_slot(meal: dict, slot: str) -> str:
    name = meal.get("name") or meal.get("sourceRecipeId") or "—"
    cals = meal.get("calories") or "?"
    nutrients = meal.get("nutrients") or {}
    protein = nutrients.get("protein")
    extra = f"  |  protein {protein}g" if protein else ""
    return f"    {slot.capitalize():<12} {name}  ({cals} kcal{extra})"


def _fmt_mealplan(plan: dict) -> str:
    plan_id = plan.get("id") or "—"
    time_frame = plan.get("timeFrame") or plan.get("time_frame") or "—"
    calories = plan.get("maxCalories") or plan.get("max_calories") or "?"
    prep = plan.get("maxPrepTimeMins") or plan.get("max_prep_time_mins") or "?"
    diets = ", ".join(plan.get("diet") or []) or "(none)"
    allergens = ", ".join(plan.get("allergens") or []) or "(none)"
    lines = [
        f"  Plan ID:   {plan_id}",
        f"  Duration:  {time_frame}",
        f"  Goal:      ≤{calories} kcal/day  |  diet: {diets}",
        f"  Prep cap:  ≤{prep} min/meal",
        f"  Allergens: {allergens}",
    ]
    for day_data in plan.get("schedule") or []:
        day_label = day_data.get("day") or "?"
        lines.append(f"\n  {day_label}:")
        for slot in ("breakfast", "lunch", "dinner"):
            meal = day_data.get(slot) or {}
            lines.append(_fmt_meal_slot(meal, slot))
    return "\n".join(lines)


def _api_error(exc: requests.HTTPError) -> str:
    if exc.response is not None:
        try:
            return exc.response.json().get("error", str(exc))
        except Exception:
            pass
    return str(exc)


# ---------------------------------------------------------------------------
# Command handlers
# ---------------------------------------------------------------------------

def cmd_register(args: argparse.Namespace) -> int:
    url = cfg.base_url()
    api = MealPlanningAPI(url)
    try:
        result = api.register_client(args.name.strip())
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    client_id = result["client_id"]
    api_key = result["api_key"]
    cfg.save(url, client_id, api_key)
    print(f"Fitness profile '{result['name']}' registered.")
    print(f"  Client ID : {client_id}")
    print(f"  API key   : {api_key}")
    print(f"  Service   : {url}")
    print(f"Credentials saved to ~/.mealplanner/credentials.json")
    print()
    print("Each instance running on a different machine gets its own client ID,")
    print("so the service tracks your meals and plans separately from your teammates.")
    return 0


def cmd_find_meal(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1

    # Apply goal preset, then allow explicit flags to override
    diet_types: list = []
    max_calories = None
    max_prep = args.max_prep

    if args.goal:
        preset = GOALS[args.goal]
        diet_types = list(preset["diet_types"])
        max_calories = preset["max_calories"]
        if max_prep is None:
            max_prep = preset["max_prep_time_mins"]
        print(f"Goal: {preset['label']}")

    if args.diet:
        diet_types = args.diet
    if args.max_calories:
        max_calories = args.max_calories

    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        recipe = api.find_recipe(
            meal_type=args.meal_type,
            max_calories=max_calories,
            diet_types=diet_types,
            allergens=args.allergens or [],
            max_prep_time_mins=max_prep,
        )
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1

    print("Meal suggestion:")
    print(_fmt_recipe(recipe))
    print()
    print("Save this meal with:")
    print(f"  fitmeals library save {recipe.get('recipe_id', '<id>')}")
    return 0


def cmd_library_list(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        recipes = api.list_recipes()
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    if not recipes:
        print("Your meal library is empty.")
        return 0
    n = len(recipes)
    print(f"Saved meals ({n} total):")
    for r in recipes:
        print()
        print(_fmt_recipe(r))
    return 0


def cmd_library_save(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        api.save_recipe(args.recipe_id)
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    print(f"Meal '{args.recipe_id}' added to your library.")
    return 0


def cmd_library_remove(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        api.remove_recipe(args.recipe_id)
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    print(f"Meal '{args.recipe_id}' removed from your library.")
    return 0


def cmd_plan_create(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1

    preset = GOALS[args.goal]
    diet_types = args.diet if args.diet else list(preset["diet_types"])
    max_calories = args.max_calories if args.max_calories else preset["max_calories"]
    max_prep = args.max_prep if args.max_prep else preset["max_prep_time_mins"]

    print(f"Building {args.time_frame} plan — goal: {preset['label']}")

    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        plan = api.create_mealplan(
            time_frame=args.time_frame,
            max_calories=max_calories,
            diet_types=diet_types,
            allergens=args.allergens or [],
            max_prep_time_mins=max_prep,
        )
    except requests.HTTPError as exc:
        body = exc.response.json() if exc.response is not None else {}
        msg = body.get("error", str(exc))
        if "failed_day" in body:
            msg += f" (failed on {body['failed_day']})"
        print(f"Error: {msg}", file=sys.stderr)
        return 1

    print("Training meal plan created:")
    print(_fmt_mealplan(plan))
    return 0


def cmd_plan_get(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        plan = api.get_mealplan(args.id)
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    print(_fmt_mealplan(plan))
    return 0


def cmd_plan_delete(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        api.delete_mealplan(args.id)
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    print(f"Plan '{args.id}' deleted.")
    return 0


def cmd_plan_swap(args: argparse.Namespace) -> int:
    creds = cfg.load()
    if not creds:
        print("No profile found. Run: fitmeals register <name>", file=sys.stderr)
        return 1
    api = MealPlanningAPI(cfg.base_url(), creds["client_id"], creds["api_key"])
    try:
        plan = api.update_mealplan(
            args.id, args.day, args.meal_type, args.recipe_id
        )
    except requests.HTTPError as exc:
        print(f"Error: {_api_error(exc)}", file=sys.stderr)
        return 1
    print("Plan updated:")
    print(_fmt_mealplan(plan))
    return 0


# ---------------------------------------------------------------------------
# Parser
# ---------------------------------------------------------------------------

def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="fitmeals",
        description="Fitness Meal Planner — plan meals around your workout goals.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "fitness goals:\n"
            "  bulk     high-protein diet, 3200 kcal/day — for muscle gain\n"
            "  cut      low-fat + low-carb, 1600 kcal/day — for fat loss\n"
            "  maintain balanced macros, 2200 kcal/day — for active maintenance\n"
            "\nexamples:\n"
            "  fitmeals register alice\n"
            "  fitmeals find-meal --goal bulk --meal-type breakfast\n"
            "  fitmeals library save <recipe_id>\n"
            "  fitmeals plan create --goal cut --time-frame week\n"
            "  fitmeals plan get <plan_id>\n"
            "  fitmeals plan swap <plan_id> --day MONDAY --meal-type LUNCH --recipe-id <id>\n"
        ),
    )
    sub = parser.add_subparsers(dest="command", required=True)

    # register
    p_reg = sub.add_parser(
        "register",
        help="Create your fitness profile on the service",
    )
    p_reg.add_argument("name", help="Unique name for this device/instance")

    # find-meal
    p_find = sub.add_parser(
        "find-meal",
        help="Find a meal that fits your training goal",
    )
    p_find.add_argument(
        "--goal",
        choices=list(GOALS),
        help="Fitness goal preset: bulk | cut | maintain",
    )
    p_find.add_argument(
        "--meal-type",
        metavar="TYPE",
        help="breakfast, lunch, or dinner",
    )
    p_find.add_argument(
        "--max-calories",
        type=int,
        metavar="N",
        help="Override calorie cap from goal preset",
    )
    p_find.add_argument(
        "--diet",
        nargs="+",
        metavar="TAG",
        choices=DIET_CHOICES,
        help="Override diet tags (overrides goal preset)",
    )
    p_find.add_argument(
        "--allergens",
        nargs="+",
        metavar="TAG",
        choices=ALLERGEN_CHOICES,
        help=f"Allergens to exclude",
    )
    p_find.add_argument(
        "--max-prep",
        type=int,
        metavar="MINS",
        help="Override max prep time from goal preset",
    )

    # library
    p_lib = sub.add_parser("library", help="Manage your saved meal library")
    lib_sub = p_lib.add_subparsers(dest="library_cmd", required=True)
    lib_sub.add_parser("list", help="List all saved meals")
    p_save = lib_sub.add_parser("save", help="Save a meal to your library")
    p_save.add_argument("recipe_id", help="Recipe ID from find-meal output")
    p_rm = lib_sub.add_parser("remove", help="Remove a meal from your library")
    p_rm.add_argument("recipe_id", help="Recipe ID to remove")

    # plan
    p_pl = sub.add_parser("plan", help="Create and manage training meal plans")
    pl_sub = p_pl.add_subparsers(dest="plan_cmd", required=True)

    p_create = pl_sub.add_parser(
        "create", help="Build a meal plan for your training goal"
    )
    p_create.add_argument(
        "--goal",
        required=True,
        choices=list(GOALS),
        help="Fitness goal: bulk | cut | maintain",
    )
    p_create.add_argument(
        "--time-frame",
        required=True,
        choices=["day", "week"],
        help="Single day or full week plan",
    )
    p_create.add_argument(
        "--max-calories",
        type=int,
        metavar="N",
        help="Override daily calorie cap from goal preset",
    )
    p_create.add_argument(
        "--max-prep",
        type=int,
        metavar="MINS",
        help="Override max prep time from goal preset",
    )
    p_create.add_argument(
        "--diet",
        nargs="+",
        metavar="TAG",
        choices=DIET_CHOICES,
        help="Override diet tags from goal preset",
    )
    p_create.add_argument(
        "--allergens",
        nargs="+",
        metavar="TAG",
        choices=ALLERGEN_CHOICES,
        help="Allergens to exclude from every meal",
    )

    p_get = pl_sub.add_parser("get", help="View a saved training plan")
    p_get.add_argument("id", help="Plan ID")

    p_del = pl_sub.add_parser("delete", help="Delete a training plan")
    p_del.add_argument("id", help="Plan ID")

    p_swap = pl_sub.add_parser("swap", help="Replace one meal in a plan")
    p_swap.add_argument("id", help="Plan ID")
    p_swap.add_argument(
        "--day",
        required=True,
        help="Day to update, e.g. MONDAY",
    )
    p_swap.add_argument(
        "--meal-type",
        required=True,
        choices=["BREAKFAST", "LUNCH", "DINNER"],
        help="Meal slot to replace",
    )
    p_swap.add_argument("--recipe-id", required=True, help="Replacement recipe ID")

    return parser


def main() -> None:
    parser = build_parser()
    args = parser.parse_args()

    lib_cmd = getattr(args, "library_cmd", None)
    plan_cmd = getattr(args, "plan_cmd", None)

    if args.command == "register":
        sys.exit(cmd_register(args))
    elif args.command == "find-meal":
        sys.exit(cmd_find_meal(args))
    elif args.command == "library":
        if lib_cmd == "list":
            sys.exit(cmd_library_list(args))
        elif lib_cmd == "save":
            sys.exit(cmd_library_save(args))
        elif lib_cmd == "remove":
            sys.exit(cmd_library_remove(args))
    elif args.command == "plan":
        if plan_cmd == "create":
            sys.exit(cmd_plan_create(args))
        elif plan_cmd == "get":
            sys.exit(cmd_plan_get(args))
        elif plan_cmd == "delete":
            sys.exit(cmd_plan_delete(args))
        elif plan_cmd == "swap":
            sys.exit(cmd_plan_swap(args))
    parser.print_help()
    sys.exit(1)


if __name__ == "__main__":
    main()
