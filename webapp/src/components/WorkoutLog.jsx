import { useState } from "react";
import { today, loadWorkouts, saveWorkouts, estimateCaloriesBurned } from "../utils";

const STRENGTH_EXERCISES = [
  "Bench Press", "Squat", "Deadlift", "Pull-up", "Overhead Press",
  "Barbell Row", "Dumbbell Curl", "Tricep Pushdown", "Leg Press", "Lunge",
  "Hip Thrust", "Cable Fly", "Lat Pulldown", "Face Pull", "Plank",
];

function ExerciseRow({ ex, onRemove }) {
  const isCardio = ex.type === "cardio";
  return (
    <div className="exercise-row" style={{ gridTemplateColumns: isCardio ? "1fr 80px 90px auto" : "1fr 60px 60px 80px auto" }}>
      <span className="ex-name">
        {isCardio && <span style={{ marginRight: 6 }}>{ex.cardioType === "running" ? "🏃" : "🚶"}</span>}
        {ex.name}
      </span>
      {isCardio ? (
        <>
          <div className="ex-stat">{ex.durationMins}<span>min</span></div>
          <div className="ex-stat">{ex.distanceMiles ? `${ex.distanceMiles} mi` : "—"}<span>distance</span></div>
        </>
      ) : (
        <>
          <div className="ex-stat">{ex.sets}<span>sets</span></div>
          <div className="ex-stat">{ex.reps}<span>reps</span></div>
          <div className="ex-stat">{ex.weight ? `${ex.weight} lb` : "BW"}<span>weight</span></div>
        </>
      )}
      <button className="btn btn-danger btn-sm" onClick={onRemove}>✕</button>
    </div>
  );
}

