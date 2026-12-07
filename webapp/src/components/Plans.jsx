import { useState } from "react";
import { api, GOALS } from "../api";
import RecipeCard from "./RecipeCard";
import { today, loadFoodLog, saveFoodLog } from "../utils";

function plansKey(clientId) { return `fittrack_plans_${clientId}`; }
function loadPlans(clientId) {
  try { return JSON.parse(localStorage.getItem(plansKey(clientId))) || []; }
  catch { return []; }
}
function persistPlans(clientId, plans) {
  localStorage.setItem(plansKey(clientId), JSON.stringify(plans));
}

const SLOTS = ["breakfast", "lunch", "dinner"];

/** Convert a plan meal slot into the shape RecipeCard expects. */
function mealToRecipe(meal) {
  return {
    recipe_id:      meal.sourceRecipeId,
    name:           meal.name,
    meal_type:      meal.mealType ? meal.mealType.toLowerCase() : undefined,
    total_time_mins: meal.totalTimeMinutes,
    description:    meal.description,
    ingredients:    meal.ingredients,
    instructions:   meal.instructions,
    nutrients:      meal.nutrients
      ? {
          kcal:    meal.nutrients.kcal    ?? meal.calories,
          protein: meal.nutrients.protein_g ?? meal.nutrients.protein,
          fat:     meal.nutrients.fat_g    ?? meal.nutrients.fat,
          carbs:   meal.nutrients.carbs_g  ?? meal.nutrients.carbs,
        }
      : meal.calories ? { kcal: meal.calories } : undefined,
  };
}

function RecipeModal({ meal, onClose }) {
  const recipe = mealToRecipe(meal);
  return (
    <div
      style={{
        position: "fixed", inset: 0, background: "rgba(0,0,0,0.65)", zIndex: 100,
        display: "flex", alignItems: "center", justifyContent: "center", padding: 16,
        overflowY: "auto",
      }}
      onClick={onClose}
    >
      <div style={{ width: "100%", maxWidth: 520 }} onClick={e => e.stopPropagation()}>
        <RecipeCard
          recipe={recipe}
          action={
            <button className="btn btn-ghost btn-sm" onClick={onClose}>✕ Close</button>
          }
        />
      </div>
    </div>
  );
}

function MealCell({ meal, onLogged }) {
  const [logged, setLogged]   = useState(false);
  const [showInfo, setShowInfo] = useState(false);

  if (!meal || (!meal.name && !meal.sourceRecipeId)) {
    return <td style={{ padding: "8px", color: "var(--text-dim)", fontSize: 12 }}>—</td>;
  }

  const name = meal.name || meal.sourceRecipeId;
  const kcal = meal.calories ? Math.round(meal.calories) : null;

  function logMeal() {
    if (!kcal) return;
    const date = today();
    const items = loadFoodLog(date);
    const id = Date.now().toString(36);
    saveFoodLog(date, [...items, { id, name, calories: kcal, source: "plan" }]);
    setLogged(true);
    onLogged();
    setTimeout(() => setLogged(false), 2500);
  }

  return (
    <td style={{ padding: "8px", verticalAlign: "top" }}>
      {showInfo && <RecipeModal meal={meal} onClose={() => setShowInfo(false)} />}

      <span style={{ display: "block", color: "var(--text-h)", fontSize: 13, marginBottom: 2 }}>
        {name}
      </span>
      {kcal && (
        <span style={{ display: "block", fontSize: 11, color: "var(--text-dim)", marginBottom: 6 }}>
          {kcal} kcal
        </span>
      )}

      <div style={{ display: "flex", gap: 4 }}>
        <button
          className="btn btn-ghost btn-sm"
          style={{ fontSize: 11, padding: "3px 8px" }}
          onClick={() => setShowInfo(true)}
        >
          Info
        </button>
        {kcal && (
          <button
            className={`btn btn-sm ${logged ? "btn-green" : "btn-ghost"}`}
            style={{ fontSize: 11, padding: "3px 8px" }}
            onClick={logMeal}
            disabled={logged}
          >
            {logged ? "Logged ✓" : "+ Log"}
          </button>
        )}
      </div>
    </td>
  );
}

