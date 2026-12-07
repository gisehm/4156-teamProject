"""Credential storage for the mealplanner CLI.

Credentials are saved to ~/.mealplanner/credentials.json so each laptop
running the client maintains its own registered identity.  The base URL
can be overridden at runtime via the MEAL_PLANNER_URL environment variable,
which lets the same installed client switch between cloud and local service
instances without re-registering.
"""

import json
import os
from pathlib import Path
from typing import Optional

_CREDS_DIR = Path.home() / ".mealplanner"
_CREDS_FILE = _CREDS_DIR / "credentials.json"

CLOUD_URL = "https://meal-planning-service-441033941199.us-east1.run.app"


def load() -> dict:
    """Return stored credentials, or {} if not yet registered."""
    if not _CREDS_FILE.exists():
        return {}
    with _CREDS_FILE.open() as fh:
        return json.load(fh)


def save(base_url: str, client_id: str, api_key: str) -> None:
    """Write credentials to ~/.mealplanner/credentials.json."""
    _CREDS_DIR.mkdir(parents=True, exist_ok=True)
    with _CREDS_FILE.open("w") as fh:
        json.dump(
            {"base_url": base_url, "client_id": client_id, "api_key": api_key},
            fh,
            indent=2,
        )


def base_url() -> str:
    """Resolve the target service URL.

    Priority: MEAL_PLANNER_URL env var > stored credentials > cloud default.
    """
    env = os.environ.get("MEAL_PLANNER_URL", "").strip()
    if env:
        return env.rstrip("/")
    creds = load()
    return creds.get("base_url", CLOUD_URL).rstrip("/")