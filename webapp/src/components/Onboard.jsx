import { useState } from "react";
import { api, GOALS } from "../api";
import { hashPassword, saveAccount, accountExists, verifyLogin } from "../utils";

function GoalPicker({ goal, setGoal }) {
  return (
    <div>
      <p className="section-title" style={{ marginBottom: 8 }}>Fitness goal</p>
      <div className="goal-grid">
        {Object.entries(GOALS).map(([key, g]) => (
          <button
            type="button"
            key={key}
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
  );
}

function RegisterForm({ onOnboard }) {
  const [username, setUsername]   = useState("");
  const [password, setPassword]   = useState("");
  const [confirm, setConfirm]     = useState("");
  const [goal, setGoal]           = useState("maintain");
  const [loading, setLoading]     = useState(false);
  const [error, setError]         = useState(null);

  async function handleSubmit(e) {
    e.preventDefault();
    setError(null);

    if (password !== confirm) {
      setError("Passwords don't match.");
      return;
    }
    if (password.length < 6) {
      setError("Password must be at least 6 characters.");
      return;
    }
    if (accountExists(username)) {
      setError("That username is already taken — sign in instead.");
      return;
    }

    setLoading(true);
    try {
      const result = await api.register(username.trim());
      const passwordHash = await hashPassword(password);
      saveAccount(username, {
        passwordHash,
        clientId: result.client_id,
        apiKey: result.api_key,
        goal,
      });
      onOnboard({ name: result.name, clientId: result.client_id, apiKey: result.api_key, goal });
    } catch (err) {
      if (err.status === 409) {
        setError("That username is already registered on the service. Try a different name.");
      } else {
        setError(err.message || "Could not create account — check your connection.");
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div className="field">
        <label htmlFor="reg-user">Username</label>
        <input
          id="reg-user"
          type="text"
          placeholder="e.g. alex"
          value={username}
          onChange={e => setUsername(e.target.value)}
          required
          autoFocus
          autoComplete="username"
        />
      </div>

      <div className="field">
        <label htmlFor="reg-pw">Password</label>
        <input
          id="reg-pw"
          type="password"
          placeholder="At least 6 characters"
          value={password}
          onChange={e => setPassword(e.target.value)}
          required
          autoComplete="new-password"
        />
      </div>

      <div className="field">
        <label htmlFor="reg-pw2">Confirm password</label>
        <input
          id="reg-pw2"
          type="password"
          placeholder="Repeat your password"
          value={confirm}
          onChange={e => setConfirm(e.target.value)}
          required
          autoComplete="new-password"
        />
      </div>

      <GoalPicker goal={goal} setGoal={setGoal} />

      {error && <div className="error-box">{error}</div>}

      <button
        type="submit"
        className="btn btn-green"
        disabled={loading || !username.trim() || !password || !confirm}
      >
        {loading ? "Creating account…" : "Create account"}
      </button>
    </form>
  );
}

function LoginForm({ onOnboard }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading]   = useState(false);
  const [error, setError]       = useState(null);

  async function handleSubmit(e) {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const profile = await verifyLogin(username, password);
      if (!profile) {
        setError("Incorrect username or password.");
        return;
      }
      onOnboard(profile);
    } catch {
      setError("Something went wrong — please try again.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div className="field">
        <label htmlFor="login-user">Username</label>
        <input
          id="login-user"
          type="text"
          placeholder="Your username"
          value={username}
          onChange={e => setUsername(e.target.value)}
          required
          autoFocus
          autoComplete="username"
        />
      </div>

      <div className="field">
        <label htmlFor="login-pw">Password</label>
        <input
          id="login-pw"
          type="password"
          placeholder="Your password"
          value={password}
          onChange={e => setPassword(e.target.value)}
          required
          autoComplete="current-password"
        />
      </div>

      {error && <div className="error-box">{error}</div>}

      <button
        type="submit"
        className="btn btn-green"
        disabled={loading || !username.trim() || !password}
      >
        {loading ? "Signing in…" : "Sign in"}
      </button>
    </form>
  );
}

export default function Onboard({ onOnboard }) {
  const [tab, setTab] = useState("login");

  return (
    <div style={{ minHeight: "100svh", display: "flex", alignItems: "center", justifyContent: "center", padding: 16 }}>
      <div className="card" style={{ width: "100%", maxWidth: 440, display: "flex", flexDirection: "column", gap: 24 }}>

        <div style={{ textAlign: "center" }}>
          <div style={{ fontSize: 48, marginBottom: 8 }}>🏋️</div>
          <h1 style={{ fontSize: 24, fontWeight: 800, marginBottom: 6 }}>FitTrack</h1>
          <p style={{ color: "var(--text-dim)", fontSize: 14 }}>Log your workouts. Fuel them right.</p>
        </div>

        <div className="tabs" style={{ marginBottom: -8 }}>
          <button className={`tab-btn${tab === "login" ? " active" : ""}`} onClick={() => setTab("login")}>
            Sign in
          </button>
          <button className={`tab-btn${tab === "register" ? " active" : ""}`} onClick={() => setTab("register")}>
            Create account
          </button>
        </div>

        {tab === "login"
          ? <LoginForm onOnboard={onOnboard} />
          : <RegisterForm onOnboard={onOnboard} />}
      </div>
    </div>
  );
}
