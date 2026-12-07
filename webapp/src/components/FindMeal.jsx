import { useState } from "react";
import { api, GOALS } from "../api";
import RecipeCard from "./RecipeCard";

const MEAL_TYPES = ["breakfast", "lunch", "dinner"];

export default function FindMeal({ creds, defaultGoal = "maintain" }) {
  const [goal, setGoal] = useState(defaultGoal);
  const [mealType, setMealType] = useState("breakfast");
  const [recipe, setRecipe] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);

  async function find() {
    setError(null); setRecipe(null); setSaved(false);
    setLoading(true);
    try {
      const preset = GOALS[goal];
      const result = await api.findMeal(creds.clientId, creds.apiKey, {
        meal_type: mealType,
        diet_type: preset.diet_type,
        max_calories: preset.max_calories,
        max_prep_time_mins: preset.max_prep_time_mins,
      });
      setRecipe(result);
    } catch (err) {
      setError(err.message || "No matching meal found");
    } finally {
      setLoading(false);
    }
  }

  async function save() {
    setSaving(true);
    try {
      await api.saveRecipe(creds.clientId, creds.apiKey, recipe.recipe_id);
      setSaved(true);
    } catch (err) {
      setError(err.message || "Could not save meal");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="stack">
      <div className="card stack">
        <p className="section-title">Fitness goal</p>
        <div className="goal-grid">
          {Object.entries(GOALS).map(([key, g]) => (
            <button key={key} className={`goal-pill${goal === key ? " active" : ""}`} onClick={() => setGoal(key)}>
              <span className="emoji">{g.emoji}</span>
              <span className="glabel">{g.label}</span>
              <span className="gdesc">{g.desc}</span>
            </button>
          ))}
        </div>

        <div className="row" style={{ marginTop: 4 }}>
          <div className="field" style={{ flex: 1 }}>
            <label htmlFor="meal-type">Meal type</label>
            <select id="meal-type" value={mealType} onChange={e => setMealType(e.target.value)}>
              {MEAL_TYPES.map(t => <option key={t} value={t}>{t.charAt(0).toUpperCase() + t.slice(1)}</option>)}
            </select>
          </div>
          <button className="btn btn-green" onClick={find} disabled={loading} style={{ height: 42 }}>
            {loading ? "Searching…" : "Find meal"}
          </button>
        </div>
      </div>

      {error && <div className="error-box">{error}</div>}

      {recipe && (
        <RecipeCard
          recipe={recipe}
          action={
            saved
              ? <span className="tag green">Saved ✓</span>
              : <button className="btn btn-ghost" onClick={save} disabled={saving} style={{ whiteSpace: "nowrap" }}>
                  {saving ? "Saving…" : "Save to library"}
                </button>
          }
        />
      )}
    </div>
  );
}
