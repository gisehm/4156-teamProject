import { useState } from "react";
import FindMeal from "./FindMeal";
import Library from "./Library";
import Plans from "./Plans";

const SUB_TABS = [
  { id: "find",    label: "Find Meal" },
  { id: "library", label: "Saved Meals" },
  { id: "plans",   label: "Meal Plans" },
];

export default function Nutrition({ profile }) {
  const [tab, setTab] = useState("find");

  return (
    <div className="stack">
      <div className="info-box">
        Meal suggestions are powered by the Meal Planning Service — an external API.
        Your workout goal (<strong>{profile.goal}</strong>) is used to filter recipes.
      </div>

      <div className="tabs" style={{ background: "var(--surface)", borderRadius: "10px 10px 0 0", border: "1px solid var(--border)", borderBottom: "none" }}>
        {SUB_TABS.map(t => (
          <button key={t.id} className={`tab-btn${tab === t.id ? " active" : ""}`} onClick={() => setTab(t.id)}>
            {t.label}
          </button>
        ))}
      </div>

      <div style={{ marginTop: -12 }}>
        {tab === "find"    && <FindMeal creds={profile} defaultGoal={profile.goal} />}
        {tab === "library" && <Library  creds={profile} />}
        {tab === "plans"   && <Plans    creds={profile} defaultGoal={profile.goal} />}
      </div>
    </div>
  );
}
