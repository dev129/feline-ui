//! Feline UI cat buddy (native). Replaces CatPet's always-running .NET part; Feline Studio,
//! Settings and the games still open on demand through CatPet.exe.
#![cfg_attr(windows, windows_subsystem = "windows")]

mod art;
mod logic;
mod settings;
#[cfg(windows)]
mod win;

#[cfg(windows)]
fn main() { std::process::exit(win::run(std::env::args().skip(1).collect())); }

#[cfg(not(windows))]
fn main() { eprintln!("feline-cat runs on Windows only"); }
