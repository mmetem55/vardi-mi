use std::f64::consts::PI;
use std::sync::{OnceLock, RwLock};

use crate::hash::{fx_map, FxHashMap};

const K_CELL: f64 = 0.01; // ~1.1 km grid cell
const K_VCELL: f64 = 0.002; // ~220 m traffic vertex cell
const K_R: f64 = 6_371_000.0;
const K_RAD: f64 = PI / 180.0;

pub struct GeoState {
    lat: Vec<f64>,
    lon: Vec<f64>,
    grid: FxHashMap<i64, Vec<i32>>,
    seg_id: Vec<i32>,
    seg_off: Vec<i32>,
    v_seg: Vec<i32>,
    v_lat: Vec<f32>,
    v_lon: Vec<f32>,
    v_grid: FxHashMap<i64, Vec<i32>>,
}

impl GeoState {
    fn new() -> Self {
        Self {
            lat: Vec::new(),
            lon: Vec::new(),
            grid: fx_map(),
            seg_id: Vec::new(),
            seg_off: Vec::new(),
            v_seg: Vec::new(),
            v_lat: Vec::new(),
            v_lon: Vec::new(),
            v_grid: fx_map(),
        }
    }
}

fn state() -> &'static RwLock<GeoState> {
    static STATE: OnceLock<RwLock<GeoState>> = OnceLock::new();
    STATE.get_or_init(|| RwLock::new(GeoState::new()))
}

#[inline]
fn key(cx: i32, cy: i32) -> i64 {
    ((cx as i64) << 32) ^ (cy as u32 as i64)
}

#[inline]
fn cell_of(v: f64) -> i32 {
    (v / K_CELL).floor() as i32
}

#[inline]
fn vcell(v: f64) -> i32 {
    (v / K_VCELL).floor() as i32
}

#[inline]
fn dist(la1: f64, lo1: f64, la2: f64, lo2: f64) -> f64 {
    let x = (lo2 - lo1) * K_RAD * ((la1 + la2) * 0.5 * K_RAD).cos();
    let y = (la2 - la1) * K_RAD;
    (x * x + y * y).sqrt() * K_R
}

#[inline]
fn project_along(
    la: &[f64],
    lo: &[f64],
    blat: f64,
    blon: f64,
    hint: i32,
    hint_lo: i32,
    hint_hi: i32,
) -> (usize, f64) {
    let n = la.len();
    let mut j0 = 0usize;
    let mut j1 = n - 2;
    if hint >= 0 {
        j0 = (hint - hint_lo).max(0) as usize;
        j1 = (hint + hint_hi).min((n - 2) as i32) as usize;
        if j0 > j1 {
            j0 = 0;
            j1 = n - 2;
        }
    }
    let mut best = f64::INFINITY;
    let mut best_t = 0.0f64;
    let mut bj = j0;
    for j in j0..=j1 {
        let cl = (la[j] * K_RAD).cos();
        let ax = lo[j] * K_RAD * cl;
        let ay = la[j] * K_RAD;
        let bx = lo[j + 1] * K_RAD * cl;
        let by = la[j + 1] * K_RAD;
        let px = blon * K_RAD * cl;
        let py = blat * K_RAD;
        let vx = bx - ax;
        let vy = by - ay;
        let l2 = vx * vx + vy * vy;
        let t = if l2 > 0.0 {
            (((px - ax) * vx + (py - ay) * vy) / l2).clamp(0.0, 1.0)
        } else {
            0.0
        };
        let dx = px - (ax + t * vx);
        let dy = py - (ay + t * vy);
        let d2 = dx * dx + dy * dy;
        if d2 < best {
            best = d2;
            best_t = t;
            bj = j;
        }
    }
    (bj, best_t)
}

fn seg_near(g: &GeoState, lat: f64, lon: f64, max_m: f64) -> i32 {
    let cx = vcell(lat);
    let cy = vcell(lon);
    let mut best = -1i32;
    let mut bd = max_m;
    for dx in -1..=1 {
        for dy in -1..=1 {
            if let Some(bucket) = g.v_grid.get(&key(cx + dx, cy + dy)) {
                for &v in bucket {
                    let idx = v as usize;
                    let d = dist(lat, lon, g.v_lat[idx] as f64, g.v_lon[idx] as f64);
                    if d < bd {
                        bd = d;
                        best = g.v_seg[idx];
                    }
                }
            }
        }
    }
    best
}

