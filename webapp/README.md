# FitTrack — Workout & Nutrition Web App

**Author:** Ashton Lollis

A React web client for the [Meal Planning Service](../README.md).  
FitTrack is a **workout tracker** that optionally connects to the Meal Planning Service to suggest and log recipes based on your fitness goal.

The app is fully independent of the service implementation — it only uses the service's public REST API and would work unchanged against any other service that implements the same endpoints.

---

## What the app does

| Feature | Description |
|---|---|
| **Workout log** | Log strength (sets × reps × weight) and cardio (running / walking) sessions with calorie estimates |
| **Food log** | Log meals manually (name + calories) or look up recipes from the Meal Planning Service |
| **Calorie summary** | See calories burned vs. consumed and your deficit or surplus for the day |
| **History** | Browse past workout sessions with aggregate stats (total sessions, kcal burned, volume lifted) |
| **Meal plans** | Generate day or week meal plans from the service, view recipe details, and log meals directly to the food log |
| **Saved meals** | Save and browse your recipe library from the service |

---

## Requirements

- Node.js 18 or later
- npm 9 or later

---

## Running locally

```bash
cd webapp
npm install
npm run dev
```

The app opens at **http://localhost:5173**.

In development, Vite proxies all `/v1/*` requests to the Meal Planning Service so there are no CORS issues.  
By default the proxy target is the deployed cloud instance. To override it:

```bash
SERVICE_URL=http://localhost:8080 npm run dev
```

---

## Connecting to the cloud service

### Default (no configuration needed)

The app points at the deployed GCP Cloud Run instance out of the box:

```
https://meal-planning-service-441033941199.us-east1.run.app
```

Just run `npm run dev` and register — the app will register your account with the live service automatically.

### Production build pointing at a custom service URL

```bash
VITE_API_URL=https://your-service-url.run.app npm run build
```

The built `dist/` folder can be served from any static host. All `/v1/*` calls go directly to `VITE_API_URL` (no proxy in production).

---

## Login and accounts

FitTrack has its own username + password login. The service's `client_id` and `api_key` are stored entirely on the frontend — users never see them.

**How it works:**

1. **Create account** — user picks a username, password, and fitness goal. The app calls `POST /v1/clients` on the Meal Planning Service to create a client, then stores `{ passwordHash, clientId, apiKey, goal }` in `localStorage` under `fittrack_accounts`.
2. **Sign in** — user enters username + password. The app hashes the password with SHA-256 and compares it to the stored hash. On match it loads the credentials and opens the dashboard.
3. **Goal editing** — click the name/goal chip in the header to open Settings and change your fitness goal at any time.

Passwords are hashed with the browser-native `crypto.subtle.digest("SHA-256", …)` before storage. The plaintext password is never persisted.

---

## How the service tells apart multiple app instances

Each user who creates an account runs `POST /v1/clients` once. The service assigns a unique `client_id` and `api_key` to that registration.

Every subsequent request sends the `X-API-Key` header. The service uses it to:

1. **Authenticate** the caller (401 if the key is missing or unknown).
2. **Identify the client** — the key maps to exactly one `client_id`, so the service knows which recipe library and meal plans belong to which user.
3. **Authorise access** — a key from user A cannot read or modify data owned by user B.

Ten users can run FitTrack simultaneously against the same cloud URL; each has their own private recipe library and meal plans because each registered separately and holds a different `client_id`. The app itself keeps usernames and passwords local — the service only knows about client IDs and API keys.

---

## End-to-end tests

Playwright tests are in `e2e/`. They run against a live dev server on port 5173 and require the cloud service to be reachable.

```bash
cd webapp
npx playwright install chromium
npx playwright test
```

### Test coverage

| # | Area | What is tested |
|---|---|---|
| 1 | Registration | New user can create an account and reach the dashboard |
| 2 | Registration | Duplicate username is rejected |
| 3 | Registration | Password mismatch is rejected |
| 4 | Login | Registered user can sign in with correct password |
| 5 | Login | Wrong password is rejected |
| 6 | Workout log | Strength exercise can be added and saved |
| 7 | Workout log | Cardio exercise can be added and saved |
| 8 | History | Saved workout session appears in History tab |
| 9 | Food log | Manual food entry appears with correct calories |
| 10 | Food log | Date navigation shows previous day |
| 11 | Meal Plans | Find Meal returns a recipe card |
| 12 | Meal Plans | Generated meal plan is displayed and persists across tab switches |
| 13 | Meal Plans | Log meal button adds calories to food log |
