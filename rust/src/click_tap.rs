//! Debug-only, for the capture latency check: how long after `arm` the first loud block
//! reached the capture seam. One atomic read per block while idle.

use std::sync::Mutex;
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering};
use std::time::Instant;

static ARMED: AtomicBool = AtomicBool::new(false);
static ELAPSED: AtomicI64 = AtomicI64::new(-1);
static SINCE: Mutex<Option<Instant>> = Mutex::new(None);

pub fn arm() {
    *SINCE.lock().unwrap() = Some(Instant::now());
    ELAPSED.store(-1, Ordering::SeqCst);
    ARMED.store(true, Ordering::SeqCst);
}

pub fn seen(samples: &[f32]) {
    if !ARMED.load(Ordering::Relaxed) {
        return;
    }
    let now = Instant::now();
    if !samples.iter().any(|v| v.abs() > 0.02) || !ARMED.swap(false, Ordering::SeqCst) {
        return;
    }
    if let Some(since) = *SINCE.lock().unwrap() {
        let nanos = now.duration_since(since).as_nanos() as i64;
        ELAPSED.store(nanos, Ordering::SeqCst);
    }
}

/// Nanoseconds from the arm to the click, or -1 while it has not arrived.
pub fn elapsed() -> i64 {
    ELAPSED.load(Ordering::SeqCst)
}

#[test]
fn only_the_first_loud_block_after_an_arm_is_timed() {
    arm();
    seen(&[0.0, 0.01, -0.01]);
    assert_eq!(elapsed(), -1);
    seen(&[0.0, 0.2, -0.2]);
    let first = elapsed();
    assert!(first >= 0);
    seen(&[0.5, 0.5]);
    assert_eq!(elapsed(), first);
}
