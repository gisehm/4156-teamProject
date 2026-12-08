"""HTTP client for the Meal Planning Service API.

This module is the only place that constructs request URLs or inspects response
JSON.  Callers (CLI, tests) work entirely through this class and never build
URLs themselves, so the client can be pointed at any service that implements
the same contract.
"""

from typing import Optional
import requests


class MealPlanningAPI:
    """Covers every endpoint of the Meal Planning Service REST API."""

    def __init__(
        self,
        base_url: str,
        client_id: Optional[str] = None,
        api_key: Optional[str] = None,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.client_id = client_id
        self.api_key = api_key

    def _auth(self) -> dict:
        return {"X-API-Key": self.api_key} if self.api_key else {}

    # ------------------------------------------------------------------
    # Client registration
    # ------------------------------------------------------------------

    def register_client(self, name: str) -> dict:
        """POST /v1/clients — register a new client.

        Returns a dict with client_id, name, and api_key.
        Raises requests.HTTPError on 4xx/5xx.
        """
        resp = requests.post(
            f"{self.base_url}/v1/clients",
            json={"name": name},
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()

    # ------------------------------------------------------------------
    # Recipe search
    # ------------------------------------------------------------------

    def find_recipe(
        self,
        meal_type: Optional[str] = None,
        max_calories: Optional[int] = None,
        diet_types: Optional[list] = None,
        allergens: Optional[list] = None,
        max_prep_time_mins: Optional[int] = None,
    ) -> dict:
        """POST /v1/clients/{client_id}/recipes — find a matching recipe.

        Returns a RecipeResponse dict (recipe_id, name, meal_type, nutrients, …).
        Already-saved recipes are skipped so repeated calls return new suggestions.
        """
        body: dict = {}
        if meal_type is not None:
            body["meal_type"] = meal_type
        if max_calories is not None:
            body["max_calories"] = max_calories
        if diet_types:
            body["diet_type"] = diet_types
        if allergens:
            body["allergens"] = allergens
        if max_prep_time_mins is not None:
            body["max_prep_time_mins"] = max_prep_time_mins
        resp = requests.post(
            f"{self.base_url}/v1/clients/{self.client_id}/recipes",
            json=body,
            headers=self._auth(),
            timeout=15,
        )
        resp.raise_for_status()
        return resp.json()

    # ------------------------------------------------------------------
    # Recipe library
    # ------------------------------------------------------------------

    def list_recipes(self) -> list:
        """GET /v1/clients/{client_id}/recipes — list saved recipes."""
        resp = requests.get(
            f"{self.base_url}/v1/clients/{self.client_id}/recipes",
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()

    def save_recipe(self, recipe_id: str) -> dict:
        """POST /v1/clients/{client_id}/recipes/{recipe_id} — save a recipe."""
        resp = requests.post(
            f"{self.base_url}/v1/clients/{self.client_id}/recipes/{recipe_id}",
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()

    def remove_recipe(self, recipe_id: str) -> dict:
        """DELETE /v1/clients/{client_id}/recipes/{recipe_id} — remove a recipe."""
        resp = requests.delete(
            f"{self.base_url}/v1/clients/{self.client_id}/recipes/{recipe_id}",
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()

    # ------------------------------------------------------------------
    # Meal plans
    # ------------------------------------------------------------------

    def create_mealplan(
        self,
        time_frame: str,
        max_calories: int,
        diet_types: list,
        allergens: list,
        max_prep_time_mins: int,
    ) -> dict:
        """POST /v1/clients/{client_id}/mealplan — generate and save a plan."""
        body = {
            "time_frame": time_frame,
            "max_calories": max_calories,
            "diet_type": diet_types,
            "allergens": allergens,
            "max_prep_time_mins": max_prep_time_mins,
        }
        resp = requests.post(
            f"{self.base_url}/v1/clients/{self.client_id}/mealplan",
            json=body,
            headers=self._auth(),
            timeout=30,
        )
        resp.raise_for_status()
        return resp.json()

    def get_mealplan(self, mealplan_id: str) -> dict:
        """GET /v1/clients/{client_id}/mealplan/{id} — retrieve a saved plan."""
        resp = requests.get(
            f"{self.base_url}/v1/clients/{self.client_id}/mealplan/{mealplan_id}",
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()

    def delete_mealplan(self, mealplan_id: str) -> None:
        """DELETE /v1/clients/{client_id}/mealplan/{id} — delete a plan."""
        resp = requests.delete(
            f"{self.base_url}/v1/clients/{self.client_id}/mealplan/{mealplan_id}",
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()

    def update_mealplan(
        self, mealplan_id: str, day: str, mealtype: str, recipe_id: str
    ) -> dict:
        """PATCH /v1/clients/{client_id}/mealplan/{id} — swap one recipe slot.

        day     — uppercase day name, e.g. "MONDAY"
        mealtype — "BREAKFAST", "LUNCH", or "DINNER"
        """
        body = {
            "day": day.upper(),
            "mealtype": mealtype.upper(),
            "recipeId": recipe_id,
        }
        resp = requests.patch(
            f"{self.base_url}/v1/clients/{self.client_id}/mealplan/{mealplan_id}",
            json=body,
            headers=self._auth(),
            timeout=10,
        )
        resp.raise_for_status()
        return resp.json()