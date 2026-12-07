// In dev the Vite proxy forwards /v1/* to the service (no CORS needed).
// In a production build set VITE_API_URL to the full service URL.
const BASE = import.meta.env.VITE_API_URL || "";

async function req(method, path, body, apiKey) {
  const headers = { "Content-Type": "application/json" };
  if (apiKey) headers["X-API-Key"] = apiKey;
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: body != null ? JSON.stringify(body) : undefined,
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw Object.assign(new Error(err.error || res.statusText), { status: res.status, data: err });
  }
  if (res.status === 204) return null;
  return res.json();
}

export const api = {
  register: (name) => req("POST", "/v1/clients", { name }),

  findMeal: (clientId, apiKey, filters) =>
    req("POST", `/v1/clients/${clientId}/recipes`, filters, apiKey),

  listLibrary: (clientId, apiKey) =>
    req("GET", `/v1/clients/${clientId}/recipes`, null, apiKey),

  saveRecipe: (clientId, apiKey, recipeId) =>
    req("POST", `/v1/clients/${clientId}/recipes/${recipeId}`, null, apiKey),

  removeRecipe: (clientId, apiKey, recipeId) =>
    req("DELETE", `/v1/clients/${clientId}/recipes/${recipeId}`, null, apiKey),

  createPlan: (clientId, apiKey, body) =>
    req("POST", `/v1/clients/${clientId}/mealplan`, body, apiKey),

  getPlan: (clientId, apiKey, planId) =>
    req("GET", `/v1/clients/${clientId}/mealplan/${planId}`, null, apiKey),

  deletePlan: (clientId, apiKey, planId) =>
    req("DELETE", `/v1/clients/${clientId}/mealplan/${planId}`, null, apiKey),

  swapMeal: (clientId, apiKey, planId, day, mealtype, recipeId) =>
    req("PATCH", `/v1/clients/${clientId}/mealplan/${planId}`,
      { day: day.toUpperCase(), mealtype: mealtype.toUpperCase(), recipeId }, apiKey),
};

export const GOALS = {
  bulk:     { label: "Bulk",     emoji: "💪", diet_type: ["high_protein"], max_calories: 3200, max_prep_time_mins: 90,  desc: "High-protein, 3200 kcal/day — build muscle" },
  cut:      { label: "Cut",      emoji: "🔥", diet_type: ["low_fat"],      max_calories: 1600, max_prep_time_mins: 45,  desc: "Low-fat, 1600 kcal/day — burn fat" },
  maintain: { label: "Maintain", emoji: "⚖️", diet_type: [],               max_calories: 2200, max_prep_time_mins: 60,  desc: "Balanced, 2200 kcal/day — stay on track" },
};
