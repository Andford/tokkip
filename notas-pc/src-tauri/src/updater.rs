// The app's own updates, from its GitHub releases (the CI publishes one per new
// version, tagged <prefix><version>; tokkip.loperstack.com reads the same).
// Asking only sends GitHub the request for the list of versions. The installer
// is downloaded when the person says so, checked (its size and, when GitHub
// gives it, its SHA-256) and run silently over the installed app, which then
// opens again. Same module in Healthy PC (Andford/tokkiphealth, with ureq),
// Tokkip PC and Tokkip Notas: copy it when it changes.

use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::time::Duration;

pub const REPO: &str = "Andford/tokkip";
pub const PREFIX: &str = "notas-pc-v";
const USER_AGENT: &str = concat!("TokkipNotas/", env!("CARGO_PKG_VERSION"));
/// The asset that installs this app.
const ASSET: &str = "-setup.exe";

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Update {
    pub version: String,
    pub notes: Vec<String>,
    pub date: String,
    pub page: String,
    pub url: String,
    pub name: String,
    pub size: u64,
    pub sha256: Option<String>,
}

#[derive(Deserialize)]
struct Release {
    tag_name: String,
    #[serde(default)]
    draft: bool,
    #[serde(default)]
    prerelease: bool,
    #[serde(default)]
    body: Option<String>,
    #[serde(default)]
    published_at: Option<String>,
    html_url: String,
    assets: Vec<Asset>,
}

#[derive(Deserialize)]
struct Asset {
    name: String,
    browser_download_url: String,
    size: u64,
    #[serde(default)]
    digest: Option<String>,
}

/// "1.4.10" > "1.4.9"; anything after the numbers (-rc1) is ignored.
pub fn newer(a: &str, b: &str) -> bool {
    let nums = |v: &str| -> Vec<u64> {
        v.split(|c: char| !c.is_ascii_digit() && c != '.').next().unwrap_or("").split('.').map(|n| n.parse().unwrap_or(0)).collect()
    };
    let (x, y) = (nums(a), nums(b));
    for i in 0..x.len().max(y.len()) {
        let (p, q) = (x.get(i).copied().unwrap_or(0), y.get(i).copied().unwrap_or(0));
        if p != q {
            return p > q;
        }
    }
    false
}

/// "- fix(ui): tokkip se ve…" → "Tokkip se ve…"
pub fn note(line: &str) -> Option<String> {
    let mut s = line.trim().trim_start_matches(['-', '*']).trim();
    if let Some(i) = s.find(": ") {
        let head = &s[..i];
        if !head.is_empty() && head.len() < 30 && head.chars().all(|c| c.is_ascii_alphanumeric() || "()-!_".contains(c)) {
            s = &s[i + 2..];
        }
    }
    let mut c = s.chars();
    c.next().map(|f| f.to_uppercase().chain(c).collect())
}

/// The newest release for `prefix` that's newer than `current`, from GitHub's JSON.
pub fn pick(json: &str, prefix: &str, current: &str) -> Result<Option<Update>, String> {
    let list: Vec<Release> = serde_json::from_str(json).map_err(|e| e.to_string())?;
    let mut best: Option<Update> = None;
    for r in list {
        if r.draft || r.prerelease || !r.tag_name.starts_with(prefix) {
            continue;
        }
        let version = r.tag_name[prefix.len()..].to_string();
        if !newer(&version, current) || best.as_ref().is_some_and(|b| !newer(&version, &b.version)) {
            continue;
        }
        let Some(a) = r.assets.iter().find(|a| a.name.ends_with(ASSET)) else { continue };
        best = Some(Update {
            notes: r.body.unwrap_or_default().lines().filter_map(note).take(12).collect(),
            date: r.published_at.unwrap_or_default(),
            page: r.html_url,
            url: a.browser_download_url.clone(),
            name: a.name.clone(),
            size: a.size,
            sha256: a.digest.as_deref().and_then(|d| d.strip_prefix("sha256:")).map(|h| h.to_ascii_lowercase()),
            version,
        });
    }
    Ok(best)
}

fn client() -> Result<reqwest::blocking::Client, String> {
    reqwest::blocking::Client::builder()
        .connect_timeout(Duration::from_secs(15))
        .timeout(Duration::from_secs(600))
        .user_agent(USER_AGENT)
        .build()
        .map_err(|e| e.to_string())
}

/// Asks GitHub whether there's a version newer than this one.
pub fn check() -> Result<Option<Update>, String> {
    let body = client()?
        .get(format!("https://api.github.com/repos/{REPO}/releases?per_page=40"))
        .header("Accept", "application/vnd.github+json")
        .send()
        .and_then(|r| r.error_for_status())
        .map_err(|e| format!("net:{e}"))?
        .text()
        .map_err(|e| format!("net:{e}"))?;
    pick(&body, PREFIX, env!("CARGO_PKG_VERSION"))
}

