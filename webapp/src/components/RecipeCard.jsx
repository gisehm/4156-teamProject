import { useState } from "react";

/** Normalise ingredients from either an array or a "|"-separated string. */
function parseIngredients(raw) {
  if (!raw) return [];
  if (Array.isArray(raw)) return raw.filter(Boolean);
  return raw.split("|").map(s => s.trim()).filter(Boolean);
}

const TRAILING_PREP = /\b(with|and|or|to|of|in|at|by|for|on|from|along)\s*$/i;

/** Normalise instructions from a "|"-separated string or plain text. */
function parseInstructions(raw) {
  if (!raw) return [];
  return raw.split("|").map(s => s.trim()).filter(s =>
    s.length >= 15 &&
    /^[A-Z]/.test(s) &&
    !TRAILING_PREP.test(s)
  );
}

export default function RecipeCard({ recipe, action }) {
  const [expanded, setExpanded] = useState(false);

  const id          = recipe.recipe_id || recipe.id;
  const name        = recipe.name || id;
  const mealType    = recipe.meal_type || recipe.course || "";
  const prep        = recipe.total_time_mins ?? recipe.totalTimeMins ?? recipe.total_time ?? "?";
  const n           = recipe.nutrients || {};
  const ingredients = parseIngredients(recipe.ingredients);
  const steps       = parseInstructions(recipe.instructions);
  const hasDetail   = ingredients.length > 0 || steps.length > 0;

  return (
    <div className="recipe-card">
      {/* header row */}
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 10 }}>
        <h3>{name}</h3>
        {action}
      </div>

      {/* tags */}
      <div className="recipe-meta">
        {mealType && <span className="tag green">{mealType}</span>}
        {prep !== "?" && <span className="tag">⏱ {prep} min</span>}
        {recipe.diet && <span className="tag">{recipe.diet}</span>}
      </div>

      {/* macros */}
      {Object.keys(n).length > 0 && (
        <div className="macros">
          {n.kcal    != null && <div className="macro"><span className="val">{Math.round(n.kcal)}</span><span className="lbl">kcal</span></div>}
          {n.protein != null && <div className="macro"><span className="val">{Math.round(n.protein)}g</span><span className="lbl">protein</span></div>}
          {n.fat     != null && <div className="macro"><span className="val">{Math.round(n.fat)}g</span><span className="lbl">fat</span></div>}
          {n.carbs   != null && <div className="macro"><span className="val">{Math.round(n.carbs)}g</span><span className="lbl">carbs</span></div>}
        </div>
      )}

      {/* description */}
      {recipe.description && (
        <p style={{ fontSize: 13, color: "var(--text-dim)", lineHeight: 1.5 }}>
          {recipe.description.length > 160
            ? recipe.description.slice(0, 160) + "…"
            : recipe.description}
        </p>
      )}

      {/* expand / collapse */}
      {hasDetail && (
        <button
          className="btn btn-ghost btn-sm"
          style={{ alignSelf: "flex-start" }}
          onClick={() => setExpanded(e => !e)}
        >
          {expanded ? "▲ Hide details" : "▼ Ingredients & instructions"}
        </button>
      )}

      {expanded && (
        <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
          {/* ingredients */}
          {ingredients.length > 0 && (
            <div>
              <p className="section-title" style={{ marginBottom: 8 }}>Ingredients</p>
              <ul style={{ margin: 0, paddingLeft: 18, display: "flex", flexDirection: "column", gap: 4 }}>
                {ingredients.map((ing, i) => (
                  <li key={i} style={{ fontSize: 13, color: "var(--text)" }}>{ing}</li>
                ))}
              </ul>
            </div>
          )}

          {/* instructions */}
          {steps.length > 0 && (
            <div>
              <p className="section-title" style={{ marginBottom: 8 }}>Instructions</p>
              <ol style={{ margin: 0, paddingLeft: 18, display: "flex", flexDirection: "column", gap: 8 }}>
                {steps.map((step, i) => (
                  <li key={i} style={{ fontSize: 13, color: "var(--text)", lineHeight: 1.6 }}>{step}</li>
                ))}
              </ol>
            </div>
          )}

          {ingredients.length > 0 && !steps.length && (
            <p style={{ fontSize: 12, color: "var(--text-dim)", fontStyle: "italic" }}>
              Full instructions available at the original recipe URL.
            </p>
          )}
        </div>
      )}

      <p style={{ fontSize: 11, color: "var(--text-dim)", wordBreak: "break-all", marginTop: 2 }}>ID: {id}</p>
    </div>
  );
}
