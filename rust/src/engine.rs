//! Host-testable engine glue. No JNI, no Android — plain `cargo test` covers this.

use phosphor_dsp::{Computer, Mode};

/// One complete, finite stereo tap window, before display gain or DSP.
#[derive(Clone, Copy, Debug, PartialEq)]
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) struct StereoPeak {
    pub left: f32,
    pub right: f32,
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
impl StereoPeak {
    /// Compact malformed frames out of the same vector the DSP will consume.
    pub(crate) fn prepare(samples: &mut Vec<f32>) -> Option<Self> {
        let mut peak = Self {
            left: 0.0,
            right: 0.0,
        };
        let mut kept = 0;
        for frame in 0..samples.len() / 2 {
            let (left, right) = (samples[frame * 2], samples[frame * 2 + 1]);
            if !left.is_finite() || !right.is_finite() {
                continue;
            }
            peak.left = peak.left.max(left.abs());
            peak.right = peak.right.max(right.abs());
            samples[kept] = left;
            samples[kept + 1] = right;
            kept += 2;
        }
        samples.truncate(kept);
        (kept != 0).then_some(peak)
    }

    pub(crate) fn max(self) -> f32 {
        self.left.max(self.right)
    }

    pub(crate) fn json(self) -> serde_json::Value {
        let dbfs = |peak: f32| (peak > 0.0).then(|| 20.0 * peak.log10());
        serde_json::json!({
            "left": self.left, "right": self.right,
            "left_dbfs": dbfs(self.left), "right_dbfs": dbfs(self.right),
        })
    }
}

/// The foreground 500ms stats read consumes this bounded window, not a second audio tap.
#[derive(Default)]
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) struct StereoWindow {
    peak: Option<StereoPeak>,
    started_ms: u64,
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
impl StereoWindow {
    pub(crate) const fn new() -> Self {
        Self {
            peak: None,
            started_ms: 0,
        }
    }

    pub(crate) fn observe(&mut self, peak: Option<StereoPeak>, now_ms: u64) {
        let Some(peak) = peak else {
            return;
        };
        if now_ms.saturating_sub(self.started_ms) > 500 {
            self.peak = None;
        }
        self.peak = Some(match self.peak {
            Some(old) => StereoPeak {
                left: old.left.max(peak.left),
                right: old.right.max(peak.right),
            },
            None => {
                self.started_ms = now_ms;
                peak
            }
        });
    }

    pub(crate) fn take(&mut self, now_ms: u64) -> Option<StereoPeak> {
        self.peak
            .take()
            .filter(|_| now_ms.saturating_sub(self.started_ms) <= 500)
    }
}

/// The producer and source boundaries use this same lock order. A drained old batch
/// finishes publication before a boundary can clear it, never after that clear.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn with_stereo_window<T>(
    ring: &std::sync::Mutex<phosphor_audio::SampleRing>,
    meter: &std::sync::Mutex<StereoWindow>,
    work: impl FnOnce(&mut phosphor_audio::SampleRing, &mut StereoWindow) -> T,
) -> T {
    let mut ring = ring.lock().unwrap();
    let mut meter = meter.lock().unwrap();
    work(&mut ring, &mut meter)
}

/// Root mean square of one frame's interleaved stereo samples, before display gain.
/// Mastered music pins its peaks; its energy still moves with the beat.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn frame_rms(samples: &[f32]) -> f32 {
    if samples.is_empty() {
        return 0.0;
    }
    let sum: f32 = samples.iter().map(|s| s * s).sum();
    let rms = (sum / samples.len() as f32).sqrt();
    if rms.is_finite() { rms } else { 0.0 }
}

/// A level read for the glass: the loudest frame since the last read, so a reader on
/// its own clock never falls between two frames. One reader each; a read empties it.
/// The zoom dial has one and the bar has one, so neither takes the other's frames.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) struct LevelHold(std::sync::atomic::AtomicU32);

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
impl LevelHold {
    pub(crate) const fn new() -> Self {
        Self(std::sync::atomic::AtomicU32::new(0))
    }

    pub(crate) fn observe(&self, level: f32) {
        if !level.is_finite() || level <= 0.0 {
            return;
        }
        let milli = (level.min(4.0) * 1000.0) as u32;
        self.0
            .fetch_max(milli, std::sync::atomic::Ordering::Relaxed);
    }

