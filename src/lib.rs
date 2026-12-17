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
pub extern "system" fn Java_io_github_gkapelakos_notchlet_MainActivity_transition(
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
