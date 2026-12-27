use std::f64::consts::PI;
use std::fmt::Write;
use std::sync::{OnceLock, RwLock};

use crate::hash::{fx_map, FxHashMap};

const K_RAD: f64 = PI / 180.0;
const K_R: f64 = 6_371_000.0;
const IST_OFFSET_SEC: i64 = 3 * 3600; // Europe/Istanbul is permanently UTC+3
const STALE_TRACK_MS: i64 = 2 * 3600 * 1000;

struct Track {
    lat: f64,
    lon: f64,
    ts: i64,
    speed: f64,
    heading: f64,
}

fn tracks() -> &'static RwLock<FxHashMap<String, Track>> {
    static TRACKS: OnceLock<RwLock<FxHashMap<String, Track>>> = OnceLock::new();
    TRACKS.get_or_init(|| RwLock::new(fx_map()))
}

#[inline]
fn metres(la1: f64, lo1: f64, la2: f64, lo2: f64) -> f64 {
    let x = (lo2 - lo1) * K_RAD * (((la1 + la2) * 0.5) * K_RAD).cos();
    let y = (la2 - la1) * K_RAD;
    (x * x + y * y).sqrt() * K_R
}

/// Howard Hinnant's exact civil date to days since Unix epoch (1970-01-01).
#[inline]
fn days_from_civil(y: i64, m: i64, d: i64) -> i64 {
    let y = if m <= 2 { y - 1 } else { y };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = y - era * 400;
    let mp = if m > 2 { m - 3 } else { m + 9 };
    let doy = (153 * mp + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + doe - 719_468
}

#[inline]
fn parse_u32_slice(b: &[u8]) -> Option<u32> {
    if b.is_empty() {
        return None;
    }
    let mut v = 0u32;
    for &c in b {
        if !c.is_ascii_digit() {
            return None;
        }
        v = v.checked_mul(10)?.checked_add((c - b'0') as u32)?;
    }
    Some(v)
}

/// Parses "YYYY-MM-DD[ T]HH:MM:SS" or trailing "HH:MM:SS" in Europe/Istanbul (UTC+3) with zero Regex/Calendar.
fn parse_ts_ms(s: &str, now_ms: i64) -> i64 {
    let b = s.as_bytes();
    if b.len() >= 19 {
        for i in 0..=b.len() - 19 {
            if b[i + 4] == b'-'
                && b[i + 7] == b'-'
                && (b[i + 10] == b' ' || b[i + 10] == b'T')
                && b[i + 13] == b':'
                && b[i + 16] == b':'
            {
                if let (Some(y), Some(mo), Some(d), Some(h), Some(mi), Some(se)) = (
                    parse_u32_slice(&b[i..i + 4]),
                    parse_u32_slice(&b[i + 5..i + 7]),
                    parse_u32_slice(&b[i + 8..i + 10]),
                    parse_u32_slice(&b[i + 11..i + 13]),
                    parse_u32_slice(&b[i + 14..i + 16]),
                    parse_u32_slice(&b[i + 17..i + 19]),
                ) {
                    if (1..=12).contains(&mo) && (1..=31).contains(&d) && h < 24 && mi < 60 && se < 60 {
                        let days = days_from_civil(y as i64, mo as i64, d as i64);
                        let local_sec = days * 86_400 + (h as i64) * 3600 + (mi as i64) * 60 + (se as i64);
                        return (local_sec - IST_OFFSET_SEC) * 1000;
                    }
                }
            }
        }
    }
    if b.len() >= 8 {
        let tail = &b[b.len() - 8..];
        if tail[2] == b':' && tail[5] == b':' {
            if let (Some(h), Some(mi), Some(se)) = (
                parse_u32_slice(&tail[0..2]),
                parse_u32_slice(&tail[3..5]),
                parse_u32_slice(&tail[6..8]),
            ) {
                if h < 24 && mi < 60 && se < 60 {
                    let now_local_sec = now_ms / 1000 + IST_OFFSET_SEC;
                    let day_start = now_local_sec.div_euclid(86_400) * 86_400;
                    let mut ts = (day_start + (h as i64) * 3600 + (mi as i64) * 60 + (se as i64) - IST_OFFSET_SEC) * 1000;
                    if ts - now_ms > 5 * 60_000 {
                        ts -= 86_400_000;
                    }
                    return ts;
                }
            }
        }
    }
    now_ms
}

#[inline]
fn format_hhmm(ts_ms: i64, out: &mut String) {
    let local_sec = (ts_ms / 1000 + IST_OFFSET_SEC).rem_euclid(86_400);
    let h = local_sec / 3600;
    let m = (local_sec % 3600) / 60;
    let _ = write!(out, "{:02}:{:02}", h, m);
}

#[inline]
fn skip_ws(b: &[u8], i: &mut usize) {
    while *i < b.len() && matches!(b[*i], b' ' | b'\t' | b'\r' | b'\n') {
        *i += 1;
    }
}

fn read_json_string(b: &[u8], i: &mut usize) -> Option<String> {
    if *i >= b.len() || b[*i] != b'"' {
        return None;
    }
    *i += 1;
    let start = *i;
    let mut has_esc = false;
    while *i < b.len() {
        let c = b[*i];
        if c == b'"' {
            let slice = &b[start..*i];
            *i += 1;
            if !has_esc {
                return std::str::from_utf8(slice).ok().map(|s| s.to_string());
            }
            let mut out = String::with_capacity(slice.len());
            let mut j = 0usize;
            while j < slice.len() {
                if slice[j] == b'\\' && j + 1 < slice.len() {
                    j += 1;
                    match slice[j] {
                        b'"' => out.push('"'),
                        b'\\' => out.push('\\'),
                        b'/' => out.push('/'),
                        b'n' => out.push('\n'),
                        b'r' => out.push('\r'),
                        b't' => out.push('\t'),
                        b'u' if j + 4 < slice.len() => {
                            if let Ok(hex) = std::str::from_utf8(&slice[j + 1..j + 5]) {
                                if let Ok(code) = u32::from_str_radix(hex, 16) {
                                    if let Some(ch) = char::from_u32(code) {
                                        out.push(ch);
                                    }
                                }
                            }
                            j += 4;
                        }
                        other => out.push(other as char),
                    }
                } else {
                    out.push(slice[j] as char);
                }
                j += 1;
            }
            return Some(out);
        }
        if c == b'\\' {
            has_esc = true;
            *i += 1;
        }
        *i += 1;
    }
    None
}

fn read_json_value_as_string(b: &[u8], i: &mut usize) -> Option<String> {
    skip_ws(b, i);
    if *i >= b.len() {
        return None;
    }
    match b[*i] {
        b'"' => read_json_string(b, i),
        b'n' => {
            if b[*i..].starts_with(b"null") {
                *i += 4;
            } else {
                while *i < b.len() && !matches!(b[*i], b',' | b'}' | b']') {
                    *i += 1;
                }
            }
            None
        }
        b'{' | b'[' => {
            let mut depth = 0i32;
            let mut in_str = false;
            while *i < b.len() {
                let c = b[*i];
                if in_str {
                    if c == b'\\' {
                        *i += 1;
                    } else if c == b'"' {
                        in_str = false;
                    }
                } else {
                    match c {
                        b'"' => in_str = true,
                        b'{' | b'[' => depth += 1,
                        b'}' | b']' => {
                            depth -= 1;
                            if depth == 0 {
                                *i += 1;
                                break;
                            }
                        }
                        _ => {}
                    }
                }
                *i += 1;
            }
            None
        }
        _ => {
            let start = *i;
            while *i < b.len() && !matches!(b[*i], b',' | b'}' | b']' | b' ' | b'\r' | b'\n' | b'\t') {
                *i += 1;
            }
            std::str::from_utf8(&b[start..*i])
                .ok()
                .map(|s| s.to_string())
        }
    }
}

#[inline]
fn sanitize_field(s: &str, out: &mut String) {
    for c in s.chars() {
        if c != '\x1e' && c != '\x1f' {
            out.push(c);
        }
    }
}

#[inline]
fn key_contains(key_lower: &str, needles: &[&str]) -> bool {
    needles.iter().any(|n| key_lower.contains(n))
}

/// Extracts and XML-unescapes the payload inside `<{method}Result>...</{method}Result>`.
pub fn extract_soap_result(xml: &str, method: &str) -> String {
    let Some(s) = xml.find("Result>") else {
        return String::new();
    };
    let start = s + 7;
    let end_tag = format!("</{}Result>", method);
    let Some(end) = xml.rfind(&end_tag) else {
        return String::new();
    };
    if end < start {
        return String::new();
    }
    let inner = &xml[start..end];
    if inner.starts_with('<') {
        return inner.to_string();
    }
    let mut out = String::with_capacity(inner.len());
    let b = inner.as_bytes();
    let mut i = 0usize;
    while i < b.len() {
        if b[i] == b'&' {
            let rest = &inner[i..];
            if rest.starts_with("&lt;") {
                out.push('<');
                i += 4;
            } else if rest.starts_with("&gt;") {
                out.push('>');
                i += 4;
            } else if rest.starts_with("&quot;") {
                out.push('"');
                i += 6;
            } else if rest.starts_with("&apos;") {
                out.push('\'');
                i += 6;
            } else if rest.starts_with("&amp;") {
                out.push('&');
                i += 5;
            } else {
                out.push('&');
                i += 1;
            }
        } else {
            if let Some(ch) = inner[i..].chars().next() {
                out.push(ch);
                i += ch.len_utf8();
            } else {
                break;
            }
        }
    }
    out
}

/// Parses live İETT vehicle JSON array in Rust, updates speed/heading tracks, evicts stale tracks,
/// and returns compact `\x1e`-delimited records with `\x1f`-delimited fields:
/// door, lat, lon, speed, hhmm, hat, yon, stopCode, plaka, operator, yonText, heading, ts, guz
pub fn parse_vehicles(json: &str, hat_filter: &str, now_ms: i64) -> String {
    let b = json.as_bytes();
    let mut i = 0usize;
    skip_ws(b, &mut i);
    if i >= b.len() || b[i] != b'[' {
        return String::new();
    }
    i += 1;

    let mut tmap = tracks().write().unwrap_or_else(|e| e.into_inner());
    // Evict stale buses so memory never grows unboundedly
    if tmap.len() > 8000 {
        tmap.retain(|_, tr| now_ms - tr.ts <= STALE_TRACK_MS);
    }

    let is_fleet = hat_filter.is_empty();
    let mut out = String::with_capacity(b.len() / 2 + 64);
    let mut first_rec = true;

    loop {
        skip_ws(b, &mut i);
        if i >= b.len() || b[i] == b']' {
            break;
        }
        if b[i] == b',' {
            i += 1;
            continue;
        }
        if b[i] != b'{' {
            break;
        }
        i += 1;

        let mut lon: Option<f64> = None;
        let mut lat: Option<f64> = None;
        let mut time_str = String::new();
        let mut door = String::new();
        let mut guz = String::new();
        let mut yon_raw = String::new();
        let mut hat_kodu = String::new();
        let mut yakin_durak = String::new();
        let mut plaka = String::new();
        let mut operator = String::new();

        loop {
            skip_ws(b, &mut i);
            if i >= b.len() || b[i] == b'}' {
                if i < b.len() {
                    i += 1;
                }
                break;
            }
            if b[i] == b',' {
                i += 1;
                continue;
            }
            let Some(key_raw) = read_json_string(b, &mut i) else {
                break;
            };
            skip_ws(b, &mut i);
            if i < b.len() && b[i] == b':' {
                i += 1;
            }
            let val_opt = read_json_value_as_string(b, &mut i);
            let Some(val) = val_opt else {
                continue;
            };
            if val.is_empty() || val == "null" || val.trim().is_empty() {
                continue;
            }
            let kl = key_raw.to_ascii_lowercase();
            if lon.is_none() && key_contains(&kl, &["boylam", "xkoor", "lon"]) {
                lon = val.trim().parse::<f64>().ok();
            } else if lat.is_none() && key_contains(&kl, &["enlem", "ykoor", "lat"]) {
                lat = val.trim().parse::<f64>().ok();
            } else if time_str.is_empty() && key_contains(&kl, &["son_konum", "saat", "zaman"]) {
                time_str = val;
            } else if door.is_empty() && key_contains(&kl, &["kapino", "kapi"]) {
                door = val;
            } else if guz.is_empty() && kl.contains("guzergah") {
                guz = val;
            } else if yon_raw.is_empty() && kl.contains("yon") {
                yon_raw = val;
            } else if hat_kodu.is_empty() && key_contains(&kl, &["hatkodu", "hat_kodu"]) {
                hat_kodu = val;
            } else if yakin_durak.is_empty() && key_contains(&kl, &["yakindurak", "enyakin"]) {
                yakin_durak = val;
            } else if plaka.is_empty() && kl.contains("plaka") {
                plaka = val;
            } else if operator.is_empty() && kl.contains("operator") {
                operator = val;
            }
        }

        let (Some(la), Some(lo)) = (lat, lon) else {
            continue;
        };
        let ts = if time_str.is_empty() {
            now_ms
        } else {
            parse_ts_ms(&time_str, now_ms)
        };
        if is_fleet && now_ms - ts > 15 * 60_000 {
            continue;
        }
        if door.is_empty() {
            door.push('?');
        }

        let mut speed = -1.0f64;
        let mut heading = 0.0f64;
        if let Some(prev) = tmap.get_mut(&door) {
            speed = prev.speed;
            heading = prev.heading;
            if ts > prev.ts {
                let dt = (ts - prev.ts) as f64 / 1000.0;
                let d = metres(prev.lat, prev.lon, la, lo);
                if (4.0..=300.0).contains(&dt) {
                    let inst = (d / dt * 3.6).min(90.0);
                    speed = if prev.speed < 0.0 {
                        inst
                    } else {
                        prev.speed * 0.4 + inst * 0.6
                    };
                    if d > 12.0 {
                        let dx = (lo - prev.lon) * K_RAD * (la * K_RAD).cos();
                        let dy = (la - prev.lat) * K_RAD;
                        heading = (dx.atan2(dy).to_degrees() + 360.0) % 360.0;
                    }
                }
                prev.lat = la;
                prev.lon = lo;
                prev.ts = ts;
                prev.speed = speed;
                prev.heading = heading;
            }
        } else {
            tmap.insert(
                door.clone(),
                Track {
                    lat: la,
                    lon: lo,
                    ts,
                    speed: -1.0,
                    heading: 0.0,
                },
            );
        }

        let yon = if yon_raw.chars().count() == 1 {
            yon_raw.as_str()
        } else if let Some(part) = guz.split('_').nth(1) {
            if part.chars().count() == 1 {
                part
            } else {
                ""
            }
        } else {
            ""
        };
        let yon_text = if yon_raw.chars().count() > 1 {
            yon_raw.as_str()
        } else {
            ""
        };
        let hat = if !hat_kodu.is_empty() {
            hat_kodu.as_str()
        } else {
            hat_filter
        };
        let stop_digits: String = yakin_durak.chars().filter(|c| c.is_ascii_digit()).collect();

        if !first_rec {
            out.push('\x1e');
        }
        first_rec = false;
        sanitize_field(&door, &mut out);
        let _ = write!(out, "\x1f{:.6}\x1f{:.6}\x1f{:.2}\x1f", la, lo, speed);
        format_hhmm(ts, &mut out);
        out.push('\x1f');
        sanitize_field(hat, &mut out);
        out.push('\x1f');
        sanitize_field(yon, &mut out);
        out.push('\x1f');
        out.push_str(&stop_digits);
        out.push('\x1f');
        sanitize_field(&plaka, &mut out);
        out.push('\x1f');
        sanitize_field(&operator, &mut out);
        out.push('\x1f');
        sanitize_field(yon_text, &mut out);
        let _ = write!(out, "\x1f{:.1}\x1f{}\x1f", heading, ts);
        sanitize_field(&guz, &mut out);
    }

    out
}