    pub(crate) fn take(&self) -> f32 {
        self.0.swap(0, std::sync::atomic::Ordering::Relaxed) as f32 / 1000.0
    }
}

/// A side shorter than this, in surface pixels, is no place for a scope.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) const SCOPE_RECT_MIN: u32 = 48;

/// Where the scope draws on a surface of `sw` by `sh` pixels, as (x, y, width, height):
/// the rectangle an open room leaves it, cut to the surface, or the whole surface. A
/// rectangle that is empty, off the surface or thinner than [`SCOPE_RECT_MIN`] on a side
/// gives the whole surface, so a stale rectangle after a turn never hides the scope.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn scope_viewport(rect: Option<[u32; 4]>, sw: u32, sh: u32) -> (u32, u32, u32, u32) {
    let whole = (0, 0, sw.max(1), sh.max(1));
    let Some([x, y, w, h]) = rect else {
        return whole;
    };
    if x >= sw || y >= sh {
        return whole;
    }
    let w = w.min(sw - x);
    let h = h.min(sh - y);
    if w < SCOPE_RECT_MIN || h < SCOPE_RECT_MIN {
        return whole;
    }
    (x, y, w, h)
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn grid_angle(mode: Mode) -> f32 {
    if mode == Mode::Xy45 {
        std::f32::consts::FRAC_PI_4
    } else {
        0.0
    }
}

/// The manual deflection gain range. The app's ZoomRange.kt holds the same pair.
pub(crate) const MANUAL_GAIN_MIN: f32 = 0.1;
pub(crate) const MANUAL_GAIN_MAX: f32 = 25.0;

/// Autosize holds through silence. Sounding frames retain the desktop constants:
/// instant peak attack, 0.999 release, 0.92 headroom, 0.01 floor, 0.1..6 target,
/// and a 0.05 effective-gain glide.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) struct AutoGain {
    enabled: bool,
    peak: f32,
    effective: f32,
    reset_open: u64,
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
impl AutoGain {
    pub(crate) fn new(manual_gain: f32) -> Self {
        Self {
            enabled: false,
            peak: 0.0,
            effective: manual_gain.clamp(MANUAL_GAIN_MIN, MANUAL_GAIN_MAX),
            reset_open: 0,
        }
    }

    pub(crate) fn set_auto(&mut self, on: bool, manual_gain: f32) -> f32 {
        self.enabled = on;
        if !on {
            self.effective = manual_gain.clamp(MANUAL_GAIN_MIN, MANUAL_GAIN_MAX);
        }
        self.effective
    }

    pub(crate) fn set_manual(&mut self, gain: f32) -> f32 {
        self.enabled = false;
        // Manual gain reaches 25 while automatic gain stays within the desktop 0.1..6 range.
        self.effective = gain.clamp(MANUAL_GAIN_MIN, MANUAL_GAIN_MAX);
        self.effective
    }

    pub(crate) fn enabled(&self) -> bool {
        self.enabled
    }

    pub(crate) fn new_local_item(&mut self, proven_open: u64, current_open: u64) {
        if proven_open != 0 && proven_open == current_open && proven_open != self.reset_open {
            self.peak = 0.0;
            self.reset_open = proven_open;
        }
    }

    pub(crate) fn update(&mut self, peak: f32) -> Option<f32> {
        if !self.enabled {
            return None;
        }
        if !peak.is_finite() || peak < 0.02 {
            return Some(self.effective);
        }
        self.peak = peak.max(self.peak * 0.999);
        let target = (0.92 / self.peak.max(0.01)).clamp(0.1, 6.0);
        self.effective += (target - self.effective) * 0.05;
        Some(self.effective)
    }
}

/// Proof the engine crates link and run: synthesize one frame of a Lissajous
/// figure, run it through the real DSP, report what came out.
pub fn engine_info() -> String {
    let mut computer = Computer::new();
    computer.set_sample_rate(48_000, 1);
    computer.mode = Mode::Xy;

    // 1/60 s of a 3:2 Lissajous at 220 Hz — stereo interleaved, like the scope feed.
    let frames = 800usize;
    let mut samples = Vec::with_capacity(frames * 2);
    for n in 0..frames {
        let t = n as f32 / 48_000.0;
        samples.push((std::f32::consts::TAU * 220.0 * 3.0 * t).sin() * 0.8);
        samples.push((std::f32::consts::TAU * 220.0 * 2.0 * t).sin() * 0.8);
    }
    let segments = computer.compute(&samples, 1080.0, 1080.0).len();

    serde_json::json!({
        "engine": "phosphor",
        "mode": computer.mode.name(),
        "segments": segments,
        "beam_presets": phosphor_beam::THEME_PRESETS.len(),
    })
    .to_string()
}

