//! %APPDATA%\FelineUI\catpet.ini, shared with Feline Studio / Settings / games (CatPet helpers).
//! Kept as ordered key=value lines so keys this app doesn't know survive a save.

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Ini { lines: Vec<(String, String)> }

impl Ini {
    pub fn parse(text: &str) -> Ini {
        let mut lines: Vec<(String, String)> = vec![];
        for raw in text.lines() {
            let Some(i) = raw.find('=') else { continue };
            if i == 0 { continue; }
            let (k, v) = (raw[..i].trim().to_string(), raw[i + 1..].trim().to_string());
            if let Some(e) = lines.iter_mut().find(|(kk, _)| *kk == k) { e.1 = v; } else { lines.push((k, v)); }
        }
        Ini { lines }
    }
    pub fn to_text(&self) -> String { self.lines.iter().map(|(k, v)| format!("{k}={v}\r\n")).collect() }
    pub fn get(&self, k: &str) -> Option<&str> { self.lines.iter().find(|(kk, _)| kk == k).map(|(_, v)| v.as_str()) }
    pub fn set(&mut self, k: &str, v: impl Into<String>) {
        let v = v.into();
        if let Some(e) = self.lines.iter_mut().find(|(kk, _)| kk == k) { e.1 = v; } else { self.lines.push((k.into(), v)); }
    }
    pub fn remove(&mut self, k: &str) { self.lines.retain(|(kk, _)| kk != k); }
    pub fn flag(&self, k: &str, def: bool) -> bool { self.get(k).map(|v| v == "1").unwrap_or(def) }
    pub fn set_flag(&mut self, k: &str, v: bool) { self.set(k, if v { "1" } else { "0" }); }
    pub fn int(&self, k: &str, def: i32, lo: i32, hi: i32) -> i32 { self.get(k).and_then(|v| v.parse().ok()).unwrap_or(def).clamp(lo, hi) }
    pub fn num(&self, k: &str) -> f64 { self.get(k).and_then(|v| v.parse::<f64>().ok()).unwrap_or(0.0).max(0.0) }
    pub fn str_or<'a>(&'a self, k: &str, def: &'a str) -> &'a str { self.get(k).filter(|v| !v.is_empty()).unwrap_or(def) }

    // ---- typed view (same defaults and limits as CatPet's Settings.cs) ----
    pub fn cats(&self) -> Vec<String> {
        let v: Vec<String> = self.get("cats").unwrap_or("Orange Tabby").split('|').filter(|s| !s.is_empty()).map(String::from).collect();
        if v.is_empty() { vec!["Orange Tabby".into()] } else { v }
    }
    pub fn set_cats(&mut self, c: &[String]) { self.set("cats", c.join("|")); }
    pub fn scale(&self) -> i32 { self.int("scale", 3, 1, 6) }
    pub fn sound(&self) -> bool { self.flag("sound", true) }
    pub fn follow(&self) -> bool { self.flag("chase", true) }
    pub fn typing(&self) -> bool { self.flag("typing", true) }
    pub fn privacy(&self) -> bool { self.flag("privacy", true) }
    pub fn alerts(&self) -> bool { self.flag("alerts", true) }
    pub fn dnd(&self) -> bool { self.flag("dnd", false) }
    pub fn nap_seconds(&self) -> i32 { self.int("nap", 120, 30, 3600) }
    pub fn corner(&self) -> &str { match self.get("corner") { Some("left") => "left", Some("free") => "free", _ => "right" } }
    pub fn needs(&self) -> bool { self.flag("needs", true) }
    pub fn hunger_minutes(&self) -> f64 { self.int("hunger", 120, 15, 600) as f64 }
    pub fn play_minutes(&self) -> f64 { self.int("play", 180, 15, 600) as f64 }
    pub fn mouse_chase(&self) -> bool { self.flag("mousechase", true) }
    pub fn chase_minutes(&self) -> f64 { self.int("chaseevery", 30, 5, 240) as f64 }
    pub fn occasions(&self) -> bool { self.flag("occasions", true) }
    /// the user's own cat colours: 6 x RGB
    pub fn custom(&self) -> Option<[u32; 6]> {
        let v = self.get("custom")?; let parts: Vec<&str> = v.split(',').collect();
        if parts.len() != 6 { return None; }
        let mut out = [0u32; 6];
        for (i, p) in parts.iter().enumerate() { out[i] = u32::from_str_radix(p.trim(), 16).ok()? & 0xFFFFFF; }
        Some(out)
    }
    pub fn custom_pattern(&self) -> &str { self.str_or("custompattern", "Tabby") }

