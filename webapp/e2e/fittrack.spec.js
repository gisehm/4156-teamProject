// @ts-check
import { test, expect } from "@playwright/test";

const pass = "Password123";

function uid() { return `ft_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`; }

// ── helpers ──────────────────────────────────────────────────────────────────

async function register(page, username, password = pass) {
  username = username || uid();
  await page.goto("/");
  await page.locator(".tab-btn", { hasText: "Create account" }).click();
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password", { exact: true }).fill(password);
  await page.getByLabel("Confirm password").fill(password);
  await page.locator("form button[type=submit]").click();
  await expect(page.getByRole("button", { name: /Today/ })).toBeVisible({ timeout: 20_000 });
  return username;
}

async function login(page, username, password = pass) {
  await page.goto("/");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.locator("form button[type=submit]").click();
  await expect(page.getByRole("button", { name: /Today/ })).toBeVisible({ timeout: 15_000 });
}

// ── auth ──────────────────────────────────────────────────────────────────────

test("1 — new user can register and reach dashboard", async ({ page }) => {
  const user = await register(page);
  await expect(page.getByText(user)).toBeVisible();
});

test("2 — duplicate username is rejected", async ({ page }) => {
  const user = await register(page);
  await page.getByRole("button", { name: "Log out" }).click();
  await page.locator(".tab-btn", { hasText: "Create account" }).click();
  await page.getByLabel("Username").fill(user);
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page.getByLabel("Confirm password").fill(pass);
  await page.locator("form button[type=submit]").click();
  await expect(page.getByText(/already taken|already registered/i)).toBeVisible();
});

test("3 — password mismatch is rejected", async ({ page }) => {
  await page.goto("/");
  await page.locator(".tab-btn", { hasText: "Create account" }).click();
  await page.getByLabel("Username").fill(uid());
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page.getByLabel("Confirm password").fill("wrongpassword");
  await page.locator("form button[type=submit]").click();
  await expect(page.getByText(/don't match/i)).toBeVisible();
});

test("4 — registered user can sign in", async ({ page }) => {
  const user = await register(page);
  await page.getByRole("button", { name: "Log out" }).click();
  await login(page, user);
  await expect(page.getByText(user)).toBeVisible();
});

test("5 — wrong password is rejected", async ({ page }) => {
  const user = await register(page);
  await page.getByRole("button", { name: "Log out" }).click();
  await page.getByLabel("Username").fill(user);
  await page.getByLabel("Password").fill("wrongpassword");
  await page.locator("form button[type=submit]").click();
  await expect(page.getByText(/incorrect/i)).toBeVisible();
});

// ── workout log ───────────────────────────────────────────────────────────────

test("6 — strength exercise can be added and session saved", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Strength/ }).click();
  await page.getByLabel("Exercise").selectOption("Bench Press");
  await page.getByLabel("Sets").fill("4");
  await page.getByLabel("Reps").fill("8");
  await page.getByLabel("Weight (lb)").fill("135");
  await page.getByRole("button", { name: "Add", exact: true }).click();
  await expect(page.locator(".ex-name", { hasText: "Bench Press" })).toBeVisible();
  await page.getByRole("button", { name: "Save session" }).click();
  await expect(page.getByText(/Session saved/i)).toBeVisible();
});

test("7 — cardio exercise can be added", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Cardio/ }).click();
  await page.getByLabel("Duration (min)").fill("30");
  await page.getByRole("button", { name: "Add", exact: true }).click();
  await expect(page.locator(".ex-name", { hasText: "Running" })).toBeVisible();
  await expect(page.getByText(/kcal est/i)).toBeVisible();
});

test("8 — saved workout appears in History tab", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Strength/ }).click();
  await page.getByLabel("Exercise").selectOption("Squat");
  await page.getByLabel("Sets").fill("3");
  await page.getByLabel("Reps").fill("10");
  await page.getByRole("button", { name: "Add", exact: true }).click();
  await page.getByRole("button", { name: "Save session" }).click();
  await page.getByRole("button", { name: /History/ }).click();
  await expect(page.getByText("Squat")).toBeVisible();
  await expect(page.getByText(/kcal burned/i)).toBeVisible();
});

// ── food log ──────────────────────────────────────────────────────────────────

test("9 — manual food entry appears with correct calories", async ({ page }) => {
  await register(page);
  await page.getByLabel("What did you eat?").fill("Chicken breast");
  await page.getByLabel("Calories").fill("250");
  await page.getByRole("button", { name: "+ Log it" }).click();
  await expect(page.getByText("Chicken breast")).toBeVisible();
  await expect(page.getByText("250 kcal").first()).toBeVisible();
});

test("10 — food log date navigation shows previous day", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: "‹" }).click();
  await expect(page.getByTestId("food-date-label")).not.toHaveText("Today");
  await page.getByRole("button", { name: "›" }).click();
  await expect(page.getByTestId("food-date-label")).toHaveText("Today");
});

// ── meal plans ────────────────────────────────────────────────────────────────

test("11 — Find Meal returns a recipe card", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Meal Plans/ }).click();
  await page.getByRole("button", { name: "Find meal", exact: true }).click();
  await expect(page.getByRole("button", { name: /Save to library/ })).toBeVisible({ timeout: 20_000 });
});

test("12 — generated meal plan persists across tab switches", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Meal Plans/ }).click();
  // Click the "Meal Plans" sub-tab inside Nutrition
  await page.locator(".tab-btn", { hasText: "Meal Plans" }).last().click();
  await page.getByRole("button", { name: "Generate plan" }).click();
  await expect(page.getByText(/monday/i)).toBeVisible({ timeout: 25_000 });
  await page.getByRole("button", { name: /Today/ }).click();
  await page.getByRole("button", { name: /Meal Plans/ }).click();
  await page.locator(".tab-btn", { hasText: "Meal Plans" }).last().click();
  await expect(page.getByText(/monday/i)).toBeVisible();
});

test("13 — Log meal button adds calories to food log", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: /Meal Plans/ }).click();
  await page.locator(".tab-btn", { hasText: "Meal Plans" }).last().click();
  await page.getByRole("button", { name: "Generate plan" }).click();
  await expect(page.getByRole("button", { name: "+ Log" }).first()).toBeVisible({ timeout: 25_000 });
  await page.getByRole("button", { name: "+ Log" }).first().click();
  await expect(page.getByText(/Meal added to today/i)).toBeVisible();
  await page.getByRole("button", { name: /Today/ }).click();
  await expect(page.getByText("from plan")).toBeVisible();
});