fn leg_speed(
    g: &GeoState,
    la1: f64,
    lo1: f64,
    la2: f64,
    lo2: f64,
    spd: &[f32],
    len: f64,
) -> f64 {
    let n = ((len / 120.0) as i32).max(1);
    let mut inv = 0.0f64;
    let mut k = 0i32;
    let n_seg = spd.len() as i32;
    for i in 0..=n {
        let t = (i as f64) / (n as f64);
        let s = seg_near(g, la1 + (la2 - la1) * t, lo1 + (lo2 - lo1) * t, 45.0);
        if s >= 0 && s < n_seg {
            let v = spd[s as usize];
            if v > 0.0 {
                inv += 1.0 / (v as f64);
                k += 1;
            }
        }
    }
    if k > 0 {
        (k as f64) / inv
    } else {
        -1.0
    }
}

pub fn init_stops(lat: Vec<f64>, lon: Vec<f64>) {
    let mut g = state().write().unwrap_or_else(|e| e.into_inner());
    let n = lat.len().min(lon.len());
    g.grid.clear();
    g.grid.reserve(n / 4 + 16);
    for i in 0..n {
        let k = key(cell_of(lat[i]), cell_of(lon[i]));
        g.grid.entry(k).or_default().push(i as i32);
    }
    for b in g.grid.values_mut() {
        b.shrink_to_fit();
    }
    g.grid.shrink_to_fit();
    g.lat = lat;
    g.lat.shrink_to_fit();
    g.lon = lon;
    g.lon.shrink_to_fit();
}

pub fn nearest(lat: f64, lon: f64, k: i32) -> Vec<i32> {
    if k <= 0 {
        return Vec::new();
    }
    let k_usize = k as usize;
    let g = state().read().unwrap_or_else(|e| e.into_inner());
    let mut cand: Vec<(f64, i32)> = Vec::new();
    let cx = cell_of(lat);
    let cy = cell_of(lon);
    for r in 0i32..=40 {
        for dx in -r..=r {
            for dy in -r..=r {
                if dx.abs().max(dy.abs()) != r {
                    continue;
                }
                if let Some(bucket) = g.grid.get(&key(cx + dx, cy + dy)) {
                    for &i in bucket {
                        let idx = i as usize;
                        cand.push((dist(lat, lon, g.lat[idx], g.lon[idx]), i));
                    }
                }
            }
        }
        if cand.len() >= k_usize && r >= 1 {
            cand.select_nth_unstable_by(k_usize - 1, |a, b| a.0.total_cmp(&b.0));
            if cand[k_usize - 1].0 <= (r as f64) * K_CELL * 111_000.0 * 0.7 {
                break;
            }
        }
    }
    let m = k_usize.min(cand.len());
    if m == 0 {
        return Vec::new();
    }
    if m < cand.len() {
        cand.select_nth_unstable_by(m - 1, |a, b| a.0.total_cmp(&b.0));
    }
    cand[..m].sort_unstable_by(|a, b| a.0.total_cmp(&b.0));
    cand[..m].iter().map(|p| p.1).collect()
}

pub fn in_box(s: f64, w: f64, n: f64, e: f64, max: i32) -> Vec<i32> {
    if max <= 0 {
        return Vec::new();
    }
    let max_u = max as usize;
    let g = state().read().unwrap_or_else(|e| e.into_inner());
    let mut out = Vec::with_capacity(max_u.min(512));
    let mut cx = cell_of(s);
    let cx_end = cell_of(n);
    while cx <= cx_end && out.len() < max_u {
        let mut cy = cell_of(w);
        let cy_end = cell_of(e);
        while cy <= cy_end && out.len() < max_u {
            if let Some(bucket) = g.grid.get(&key(cx, cy)) {
                for &i in bucket {
                    let idx = i as usize;
                    let la = g.lat[idx];
                    let lo = g.lon[idx];
                    if la >= s && la <= n && lo >= w && lo <= e {
                        out.push(i);
                        if out.len() >= max_u {
                            break;
                        }
                    }
                }
            }
            cy += 1;
        }
        cx += 1;
    }
    out
}

