use serde::Serialize;
use tauri::{
    menu::{Menu, MenuItem, Submenu},
    AppHandle, Manager,
};
use tauri_plugin_dialog::{DialogExt, MessageDialogButtons, MessageDialogKind};
use tauri_plugin_updater::UpdaterExt;

const DEFAULT_APP_URL: &str = "https://iams.utm.my";

#[derive(Serialize)]
struct UpdateInfo {
    available: bool,
    version: Option<String>,
    notes: Option<String>,
    current_version: String,
}

#[derive(Serialize)]
struct AppConfig {
    app_url: String,
    version: String,
}

fn resolved_app_url() -> String {
    option_env!("IAMS_APP_URL")
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(DEFAULT_APP_URL)
        .to_string()
}

#[tauri::command]
fn get_app_config(app: AppHandle) -> AppConfig {
    AppConfig {
        app_url: resolved_app_url(),
        version: app.package_info().version.to_string(),
    }
}

#[tauri::command]
async fn check_for_updates(app: AppHandle) -> Result<UpdateInfo, String> {
    let current_version = app.package_info().version.to_string();
    let updater = app.updater().map_err(|e| e.to_string())?;
    match updater.check().await.map_err(|e| e.to_string())? {
        Some(update) => Ok(UpdateInfo {
            available: true,
            version: Some(update.version.clone()),
            notes: update.body.clone(),
            current_version,
        }),
        None => Ok(UpdateInfo {
            available: false,
            version: None,
            notes: None,
            current_version,
        }),
    }
}

#[tauri::command]
async fn install_update(app: AppHandle) -> Result<(), String> {
    let updater = app.updater().map_err(|e| e.to_string())?;
    if let Some(update) = updater.check().await.map_err(|e| e.to_string())? {
        update
            .download_and_install(|_, _| {}, || {})
            .await
            .map_err(|e| e.to_string())?;
        app.restart();
    }
    Ok(())
}

async fn prompt_for_update(app: AppHandle, silent_when_current: bool) {
    let updater = match app.updater() {
        Ok(u) => u,
        Err(err) => {
            if !silent_when_current {
                app.dialog()
                    .message(format!("Updater unavailable: {err}"))
                    .title("IAMS Updates")
                    .kind(MessageDialogKind::Error)
                    .blocking_show();
            }
            return;
        }
    };

    match updater.check().await {
        Ok(Some(update)) => {
            let notes = update
                .body
                .clone()
                .unwrap_or_else(|| "Bug fixes and improvements.".to_string());
            let should_install = app
                .dialog()
                .message(format!(
                    "IAMS v{} is available.\n\n{}\n\nInstall and restart now?",
                    update.version, notes
                ))
                .title("Update Available")
                .kind(MessageDialogKind::Info)
                .buttons(MessageDialogButtons::OkCancelCustom(
                    "Install & Restart".into(),
                    "Later".into(),
                ))
                .blocking_show();

            if should_install {
                match update.download_and_install(|_, _| {}, || {}).await {
                    Ok(_) => app.restart(),
                    Err(err) => {
                        app.dialog()
                            .message(format!("Update failed: {err}"))
                            .title("Update Error")
                            .kind(MessageDialogKind::Error)
                            .blocking_show();
                    }
                }
            }
        }
        Ok(None) => {
            if !silent_when_current {
                app.dialog()
                    .message(format!(
                        "You are on the latest version (v{}).",
                        app.package_info().version
                    ))
                    .title("IAMS Updates")
                    .kind(MessageDialogKind::Info)
                    .blocking_show();
            }
        }
        Err(err) => {
            if !silent_when_current {
                app.dialog()
                    .message(format!("Could not check for updates: {err}"))
                    .title("IAMS Updates")
                    .kind(MessageDialogKind::Warning)
                    .blocking_show();
            }
        }
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_process::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .invoke_handler(tauri::generate_handler![
            get_app_config,
            check_for_updates,
            install_update
        ])
        .setup(|app| {
            let check_item =
                MenuItem::with_id(app, "check_updates", "Check for Updates...", true, None::<&str>)?;
            let reload_item =
                MenuItem::with_id(app, "reload_app", "Reload Portal", true, Some("CmdOrCtrl+R"))?;
            let quit_item =
                MenuItem::with_id(app, "quit_app", "Quit IAMS", true, Some("CmdOrCtrl+Q"))?;

            let app_menu = Submenu::with_items(
                app,
                "IAMS",
                true,
                &[&check_item, &reload_item, &quit_item],
            )?;
            let menu = Menu::with_items(app, &[&app_menu])?;
            app.set_menu(menu)?;

            // Silent background update check on startup
            let startup_handle = app.handle().clone();
            tauri::async_runtime::spawn(async move {
                prompt_for_update(startup_handle, true).await;
            });

            Ok(())
        })
        .on_menu_event(|app, event| match event.id().as_ref() {
            "check_updates" => {
                let handle = app.clone();
                tauri::async_runtime::spawn(async move {
                    prompt_for_update(handle, false).await;
                });
            }
            "reload_app" => {
                if let Some(win) = app.get_webview_window("main") {
                    let _ = win.eval("window.location.reload()");
                }
            }
            "quit_app" => app.exit(0),
            _ => {}
        })
        .run(tauri::generate_context!())
        .expect("error while running IAMS desktop application");
}
