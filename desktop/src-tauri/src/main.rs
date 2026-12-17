#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::collections::{HashMap, HashSet};
use std::fs::OpenOptions;
use std::io::Write;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use tauri::{
    menu::{Menu, MenuItem, PredefinedMenuItem},
    tray::TrayIconBuilder,
    AppHandle, Manager, State, WindowEvent,
};
use tauri_plugin_autostart::ManagerExt as AutostartExt;
use tauri_plugin_notification::NotificationExt;

const API_BASE: &str = "https://lifora-api.onrender.com";
const APP_ORIGIN: &str = "https://lifora.oxytumzone.com";
const KEYRING_SERVICE: &str = "LIFORA";
const KEYRING_USER: &str = "desktop-token";
const DEFAULT_POLL_SECONDS: u64 = 60;

struct DesktopState {
    token: Arc<Mutex<Option<String>>>,
    action_urls: Mutex<HashMap<i32, String>>,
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

enum PollOutcome {
    Ok,
    Unauthorized,
    Failed,
}

fn log_path() -> Option<PathBuf> {
    std::env::var_os("LOCALAPPDATA").map(|dir| PathBuf::from(dir).join("LIFORA").join("lifora-desktop.log"))
}

/// Lightweight append-only diagnostic log. Never write notification bodies, tokens or credentials.
fn log_line(message: &str) {
    let Some(path) = log_path() else { return };
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let now = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0);
    if let Ok(mut file) = OpenOptions::new().create(true).append(true).open(path) {
        let _ = writeln!(file, "{now} {message}");
    }
}

fn poll_interval() -> Duration {
    let seconds = std::env::var("LIFORA_DESKTOP_POLL_SECONDS")
        .ok()
        .and_then(|value| value.parse::<u64>().ok())
        .map(|value| value.clamp(2, 3600))
        .unwrap_or(DEFAULT_POLL_SECONDS);
    Duration::from_secs(seconds)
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
        log_line("desktop login rejected");
        return Err(message.to_string());
    }
    let auth: AuthResponse = resp.json().await.map_err(|e| e.to_string())?;
    let token = auth
        .token
        .ok_or_else(|| "The server did not return a desktop token.".to_string())?;
    save_token(&token)?;
    *state.token.lock().unwrap() = Some(token);
    log_line("desktop connected");
    if let Some(window) = app.get_webview_window("connect") {
        let _ = window.hide();
    }
    if let Some(window) = app.get_webview_window("main") {
        let _ = window.show();
        let _ = window.unminimize();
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
    log_line("desktop disconnected");
}

fn ack_notification(client: &reqwest::blocking::Client, token: &str, id: i64) -> bool {
    match client
        .post(format!("{API_BASE}/api/v1/notifications/desktop/{id}/ack"))
        .bearer_auth(token)
        .send()
    {
        Ok(resp) if resp.status().is_success() => true,
        Ok(resp) => {
            log_line(&format!("desktop ack failed id={id} status={}", resp.status().as_u16()));
            false
        }
        Err(_) => {
            log_line(&format!("desktop ack network error id={id}"));
            false
        }
    }
}