pub fn route_distance(rlat: &[f64], rlon: &[f64], target: i32, blat: f64, blon: f64, hint: i32) -> f64 {
    let n = rlat.len().min(rlon.len());
    if n < 2 || target < 0 || (target as usize) >= n {
        return -1.0;
    }
    let mut cum = vec![0.0f64; n];
    for i in 1..n {
        cum[i] = cum[i - 1] + dist(rlat[i - 1], rlon[i - 1], rlat[i], rlon[i]);
    }
    let (bj, bt) = project_along(&rlat[..n], &rlon[..n], blat, blon, hint, 4, 3);
    let best_s = cum[bj] + bt * (cum[bj + 1] - cum[bj]);
    let left = cum[target as usize] - best_s;
    if left < -120.0 {
        -1.0
    } else {
        left.max(0.0)
    }
}

pub fn init_segments(ids: Vec<i32>, offs: Vec<i32>, lat: Vec<f32>, lon: Vec<f32>) {
    let mut g = state().write().unwrap_or_else(|e| e.into_inner());
    let n = ids.len();
    let nv = lat.len().min(lon.len());
    g.v_seg = vec![0i32; nv];
    g.v_grid.clear();
    g.v_grid.reserve(nv / 4 + 16);
    if offs.len() > n {
        for s in 0..n {
            let start = offs[s].max(0) as usize;
            let end = (offs[s + 1].max(0) as usize).min(nv);
            for v in start..end {
                g.v_seg[v] = s as i32;
                let k = key(vcell(lat[v] as f64), vcell(lon[v] as f64));
                g.v_grid.entry(k).or_default().push(v as i32);
            }
        }
    }
    for b in g.v_grid.values_mut() {
        b.shrink_to_fit();
    }
    g.v_grid.shrink_to_fit();
    g.v_seg.shrink_to_fit();
    g.seg_id = ids;
    g.seg_id.shrink_to_fit();
    g.seg_off = offs;
    g.seg_off.shrink_to_fit();
    g.v_lat = lat;
    g.v_lat.shrink_to_fit();
    g.v_lon = lon;
    g.v_lon.shrink_to_fit();
}

pub fn segments_in_box(s: f64, w: f64, n: f64, e: f64, max: i32) -> Vec<i32> {
    if max <= 0 {
        return Vec::new();
    }
    let max_u = max as usize;
    let g = state().read().unwrap_or_else(|e| e.into_inner());
    let mut out = Vec::with_capacity(max_u.min(1024));
    let mut seen = vec![false; g.seg_id.len()];
    let mut cx = vcell(s);
    let cx_end = vcell(n);
    while cx <= cx_end && out.len() < max_u {
        let mut cy = vcell(w);
        let cy_end = vcell(e);
        while cy <= cy_end && out.len() < max_u {
            if let Some(bucket) = g.v_grid.get(&key(cx, cy)) {
                for &v in bucket {
                    let sg = g.v_seg[v as usize] as usize;
                    if sg < seen.len() && !seen[sg] {
                        seen[sg] = true;
                        out.push(sg as i32);
                        if out.len() >= max_u {
                            break;
                        }
                    }
                }
            }
            cy += 1;
        }
        cx += 1;
    }
    out
}

pub fn eta_traffic(
    rlat: &[f64],
    rlon: &[f64],
    target: i32,
    blat: f64,
    blon: f64,
    hint: i32,
    speeds: &[f32],
    sched_min_per_km: f64,
) -> Option<[f64; 4]> {
    let n = rlat.len().min(rlon.len());
    if n < 2 || target < 1 || (target as usize) >= n {
        return None;
    }
    let target_u = target as usize;
    let g = state().read().unwrap_or_else(|e| e.into_inner());
    let mut cum = vec![0.0f64; n];
    for i in 1..n {
        cum[i] = cum[i - 1] + dist(rlat[i - 1], rlon[i - 1], rlat[i], rlon[i]);
    }
    let (bj, bt) = project_along(&rlat[..n], &rlon[..n], blat, blon, hint, 4, 3);
    let bus_s = cum[bj] + bt * (cum[bj + 1] - cum[bj]);
    if cum[target_u] - bus_s < -120.0 {
        return None;
    }
    let mut meters = 0.0f64;
    let mut sched = 0.0f64;
    let mut traffic = 0.0f64;
    let mut known = 0.0f64;
    for k in bj..target_u {
        let len = cum[k + 1] - cum[k];
        let part = if k == bj { (1.0 - bt) * len } else { len };
        if part <= 0.0 {
            continue;
        }
        let v = if !speeds.is_empty() {
            leg_speed(&g, rlat[k], rlon[k], rlat[k + 1], rlon[k + 1], speeds, len)
        } else {
            -1.0
        };
        let mut s_min = part / 1000.0 * sched_min_per_km;
        let mut t_min = if v > 0.0 {
            let vb = (v * 0.8).clamp(6.0, 60.0);
            known += part;
            part / (vb / 3.6) / 60.0
        } else {
            s_min
        };
        if k + 1 < target_u {
            t_min += 20.0 / 60.0;
            s_min += 20.0 / 60.0;
        }
        meters += part;
        sched += s_min;
        traffic += t_min;
    }
    let coverage = if meters > 0.0 { known / meters } else { 0.0 };
    Some([meters, sched, traffic, coverage])
}