/// Host-testable synthetic scope feed: an evolving, phase-continuous Lissajous figure
/// in the same sample domain as a real track.
pub struct Feeder {
    t0: std::time::Instant,
    last: f64,
    phase_x: f64,
    phase_y: f64,
}

/// Configure the desktop DSP's real polyphase reconstruction rate. The input feed stays
/// 48 kHz; `factor` adds samples inside `Computer` instead of splitting one captured window
/// into several independently decayed renderer advances (the "2-3 circles" defect).
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn set_reconstruction_rate(computer: &mut Computer, factor: u32) -> u32 {
    let factor = factor.clamp(1, 8);
    computer.set_sample_rate(48_000, factor);
    factor
}

/// One display frame consumes one contiguous tap window and produces one beam deposit.
/// Keeping this host-testable guards the Android render loop's sample-window contract.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn compute_scope_frame(
    computer: &mut Computer,
    samples: &[f32],
    width: f32,
    height: f32,
) -> Vec<[f32; 5]> {
    computer.compute(samples, width, height).to_vec()
}

/// Final deposit transform used by the Android renderer's existing tube envelopes.
/// Geometry changes preserve segment energy. Only the startup cathode envelope scales it.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) fn map_deposit_segment(
    segment: &[f32; 5],
    width: f32,
    height: f32,
    scale_xy: f32,
    scale_y: f32,
    brightness: f32,
) -> [f32; 5] {
    let cx = width * 0.5;
    let cy = height * 0.5;
    [
        cx + (segment[0] - cx) * scale_xy,
        cy + (segment[1] - cy) * scale_xy * scale_y,
        cx + (segment[2] - cx) * scale_xy,
        cy + (segment[3] - cy) * scale_xy * scale_y,
        segment[4] * brightness,
    ]
}

impl Feeder {
    pub fn new() -> Feeder {
        Feeder {
            t0: std::time::Instant::now(),
            last: 0.0,
            phase_x: 0.0,
            phase_y: 0.0,
        }
    }
    pub fn reset(&mut self) {
        self.t0 = std::time::Instant::now();
        self.last = 0.0;
    }
    /// Interleaved stereo at 48 kHz covering the wall-clock time since the last call.
    pub fn frame_samples(&mut self) -> Vec<f32> {
        let now = self.t0.elapsed().as_secs_f64();
        let dt = (now - self.last).clamp(0.0, 0.05);
        self.last = now;
        let n = ((dt * 48_000.0) as usize).clamp(64, 4096);

        // A slowly morphing ratio walks the figure through the Lissajous family.
        let base = 220.0 * std::f64::consts::TAU / 48_000.0;
        let ratio = 1.5 + 0.5 * (now * 0.11).sin();
        let mut out = Vec::with_capacity(n * 2);
        for _ in 0..n {
            self.phase_x += base * ratio;
            self.phase_y += base;
            out.push((self.phase_x.sin() * 0.75) as f32);
            out.push((self.phase_y.sin() * 0.75) as f32);
        }
        out
    }
}

impl Default for Feeder {
    fn default() -> Self {
        Self::new()
    }
}

#[cfg(test)]
mod tests {
    use phosphor_audio::SampleRing;
    use phosphor_dsp::{Computer, Mode};

    #[test]
    fn render_deposit_energy_stays_exact_across_geometry_and_surface_sizes() {
        // Exercise real DSP segments through the renderer's final deposit transform.
        let mut computer = Computer::new();
        super::set_reconstruction_rate(&mut computer, 4);
        computer.mode = Mode::Xy;
        computer.beam_energy = 13.5;
        let samples: Vec<f32> = (0..480)
            .flat_map(|n| {
                let phase = std::f32::consts::TAU * 440.0 * n as f32 / 48_000.0;
                [phase.sin() * 0.7, phase.cos() * 0.7]
            })
            .collect();
        let segments = super::compute_scope_frame(&mut computer, &samples, 1080.0, 1920.0);
        assert!(!segments.is_empty());
        assert!(segments.iter().any(|s| s[4] > 0.0));
        for (width, height) in [(1080.0, 1920.0), (1920.0, 1080.0), (480.0, 270.0)] {
            for step in 0..=100 {
                let scale = step as f32 / 100.0;
                for segment in &segments {
                    let mapped =
                        super::map_deposit_segment(segment, width, height, 1.0, scale, 1.0);
                    assert_eq!(mapped[4].to_bits(), segment[4].to_bits());
                }
            }
        }
        assert_eq!(computer.beam_energy, 13.5);
    }

