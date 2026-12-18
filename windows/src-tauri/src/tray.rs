// Notification-area icon: Open, Wardrobe, Settings, Pause, Quit, and
// "Update to …" when a newer Tokkip PC is out (updater.rs).

use tauri::menu::{Menu, MenuItem, PredefinedMenuItem};
use tauri::tray::TrayIconBuilder;
use tauri::{AppHandle, Emitter, Manager, Wry};

use crate::i18n::{n_, t};
use crate::island::WINDOW_LABEL;

/// The menu's items, id and English label, in order. The labels are shown in
/// the interface language (i18n.rs) and follow it when it changes.
const ITEMS: [(&str, &str); 5] = [
    ("open", n_("Open Tokkip")),
    ("wardrobe", n_("Wardrobe…")),
    ("settings", n_("Settings…")),
    ("pause", n_("Pause")),
    ("quit", n_("Quit")),
];

/// Kept so a language change relabels the menu without rebuilding the tray.
struct Items(Vec<(&'static str, MenuItem<Wry>)>);
/// The menu, to add the update item when one is found.
struct TrayMenu(Menu<Wry>);

pub fn build(app: &AppHandle) -> tauri::Result<()> {
    let mut items = Vec::new();
    for (id, label) in ITEMS {
        items.push((label, MenuItem::with_id(app, id, t(label), true, None::<&str>)?));
    }
    let [open, wardrobe, settings, pause, quit] = [0, 1, 2, 3, 4].map(|i| &items[i].1);
    let sep1 = PredefinedMenuItem::separator(app)?;
    let sep2 = PredefinedMenuItem::separator(app)?;

    let menu = Menu::with_items(app, &[open, &sep1, wardrobe, settings, pause, &sep2, quit])?;
    app.manage(Items(items));
    app.manage(TrayMenu(menu.clone()));

    let mut builder = TrayIconBuilder::with_id("tokkip")
        .tooltip("Tokkip")
        .menu(&menu)
        .on_menu_event(|app: &AppHandle, event| match event.id.as_ref() {
            "quit" => app.exit(0),
            "settings" | "update" => crate::show_settings_window(app),
            id => {
                let _ = app.emit_to(WINDOW_LABEL, "tray", id.to_string());
            }
        });

    if let Some(icon) = app.default_window_icon().cloned() {
        builder = builder.icon(icon);
    }

    builder.build(app)?;
    Ok(())
}

/// Relabels the menu in the current language.
pub fn retitle(app: &AppHandle) {
    let Some(items) = app.try_state::<Items>() else { return };
    for (label, item) in &items.0 {
        let _ = item.set_text(t(label));
    }
}

/// A newer version is out: the tray says so, at the top of its menu, and its
/// tooltip too. Clicking it opens Settings, where it installs.
pub fn offer_update(app: &AppHandle, version: &str) {
    let label = crate::i18n::t(n_("Update Tokkip to {0}…")).replace("{0}", version);
    if let Some(m) = app.try_state::<TrayMenu>() {
        if let Ok(item) = MenuItem::with_id(app, "update", label, true, None::<&str>) {
            let _ = m.0.insert(&item, 0);
            if let Ok(sep) = PredefinedMenuItem::separator(app) {
                let _ = m.0.insert(&sep, 1);
            }
        }
    }
    if let Some(tray) = app.tray_by_id("tokkip") {
        let _ = tray.set_tooltip(Some(format!("Tokkip · {}", crate::i18n::t(n_("a new version is ready")))));
    }
}