/// Downloads the installer into `dir`, telling `progress` (0..1) as it goes,
/// and checks it arrived whole. Only GitHub's own download hosts.
pub fn download(u: &Update, dir: &Path, progress: impl Fn(f64)) -> Result<PathBuf, String> {
    if !u.url.starts_with("https://github.com/") {
        return Err("url".into());
    }
    if !u.name.chars().all(|c| c.is_ascii_alphanumeric() || "-._".contains(c)) {
        return Err("name".into());
    }
    std::fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    let path = dir.join(&u.name);
    let mut reader = client()?.get(&u.url).send().and_then(|r| r.error_for_status()).map_err(|e| format!("net:{e}"))?;
    let mut file = std::fs::File::create(&path).map_err(|e| e.to_string())?;
    let mut hash = Sha256::new();
    let mut got = 0u64;
    let mut buf = vec![0u8; 64 * 1024];
    loop {
        let n = reader.read(&mut buf).map_err(|e| format!("net:{e}"))?;
        if n == 0 {
            break;
        }
        file.write_all(&buf[..n]).map_err(|e| e.to_string())?;
        hash.update(&buf[..n]);
        got += n as u64;
        if u.size > 0 {
            progress(got as f64 / u.size as f64);
        }
    }
    file.flush().map_err(|e| e.to_string())?;
    drop(file);
    let sum = format!("{:x}", hash.finalize());
    if got != u.size || u.sha256.as_ref().is_some_and(|h| *h != sum) {
        let _ = std::fs::remove_file(&path);
        return Err("broken".into());
    }
    Ok(path)
}

/// Runs the installer silently over this app and opens it again when it's done.
/// The caller quits right after, so the files aren't in use.
pub fn install(installer: &Path) -> Result<(), String> {
    let exe = std::env::current_exe().map_err(|e| e.to_string())?;
    let q = |p: &Path| p.display().to_string().replace('\'', "''");
    let script = format!(
        "Start-Sleep -Seconds 2; Start-Process -FilePath '{}' -ArgumentList '/S' -Wait; Start-Process -FilePath '{}'",
        q(installer),
        q(&exe)
    );
    let mut cmd = std::process::Command::new("powershell.exe");
    cmd.args(["-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", &script]);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(0x0800_0000 | 0x0000_0008); // no window, detached
    }
    cmd.spawn().map(|_| ()).map_err(|e| e.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn compares_versions() {
        assert!(newer("1.4.10", "1.4.9"));
        assert!(newer("1.5.0", "1.4.12"));
        assert!(newer("2.0", "1.9.9"));
        assert!(!newer("1.4.1", "1.4.1"));
        assert!(!newer("1.4.0", "1.4.1"));
        assert!(!newer("1.4.1-rc1", "1.4.1"));
    }

    #[test]
    fn cleans_notes() {
        assert_eq!(note("- fix(ui): tokkip se ve completo").as_deref(), Some("Tokkip se ve completo"));
        assert_eq!(note("- feat!: algo nuevo").as_deref(), Some("Algo nuevo"));
        assert_eq!(note("- Mejoras: varias cosas y más").as_deref(), Some("Varias cosas y más"));
        assert_eq!(note("   ").as_deref(), None);
    }

    const JSON: &str = r#"[
      {"tag_name":"android-v2.3.0","draft":false,"prerelease":false,"body":"","published_at":"2026-12-17","html_url":"h","assets":[{"name":"a.apk","browser_download_url":"https://github.com/x/a.apk","size":1}]},
      {"tag_name":"notas-pc-v1.4.2","draft":false,"prerelease":false,"body":"- fix: uno\n- feat(x): dos","published_at":"2026-12-18","html_url":"https://github.com/r/1.4.2","assets":[{"name":"TokkipNotas-Windows-1.4.2-setup.exe","browser_download_url":"https://github.com/x/s.exe","size":10,"digest":"sha256:ABCD"}]},
      {"tag_name":"notas-pc-v1.5.0","draft":true,"prerelease":false,"body":"","html_url":"h","assets":[]},
      {"tag_name":"notas-pc-v1.4.3","draft":false,"prerelease":false,"body":"","html_url":"h","assets":[]},
      {"tag_name":"notas-pc-v1.4.1","draft":false,"prerelease":false,"body":"","html_url":"h","assets":[{"name":"TokkipNotas-Windows-1.4.1-setup.exe","browser_download_url":"https://github.com/x/o.exe","size":9}]}
    ]"#;

    #[test]
    fn picks_the_newest_installable_release() {
        let u = pick(JSON, "notas-pc-v", "1.4.1").unwrap().unwrap();
        assert_eq!(u.version, "1.4.2"); // 1.5.0 is a draft, 1.4.3 has no installer
        assert_eq!(u.notes, vec!["Uno", "Dos"]);
        assert_eq!(u.sha256.as_deref(), Some("abcd"));
        assert!(pick(JSON, "notas-pc-v", "1.4.2").unwrap().is_none());
    }

    #[test]
    fn refuses_other_hosts_and_odd_names() {
        let mut u = pick(JSON, "notas-pc-v", "1.0.0").unwrap().unwrap();
        u.url = "https://example.com/x.exe".into();
        assert_eq!(download(&u, &std::env::temp_dir(), |_| {}).unwrap_err(), "url");
        u.url = "https://github.com/x/s.exe".into();
        u.name = "..\\evil.exe".into();
        assert_eq!(download(&u, &std::env::temp_dir(), |_| {}).unwrap_err(), "name");
    }
}
