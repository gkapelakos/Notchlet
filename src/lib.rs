// States crossing JNI are 0 (hidden), 1 (compact) and 2 (expanded).
const HIDDEN: i32 = 0;
const COMPACT: i32 = 1;
const EXPANDED: i32 = 2;

fn transition(state: i32, event: i32) -> i32 {
    match (state, event) {
        (EXPANDED, 1) => EXPANDED, // Duplicate power broadcasts preserve expansion.
        (_, 1) => COMPACT,
        (COMPACT, 2) => EXPANDED,
        (EXPANDED, 2) => COMPACT,
        _ => HIDDEN,
    }
}

#[no_mangle]
pub extern "system" fn Java_io_github_gkapelakos_notchlet_Island_transition(
    _env: *mut std::ffi::c_void,
    _class: *mut std::ffi::c_void,
    state: i32,
    event: i32,
) -> i32 {
    transition(state, event)
}

#[test]
fn charging_cycle() {
    let compact = transition(HIDDEN, 1);
    assert_eq!(compact, COMPACT);
    let open = transition(compact, 2);
    assert_eq!(open, EXPANDED);
    assert_eq!(transition(open, 2), COMPACT);
    assert_eq!(transition(open, 0), HIDDEN);
}

#[test]
fn repeated_events_are_idle() {
    for state in [COMPACT, EXPANDED] {
        assert_eq!(transition(state, 1), state);
    }
    assert_eq!(transition(HIDDEN, 2), HIDDEN);
    assert_eq!(transition(HIDDEN, 0), HIDDEN);
}

// Priority is call, alert, torch, timer, media, progress, power, clock. Recompute from the current snapshot so removing
// a call restores media without a timer or a background worker.
fn select(active: i32, enabled: i32) -> i32 {
    let mask = active & enabled;
    [4, 16, 32, 64, 2, 8, 1, 128].into_iter().find(|bit| mask & bit != 0).unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_io_github_gkapelakos_notchlet_IslandService_select(
    _env: *mut std::ffi::c_void,
    _class: *mut std::ffi::c_void,
    active: i32,
    enabled: i32,
) -> i32 {
    select(active, enabled)
}

#[test]
fn calls_interrupt_media_and_respect_preferences() {
    assert_eq!(select(7, 7), 4);
    assert_eq!(select(3, 7), 2);
    assert_eq!(select(7, 3), 2);
    assert_eq!(select(7, 1), 1);
    assert_eq!(select(7, 0), 0);
    assert_eq!(select(0, 7), 0);
}

/// Compute a position from the last player callback, without querying the player.
fn position(base: i64, elapsed: i64, speed: f32, duration: i64) -> i64 {
    let delta = if speed.is_finite() {
        (elapsed.max(0) as f64 * speed as f64) as i64
    } else {
        0
    };
    base.saturating_add(delta).clamp(0, duration.max(0))
}

#[no_mangle]
pub extern "system" fn Java_io_github_gkapelakos_notchlet_Island_position(
    _env: *mut std::ffi::c_void,
    _class: *mut std::ffi::c_void,
    base: i64,
    elapsed: i64,
    speed: f32,
    duration: i64,
) -> i64 {
    position(base, elapsed, speed, duration)
}

#[test]
fn timeline_respects_speed_and_pause() {
    assert_eq!(position(500, 2000, 1.5, 8000), 3500);
    assert_eq!(position(500, 2000, 0.0, 8000), 500);
    assert_eq!(position(500, -100, 1.0, 8000), 500);
}

#[test]
fn timeline_stops_at_boundaries() {
    assert_eq!(position(500, 2000, 1.0, 1000), 1000);
    assert_eq!(position(500, 2000, -1.0, 1000), 0);
    assert_eq!(position(500, 2000, f32::NAN, 1000), 500);
}

#[test]
fn progress_precedes_power_and_yields_to_media() {
    assert_eq!(select(9, 15), 8);
    assert_eq!(select(11, 15), 2);
    assert_eq!(select(15, 15), 4);
    assert_eq!(select(9, 7), 1);
}

#[test]
fn short_alerts_restore_lower_priority_items() {
    assert_eq!(select(255, 255), 4);
    assert_eq!(select(251, 255), 16);
    assert_eq!(select(235, 255), 32);
    assert_eq!(select(203, 255), 64);
    assert_eq!(select(131, 129), 1);
    assert_eq!(select(128, 128), 128);
}
