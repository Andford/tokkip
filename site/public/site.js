// tokkip.loperstack.com: the download buttons always point to each app's latest
// release, the news list shows what changed, and sections rise in as you scroll.
// The versions come from api/versiones.php (this same site, which asks GitHub
// and keeps the answer 10 minutes): the visitor's browser talks to nobody else.
(() => {
  const NAMES = {
    tokkip: "Tokkip",
    pc: "Tokkip PC",
    notas: "Tokkip Notas para Android",
    "notas-pc": "Tokkip Notas para Windows",
    fit: "Tokkip Fit",
    "healthy-pc": "Tokkip Healthy PC",
    health: "Tokkip Health",
  };
  const fecha = (iso) => new Date(iso).toLocaleDateString("es-MX", { day: "numeric", month: "long", year: "numeric" });
  const mb = (b) => (b / 1048576 >= 10 ? Math.round(b / 1048576) : (b / 1048576).toFixed(1)) + " MB";

  // Sections rise in, once, as they come into view.
  const quieto = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const items = document.querySelectorAll(".aparece");
  if (quieto || !("IntersectionObserver" in window)) items.forEach((el) => el.classList.add("visible"));
  else {
    const io = new IntersectionObserver((es) => {
      for (const e of es) if (e.isIntersecting) { e.target.classList.add("visible"); io.unobserve(e.target); }
    }, { rootMargin: "0px 0px -8% 0px" });
    items.forEach((el) => io.observe(el));
  }

  // Tabs inside the family cards (the island's tabs are tokkip.js's).
  for (const box of document.querySelectorAll(".app [data-tabs]")) {
    const tabs = [...box.querySelectorAll("[role=tab]")];
    for (const t of tabs) t.addEventListener("click", () => {
      for (const o of tabs) {
        const on = o === t;
        o.setAttribute("aria-selected", String(on));
        o.tabIndex = on ? 0 : -1;
        document.getElementById(o.getAttribute("aria-controls")).hidden = !on;
      }
    });
  }

  const lista = document.querySelector("[data-novedades]");
  fetch("api/versiones.php", { cache: "no-cache" })
    .then((r) => (r.ok ? r.json() : Promise.reject(r.status)))
    .then(({ apps }) => {
      // Download buttons and versions.
      for (const row of document.querySelectorAll(".descargas [data-app]")) {
        const ids = row.dataset.app.split(" ");
        const versions = ids.map((id) => apps[id] && `${ids.length > 1 ? (id.endsWith("-pc") ? "Windows " : "Android ") : ""}${apps[id].version}`).filter(Boolean);
        const v = row.querySelector(".version");
        if (v && versions.length) v.textContent = `Versión ${versions.join(" · ")}, del ${fecha(apps[ids[0]]?.date ?? apps[ids[ids.length - 1]].date)}.`;
        for (const a of row.querySelectorAll("a[data-asset]")) {
          const app = apps[a.dataset.for || ids[0]];
          const asset = app?.assets.find((x) => new RegExp(a.dataset.asset).test(x.name));
          if (!asset) continue;
          a.href = asset.url;
          a.title = `${asset.name} · ${mb(asset.size)}`;
          a.setAttribute("download", "");
        }
      }
      // What's new: the latest release of each app, newest first.
      const rel = Object.entries(apps).sort((a, b) => b[1].date.localeCompare(a[1].date));
      if (!rel.length) throw new Error("sin releases");
      lista.replaceChildren(...rel.map(([id, r]) => {
        const li = document.createElement("li");
        li.className = "aparece visible";
        const cab = document.createElement("div");
        cab.className = "nov-cabeza";
        const b = document.createElement("b");
        b.textContent = NAMES[id] ?? id;
        const ver = document.createElement("span");
        ver.className = "chip";
        ver.textContent = r.version;
        const f = document.createElement("time");
        f.dateTime = r.date;
        f.textContent = fecha(r.date);
        cab.append(b, ver, f);
        const ul = document.createElement("ul");
        for (const line of r.notes.slice(0, 4)) {
          const n = document.createElement("li");
          n.textContent = line;
          ul.append(n);
        }
        const link = document.createElement("a");
        link.href = r.url;
        link.textContent = "Ver todo lo nuevo";
        li.append(cab, ul, link);
        return li;
      }));
    })
    .catch(() => {
      const li = document.createElement("li");
      li.className = "cargando";
      li.innerHTML = 'No pude traer las versiones ahorita. Están en <a href="https://github.com/Andford/tokkip/releases">GitHub</a>.';
      lista.replaceChildren(li);
    });
})();