    /// What the Feline UI shell reads: same JSON as CatPet's Settings.BridgeJson.
    pub fn bridge_json(&self, occasion: Option<(&str, &str, &str)>) -> String {
        let occ_on = self.occasions();
        let (id, wl, wd) = match (occ_on, occasion) { (true, Some(o)) => o, _ => ("", "@catos/wallpaper-day", "@catos/wallpaper-night") };
        let esc = |v: &str| v.replace('\\', "\\\\").replace('"', "\\\"");
        let b = |v: bool| if v { "true" } else { "false" };
        let look = match self.get("look") { Some("light") => "light", Some("dark") => "dark", _ => "auto" };
        let snow = match self.get("snow") { Some("off") => "off", Some("more") => "more", _ => "light" };
        let lite = match self.get("lite") { Some("on") => "on", Some("off") => "off", _ => "auto" };
        let wall = |k: &str, d: &str| { let v = self.str_or(k, d); if v == "own" || v.starts_with("@catos/wallpaper-") { v.to_string() } else { d.to_string() } };
        format!(
            "{{\n  \"glass\": {},\n  \"realBlur\": {},\n  \"look\": \"{}\",\n  \"occasions\": {},\n  \"occasion\": \"{}\",\n  \"wallpaperLight\": \"{}\",\n  \"wallpaperDark\": \"{}\",\n  \"autoUpdate\": {},\n  \"baseLight\": \"{}\",\n  \"baseDark\": \"{}\",\n  \"snow\": \"{}\",\n  \"magnify\": {},\n  \"lite\": \"{}\",\n  \"ownWallpaper\": \"{}\"\n}}\n",
            self.int("glass", 60, 0, 100), b(self.flag("realblur", false)), look, b(occ_on), id, wl, wd, b(self.flag("autoupdate", true)),
            esc(&wall("walllight", "@catos/wallpaper-day")), esc(&wall("walldark", "@catos/wallpaper-night")), snow, b(self.flag("magnify", true)), lite,
            esc(self.get("ownwallpaper").unwrap_or("")),
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn keeps_unknown_keys_and_order() {
        let mut i = Ini::parse("cats=Black|White\r\nfuture=42\r\nscale=9\r\n");
        assert_eq!(i.cats(), vec!["Black", "White"]); assert_eq!(i.scale(), 6, "clamped like CatPet");
        i.set_flag("sound", false);
        assert_eq!(i.to_text(), "cats=Black|White\r\nfuture=42\r\nscale=9\r\nsound=0\r\n");
    }
    #[test]
    fn defaults_like_catpet() {
        let i = Ini::parse("");
        assert_eq!(i.cats(), vec!["Orange Tabby"]); assert_eq!(i.scale(), 3); assert!(i.sound()); assert!(!i.dnd()); assert_eq!(i.nap_seconds(), 120); assert_eq!(i.corner(), "right");
    }
    #[test]
    fn custom_colours() {
        let i = Ini::parse("custom=00F28C38,00FFE3C4,00C9651E,007BC96F,00F28C38,00C9651E");
        assert_eq!(i.custom().unwrap()[0], 0xF28C38);
        assert!(Ini::parse("custom=1,2").custom().is_none());
    }
    #[test]
    fn bridge_matches_catpet_format() {
        let i = Ini::parse("glass=45\nsnow=more\nlite=on\nwalllight=@catos/wallpaper-sunset\n");
        let j = i.bridge_json(Some(("christmas", "@catos/wallpaper-christmas-day", "@catos/wallpaper-christmas-night")));
        assert!(j.starts_with("{\n  \"glass\": 45,\n"));
        assert!(j.contains("\"occasion\": \"christmas\""));
        assert!(j.contains("\"baseLight\": \"@catos/wallpaper-sunset\""));
        assert!(j.contains("\"snow\": \"more\""));
        assert!(j.contains("\"lite\": \"on\""));
        assert!(j.ends_with("\"ownWallpaper\": \"\"\n}\n"));
    }
}
