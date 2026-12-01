//! HDR beam: the rules that do not need a device.
//!
//! The scope draws into an 8-bit sRGB surface by default, where 1.0 is the brightest a
//! pixel can be. When the driver offers a 16-bit float surface, Android reads it as
//! linear extended sRGB: 1.0 is still SDR white, and a value above 1.0 is brighter than
//! white on a panel that has the headroom. The beam and its flash are lifted above 1.0.
//! The graticule and the background stay at SDR level, so only the trace gains light.

use phosphor_beam::Theme;

/// The float surface format that carries values above SDR white.
pub const FLOAT_FORMAT: wgpu::TextureFormat = wgpu::TextureFormat::Rgba16Float;

/// 1.0 is SDR white: the float surface with no lift.
pub const BOOST_MIN: f32 = 1.0;
pub const BOOST_MAX: f32 = 8.0;

/// No surface has been configured yet.
pub const STATE_UNKNOWN: u8 = 0;
/// The driver does not offer the float surface. The switch has no effect.
pub const STATE_NOT_OFFERED: u8 = 1;
/// The driver offers the float surface and the scope draws in SDR.
pub const STATE_OFFERED: u8 = 2;
/// The scope draws into the float surface.
pub const STATE_ACTIVE: u8 = 3;

/// A saved or requested boost, held inside the supported range.
pub fn boost(requested: f32) -> f32 {
    if requested.is_finite() {
        requested.clamp(BOOST_MIN, BOOST_MAX)
    } else {
        BOOST_MIN
    }
}

/// The surface format for this switch position: the float format when HDR is on and the
/// driver offers it, otherwise the first sRGB format, otherwise the first format offered.
pub fn pick_format(offered: &[wgpu::TextureFormat], hdr_on: bool) -> wgpu::TextureFormat {
    if hdr_on && offered.contains(&FLOAT_FORMAT) {
        return FLOAT_FORMAT;
    }
    offered
        .iter()
        .find(|f| f.is_srgb())
        .copied()
        .unwrap_or(offered[0])
}

pub fn state(offered: &[wgpu::TextureFormat], in_use: wgpu::TextureFormat) -> u8 {
    if in_use == FLOAT_FORMAT {
        STATE_ACTIVE
    } else if offered.contains(&FLOAT_FORMAT) {
        STATE_OFFERED
    } else {
        STATE_NOT_OFFERED
    }
}

/// The factor for a theme colour. The composite shader decodes theme colours with
/// `pow(c, 2.2)` and has no upper clamp, so this factor becomes `boost` in linear light.
pub fn theme_gain(boost_linear: f32) -> f32 {
    boost(boost_linear).powf(1.0 / 2.2)
}

/// The theme with its beam and flash lifted. Grid and background do not change.
pub fn boosted(theme: Theme, boost_linear: f32) -> Theme {
    let gain = theme_gain(boost_linear);
    Theme {
        beam_color: theme.beam_color.map(|c| c * gain),
        flash_color: theme.flash_color.map(|c| c * gain),
        ..theme
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use wgpu::TextureFormat as F;

    // The list the Galaxy S25 (Adreno 830, Vulkan) reported on 2026-12-01.
    const S25: [F; 4] = [
        F::Rgba8UnormSrgb,
        F::Rgba8Unorm,
        F::Rgba16Float,
        F::Rgb10a2Unorm,
    ];

    #[test]
    fn off_keeps_the_srgb_surface() {
        assert_eq!(pick_format(&S25, false), F::Rgba8UnormSrgb);
        assert_eq!(state(&S25, F::Rgba8UnormSrgb), STATE_OFFERED);
    }

    #[test]
    fn on_takes_the_float_surface_when_offered() {
        assert_eq!(pick_format(&S25, true), F::Rgba16Float);
        assert_eq!(state(&S25, F::Rgba16Float), STATE_ACTIVE);
    }

    #[test]
    fn on_without_the_float_surface_changes_nothing() {
        let plain = [F::Rgba8Unorm, F::Rgba8UnormSrgb];
        assert_eq!(pick_format(&plain, true), pick_format(&plain, false));
        assert_eq!(pick_format(&plain, true), F::Rgba8UnormSrgb);
        assert_eq!(state(&plain, F::Rgba8UnormSrgb), STATE_NOT_OFFERED);
    }

    #[test]
    fn no_srgb_format_falls_back_to_the_first() {
        let odd = [F::Rgba8Unorm, F::Rgb10a2Unorm];
        assert_eq!(pick_format(&odd, false), F::Rgba8Unorm);
    }

    #[test]
    fn boost_stays_in_range() {
        assert_eq!(boost(0.2), BOOST_MIN);
        assert_eq!(boost(3.0), 3.0);
        assert_eq!(boost(99.0), BOOST_MAX);
        assert_eq!(boost(f32::NAN), BOOST_MIN);
        assert_eq!(boost(f32::INFINITY), BOOST_MIN);
    }

    #[test]
    fn the_shader_decode_turns_the_gain_into_the_boost() {
        for b in [1.0_f32, 2.0, 3.0, 8.0] {
            let linear = theme_gain(b).powf(2.2);
            assert!((linear - b).abs() < 1e-3, "boost {b} became {linear}");
        }
    }

    #[test]
    fn only_beam_and_flash_are_lifted() {
        let base = phosphor_beam::THEME_PRESETS[0].1;
        let lifted = boosted(base, 4.0);
        let gain = theme_gain(4.0);
        assert_eq!(lifted.grid_color, base.grid_color);
        assert_eq!(lifted.background_color, base.background_color);
        for i in 0..3 {
            assert!((lifted.beam_color[i] - base.beam_color[i] * gain).abs() < 1e-6);
            assert!((lifted.flash_color[i] - base.flash_color[i] * gain).abs() < 1e-6);
        }
    }

    #[test]
    fn a_boost_of_one_changes_nothing() {
        let base = phosphor_beam::THEME_PRESETS[1].1;
        let same = boosted(base, 1.0);
        assert_eq!(same.beam_color, base.beam_color);
        assert_eq!(same.flash_color, base.flash_color);
    }
}
