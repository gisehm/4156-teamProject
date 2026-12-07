import { useState } from "react";
import Onboard from "./components/Onboard";
import Dashboard from "./components/Dashboard";
import "./App.css";

export default function App() {
  const [profile, setProfile] = useState(() => {
    try { return JSON.parse(localStorage.getItem("fittrack_profile")) || null; }
    catch { return null; }
  });

  function onOnboard(p) {
    localStorage.setItem("fittrack_profile", JSON.stringify(p));
    setProfile(p);
  }

  function onProfileUpdate(p) {
    localStorage.setItem("fittrack_profile", JSON.stringify(p));
    setProfile(p);
  }

  function onLogout() {
    localStorage.removeItem("fittrack_profile");
    setProfile(null);
  }

  return (
    <div className="app">
      {profile
        ? <Dashboard profile={profile} onLogout={onLogout} onProfileUpdate={onProfileUpdate} />
        : <Onboard onOnboard={onOnboard} />}
    </div>
  );
}
