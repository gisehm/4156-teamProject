import { useState } from "react";
import { loadWorkouts, saveWorkouts, today } from "../utils";

function deleteWorkout(id) {
  const list = loadWorkouts().filter(w => w.id !== id);
  saveWorkouts(list);
  return list;
}

function weekStart() {
  const d = new Date();
  d.setDate(d.getDate() - d.getDay());
  return d.toISOString().slice(0, 10);
}

function StatCard({ value, label }) {
  return (
    <div style={{ flex: 1, background: "var(--surface2)", border: "1px solid var(--border)", borderRadius: 10, padding: "14px 16px", textAlign: "center" }}>
      <div style={{ fontSize: 22, fontWeight: 800, color: "var(--text-h)" }}>{value}</div>
      <div style={{ fontSize: 11, color: "var(--text-dim)", textTransform: "uppercase", letterSpacing: ".05em", marginTop: 2 }}>{label}</div>
    </div>
  );
}

export default function WorkoutHistory() {
  const [workouts, setWorkouts] = useState(loadWorkouts);

  function remove(id) {
    setWorkouts(deleteWorkout(id));
  }

  if (workouts.length === 0) {
    return <div className="card empty-state">No workout history yet. Log your first session!</div>;
  }

  const ws = weekStart();
  const thisWeek   = workouts.filter(w => w.date >= ws);
  const totalKcal  = workouts.reduce((s, w) => s + (w.caloriesBurned || 0), 0);
  const weekKcal   = thisWeek.reduce((s, w) => s + (w.caloriesBurned || 0), 0);
  const totalVol   = workouts.reduce((s, w) =>
    s + w.exercises.filter(e => e.type !== "cardio").reduce((v, e) => v + (e.weight ? e.sets * e.reps * e.weight : 0), 0), 0);

  return (
    <div className="stack">
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
        <StatCard value={workouts.length} label="Total sessions" />
        <StatCard value={thisWeek.length} label="This week" />
        <StatCard value={`${totalKcal.toLocaleString()} kcal`} label="Total burned" />
        <StatCard value={`${weekKcal} kcal`} label="Burned this week" />
        {totalVol > 0 && <StatCard value={`${(totalVol / 1000).toFixed(1)}k lb`} label="Total volume" />}
      </div>

      <p style={{ fontSize: 13, color: "var(--text-dim)" }}>
        {workouts.length} session{workouts.length !== 1 ? "s" : ""} logged
      </p>
      {workouts.map(w => {
        const totalSets = w.exercises.reduce((s, e) => s + e.sets, 0);
        const totalVol  = w.exercises.reduce((v, e) => v + (e.weight ? e.sets * e.reps * e.weight : 0), 0);
        const date = new Date(w.date + "T12:00:00");
        return (
          <div key={w.id} className="session-card">
            <div className="session-header">
              <div>
                <span className="session-date">
                  {date.toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" })}
                </span>
                <span className="session-meta" style={{ marginLeft: 12 }}>
                  {w.exercises.length} exercises · {totalSets} sets
                  {totalVol > 0 ? ` · ${totalVol.toLocaleString()} lb` : ""}
                  {w.caloriesBurned ? ` · ~${w.caloriesBurned} kcal burned` : ""}
                </span>
              </div>
              <button className="btn btn-danger btn-sm" onClick={() => remove(w.id)}>Delete</button>
            </div>

            <div className="stack" style={{ gap: 6 }}>
              {w.exercises.map((ex, i) => (
                <div key={i} style={{ display: "flex", justifyContent: "space-between", fontSize: 13, color: "var(--text-dim)", padding: "4px 0", borderBottom: "1px solid var(--border)" }}>
                  <span style={{ color: "var(--text-h)", fontWeight: 500 }}>{ex.name}</span>
                  <span>
                    {ex.type === "cardio"
                      ? `${ex.durationMins} min${ex.distanceMiles ? ` · ${ex.distanceMiles} mi` : ""}`
                      : `${ex.sets}×${ex.reps}${ex.weight ? ` @ ${ex.weight} lb` : ""}`}
                  </span>
                </div>
              ))}
            </div>

            {w.notes && (
              <p style={{ marginTop: 10, fontSize: 13, color: "var(--text-dim)", fontStyle: "italic" }}>
                "{w.notes}"
              </p>
            )}
          </div>
        );
      })}
    </div>
  );
}
