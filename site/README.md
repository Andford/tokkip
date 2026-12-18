# tokkip.loperstack.com

The family's site, on Andy's Hostinger hosting (static HTML + a little PHP).

- `src/*.html` — the pages; `python3 build.py` writes them to `public/` with Tokkip's shapes and the Material Symbols icons inlined.
- `public/` — what goes to the hosting's `public_html`: `styles.css`, `site.js` (downloads, news, reveal), `tokkip.js` (Tokkip alive in the hero and the season and family canvases; a bundle of `windows/src/tokkip`), `img/`, `api/`.
- `public/api/versiones.php` — each app's latest release, asked to GitHub by the server and cached 10 minutes in `api/cache/` (the visitor's browser never calls GitHub). `api/descargar.php` behind `/descargar/<app>[/reloj|caratula]`: a link that always gives the latest file.
- Fonts (`fonts/`) and the older images (`img/isla-*`, `icon-180.png`, `og.png`, `favicon.png`) live only on the hosting: uploading `public/` never deletes them.

Releases come from CI (`.github/scripts/release.sh`): when an app's version has no tag yet on main, its release `<app>-v<version>` is published. The apps' updaters read the same releases.
