//! Pure helpers for the desktop app, kept separate so they can be unit-tested without Tauri.

/// Only same-origin absolute paths may be opened from a notification action.
///
/// Rejects scheme-relative URLs (`//host`), absolute URLs, backslashes (browsers treat them as
/// slashes, turning `/\evil.example` into `//evil.example`), whitespace and control characters.
pub fn is_safe_action_path(path: &str) -> bool {
    if !path.starts_with('/') || path.starts_with("//") {
        return false;
    }
    if path.contains('\\') || path.contains("://") {
        return false;
    }
    !path.chars().any(|c| c.is_whitespace() || c.is_control())
}

/// Keeps the configurable poll interval within a sane range.
pub fn clamp_poll_seconds(value: u64) -> u64 {
    value.clamp(2, 3600)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn accepts_relative_same_origin_paths() {
        assert!(is_safe_action_path("/notifications"));
        assert!(is_safe_action_path("/tasks/42"));
        assert!(is_safe_action_path("/finance?tab=budgets"));
        assert!(is_safe_action_path("/"));
    }

    #[test]
    fn rejects_navigation_out_of_the_app_origin() {
        assert!(!is_safe_action_path(""));
        assert!(!is_safe_action_path("notifications"));
        assert!(!is_safe_action_path("//evil.example"));
        assert!(!is_safe_action_path("///evil.example"));
        assert!(!is_safe_action_path("https://evil.example"));
        assert!(!is_safe_action_path("javascript:alert(1)"));
        assert!(!is_safe_action_path("data:text/html,<script>alert(1)</script>"));
        // Browsers normalise backslashes to slashes, so this would become //evil.example.
        assert!(!is_safe_action_path("/\\evil.example"));
        assert!(!is_safe_action_path("/\t/evil.example"));
        assert!(!is_safe_action_path("/notifi\ncations"));
    }

    #[test]
    fn clamps_the_poll_interval() {
        assert_eq!(clamp_poll_seconds(0), 2);
        assert_eq!(clamp_poll_seconds(1), 2);
        assert_eq!(clamp_poll_seconds(5), 5);
        assert_eq!(clamp_poll_seconds(60), 60);
        assert_eq!(clamp_poll_seconds(99_999), 3600);
    }
}