    #[test]
    fn render_deposit_retains_cathode_envelope_and_nondefault_energy() {
        let segment = [10.0, 20.0, 30.0, 40.0, 2.75];
        for step in 0..=100 {
            let brightness = step as f32 / 100.0;
            let mapped = super::map_deposit_segment(&segment, 100.0, 200.0, 0.5, 0.25, brightness);
            assert_eq!(&mapped[..4], &[30.0, 90.0, 40.0, 92.5]);
            assert_eq!(mapped[4], 2.75 * brightness);
        }
        assert_eq!(
            super::map_deposit_segment(&segment, 100.0, 200.0, 1.0, 1.0, 1.0),
            segment
        );
    }

    /// A pure 440 Hz quadrature circle, produced in 10 ms capture chunks and drained at
    /// 120 Hz, must stay phase-contiguous across window boundaries and reconstruct as one
    /// deposit per display frame. Renderer-side substeps once created overlapping circles
    /// and froze decay on empty ticks.
    #[test]
    fn pure_circle_render_path_reconstructs_at_selected_rate() {
        const RATE: usize = 48_000;
        const HZ: f64 = 440.0;
        const OVERSAMPLE: usize = 4;
        let total_frames = RATE / 2;
        let mut source = Vec::with_capacity(total_frames * 2);
        for n in 0..total_frames {
            let phase = std::f64::consts::TAU * HZ * n as f64 / RATE as f64;
            source.push(phase.sin() as f32);
            source.push(phase.cos() as f32);
        }

        let mut ring = SampleRing::new(RATE as u32);
        let mut computer = Computer::new();
        super::set_reconstruction_rate(&mut computer, OVERSAMPLE as u32);
        computer.mode = Mode::Xy;
        let mut pushed_frames = 0usize;
        let mut last_phase: Option<f64> = None;
        let expected_step = std::f64::consts::TAU * HZ / RATE as f64;
        let mut windows = Vec::new();
        let mut display_advances = 0usize;
        let mut segment_counts = Vec::new();

        // 100 Hz AudioRecord chunks drained by a 120 Hz display loop.
        for display_tick in 1..=60 {
            let producer_due = display_tick * RATE / 120;
            while pushed_frames + RATE / 100 <= producer_due {
                let next = pushed_frames + RATE / 100;
                ring.push_interleaved(&source[pushed_frames * 2..next * 2]);
                pushed_frames = next;
            }
            let samples = ring.take_stereo_samples();
            windows.push(samples.len() / 2);

            for pair in samples.chunks_exact(2) {
                let phase = (pair[0] as f64).atan2(pair[1] as f64);
                if let Some(previous) = last_phase {
                    let delta = (phase - previous).rem_euclid(std::f64::consts::TAU);
                    assert!(
                        (delta - expected_step).abs() < 2.0e-6,
                        "phase discontinuity: got {delta}, expected {expected_step}"
                    );
                }
                last_phase = Some(phase);
            }

            let segments = super::compute_scope_frame(&mut computer, &samples, 1000.0, 1000.0);
            display_advances += 1;
            segment_counts.push(segments.len());
        }

        let nonempty = windows.iter().filter(|&&n| n > 0).count();
        let first_nonempty_segments = segment_counts.iter().copied().find(|&n| n > 0).unwrap();
        println!(
            "phase_discontinuities=0 nonempty_windows={nonempty} pushed_frames={pushed_frames} \
             display_advances={display_advances} first_10ms_segments={first_nonempty_segments}",
        );
        assert_eq!(
            display_advances, 60,
            "active display cadence must never freeze on an empty tap"
        );
        assert_eq!(
            first_nonempty_segments, 1_919,
            "4x must reconstruct the contiguous 480-frame window to 1,920 points",
        );
    }

    #[test]
    fn engine_info_reports_segments() {
        let info = super::engine_info();
        let v: serde_json::Value = serde_json::from_str(&info).unwrap();
        assert_eq!(v["engine"], "phosphor");
        assert!(
            v["segments"].as_u64().unwrap() > 0,
            "DSP produced no segments: {info}"
        );
    }

