#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::sync::{Arc, Mutex};
use std::time::Duration;

use serde::{Deserialize, Serialize};
use tauri::{
    menu::{Menu, MenuItem, PredefinedMenuItem},
    tray::TrayIconBuilder,
    AppHandle, Manager, State, WindowEvent,
};
use tauri_plugin_autostart::ManagerExt as AutostartExt;
use tauri_plugin_notification::NotificationExt;

const API_BASE: &str = "https://lifora-api.onrender.com";
const KEYRING_SERVICE: &str = "LIFORA";
const KEYRING_USER: &str = "desktop-token";
const POLL_INTERVAL: Duration = Duration::from_secs(60);

struct DesktopState {
    token: Arc<Mutex<Option<String>>>,
}

#[derive(Deserialize)]
struct AuthResponse {
    token: Option<String>,
}

#[derive(Serialize, Deserialize, Clone)]
struct NotificationItem {
    id: i64,
    title: String,
    #[serde(default)]
    message: Option<String>,
    #[serde(rename = "actionUrl", default)]
    action_url: Option<String>,
}

fn keyring_entry() -> Result<keyring::Entry, String> {
    keyring::Entry::new(KEYRING_SERVICE, KEYRING_USER).map_err(|e| format!("Credential store unavailable: {e}"))
}

fn load_token() -> Option<String> {
    keyring_entry().ok()?.get_password().ok()
}

fn save_token(token: &str) -> Result<(), String> {
    keyring_entry()?
        .set_password(token)
        .map_err(|e| format!("Could not store the token in Windows Credential Manager: {e}"))
}

fn delete_token() {
    if let Ok(entry) = keyring_entry() {
        let _ = entry.delete_credential();
    }
}

#[tauri::command]
async fn desktop_login(
    email: String,
    password: String,
    state: State<'_, DesktopState>,
    app: AppHandle,
) -> Result<String, String> {
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(60))
        .build()
        .map_err(|e| e.to_string())?;
    let resp = client
        .post(format!("{API_BASE}/api/v1/auth/login"))
        .header("X-Lifora-Client", "desktop")
        .json(&serde_json::json!({ "email": email, "password": password }))
        .send()
        .await
        .map_err(|e| format!("Network error: {e}"))?;
    if !resp.status().is_success() {
        let body: serde_json::Value = resp.json().await.unwrap_or_default();
        let message = body
            .get("message")
            .and_then(|v| v.as_str())
            .unwrap_or("Sign-in failed. Check your email and password.");
        return Err(message.to_string());
    }
    let auth: AuthResponse = resp.json().await.map_err(|e| e.to_string())?;
    let token = auth
        .token
        .ok_or_else(|| "The server did not return a desktop token.".to_string())?;
    save_token(&token)?;
    *state.token.lock().unwrap() = Some(token);
    if let Some(window) = app.get_webview_window("connect") {
        let _ = window.hide();
    }
    if let Some(window) = app.get_webview_window("main") {
        let _ = window.show();
        let _ = window.set_focus();
    }
    Ok("Connected".into())
}

#[tauri::command]
fn desktop_status(state: State<'_, DesktopState>) -> bool {
    state.token.lock().unwrap().is_some()
}

#[tauri::command]
fn desktop_logout(state: State<'_, DesktopState>) {
    delete_token();
    *state.token.lock().unwrap() = None;
}

fn poll_once(app: &AppHandle, client: &reqwest::blocking::Client, token: &str) {
    let resp = match client
        .get(format!("{API_BASE}/api/v1/notifications/desktop/pending"))
        .bearer_auth(token)
        .send()
    {
        Ok(r) if r.status().is_success() => r,
        _ => return,
    };
    let items: Vec<NotificationItem> = resp.json().unwrap_or_default();
    for item in items {
        let body = item.message.clone().unwrap_or_default();
        let _ = app
            .notification()
            .builder()
            .title(&item.title)
            .body(&body)
            .show();
        let _ = client
            .post(format!(
                "{API_BASE}/api/v1/notifications/desktop/{}/ack",
                item.id
            ))
            .bearer_auth(token)
            .send();
        let _ = item.action_url;
    }
}

fn start_poller(app: AppHandle, token: Arc<Mutex<Option<String>>>) {
    std::thread::spawn(move || {
        let client = match reqwest::blocking::Client::builder()
            .timeout(Duration::from_secs(45))
            .build()
        {
            Ok(c) => c,
            Err(_) => return,
        };
        loop {
            std::thread::sleep(POLL_INTERVAL);
            let current = token.lock().unwrap().clone();
            if let Some(t) = current {
                poll_once(&app, &client, &t);
            }
        }
    });
}

fn main() {
    let token = Arc::new(Mutex::new(load_token()));
    let token_for_poller = token.clone();

    tauri::Builder::default()
        .plugin(tauri_plugin_notification::init())
        .plugin(tauri_plugin_autostart::init(
            tauri_plugin_autostart::MacosLauncher::LaunchAgent,
            None,
        ))
        .manage(DesktopState { token })
        .invoke_handler(tauri::generate_handler![
            desktop_login,
            desktop_status,
            desktop_logout
        ])
        .setup(move |app| {
            let _ = app.autolaunch().enable();
            start_poller(app.handle().clone(), token_for_poller.clone());

            let open = MenuItem::with_id(app, "open", "Open LIFORA", true, None::<&str>)?;
            let connect = MenuItem::with_id(
                app,
                "connect",
                "Connect desktop notifications…",
                true,
                None::<&str>,
            )?;
            let read_all = MenuItem::with_id(app, "read-all", "Mark notifications read", true, None::<&str>)?;
            let quit = MenuItem::with_id(app, "quit", "Quit", true, None::<&str>)?;
            let separator = PredefinedMenuItem::separator(app)?;
            let menu = Menu::with_items(app, &[&open, &connect, &read_all, &separator, &quit])?;

            let mut tray = TrayIconBuilder::new()
                .menu(&menu)
                .tooltip("LIFORA")
                .on_menu_event(|app, event| match event.id.as_ref() {
                    "open" => {
                        if let Some(window) = app.get_webview_window("main") {
                            let _ = window.show();
                            let _ = window.set_focus();
                        }
                    }
                    "connect" => {
                        if let Some(window) = app.get_webview_window("connect") {
                            let _ = window.show();
                            let _ = window.center();
                            let _ = window.set_focus();
                        }
                    }
                    "read-all" => {
                        let state = app.state::<DesktopState>();
                        let token = state.token.lock().unwrap().clone();
                        if let Some(t) = token {
                            let client = reqwest::blocking::Client::new();
                            let _ = client
                                .post(format!("{API_BASE}/api/v1/notifications/read-all"))
                                .bearer_auth(t)
                                .send();
                        }
                    }
                    "quit" => app.exit(0),
                    _ => {}
                });
            if let Some(icon) = app.default_window_icon() {
                tray = tray.icon(icon.clone());
            }
            tray.build(app)?;
            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                if window.label() == "main" {
                    api.prevent_close();
                    let _ = window.hide();
                }
            }
        })
        .run(tauri::generate_context!())
        .expect("error while running LIFORA desktop");
}
