//! phosphor-mobil3-core — the Rust side of the app: engine glue now, render thread,
//! deck, and sources as the milestones land. Host-testable logic stays cfg-free;
//! everything JNI lives behind `cfg(target_os = "android")` in `jni_glue`.

#[cfg(any(all(target_os = "android", debug_assertions), test))]
mod click_tap;
#[cfg(any(target_os = "android", test))]
mod deck_activation;
#[cfg(any(target_os = "android", test))]
mod deck_close;
#[cfg(any(target_os = "android", test))]
mod deck_events;
pub mod engine;
pub mod hdr;
pub mod selftest;

#[cfg(target_os = "android")]
pub mod deck;

#[cfg(target_os = "android")]
#[cfg(target_os = "android")]
pub mod render;

#[cfg(target_os = "android")]
mod jni_glue;