pub fn locate_on_route(rlat: &[f64], rlon: &[f64], blat: f64, blon: f64, hint: i32) -> f64 {
    let n = rlat.len().min(rlon.len());
    if n < 2 {
        return -1.0;
    }
    let (bj, bt) = project_along(&rlat[..n], &rlon[..n], blat, blon, hint, 5, 4);
    (bj as f64) + bt
}



#[inline]
fn push_u32(out: &mut Vec<u8>, mut v: u32) {
    if v == 0 {
        out.push(b'0');
        return;
    }
    let mut buf = [0u8; 10];
    let mut i = 10;
    while v > 0 {
        i -= 1;
        buf[i] = b'0' + (v % 10) as u8;
        v /= 10;
    }
    out.extend_from_slice(&buf[i..]);
}

#[inline]
fn push_i32(out: &mut Vec<u8>, v: i32) {
    if v < 0 {
        out.push(b'-');
        push_u32(out, (-(v as i64)) as u32);
    } else {
        push_u32(out, v as u32);
    }
}

#[inline]
fn push_fixed(out: &mut Vec<u8>, v: f64, scale: i64, frac_digits: usize) {
    let scaled = (v * scale as f64).round() as i64;
    let abs = if scaled < 0 {
        out.push(b'-');
        scaled.unsigned_abs()
    } else {
        scaled as u64
    };
    let su = scale as u64;
    let int_part = abs / su;
    let mut frac = abs % su;
    push_u32(out, int_part as u32);
    out.push(b'.');
    let mut fbuf = [b'0'; 6];
    let mut i = frac_digits;
    while i > 0 {
        i -= 1;
        fbuf[i] = b'0' + (frac % 10) as u8;
        frac /= 10;
    }
    out.extend_from_slice(&fbuf[..frac_digits]);
}

#[inline]
fn push_fixed_5(out: &mut Vec<u8>, v: f64) {
    push_fixed(out, v, 100_000, 5);
}

#[inline]
fn push_fixed_6(out: &mut Vec<u8>, v: f64) {
    push_fixed(out, v, 1_000_000, 6);
}

