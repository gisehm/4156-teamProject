import { useState } from "react";
import WorkoutLog from "./WorkoutLog";
import WorkoutHistory from "./WorkoutHistory";
import Nutrition from "./Nutrition";
import FoodLog from "./FoodLog";
import CalorieSummary from "./CalorieSummary";
import { GOALS } from "../api";
import { today, loadFoodLog, estimateCaloriesBurned, loadWorkouts } from "../utils";

const TABS = [
  { id: "log",       label: "Today",      emoji: "⚡" },
  { id: "history",   label: "History",    emoji: "📅" },
  { id: "nutrition", label: "Meal Plans", emoji: "🥗" },
];

function getTodayBurned() {
  const session = loadWorkouts().find(w => w.date === today());
  return session?.caloriesBurned ?? 0;
}

function getTodayConsumed() {
  return loadFoodLog(today()).reduce((s, i) => s + i.calories, 0);
}

function SettingsModal({ profile, onSave, onClose }) {
  const [goal, setGoal] = useState(profile.goal);

  function save() {
    onSave(goal);
    onClose();
  }

  return (
    <div
      style={{
        position: "fixed", inset: 0, background: "rgba(0,0,0,0.6)", zIndex: 100,
        display: "flex", alignItems: "center", justifyContent: "center", padding: 16,
      }}
      onClick={onClose}
    >
      <div
        className="card"
        style={{ width: "100%", maxWidth: 400, display: "flex", flexDirection: "column", gap: 20 }}
        onClick={e => e.stopPropagation()}
      >
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
          <h2 style={{ fontSize: 16 }}>Settings</h2>
          <button className="btn btn-ghost btn-sm" onClick={onClose}>✕</button>
        </div>

        <div>
          <p style={{ fontSize: 13, color: "var(--text-dim)", marginBottom: 4 }}>
            Signed in as <strong style={{ color: "var(--text-h)" }}>{profile.name}</strong>
          </p>
        </div>

        <div>
          <p className="section-title" style={{ marginBottom: 10 }}>Fitness goal</p>
          <div className="goal-grid">
            {Object.entries(GOALS).map(([key, g]) => (
              <button
                key={key}
                type="button"
                className={`goal-pill${goal === key ? " active" : ""}`}
                onClick={() => setGoal(key)}
              >
                <span className="emoji">{g.emoji}</span>
                <span className="glabel">{g.label}</span>
                <span className="gdesc">{g.desc}</span>
              </button>
            ))}
          </div>
        </div>

        <button className="btn btn-green" onClick={save}>Save changes</button>
      </div>
    </div>
  );
}

export default function Dashboard({ profile: initialProfile, onLogout, onProfileUpdate }) {
  const [profile, setProfile]   = useState(initialProfile);
  const [tab, setTab]           = useState("log");
  const [burned, setBurned]     = useState(getTodayBurned);
  const [consumed, setConsumed] = useState(getTodayConsumed);
  const [showSettings, setShowSettings] = useState(false);
  const goal = GOALS[profile.goal] || GOALS.maintain;

  function saveGoal(newGoal) {
    const updated = { ...profile, goal: newGoal };
    setProfile(updated);
    onProfileUpdate(updated);
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", minHeight: "100svh" }}>
      {showSettings && (
        <SettingsModal
          profile={profile}
          onSave={saveGoal}
          onClose={() => setShowSettings(false)}
        />
      )}

      {/* header */}
      <header style={{
        background: "var(--surface)", borderBottom: "1px solid var(--border)",
        padding: "0 20px", display: "flex", alignItems: "center",
        justifyContent: "space-between", gap: 12, flexWrap: "wrap",
      }}>
        <div style={{ display: "flex", alignItems: "center", gap: 10, padding: "12px 0" }}>
          <span style={{ fontSize: 22 }}>🏋️</span>
          <span style={{ fontWeight: 800, fontSize: 17, color: "var(--text-h)" }}>FitTrack</span>
        </div>

        <div className="tabs" style={{ border: "none", flex: 1, justifyContent: "center" }}>
          {TABS.map(t => (
            <button key={t.id} className={`tab-btn${tab === t.id ? " active" : ""}`} onClick={() => setTab(t.id)}>
              {t.emoji} {t.label}
            </button>
          ))}
        </div>

        <div style={{ display: "flex", alignItems: "center", gap: 10, padding: "12px 0" }}>
          <button
            className="btn btn-ghost btn-sm"
            onClick={() => setShowSettings(true)}
            style={{ fontSize: 13 }}
          >
            {profile.name} · <span style={{ color: "var(--green)" }}>{goal.label}</span> ⚙️
          </button>
          <button className="btn btn-ghost btn-sm" onClick={onLogout}>Log out</button>
        </div>
      </header>

      <main style={{ flex: 1 }}>
        <div className="page-wrap">
          {tab === "log" && (
            <>
              <CalorieSummary burned={burned} consumed={consumed} />
              <WorkoutLog onCaloriesChange={setBurned} />
              <FoodLog profile={profile} onTotalChange={setConsumed} />
            </>
          )}
          {tab === "history"   && <WorkoutHistory />}
          {tab === "nutrition" && <Nutrition profile={profile} />}
        </div>
      </main>
    </div>
  );
}
