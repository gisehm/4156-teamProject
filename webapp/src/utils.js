export function today() {
  return new Date().toISOString().slice(0, 10);
}

/** Calorie burn rates (kcal/min) for cardio types. */
const CARDIO_RATE = { running: 10, walking: 4 };

/** Estimates calories burned across a mixed list of strength + cardio exercises. */
export function estimateCaloriesBurned(exercises) {
  return Math.round(
    exercises.reduce((total, ex) => {
      if (ex.type === "cardio") {
        const rate = CARDIO_RATE[ex.cardioType] ?? 6;
        return total + rate * (ex.durationMins || 0);
      }
      // strength: ~8 cal/set base + 2 cal per 100 lb of load
      const perSet = 8 + (ex.weight ? (ex.weight / 100) * 2 : 0);
      return total + perSet * ex.sets;
    }, 0)
  );
}

// ── account storage (username → { passwordHash, clientId, apiKey, goal }) ────
export async function hashPassword(password) {
  const buf = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(password)
  );
  return Array.from(new Uint8Array(buf))
    .map(b => b.toString(16).padStart(2, "0"))
    .join("");
}

function loadAccounts() {
  try { return JSON.parse(localStorage.getItem("fittrack_accounts")) || {}; }
  catch { return {}; }
}

export function accountExists(username) {
  return username.toLowerCase() in loadAccounts();
}

export function saveAccount(username, record) {
  const accounts = loadAccounts();
  accounts[username.toLowerCase()] = record;
  localStorage.setItem("fittrack_accounts", JSON.stringify(accounts));
}

export async function verifyLogin(username, password) {
  const accounts = loadAccounts();
  const record = accounts[username.toLowerCase()];
  if (!record) return null;
  const hash = await hashPassword(password);
  if (hash !== record.passwordHash) return null;
  return { name: username, clientId: record.clientId, apiKey: record.apiKey, goal: record.goal };
}

// ── workout storage ──────────────────────────────────────────────────────────
export function loadWorkouts() {
  try { return JSON.parse(localStorage.getItem("fittrack_workouts")) || []; }
  catch { return []; }
}
export function saveWorkouts(list) {
  localStorage.setItem("fittrack_workouts", JSON.stringify(list));
}

// ── food log storage  (keyed by date string) ─────────────────────────────────
export function loadFoodLog(date) {
  try {
    return (JSON.parse(localStorage.getItem("fittrack_food")) || {})[date] || [];
  } catch { return []; }
}
export function saveFoodLog(date, items) {
  const all = JSON.parse(localStorage.getItem("fittrack_food")) || {};
  all[date] = items;
  localStorage.setItem("fittrack_food", JSON.stringify(all));
}