/// Builds the full MapLibre GeoJSON FeatureCollection for all stops in one pre-allocated Rust buffer.
/// Uses direct fixed-point byte formatting instead of std::fmt for ~5x faster serialization.
pub fn stops_geojson(lat: &[f64], lon: &[f64], codes: &[i32]) -> String {
    let n = lat.len().min(lon.len()).min(codes.len());
    let mut out: Vec<u8> = Vec::with_capacity(n * 112 + 48);
    out.extend_from_slice(br#"{"type":"FeatureCollection","features":["#);
    for i in 0..n {
        if i > 0 {
            out.push(b',');
        }
        out.extend_from_slice(br#"{"type":"Feature","geometry":{"type":"Point","coordinates":["#);
        push_fixed_6(&mut out, lon[i]);
        out.push(b',');
        push_fixed_6(&mut out, lat[i]);
        out.extend_from_slice(br#"]},"properties":{"c":"#);
        push_i32(&mut out, codes[i]);
        out.extend_from_slice(br#"}}"#);
    }
    out.extend_from_slice(br#"]}"#);
    // SAFETY: only ASCII bytes are ever pushed.
    unsafe { String::from_utf8_unchecked(out) }
}


/// Builds the full MapLibre GeoJSON FeatureCollection for visible traffic segments in Rust
/// using direct fixed-point byte formatting and a reusable generation-stamped seen buffer.
pub fn traffic_geojson(
    s: f64,
    w: f64,
    n: f64,
    e: f64,
    zoom: f64,
    cong: &[i8],
    major: &[u8],
) -> String {
    use std::cell::RefCell;
    thread_local! {
        static SEEN: RefCell<(Vec<u32>, u32)> = const { RefCell::new((Vec::new(), 0)) };
    }
    const COLORS: [&[u8]; 6] = [
        b"#9E9E9E", b"#2E9E5B", b"#9CCC3C", b"#FFB300", b"#E53935", b"#8E0000",
    ];
    let step_z: usize = if zoom < 10.5 {
        6
    } else if zoom < 12.0 {
        3
    } else if zoom < 13.5 {
        2
    } else {
        1
    };
    let cap: usize = if zoom < 10.5 {
        5_000
    } else if zoom < 12.0 {
        11_000
    } else if zoom < 13.5 {
        18_000
    } else {
        30_000
    };

    let g = state().read().unwrap_or_else(|err| err.into_inner());
    let n_seg = g.seg_id.len().min(cong.len());
    if n_seg == 0 || g.seg_off.len() <= n_seg {
        return r#"{"type":"FeatureCollection","features":[]}"#.to_string();
    }

    let mut found: Vec<(u8, usize)> = Vec::with_capacity(4096);
    SEEN.with(|cell| {
        let mut st = cell.borrow_mut();
        if st.0.len() < n_seg {
            st.0.resize(n_seg, 0);
        }
        st.1 = st.1.wrapping_add(1);
        if st.1 == 0 {
            st.0.fill(0);
            st.1 = 1;
        }
        let stamp = st.1;
        let seen = &mut st.0;

        let mut cx = vcell(s);
        let cx_end = vcell(n);
        while cx <= cx_end {
            let mut cy = vcell(w);
            let cy_end = vcell(e);
            while cy <= cy_end {
                if let Some(bucket) = g.v_grid.get(&key(cx, cy)) {
                    for &v in bucket {
                        let sg = g.v_seg[v as usize] as usize;
                        if sg < n_seg && seen[sg] != stamp {
                            seen[sg] = stamp;
                            let c = cong[sg];
                            if c > 0 {
                                let big = sg < major.len() && major[sg] != 0;
                                let prio = (if big { 2u8 } else { 0u8 }) + (if c >= 3 { 1u8 } else { 0u8 });
                                found.push((prio, sg));
                            }
                        }
                    }
                }
                cy += 1;
            }
            cx += 1;
        }
    });

    if found.is_empty() {
        return r#"{"type":"FeatureCollection","features":[]}"#.to_string();
    }

    let take = found.len().min(cap);
    if found.len() > take {
        found.select_nth_unstable_by(take - 1, |a, b| b.0.cmp(&a.0));
        found.truncate(take);
    }

    let nv = g.v_lat.len().min(g.v_lon.len());
    let mut out: Vec<u8> = Vec::with_capacity(take * 128 + 64);
    out.extend_from_slice(br#"{"type":"FeatureCollection","features":["#);
    let mut first = true;
    for &(_, sg) in &found {
        let a = g.seg_off[sg].max(0) as usize;
        let b = (g.seg_off[sg + 1].max(0) as usize).min(nv);
        if b <= a {
            continue;
        }
        let c = (cong[sg] as i32).clamp(0, 5) as usize;
        let big = sg < major.len() && major[sg] != 0;
        let step = ((b - a) / 2).min(step_z).max(1);
        if !first {
            out.push(b',');
        }
        first = false;
        out.extend_from_slice(br#"{"type":"Feature","properties":{"color":""#);
        out.extend_from_slice(COLORS[c]);
        out.extend_from_slice(if big {
            br#"","k":1},"geometry":{"type":"LineString","coordinates":["#
        } else {
            br#"","k":0},"geometry":{"type":"LineString","coordinates":["#
        });
        let mut k = a;
        let mut f = true;
        while k < b {
            if !f {
                out.push(b',');
            }
            f = false;
            out.push(b'[');
            push_fixed_5(&mut out, g.v_lon[k] as f64);
            out.push(b',');
            push_fixed_5(&mut out, g.v_lat[k] as f64);
            out.push(b']');
            k += step;
        }
        if (b - 1 - a) % step != 0 {
            out.extend_from_slice(b",[");
            push_fixed_5(&mut out, g.v_lon[b - 1] as f64);
            out.push(b',');
            push_fixed_5(&mut out, g.v_lat[b - 1] as f64);
            out.push(b']');
        }
        out.extend_from_slice(br#"]}}"#);
    }
    out.extend_from_slice(br#"]}"#);
    // SAFETY: only ASCII bytes are ever pushed.
    unsafe { String::from_utf8_unchecked(out) }
}