function PlanView({ plan, creds, onDelete, onMealLogged }) {
  const [deleting, setDeleting] = useState(false);

  async function del() {
    setDeleting(true);
    try { await api.deletePlan(creds.clientId, creds.apiKey, plan.id); onDelete(plan.id); }
    catch { setDeleting(false); }
  }

  return (
    <div className="card stack">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8 }}>
        <div>
          <span style={{ fontSize: 13, color: "var(--text-dim)" }}>Plan ID: {plan.id}</span>
          <div style={{ display: "flex", gap: 8, marginTop: 4, flexWrap: "wrap" }}>
            <span className="tag green">{plan.timeFrame}</span>
            {plan.maxCalories  && <span className="tag">≤{plan.maxCalories} kcal/day</span>}
            {plan.maxPrepTimeMins && <span className="tag">≤{plan.maxPrepTimeMins} min prep</span>}
            {(plan.diet || []).map(d => <span key={d} className="tag">{d}</span>)}
          </div>
        </div>
        <button className="btn btn-danger" onClick={del} disabled={deleting}>
          {deleting ? "Deleting…" : "Delete plan"}
        </button>
      </div>

      <div style={{ overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 13 }}>
          <thead>
            <tr style={{ color: "var(--text-dim)" }}>
              <th style={{ textAlign: "left", padding: "6px 8px", borderBottom: "1px solid var(--border)", whiteSpace: "nowrap" }}>Day</th>
              {SLOTS.map(s => (
                <th key={s} style={{ textAlign: "left", padding: "6px 8px", borderBottom: "1px solid var(--border)", textTransform: "capitalize" }}>
                  {s}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {(plan.schedule || []).map((day, i) => (
              <tr key={i} style={{ borderBottom: "1px solid var(--border)" }}>
                <td style={{ padding: "8px", fontWeight: 600, color: "var(--text-h)", textTransform: "capitalize", whiteSpace: "nowrap" }}>
                  {String(day.day).toLowerCase()}
                </td>
                {SLOTS.map(slot => (
                  <MealCell key={slot} meal={day[slot]} onLogged={onMealLogged} />
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export default function Plans({ creds, defaultGoal = "maintain" }) {
  const [plans, setPlans]     = useState(() => loadPlans(creds.clientId));
  const [goal, setGoal]       = useState(defaultGoal);
  const [timeFrame, setTimeFrame] = useState("week");
  const [creating, setCreating] = useState(false);
  const [error, setError]     = useState(null);
  const [loggedNotice, setLoggedNotice] = useState(false);

  async function create() {
    setError(null); setCreating(true);
    try {
      const preset = GOALS[goal];
      const plan = await api.createPlan(creds.clientId, creds.apiKey, {
        time_frame: timeFrame,
        max_calories: preset.max_calories,
        diet_type: preset.diet_type,
        allergens: [],
        max_prep_time_mins: preset.max_prep_time_mins,
      });
      setPlans(p => {
        const next = [plan, ...p];
        persistPlans(creds.clientId, next);
        return next;
      });
    } catch (err) {
      setError(err.message || "Could not create plan");
    } finally {
      setCreating(false);
    }
  }

  function handleMealLogged() {
    setLoggedNotice(true);
    setTimeout(() => setLoggedNotice(false), 3000);
  }

  return (
    <div className="stack">
      <div className="card stack">
        <p className="section-title">New training plan</p>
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
            <label htmlFor="timeframe">Duration</label>
            <select id="timeframe" value={timeFrame} onChange={e => setTimeFrame(e.target.value)}>
              <option value="day">Single day</option>
              <option value="week">Full week</option>
            </select>
          </div>
          <button className="btn btn-green" onClick={create} disabled={creating} style={{ height: 42 }}>
            {creating ? "Building plan…" : "Generate plan"}
          </button>
        </div>
      </div>

      {error && <div className="error-box">{error}</div>}
      {loggedNotice && <div className="success-box">Meal added to today's food log.</div>}

      {plans.length === 0 && !error && (
        <div className="card" style={{ textAlign: "center", color: "var(--text-dim)", padding: 32 }}>
          No plans yet — generate one above.
        </div>
      )}

      {plans.map(plan => (
        <PlanView key={plan.id} plan={plan} creds={creds} onDelete={id => {
          setPlans(p => {
            const next = p.filter(x => x.id !== id);
            persistPlans(creds.clientId, next);
            return next;
          });
        }} onMealLogged={handleMealLogged} />
      ))}
    </div>
  );
}
