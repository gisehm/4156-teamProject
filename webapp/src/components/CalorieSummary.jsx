export default function CalorieSummary({ burned, consumed }) {
  const net = consumed - burned;         // positive = surplus, negative = deficit
  const hasData = burned > 0 || consumed > 0;

  const netLabel = net === 0 ? "Even"
    : net > 0 ? `+${net} surplus`
    : `${net} deficit`;

  const netColor = net < 0 ? "var(--green)"
    : net === 0 ? "var(--text-dim)"
    : "var(--yellow)";

  const pctBurned   = hasData ? Math.min(100, Math.round((burned   / Math.max(burned, consumed)) * 100)) : 0;
  const pctConsumed = hasData ? Math.min(100, Math.round((consumed / Math.max(burned, consumed)) * 100)) : 0;

  return (
    <div className="card" style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <p className="section-title" style={{ margin: 0 }}>Today's calorie balance</p>

      <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr 1fr", gap: 12, textAlign: "center" }}>
        <div>
          <div style={{ fontSize: 26, fontWeight: 800, color: "var(--text-h)" }}>{burned}</div>
          <div style={{ fontSize: 12, color: "var(--text-dim)", marginTop: 2 }}>🔥 Burned</div>
        </div>
        <div>
          <div style={{ fontSize: 26, fontWeight: 800, color: netColor }}>{netLabel}</div>
          <div style={{ fontSize: 12, color: "var(--text-dim)", marginTop: 2 }}>Net balance</div>
        </div>
        <div>
          <div style={{ fontSize: 26, fontWeight: 800, color: "var(--text-h)" }}>{consumed}</div>
          <div style={{ fontSize: 12, color: "var(--text-dim)", marginTop: 2 }}>🍽️ Consumed</div>
        </div>
      </div>

      {/* progress bars */}
      {hasData && (
        <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
          <Bar label="Burned"   value={burned}   pct={pctBurned}   color="var(--green)" />
          <Bar label="Consumed" value={consumed} pct={pctConsumed} color="var(--yellow)" />
        </div>
      )}

      {!hasData && (
        <p style={{ fontSize: 13, color: "var(--text-dim)", textAlign: "center" }}>
          Log a workout and add meals below to see your balance.
        </p>
      )}
    </div>
  );
}

function Bar({ label, value, pct, color }) {
  return (
    <div>
      <div style={{ display: "flex", justifyContent: "space-between", fontSize: 12, color: "var(--text-dim)", marginBottom: 4 }}>
        <span>{label}</span><span>{value} kcal</span>
      </div>
      <div style={{ background: "var(--surface2)", borderRadius: 4, height: 8, overflow: "hidden" }}>
        <div style={{ width: `${pct}%`, height: "100%", background: color, borderRadius: 4, transition: "width .4s" }} />
      </div>
    </div>
  );
}