    #[test]
    fn auto_gain_uses_desktop_attack_and_glide_constants() {
        let mut ag = super::AutoGain::new(1.0);
        ag.set_auto(true, 1.0);
        let effective = ag.update(0.5).unwrap();
        // target = 0.92 / 0.5 = 1.84; glide = 1 + (1.84 - 1) * 0.05.
        assert!((effective - 1.042).abs() < 1e-6, "effective={effective}");
    }

    #[test]
    fn auto_gain_releases_peak_slowly_and_clamps_target() {
        let mut ag = super::AutoGain::new(1.0);
        ag.set_auto(true, 1.0);
        let loud = ag.update(20.0).unwrap(); // target clamps to 0.1
        assert!((loud - 0.955).abs() < 1e-6, "loud={loud}");
        let released = ag.update(0.02).unwrap(); // Only sounding frames release the tracked peak.
        let expected_target = (0.92_f32 / (20.0_f32 * 0.999)).clamp(0.1, 6.0);
        let expected = loud + (expected_target - loud) * 0.05;
        assert!((released - expected).abs() < 1e-6, "released={released}");

        ag.new_local_item(1, 1);
        let quiet = ag.update(0.02).unwrap(); // New quiet track's target clamps to 6.
        assert!((quiet - (released + (6.0 - released) * 0.05)).abs() < 1e-6);
    }

    #[test]
    fn dial_level_is_the_loudest_frame_since_the_last_read() {
        assert_eq!(super::frame_rms(&[]), 0.0);
        assert!((super::frame_rms(&[0.5, -0.5, 0.5, -0.5]) - 0.5).abs() < 1e-6);
        assert!((super::frame_rms(&[1.0, 0.0, 0.0, 0.0]) - 0.5).abs() < 1e-6);
        assert_eq!(super::frame_rms(&[f32::NAN, 0.0]), 0.0);

        let hold = super::LevelHold::new();
        assert_eq!(hold.take(), 0.0);
        hold.observe(0.2);
        hold.observe(0.7);
        hold.observe(0.0); // An empty frame between two buffers does not lower the read.
        hold.observe(0.3);
        hold.observe(f32::NAN);
        assert!((hold.take() - 0.7).abs() < 1e-3);
        assert_eq!(hold.take(), 0.0); // A read empties it.
        hold.observe(99.0);
        assert!((hold.take() - 4.0).abs() < 1e-3);

        // The level rides the frame the renderer already drains: no second audio tap, and
        // one measure of that frame for both readers.
        let render = include_str!("render.rs");
        assert_eq!(render.matches("frame_rms(&samples)").count(), 1);
        assert!(render.contains("let frame_level = crate::engine::frame_rms(&samples);"));
        assert!(render.contains("DIAL_LEVEL.observe(frame_level);"));
        assert!(render.contains("BAR_LEVEL.observe(frame_level);"));
        let glue = include_str!("jni_glue.rs");
        assert_eq!(glue.matches("crate::render::DIAL_LEVEL.take()").count(), 1);
        assert_eq!(glue.matches("crate::render::BAR_LEVEL.take()").count(), 1);
    }

    #[test]
    fn stereo_peak_raw_channels_dbfs_and_one_shared_tap() {
        for (input, expected) in [
            (vec![0.0, 0.0, -0.5, 0.0], (0.5, 0.0)),
            (vec![0.0, -0.25, 0.0, 0.125], (0.0, 0.25)),
            (vec![-1.0, 0.25, 0.5, -0.125], (1.0, 0.25)),
        ] {
            let mut ring = SampleRing::new(48_000);
            ring.push_interleaved(&input);
            let mut samples = ring.take_stereo_samples();
            let peak = super::StereoPeak::prepare(&mut samples).unwrap();
            assert_eq!((peak.left, peak.right), expected);
            assert!(ring.take_stereo_samples().is_empty());
            let raw = peak.json();
            for (key, magnitude) in [("left", peak.left), ("right", peak.right)] {
                assert_eq!(raw[key].as_f64().unwrap(), magnitude as f64);
                let db = &raw[format!("{key}_dbfs")];
                if magnitude == 0.0 {
                    assert!(db.is_null());
                } else {
                    assert!(
                        (db.as_f64().unwrap() - 20.0 * (magnitude as f64).log10()).abs() < 1e-5
                    );
                }
            }
            for gain in [0.1, 1.0, 6.0, 7.0] {
                let mut computer = Computer::new();
                computer.gain = gain;
                super::compute_scope_frame(&mut computer, &samples, 1080.0, 1920.0);
                assert_eq!(peak.json(), raw);
            }
        }
        // Android source boundary: the renderer, not this host test, owns the production tap.
        let render = include_str!("render.rs");
        assert_eq!(render.matches("take_stereo_samples()").count(), 1);
        assert!(render.contains("StereoPeak::prepare(&mut samples)"));
        assert!(render.contains("raw_peak.map_or(0.0, crate::engine::StereoPeak::max)"));
        assert!(render.contains("compute_scope_frame(&mut computer, &samples"));
        assert!(!include_str!("jni_glue.rs").contains("take_stereo_samples"));
    }