fn poll_once(
    app: &AppHandle,
    client: &reqwest::blocking::Client,
    token: &str,
    seen: &Mutex<HashSet<i64>>,
) -> PollOutcome {
    let resp = match client
        .get(format!("{API_BASE}/api/v1/notifications/desktop/pending"))
        .bearer_auth(token)
        .send()
    {
        Ok(r) if r.status().is_success() => r,
        Ok(r) if r.status().as_u16() == 401 => {
            log_line("desktop poll unauthorized");
            return PollOutcome::Unauthorized;
        }
        Ok(r) => {
            log_line(&format!("desktop poll failed status={}", r.status().as_u16()));
            return PollOutcome::Failed;
        }
        Err(_) => {
            log_line("desktop poll network error");
            return PollOutcome::Failed;
        }
    };
    let items: Vec<NotificationItem> = resp.json().unwrap_or_default();
    let mut shown = 0usize;
    let mut skipped = 0usize;
    for item in items {
        // Acknowledged items disappear server-side. If an older ack failed, retry the ack without showing a duplicate toast.
        if seen.lock().unwrap().contains(&item.id) {
            if ack_notification(client, token, item.id) {
                seen.lock().unwrap().remove(&item.id);
            } else {
                skipped += 1;
            }
            continue;
        }
        let body = item.message.clone().unwrap_or_default();
        let shown_result = app
            .notification()
            .builder()
            .id(item.id as i32)
            .title(&item.title)
            .body(&body)
            .show();
        if let Err(err) = shown_result {
            log_line(&format!("desktop toast failed id={} error={}", item.id, err));
            continue;
        }
        if let Some(url) = item.action_url.clone() {
            if url.starts_with('/') && !url.starts_with("//") {
                app.state::<DesktopState>().action_urls.lock().unwrap().insert(item.id as i32, url);
            }
        }
        seen.lock().unwrap().insert(item.id);
        shown += 1;
        log_line(&format!("desktop toast shown id={}", item.id));
        if ack_notification(client, token, item.id) {
            seen.lock().unwrap().remove(&item.id);
        }
    }
    if seen.lock().unwrap().len() > 500 {
        seen.lock().unwrap().clear();
    }
    if shown > 0 || skipped > 0 {
        log_line(&format!("desktop poll processed shown={shown} pending_ack={skipped}"));
    }
    PollOutcome::Ok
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
        let seen = Mutex::new(HashSet::new());
        log_line("desktop poller started");
        loop {
            let current = token.lock().unwrap().clone();
            if let Some(t) = current {
                if let PollOutcome::Unauthorized = poll_once(&app, &client, &t, &seen) {
                    // The stored token is no longer valid: clear it so the user is prompted to reconnect instead of polling forever.
                    delete_token();
                    *token.lock().unwrap() = None;
                    log_line("desktop token cleared after unauthorized response");
                }
            }
            std::thread::sleep(poll_interval());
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
        .manage(DesktopState {
            token,
            action_urls: Mutex::new(HashMap::new()),
        })
        .invoke_handler(tauri::generate_handler![
            desktop_login,
            desktop_status,
            desktop_logout
        ])
        .setup(move |app| {
            let _ = app.autolaunch().enable();
            start_poller(app.handle().clone(), token_for_poller.clone());

            // Register a click handler before any notification is shown so Windows reports toast clicks.
            let click_handle = app.handle().clone();
            app.notification().on_action(move |performed| {
                if performed.action_id() != "tap" && performed.action_id() != "default" {
                    return;
                }
                let notification_id = performed.notification().map(|n| n.id());
                let action_url = notification_id.and_then(|id| {
                    click_handle
                        .state::<DesktopState>()
                        .action_urls
                        .lock()
                        .unwrap()
                        .remove(&id)
                });
                if let Some(window) = click_handle.get_webview_window("main") {
                    let _ = window.show();
                    let _ = window.unminimize();
                    let _ = window.set_focus();
                    if let Some(path) = action_url {
                        if path.starts_with('/') && !path.starts_with("//") {
                            if let Ok(url) = tauri::Url::parse(&format!("{APP_ORIGIN}{path}")) {
                                let _ = window.navigate(url);
                            }
                        }
                    }
                }
                log_line("desktop toast clicked");
            })?;

            let open = MenuItem::with_id(app, "open", "Open LIFORA", true, None::<&str>)?;
            let connect = MenuItem::with_id(
                app,
                "connect",
                "Connect desktop notifications.",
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
                            let _ = window.unminimize();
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
            log_line("desktop tray ready");
            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                if window.label() == "main" {
                    api.prevent_close();
                    let _ = window.hide();
                    log_line("desktop main window hidden to tray");
                }
            }
        })
        .run(tauri::generate_context!())
        .expect("error while running LIFORA desktop");
}