function AddExerciseForm({ onAdd }) {
  const [exType, setExType] = useState("strength");

  // strength fields
  const [name, setName]     = useState("");
  const [custom, setCustom] = useState("");
  const [sets, setSets]     = useState("3");
  const [reps, setReps]     = useState("10");
  const [weight, setWeight] = useState("");

  // cardio fields
  const [cardioType, setCardioType]       = useState("running");
  const [duration, setDuration]           = useState("");
  const [distance, setDistance]           = useState("");

  function reset() {
    setName(""); setCustom(""); setSets("3"); setReps("10"); setWeight("");
    setDuration(""); setDistance("");
  }

  function submit(e) {
    e.preventDefault();
    if (exType === "cardio") {
      if (!duration) return;
      onAdd({
        type: "cardio",
        cardioType,
        name: cardioType === "running" ? "Running" : "Walking",
        durationMins: parseInt(duration),
        distanceMiles: distance ? parseFloat(distance) : null,
      });
    } else {
      const exName = name === "__custom__" ? custom.trim() : name;
      if (!exName || !sets || !reps) return;
      onAdd({
        type: "strength",
        name: exName,
        sets: parseInt(sets),
        reps: parseInt(reps),
        weight: weight ? parseFloat(weight) : null,
      });
    }
    reset();
  }

  return (
    <form onSubmit={submit} style={{ background: "var(--surface2)", borderRadius: 10, padding: 16, border: "1px solid var(--border)", display: "flex", flexDirection: "column", gap: 14 }}>
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
        <p className="section-title" style={{ margin: 0 }}>Add exercise</p>
        <div style={{ display: "flex", gap: 6 }}>
          {[["strength", "🏋️ Strength"], ["cardio", "🏃 Cardio"]].map(([val, label]) => (
            <button
              key={val} type="button"
              className={`btn btn-sm ${exType === val ? "btn-green" : "btn-ghost"}`}
              onClick={() => setExType(val)}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {exType === "strength" ? (
        <div className="row">
          <div className="field" style={{ flex: 2 }}>
            <label htmlFor="ex-name">Exercise</label>
            <select id="ex-name" value={name} onChange={e => setName(e.target.value)} required>
              <option value="">Select…</option>
              {STRENGTH_EXERCISES.map(p => <option key={p} value={p}>{p}</option>)}
              <option value="__custom__">Custom…</option>
            </select>
          </div>
          {name === "__custom__" && (
            <div className="field" style={{ flex: 2 }}>
              <label htmlFor="ex-custom-name">Name</label>
              <input id="ex-custom-name" value={custom} onChange={e => setCustom(e.target.value)} placeholder="Exercise name" required />
            </div>
          )}
          <div className="field" style={{ width: 70 }}>
            <label htmlFor="ex-sets">Sets</label>
            <input id="ex-sets" type="number" min="1" max="20" value={sets} onChange={e => setSets(e.target.value)} required />
          </div>
          <div className="field" style={{ width: 70 }}>
            <label htmlFor="ex-reps">Reps</label>
            <input id="ex-reps" type="number" min="1" max="100" value={reps} onChange={e => setReps(e.target.value)} required />
          </div>
          <div className="field" style={{ width: 90 }}>
            <label htmlFor="ex-weight">Weight (lb)</label>
            <input id="ex-weight" type="number" min="0" step="2.5" value={weight} onChange={e => setWeight(e.target.value)} placeholder="BW" />
          </div>
        </div>
      ) : (
        <div className="row">
          <div className="field" style={{ flex: 1 }}>
            <label>Type</label>
            <select value={cardioType} onChange={e => setCardioType(e.target.value)}>
              <option value="running">🏃 Running</option>
              <option value="walking">🚶 Walking</option>
            </select>
          </div>
          <div className="field" style={{ width: 110 }}>
            <label htmlFor="ex-duration">Duration (min)</label>
            <input id="ex-duration" type="number" min="1" max="600" value={duration} onChange={e => setDuration(e.target.value)} placeholder="30" required />
          </div>
          <div className="field" style={{ width: 110 }}>
            <label htmlFor="ex-distance">Distance (mi)</label>
            <input id="ex-distance" type="number" min="0" step="0.1" value={distance} onChange={e => setDistance(e.target.value)} placeholder="optional" />
          </div>
          {duration && (
            <div style={{ alignSelf: "flex-end", paddingBottom: 10, fontSize: 13, color: "var(--green)", whiteSpace: "nowrap" }}>
              ~{cardioType === "running" ? 10 : 4} kcal/min
            </div>
          )}
        </div>
      )}

      <div style={{ display: "flex", justifyContent: "flex-end" }}>
        <button type="submit" className="btn btn-blue btn-sm">Add</button>
      </div>
    </form>
  );
}

export default function WorkoutLog({ onCaloriesChange }) {
  const todayStr = today();
  const [workouts, setWorkouts]   = useState(loadWorkouts);
  const [exercises, setExercises] = useState(() => {
    return loadWorkouts().find(w => w.date === todayStr)?.exercises || [];
  });
  const [notes, setNotes] = useState(() => {
    return loadWorkouts().find(w => w.date === todayStr)?.notes || "";
  });
  const [saved, setSaved] = useState(false);

  const estimated   = estimateCaloriesBurned(exercises);
  const totalSets   = exercises.filter(e => e.type !== "cardio").reduce((s, e) => s + e.sets, 0);
  const totalVolume = exercises.filter(e => e.type !== "cardio").reduce((v, e) => v + (e.weight ? e.sets * e.reps * e.weight : 0), 0);
  const cardioMins  = exercises.filter(e => e.type === "cardio").reduce((s, e) => s + e.durationMins, 0);

  function addExercise(ex) {
    const next = [...exercises, ex];
    setExercises(next);
    onCaloriesChange(estimateCaloriesBurned(next));
    setSaved(false);
  }

  function removeExercise(i) {
    const next = exercises.filter((_, idx) => idx !== i);
    setExercises(next);
    onCaloriesChange(estimateCaloriesBurned(next));
  }

  function saveSession() {
    if (exercises.length === 0) return;
    const updated = workouts.filter(w => w.date !== todayStr);
    const session = {
      id: Date.now().toString(),
      date: todayStr,
      exercises,
      notes,
      caloriesBurned: estimateCaloriesBurned(exercises),
    };
    const next = [session, ...updated];
    saveWorkouts(next);
    setWorkouts(next);
    setSaved(true);
  }

  return (
    <div className="stack">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8 }}>
        <div>
          <h2 style={{ fontSize: 20, fontWeight: 800 }}>Today's workout</h2>
          <p style={{ fontSize: 13, color: "var(--text-dim)", marginTop: 2 }}>
            {new Date().toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric" })}
          </p>
        </div>
        {exercises.length > 0 && (
          <div style={{ display: "flex", gap: 14, fontSize: 13, color: "var(--text-dim)", flexWrap: "wrap" }}>
            {totalSets   > 0 && <span><strong style={{ color: "var(--text-h)" }}>{totalSets}</strong> sets</span>}
            {totalVolume > 0 && <span><strong style={{ color: "var(--text-h)" }}>{totalVolume.toLocaleString()}</strong> lb</span>}
            {cardioMins  > 0 && <span><strong style={{ color: "var(--text-h)" }}>{cardioMins}</strong> cardio min</span>}
            <span><strong style={{ color: "var(--green)" }}>~{estimated}</strong> kcal est.</span>
          </div>
        )}
      </div>

      {exercises.length > 0 ? (
        <div className="stack">
          {exercises.map((ex, i) => (
            <ExerciseRow key={i} ex={ex} onRemove={() => removeExercise(i)} />
          ))}
        </div>
      ) : (
        <div className="card empty-state">No exercises yet — add one below.</div>
      )}

      <AddExerciseForm onAdd={addExercise} />

      <div className="card stack">
        <div className="field">
          <label>Session notes (optional)</label>
          <textarea value={notes} onChange={e => setNotes(e.target.value)} placeholder="How did it go? PRs hit? Notes for next time…" />
        </div>
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end", alignItems: "center" }}>
          {saved && <span style={{ color: "var(--green)", fontSize: 14 }}>Session saved ✓</span>}
          <button className="btn btn-green" onClick={saveSession} disabled={exercises.length === 0}>
            Save session
          </button>
        </div>
      </div>
    </div>
  );
}