    #[test]
    fn stereo_peak_silence_no_data_finite_pairs_and_odd_tail_are_distinct() {
        let mut ring = SampleRing::new(48_000);
        ring.push_interleaved(&[0.5]);
        assert_eq!(
            super::StereoPeak::prepare(&mut ring.take_stereo_samples()),
            None
        );
        ring.push_interleaved(&[-0.25]);
        let completed = super::StereoPeak::prepare(&mut ring.take_stereo_samples()).unwrap();
        assert_eq!((completed.left, completed.right), (0.5, 0.25));
        for mut samples in [
            vec![],
            vec![0.8],
            vec![f32::NAN, 0.0],
            vec![0.0, f32::INFINITY],
        ] {
            assert_eq!(super::StereoPeak::prepare(&mut samples), None);
            assert!(samples.is_empty());
        }
        let mut samples = vec![0.0, 0.0];
        let silence = super::StereoPeak::prepare(&mut samples).unwrap();
        assert_eq!(silence.max(), 0.0);
        assert_eq!(silence.json()["left"], 0.0);
        assert!(silence.json()["left_dbfs"].is_null());
        let mut samples = vec![f32::NAN, 1.0, -0.5, 0.25, 0.0, f32::NEG_INFINITY, 100.0];
        let peak = super::StereoPeak::prepare(&mut samples).unwrap();
        assert_eq!(samples, [-0.5, 0.25]);
        assert_eq!((peak.left, peak.right), (0.5, 0.25));
        let over = super::StereoPeak {
            left: 2.0,
            right: f32::MIN_POSITIVE,
        }
        .json();
        assert!(over["left_dbfs"].as_f64().unwrap() > 6.0);
        assert!(over["right_dbfs"].as_f64().unwrap().is_finite());
    }

    #[test]
    fn stereo_peak_window_keeps_empty_presentation_gaps_but_expires_and_consumes() {
        let mut meter = super::StereoWindow::new();
        assert_eq!(meter.take(0), None);
        let left = super::StereoPeak {
            left: 0.5,
            right: 0.0,
        };
        let right = super::StereoPeak {
            left: 0.0,
            right: 0.25,
        };
        meter.observe(Some(left), 10);
        for frame in 2..60 {
            meter.observe(None, frame * 8);
        }
        meter.observe(Some(right), 490);
        assert_eq!(
            meter.take(500),
            Some(super::StereoPeak {
                left: 0.5,
                right: 0.25
            })
        );
        assert_eq!(meter.take(501), None);
        let zero = super::StereoPeak {
            left: 0.0,
            right: 0.0,
        };
        meter.observe(Some(zero), 520);
        assert_eq!(meter.take(1020), Some(zero));
        meter.observe(Some(left), 1100);
        assert_eq!(meter.take(1601), None);
        meter.observe(Some(left), 1700);
        meter.observe(Some(right), 2201);
        assert_eq!(meter.take(2201), Some(right)); // Hidden HUD cannot collect a lifetime peak.
    }

