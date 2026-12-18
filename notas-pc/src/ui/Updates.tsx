// Tokkip Notas' own updates: GitHub releases notas-pc-v<version>, read by
// src-tauri/src/updater.rs. Settings shows the panel; once a day (if left on)
// the app asks by itself and the sidebar shows a dot on Ajustes.

import { useEffect, useState } from "preact/hooks";
import { Download, RefreshCw } from "lucide-preact";
import { isTauri } from "../data/backend";
import { SectionLabel } from "./kit";

export interface AppUpdate {
  version: string;
  notes: string[];
  date: string;
  page: string;
  url: string;
  name: string;
  size: number;
  sha256: string | null;
}

const KEY_ON = "tokkip.notas.updates";
const KEY_LAST = "tokkip.notas.updates.last";
const DAY = 20 * 3600_000;
const get = (k: string) => { try { return localStorage.getItem(k); } catch { return null; } };
const set = (k: string, v: string) => { try { localStorage.setItem(k, v); } catch { /* not kept */ } };

let found: AppUpdate | null = null;
const subs = new Set<(u: AppUpdate | null) => void>();
const publish = (u: AppUpdate | null) => { found = u; subs.forEach((s) => s(u)); };

export function useUpdate(): AppUpdate | null {
  const [u, setU] = useState(found);
  useEffect(() => { subs.add(setU); return () => void subs.delete(setU); }, []);
  return u;
}

async function check(): Promise<AppUpdate | null> {
  if (!isTauri()) return null;
  const { invoke } = await import("@tauri-apps/api/core");
  const u = await invoke<AppUpdate | null>("app_update_check");
  set(KEY_LAST, String(Date.now()));
  publish(u);
  return u;
}

/** On start: once a day, quietly. */
export function checkSometimes() {
  if (get(KEY_ON) === "0" || Date.now() - Number(get(KEY_LAST) ?? 0) < DAY) return;
  window.setTimeout(() => void check().catch(() => {}), 5000);
}

const why = (e: unknown) => {
  const s = String(e);
  if (s.includes("net")) return "No pude llegar a GitHub. ¿Hay internet?";
  if (s.includes("broken")) return "La descarga llegó incompleta, así que no la instalé. Inténtalo otra vez.";
  return s.slice(0, 120);
};

export function UpdatesPanel() {
  const u = useUpdate();
  const [on, setOn] = useState(get(KEY_ON) !== "0");
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState("");
  const [p, setP] = useState<number | null>(null);

  const look = async () => {
    setBusy(true);
    setMsg("");
    try {
      if (!(await check())) setMsg("Ya tienes la versión más nueva.");
    } catch (e) {
      setMsg(why(e));
    }
    setBusy(false);
  };
  const install = async () => {
    if (!u) return;
    setMsg("");
    setP(0);
    const { invoke } = await import("@tauri-apps/api/core");
    const { listen } = await import("@tauri-apps/api/event");
    const off = await listen<number>("update-progress", (e) => setP(e.payload));
    try {
      await invoke("app_update_install", { update: u });
    } catch (e) {
      setP(null);
      setMsg(why(e));
    } finally {
      off();
    }
  };

  return (
    <>
      <SectionLabel>Actualizaciones</SectionLabel>
      <div class="panel updates">
        <label class="setting-row">
          <span>
            <b>Avisarme cuando haya versión nueva</b>
            <small class="dim2">Tienes la versión {__APP_VERSION__}. Solo le pregunta a GitHub, una vez al día.</small>
          </span>
          <input type="checkbox" class="switch" checked={on} onChange={(e) => { const v = (e.target as HTMLInputElement).checked; setOn(v); set(KEY_ON, v ? "1" : "0"); }} />
        </label>
        {u ? (
          <div class="update-found">
            <b>La versión {u.version} está lista</b>
            {u.notes.length > 0 && <ul>{u.notes.slice(0, 5).map((n) => <li key={n}>{n}</li>)}</ul>}
            {p === null ? (
              <button class="btn primary" onClick={install}><Download size={16} /> Actualizar a la {u.version}</button>
            ) : (
              <div class="update-progress">
                <div class="update-bar"><span style={{ width: `${Math.round(p * 100)}%` }} /></div>
                <small class="dim2">{p >= 1 ? "Instalando… Tokkip Notas se va a cerrar y volver a abrir sola." : `Descargando ${Math.round(p * 100)}%…`}</small>
              </div>
            )}
          </div>
        ) : (
          <button class="btn small" disabled={busy || !isTauri()} onClick={look}>
            <RefreshCw size={14} class={busy ? "spin" : ""} /> {busy ? "Buscando…" : "Buscar actualizaciones"}
          </button>
        )}
        {msg && <p class="dim2 small">{msg}</p>}
      </div>
    </>
  );
}
