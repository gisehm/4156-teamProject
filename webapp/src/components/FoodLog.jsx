import { useState } from "react";
import { api, GOALS } from "../api";
import { today, loadFoodLog, saveFoodLog } from "../utils";

function newId() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 6); }

function offsetDate(base, days) {
  const d = new Date(base + "T12:00:00");
  d.setDate(d.getDate() + days);
  return d.toISOString().slice(0, 10);
}

export default function FoodLog({ profile, onTotalChange }) {
  const [date, setDate] = useState(today);
  const isToday = date === today();
  const [items, setItems] = useState(() => loadFoodLog(today()));

  // manual entry state
  const [manualName, setManualName]     = useState("");
  const [manualCals, setManualCals]     = useState("");

  // recipe search state
  const [showRecipe, setShowRecipe]     = useState(false);
  const [mealType, setMealType]         = useState("breakfast");
  const [searching, setSearching]       = useState(false);
  const [recipeResult, setRecipeResult] = useState(null);
  const [recipeError, setRecipeError]   = useState(null);

  function changeDate(newDate) {
    setDate(newDate);
    const loaded = loadFoodLog(newDate);
    setItems(loaded);
    if (newDate === today()) onTotalChange(loaded.reduce((s, i) => s + i.calories, 0));
  }

  function persist(next) {
    saveFoodLog(date, next);
    setItems(next);
    if (isToday) onTotalChange(next.reduce((s, i) => s + i.calories, 0));
  }

  function addManual(e) {
    e.preventDefault();
    if (!manualName.trim() || !manualCals) return;
    const next = [...items, { id: newId(), name: manualName.trim(), calories: parseInt(manualCals), source: "manual" }];
    persist(next);
    setManualName(""); setManualCals("");
  }

  async function tryAnother() {
    if (recipeResult?.recipe_id) {
      try {
        await api.saveRecipe(profile.clientId, profile.apiKey, recipeResult.recipe_id);
      } catch (_) {
        // already saved or save failed — still try to get next
      }
    }
    searchRecipe();
  }

  async function searchRecipe() {
    setRecipeError(null); setRecipeResult(null); setSearching(true);
    try {
      const preset = GOALS[profile.goal] || GOALS.maintain;
      const r = await api.findMeal(profile.clientId, profile.apiKey, {
        meal_type: mealType,
        diet_type: preset.diet_type,
        max_calories: preset.max_calories,
        max_prep_time_mins: preset.max_prep_time_mins,
      });
      setRecipeResult(r);
    } catch (err) {
      setRecipeError(err.message || "No matching meal found");
    } finally {
      setSearching(false);
    }
  }

  function addRecipe() {
    if (!recipeResult) return;
    const kcal = recipeResult.nutrients?.kcal ? Math.round(recipeResult.nutrients.kcal) : 0;
    const next = [...items, {
      id: newId(),
      name: recipeResult.name || recipeResult.recipe_id,
      calories: kcal,
      source: "recipe",
      recipeId: recipeResult.recipe_id,
    }];
    persist(next);
    setRecipeResult(null); setShowRecipe(false);
  }

  function removeItem(id) {
    const next = items.filter(i => i.id !== id);
    persist(next);
  }

  const total = items.reduce((s, i) => s + i.calories, 0);

  return (
    <div className="card stack">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8 }}>
        <p className="section-title" style={{ margin: 0 }}>Food log</p>
        <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
          <button className="btn btn-ghost btn-sm" style={{ padding: "4px 8px" }} onClick={() => changeDate(offsetDate(date, -1))}>‹</button>
          <span data-testid="food-date-label" style={{ fontSize: 13, color: isToday ? "var(--green)" : "var(--text-dim)", minWidth: 90, textAlign: "center" }}>
            {isToday ? "Today" : new Date(date + "T12:00:00").toLocaleDateString("en-US", { month: "short", day: "numeric" })}
          </span>
          <button className="btn btn-ghost btn-sm" style={{ padding: "4px 8px" }} disabled={isToday} onClick={() => changeDate(offsetDate(date, 1))}>›</button>
        </div>
        {total > 0 && (
          <span style={{ fontSize: 14, fontWeight: 700, color: "var(--text-h)" }}>
            {total} kcal
          </span>
        )}
      </div>

      {/* logged items */}
      {items.length > 0 && (
        <div className="stack" style={{ gap: 6 }}>
          {items.map(item => (
            <div key={item.id} style={{
              display: "flex", justifyContent: "space-between", alignItems: "center",
              background: "var(--surface2)", borderRadius: 8, padding: "8px 12px",
              border: "1px solid var(--border)",
            }}>
              <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                <span style={{ fontSize: 13 }}>
                  {item.source === "recipe" ? "🍽️" : item.source === "plan" ? "📅" : "✏️"}
                </span>
                <div>
                  <span style={{ fontSize: 14, color: "var(--text-h)", fontWeight: 500 }}>{item.name}</span>
                  {item.source === "recipe" && <span style={{ fontSize: 11, color: "var(--text-dim)", marginLeft: 6 }}>from service</span>}
                  {item.source === "plan"   && <span style={{ fontSize: 11, color: "var(--text-dim)", marginLeft: 6 }}>from plan</span>}
                </div>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                <span style={{ fontSize: 14, fontWeight: 600, color: "var(--yellow)" }}>
                  {item.calories} kcal
                </span>
                <button className="btn btn-danger btn-sm" onClick={() => removeItem(item.id)}>✕</button>
              </div>
            </div>
          ))}
        </div>
      )}

      {items.length === 0 && (
        <p style={{ fontSize: 13, color: "var(--text-dim)", textAlign: "center", padding: "8px 0" }}>
          {isToday ? "Nothing logged yet — add a meal below." : "Nothing logged on this day."}
        </p>
      )}

      {isToday && (<>{/* manual entry form */}
      <form onSubmit={addManual} style={{ display: "flex", gap: 8, flexWrap: "wrap", alignItems: "flex-end" }}>
        <div className="field" style={{ flex: 2, minWidth: 160 }}>
          <label htmlFor="food-name">What did you eat?</label>
          <input
            id="food-name"
            value={manualName}
            onChange={e => setManualName(e.target.value)}
            placeholder="e.g. Chicken breast, protein shake…"
          />
        </div>
        <div className="field" style={{ width: 110 }}>
          <label htmlFor="food-cals">Calories</label>
          <input
            id="food-cals"
            type="number" min="1" max="5000"
            value={manualCals}
            onChange={e => setManualCals(e.target.value)}
            placeholder="kcal"
          />
        </div>
        <button type="submit" className="btn btn-ghost btn-sm" style={{ height: 40 }}
          disabled={!manualName.trim() || !manualCals}>
          + Log it
        </button>
        <button type="button" className="btn btn-blue btn-sm" style={{ height: 40 }}
          onClick={() => { setShowRecipe(s => !s); setRecipeResult(null); setRecipeError(null); }}>
          🔍 Suggest a recipe
        </button>
      </form>

      {/* recipe search panel */}
      {showRecipe && (
        <div style={{ background: "var(--surface2)", border: "1px solid var(--border)", borderRadius: 10, padding: 14, display: "flex", flexDirection: "column", gap: 12 }}>
          <p style={{ fontSize: 13, color: "var(--text-dim)", margin: 0 }}>
            Search the meal planning service for a recipe — it'll fill in the calories automatically.
          </p>
          <div className="row">
            <div className="field" style={{ flex: 1 }}>
              <label>Meal type</label>
              <select value={mealType} onChange={e => setMealType(e.target.value)}>
                {["breakfast","lunch","dinner"].map(t => (
                  <option key={t} value={t}>{t.charAt(0).toUpperCase() + t.slice(1)}</option>
                ))}
              </select>
            </div>
            <button className="btn btn-blue btn-sm" style={{ height: 40, alignSelf: "flex-end" }}
              onClick={searchRecipe} disabled={searching}>
              {searching ? "Searching…" : "Search"}
            </button>
          </div>

          {recipeError && <div className="error-box" style={{ fontSize: 13 }}>{recipeError}</div>}

          {recipeResult && (
            <div style={{ background: "var(--surface)", border: "1px solid var(--border)", borderRadius: 8, padding: 12 }}>
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 8, flexWrap: "wrap" }}>
                <div>
                  <div style={{ fontWeight: 700, color: "var(--text-h)", fontSize: 14 }}>
                    {recipeResult.name || recipeResult.recipe_id}
                  </div>
                  <div style={{ fontSize: 13, color: "var(--text-dim)", marginTop: 2 }}>
                    {recipeResult.meal_type} · {recipeResult.total_time_mins ?? "?"}  min prep
                  </div>
                  {recipeResult.nutrients?.kcal && (
                    <div style={{ fontSize: 15, fontWeight: 700, color: "var(--yellow)", marginTop: 4 }}>
                      {Math.round(recipeResult.nutrients.kcal)} kcal
                      {recipeResult.nutrients.protein_g && ` · ${Math.round(recipeResult.nutrients.protein_g)}g protein`}
                    </div>
                  )}
                </div>
                <div style={{ display: "flex", gap: 8 }}>
                  <button className="btn btn-ghost btn-sm" onClick={tryAnother} disabled={searching}>
                    Try another
                  </button>
                  <button className="btn btn-green btn-sm" onClick={addRecipe}
                    disabled={!recipeResult.nutrients?.kcal}>
                    Add to log
                  </button>
                </div>
              </div>
              {!recipeResult.nutrients?.kcal && (
                <p style={{ fontSize: 12, color: "var(--red)", marginTop: 6 }}>
                  No calorie data available for this recipe — log it manually instead.
                </p>
              )}
            </div>
          )}
        </div>
      )}
      </>)}
    </div>
  );
}