    #[test]
    fn stereo_peak_source_boundary_clears_a_delayed_old_drained_batch() {
        use std::sync::{Arc, Mutex, mpsc};
        let ring = Arc::new(Mutex::new(SampleRing::new(48_000)));
        let meter = Arc::new(Mutex::new(super::StereoWindow::new()));
        ring.lock().unwrap().push_interleaved(&[0.75, 0.25]);
        let (drained_tx, drained_rx) = mpsc::channel();
        let (resume_tx, resume_rx) = mpsc::channel();
        let producer = {
            let (ring, meter) = (ring.clone(), meter.clone());
            std::thread::spawn(move || {
                super::with_stereo_window(&ring, &meter, |ring, meter| {
                    let mut samples = ring.take_stereo_samples();
                    let peak = super::StereoPeak::prepare(&mut samples);
                    drained_tx.send(()).unwrap();
                    resume_rx.recv().unwrap();
                    meter.observe(peak, 100);
                })
            })
        };
        drained_rx.recv().unwrap();
        let boundary = {
            let (ring, meter) = (ring.clone(), meter.clone());
            std::thread::spawn(move || {
                super::with_stereo_window(&ring, &meter, |ring, meter| {
                    ring.clear_pending();
                    *meter = super::StereoWindow::new();
                })
            })
        };
        resume_tx.send(()).unwrap();
        producer.join().unwrap();
        boundary.join().unwrap();
        assert_eq!(meter.lock().unwrap().take(101), None);
        // A replacement's measured zero must not inherit the retired loud peak.
        super::with_stereo_window(&ring, &meter, |ring, meter| {
            ring.push_interleaved(&[0.0, 0.0]);
            meter.observe(
                super::StereoPeak::prepare(&mut ring.take_stereo_samples()),
                110,
            );
        });
        assert_eq!(meter.lock().unwrap().take(120).unwrap().max(), 0.0);
        // Host helper coverage ends at these Android-owned adapters, checked as source strings.
        let render = include_str!("render.rs");
        let deck = include_str!("deck.rs");
        assert!(render.contains("= with_stereo_window(|ring, meter|"));
        assert!(deck.contains("crate::render::with_stereo_window(|ring, meter|"));
        assert!(deck.contains("*meter = crate::engine::StereoWindow::new()"));
        assert!(
            deck.split("pub fn close()")
                .nth(1)
                .unwrap()
                .contains("set_ring_active(false)")
        );
    }

    #[test]
    fn auto_gain_holds_dead_space_and_releases_only_sounding_frames() {
        let mut gain = super::AutoGain::new(1.0);
        gain.set_auto(true, 1.0);
        for _ in 0..100 {
            gain.update(0.8);
        }
        let (peak, effective) = (gain.peak, gain.effective);
        for _ in 0..10_000 {
            for silent in [0.0, 0.019999, -1.0, f32::NAN, f32::INFINITY] {
                assert_eq!(gain.update(silent), Some(effective));
                assert_eq!(gain.peak, peak);
            }
        }
        gain.update(0.02);
        assert_eq!(gain.peak, peak * 0.999);
        let expected = effective + ((0.92 / (peak * 0.999)) - effective) * 0.05;
        assert!((gain.effective - expected).abs() < 1e-6);
        gain.update(0.8);
        assert_eq!(gain.peak, 0.8);
    }

    #[test]
    fn auto_gain_only_current_new_item_resets_peak_without_jumping_gain() {
        let mut gain = super::AutoGain::new(1.0);
        gain.set_auto(true, 1.0);
        gain.update(0.8);
        let effective = gain.effective;
        for (proof, current) in [(0, 0), (1, 2), (1, 0)] {
            gain.new_local_item(proof, current);
            assert_eq!(gain.peak, 0.8);
        }
        gain.set_auto(true, 1.0); // Repeated restore is not a track.
        assert_eq!(gain.peak, 0.8);
        gain.new_local_item(2, 2);
        assert_eq!(gain.peak, 0.0);
        assert_eq!(gain.effective, effective);
        gain.update(0.25);
        gain.new_local_item(2, 2); // Duplicate TrackStarted cannot re-reset.
        assert_eq!(gain.peak, 0.25);
        gain.new_local_item(2, 3); // Delayed old render command cannot reset a newer item.
        assert_eq!(gain.peak, 0.25);
        gain.new_local_item(3, 3);
        assert_eq!(gain.peak, 0.0);
        assert_eq!(gain.set_manual(25.0), 25.0);
        assert_eq!(gain.set_manual(99.0), super::MANUAL_GAIN_MAX);
        assert_eq!(gain.set_manual(0.01), super::MANUAL_GAIN_MIN);
        assert_eq!(gain.set_manual(7.0), 7.0);
        gain.set_auto(true, 7.0);
        gain.update(0.0);
        assert_eq!(gain.effective, 7.0); // Silence still holds the manual landing.
        for _ in 0..10_000 {
            gain.update(0.02);
        }
        assert!((gain.effective - 6.0).abs() < 0.0001);
    }

