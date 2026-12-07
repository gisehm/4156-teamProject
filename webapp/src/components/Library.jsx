import { useState, useEffect } from "react";
import { api } from "../api";
import RecipeCard from "./RecipeCard";

export default function Library({ creds }) {
  const [recipes, setRecipes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [removing, setRemoving] = useState(null);

  useEffect(() => { load(); }, []);

  async function load() {
    setLoading(true); setError(null);
    try {
      setRecipes(await api.listLibrary(creds.clientId, creds.apiKey));
    } catch (err) {
      setError(err.message || "Could not load library");
    } finally {
      setLoading(false);
    }
  }

  async function remove(id) {
    setRemoving(id);
    try {
      await api.removeRecipe(creds.clientId, creds.apiKey, id);
      setRecipes(r => r.filter(x => (x.id || x.recipe_id) !== id));
    } catch (err) {
      setError(err.message || "Could not remove meal");
    } finally {
      setRemoving(null);
    }
  }

  if (loading) return <div className="spinner">Loading your library…</div>;

  return (
    <div className="stack">
      {error && <div className="error-box">{error}</div>}
      {recipes.length === 0
        ? <div className="card" style={{ textAlign: "center", color: "var(--text-dim)", padding: 40 }}>
            Your library is empty. Find a meal and save it!
          </div>
        : recipes.map(r => {
            const id = r.id || r.recipe_id;
            return (
              <RecipeCard
                key={id}
                recipe={r}
                action={
                  <button
                    className="btn btn-danger"
                    onClick={() => remove(id)}
                    disabled={removing === id}
                    style={{ whiteSpace: "nowrap" }}
                  >
                    {removing === id ? "Removing…" : "Remove"}
                  </button>
                }
              />
            );
          })
      }
    </div>
  );
}