    #[test]
    fn grid_angle_follows_the_local_mode() {
        for mode in Mode::ALL {
            let expected = if mode == Mode::Xy45 {
                std::f32::consts::FRAC_PI_4
            } else {
                0.0
            };
            assert_eq!(super::grid_angle(mode), expected);
        }
        let compact =
            |source: &str| -> String { source.chars().filter(|ch| !ch.is_whitespace()).collect() };
        let render = compact(include_str!("render.rs"));
        let assignment = "r.grid_angle=crate::engine::grid_angle(";
        let angle = render.find(assignment).unwrap();
        let flip = render.find("ifletSome(f)=flip.as_mut()").unwrap();
        assert!(angle > flip);
        assert!(render[flip..angle].contains("computer.mode=mode_from_index(f.pending_mode);"));
        let arguments = render[angle..]
            .split_once(';')
            .unwrap()
            .0
            .strip_prefix(assignment)
            .unwrap()
            .strip_suffix(')')
            .unwrap()
            .trim_end_matches(',');
        assert_eq!(arguments, "computer.mode");
    }

    #[test]
    fn the_scope_stands_in_the_rectangle_a_room_leaves_it() {
        let whole = (0, 0, 1080, 2340);
        assert_eq!(super::scope_viewport(None, 1080, 2340), whole);
        // Upright, a room below: the strip above it.
        assert_eq!(
            super::scope_viewport(Some([0, 0, 1080, 700]), 1080, 2340),
            (0, 0, 1080, 700)
        );
        // Sideways, a room on the right: the square on the left.
        assert_eq!(
            super::scope_viewport(Some([0, 0, 1080, 1080]), 2340, 1080),
            (0, 0, 1080, 1080)
        );
        // No width or no height is how the caller gives the whole surface back.
        assert_eq!(super::scope_viewport(Some([0, 0, 0, 0]), 1080, 2340), whole);
        assert_eq!(
            super::scope_viewport(Some([10, 10, 500, 0]), 1080, 2340),
            whole
        );
        // A rectangle from before a turn is cut to the surface it meets now...
        assert_eq!(
            super::scope_viewport(Some([0, 0, 1080, 700]), 2340, 1080),
            (0, 0, 1080, 700)
        );
        assert_eq!(
            super::scope_viewport(Some([600, 900, 1080, 700]), 1080, 2340),
            (600, 900, 480, 700)
        );
        // ...and one that falls off it, or leaves a sliver, gives the whole surface.
        assert_eq!(
            super::scope_viewport(Some([1080, 0, 500, 500]), 1080, 2340),
            whole
        );
        assert_eq!(
            super::scope_viewport(Some([0, 2340, 500, 500]), 1080, 2340),
            whole
        );
        assert_eq!(
            super::scope_viewport(Some([1040, 0, 500, 500]), 1080, 2340),
            whole
        );
        assert_eq!(
            super::scope_viewport(Some([0, 0, 47, 500]), 1080, 2340),
            whole
        );
        assert_eq!(
            super::scope_viewport(Some([0, 0, 48, 48]), 1080, 2340),
            (0, 0, 48, 48)
        );
        // A surface with no size still gives the renderer one pixel to hold.
        assert_eq!(super::scope_viewport(None, 0, 0), (0, 0, 1, 1));

        // The renderer asks this once a frame and draws where it says.
        let compact =
            |source: &str| -> String { source.chars().filter(|ch| !ch.is_whitespace()).collect() };
        let render = compact(include_str!("render.rs"));
        assert!(
            render.contains(
                "crate::engine::scope_viewport(scope_rect,a.config.width,a.config.height)"
            )
        );
        assert!(render.contains("(vxasf32,vyasf32,w,h),Some(wgpu::Color::BLACK)"));
        assert!(include_str!("jni_glue.rs").contains("crate::render::Cmd::SetScopeRect"));
    }

    #[test]
    fn manual_gain_disarms_auto_and_lands_exactly() {
        let mut ag = super::AutoGain::new(1.0);
        ag.set_auto(true, 1.0);
        ag.update(0.25);
        assert!(ag.enabled());
        assert_eq!(ag.set_manual(2.4), 2.4);
        assert!(!ag.enabled());
        assert_eq!(ag.update(0.01), None);
    }
}
