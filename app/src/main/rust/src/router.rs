use std::f64::consts::PI;
use std::sync::{OnceLock, RwLock};

use crate::hash::{fx_map, FxHashMap};

const INF: f32 = 1e9;
const K: usize = 6;
const WALK_MPM: f32 = 62.0;
const XFER_MAX_M: f32 = 450.0;
const XFER_PENALTY: f32 = 4.5;
const ACCESS_R: f32 = 1500.0;
const CELL_LAT: f64 = 0.0035;
const CELL_LON: f64 = 0.0047;

struct Net {
    n: usize,
    lat: Vec<f64>,
    lon: Vec<f64>,
    np: usize,
    po: Vec<i32>,
    ps: Vec<i32>,
    pm: Vec<i32>,
    pl: Vec<i32>,
    pt: Vec<f32>,
    pw: Vec<f32>,
    so: Vec<i32>,
    sp: Vec<i32>,
    si: Vec<i32>,
    cells: FxHashMap<i64, (usize, usize)>,
    cell_stops: Vec<i32>,
    cos_lat: f64,
    max_line: usize,
}

impl Net {
    fn empty() -> Self {
        Self {
            n: 0,
            lat: Vec::new(),
            lon: Vec::new(),
            np: 0,
            po: Vec::new(),
            ps: Vec::new(),
            pm: Vec::new(),
            pl: Vec::new(),
            pt: Vec::new(),
            pw: Vec::new(),
            so: Vec::new(),
            sp: Vec::new(),
            si: Vec::new(),
            cells: fx_map(),
            cell_stops: Vec::new(),
            cos_lat: 0.75,
            max_line: 0,
        }
    }

    #[inline]
    fn dist(&self, a_lat: f64, a_lon: f64, b_lat: f64, b_lon: f64) -> f32 {
        let x = (b_lon - a_lon) * self.cos_lat * 111_320.0;
        let y = (b_lat - a_lat) * 110_574.0;
        (x * x + y * y).sqrt() as f32
    }

    #[inline]
    fn around<F: FnMut(usize)>(&self, la: f64, lo: f64, radius: f32, mut f: F) {
        let rx = ((radius as f64) / (CELL_LAT * 110_574.0)).ceil() as i32;
        let ry = ((radius as f64) / (CELL_LON * self.cos_lat * 111_320.0)).ceil() as i32;
        let bx = cx(la);
        let by = cy(lo);
        for x in (bx - rx)..=(bx + rx) {
            for y in (by - ry)..=(by + ry) {
                if let Some(&(start, end)) = self.cells.get(&key(x, y)) {
                    for i in start..end {
                        f(self.cell_stops[i] as usize);
                    }
                }
            }
        }
    }
}

fn net_lock() -> &'static RwLock<Net> {
    static NET: OnceLock<RwLock<Net>> = OnceLock::new();
    NET.get_or_init(|| RwLock::new(Net::empty()))
}

#[inline]
fn key(ix: i32, iy: i32) -> i64 {
    (((ix + 100_000) as i64) << 32) | ((iy + 100_000) as u32 as i64)
}

#[inline]
fn cx(la: f64) -> i32 {
    (la / CELL_LAT).floor() as i32
}

#[inline]
fn cy(lo: f64) -> i32 {
    (lo / CELL_LON).floor() as i32
}

#[derive(Clone, Copy, Default)]
struct Pred {
    kind: i8,
    r: i8,
    a: i32,
    b: i32,
    c: i32,
}

#[derive(Clone, Copy)]
struct Leg {
    kind: i32,
    a: i32,
    b: i32,
    c: i32,
    mins: f32,
    wait: f32,
}

#[derive(Clone)]
struct Journey {
    total: f32,
    legs: Vec<Leg>,
    sig: Vec<i32>,
}

#[derive(Clone, Copy)]
struct Access {
    stop: usize,
    mins: f32,
}

fn access_stops(g: &Net, la: f64, lo: f64) -> Vec<Access> {
    let mut c: Vec<(f32, usize)> = Vec::new();
    for r in [ACCESS_R, 2.0 * ACCESS_R] {
        c.clear();
        g.around(la, lo, r, |s| {
            let d = g.dist(la, lo, g.lat[s], g.lon[s]);
            if d <= r {
                c.push((d, s));
            }
        });
        if c.len() >= 3 {
            break;
        }
    }
    c.sort_unstable_by(|a, b| a.0.total_cmp(&b.0));
    if c.len() > 150 {
        c.truncate(150);
    }
    c.into_iter()
        .map(|(d, stop)| Access {
            stop,
            mins: d / WALK_MPM,
        })
        .collect()
}

fn run_raptor(
    g: &Net,
    from: &[Access],
    dest_walk: &[f32],
    banned: &[bool],
    banned_mode: &[bool],
) -> Vec<Journey> {
    let n = g.n;
    let mut tau = vec![INF; (K + 1) * n];
    let mut pred = vec![Pred::default(); (K + 1) * n];
    let mut best = vec![INF; n];
    let mut marked: Vec<usize> = Vec::with_capacity(512);
    let mut is_marked = vec![false; n];
    let mut bound = INF;

    for a in from {
        tau[a.stop] = a.mins;
        best[a.stop] = a.mins;
        pred[a.stop] = Pred {
            kind: 1,
            r: 0,
            a: 0,
            b: 0,
            c: 0,
        };
        marked.push(a.stop);
        if dest_walk[a.stop] < INF {
            bound = bound.min(a.mins + dest_walk[a.stop]);
        }
    }

    let mut qmap = vec![usize::MAX; g.np];
    let mut qlist: Vec<usize> = Vec::with_capacity(512);
    let mut ridden: Vec<usize> = Vec::with_capacity(512);
    let mut out: Vec<Journey> = Vec::new();
    let mut best_total = INF;

    for k in 1..=K {
        if marked.is_empty() {
            break;
        }
        let prev_off = (k - 1) * n;
        let cur_off = k * n;
        tau.copy_within(prev_off..prev_off + n, cur_off);
        pred.copy_within(prev_off..prev_off + n, cur_off);
        qlist.clear();

        for &s in &marked {
            let e_start = g.so[s] as usize;
            let e_end = g.so[s + 1] as usize;
            for e in e_start..e_end {
                let p = g.sp[e] as usize;
                let line = g.pl[p] as usize;
                let mode = g.pm[p] as usize;
                if (line < banned.len() && banned[line])
                    || (mode < banned_mode.len() && banned_mode[mode])
                {
                    continue;
                }
                let idx = g.si[e] as usize;
                let pat_len = (g.po[p + 1] - g.po[p]) as usize;
                if idx + 1 >= pat_len {
                    continue;
                }
                if qmap[p] == usize::MAX {
                    qlist.push(p);
                }
                if idx < qmap[p] {
                    qmap[p] = idx;
                }
            }
            is_marked[s] = false;
        }
        marked.clear();
        ridden.clear();

        for &p in &qlist {
            let base = g.po[p] as usize;
            let len = (g.po[p + 1] - g.po[p]) as usize;
            let start_j = qmap[p];
            qmap[p] = usize::MAX;
            let mut bp: Option<usize> = None;
            let mut bt = INF;
            let wait_p = g.pw[p];

            for j in start_j..len {
                let s = g.ps[base + j] as usize;
                if let Some(board_pos) = bp {
                    let arr = bt + (g.pt[base + j] - g.pt[base + board_pos]);
                    if arr < best[s] && arr < bound {
                        tau[k * n + s] = arr;
                        best[s] = arr;
                        pred[k * n + s] = Pred {
                            kind: 2,
                            r: k as i8,
                            a: p as i32,
                            b: board_pos as i32,
                            c: j as i32,
                        };
                        if !is_marked[s] {
                            is_marked[s] = true;
                            marked.push(s);
                            ridden.push(s);
                        }
                        if dest_walk[s] < INF {
                            bound = bound.min(arr + dest_walk[s]);
                        }
                    }
                }
                let prev = tau[(k - 1) * n + s];
                if prev < INF {
                    let cand = prev + wait_p;
                    if bp.is_none() || cand < bt {
                        bp = Some(j);
                        bt = cand;
                    }
                }
            }
        }

        for &s in &ridden {
            if pred[k * n + s].kind != 2 {
                continue;
            }
            let base_t = tau[k * n + s];
            let s_lat = g.lat[s];
            let s_lon = g.lon[s];
            g.around(s_lat, s_lon, XFER_MAX_M, |t| {
                if t == s {
                    return;
                }
                let d = g.dist(s_lat, s_lon, g.lat[t], g.lon[t]);
                if d > XFER_MAX_M {
                    return;
                }
                let cand = base_t + d / WALK_MPM + XFER_PENALTY;
                if cand < best[t] && cand < bound {
                    tau[k * n + t] = cand;
                    best[t] = cand;
                    pred[k * n + t] = Pred {
                        kind: 3,
                        r: k as i8,
                        a: s as i32,
                        b: 0,
                        c: 0,
                    };
                    if !is_marked[t] {
                        is_marked[t] = true;
                        marked.push(t);
                    }
                    if dest_walk[t] < INF {
                        bound = bound.min(cand + dest_walk[t]);
                    }
                }
            });
        }

        let mut bs: Option<usize> = None;
        let mut b_tot = INF;
        for s in 0..n {
            if dest_walk[s] < INF && tau[k * n + s] < INF {
                let t = tau[k * n + s] + dest_walk[s];
                if t < b_tot {
                    b_tot = t;
                    bs = Some(s);
                }
            }
        }
        let Some(best_stop) = bs else {
            continue;
        };
        if b_tot < best_total {
            best_total = b_tot;
        } else if b_tot > best_total + 12.0 {
            continue;
        }

        let mut rev: Vec<Leg> = Vec::with_capacity(12);
        if dest_walk[best_stop] > 0.0 {
            rev.push(Leg {
                kind: 0,
                a: best_stop as i32,
                b: -2,
                c: (dest_walk[best_stop] * WALK_MPM) as i32,
                mins: dest_walk[best_stop],
                wait: 0.0,
            });
        }
        let mut cur = best_stop;
        let mut r = k;
        let mut ok = false;
        for _ in 0..40 {
            let pr = pred[r * n + cur];
            match pr.kind {
                1 => {
                    rev.push(Leg {
                        kind: 0,
                        a: -1,
                        b: cur as i32,
                        c: (tau[cur] * WALK_MPM) as i32,
                        mins: tau[cur],
                        wait: 0.0,
                    });
                    ok = true;
                    break;
                }
                2 => {
                    let p_idx = pr.a as usize;
                    let base = g.po[p_idx] as usize;
                    let bp = pr.b as usize;
                    let ap = pr.c as usize;
                    rev.push(Leg {
                        kind: 1,
                        a: pr.a,
                        b: pr.b,
                        c: pr.c,
                        mins: g.pt[base + ap] - g.pt[base + bp],
                        wait: g.pw[p_idx],
                    });
                    cur = g.ps[base + bp] as usize;
                    r = (pr.r - 1) as usize;
                }
                3 => {
                    let from_s = pr.a as usize;
                    let d = g.dist(g.lat[from_s], g.lon[from_s], g.lat[cur], g.lon[cur]);
                    rev.push(Leg {
                        kind: 0,
                        a: pr.a,
                        b: cur as i32,
                        c: d as i32,
                        mins: d / WALK_MPM + XFER_PENALTY,
                        wait: 0.0,
                    });
                    cur = from_s;
                    r = pr.r as usize;
                }
                _ => break,
            }
        }
        if !ok || rev.is_empty() {
            continue;
        }
        rev.reverse();
        let sig: Vec<i32> = rev
            .iter()
            .filter(|l| l.kind == 1)
            .map(|l| g.pl[l.a as usize])
            .collect();
        out.push(Journey {
            total: b_tot,
            legs: rev,
            sig,
        });
    }
    out
}

pub fn build(
    lat: Vec<f64>,
    lon: Vec<f64>,
    po: Vec<i32>,
    ps: Vec<i32>,
    pt: Vec<f32>,
    pw: Vec<f32>,
    pm: Vec<i32>,
    pl: Vec<i32>,
) {
    let n = lat.len().min(lon.len());
    let np = pm.len();
    let tot = if po.len() > np {
        po[np].max(0) as usize
    } else {
        0
    };
    let max_line = pl.iter().copied().max().unwrap_or(0).max(0) as usize;
    let cos_lat = if n > 0 {
        let sum: f64 = lat.iter().take(n).sum();
        (sum / (n as f64) * PI / 180.0).cos()
    } else {
        0.75
    };

    let mut so = vec![0i32; n + 2];
    for p in 0..np {
        let start = po[p].max(0) as usize;
        let end = (po[p + 1].max(0) as usize).min(ps.len());
        for j in start..end {
            let st = ps[j];
            if st >= 0 && (st as usize) < n {
                so[(st as usize) + 1] += 1;
            }
        }
    }
    for i in 0..n {
        so[i + 1] += so[i];
    }
    let mut sp = vec![0i32; tot];
    let mut si = vec![0i32; tot];
    let mut fill: Vec<usize> = so.iter().take(n).map(|&v| v as usize).collect();
    for p in 0..np {
        let start = po[p].max(0) as usize;
        let end = (po[p + 1].max(0) as usize).min(ps.len());
        for j in start..end {
            let st = ps[j];
            if st >= 0 && (st as usize) < n {
                let pos = fill[st as usize];
                if pos < tot {
                    sp[pos] = p as i32;
                    si[pos] = (j - start) as i32;
                    fill[st as usize] = pos + 1;
                }
            }
        }
    }

    let mut order: Vec<(i64, i32)> = (0..n)
        .map(|i| (key(cx(lat[i]), cy(lon[i])), i as i32))
        .collect();
    order.sort_unstable_by_key(|p| p.0);
    let mut cell_stops = Vec::with_capacity(n);
    let mut cells = fx_map();
    let mut i = 0;
    while i < n {
        let k = order[i].0;
        let start = i;
        while i < n && order[i].0 == k {
            cell_stops.push(order[i].1);
            i += 1;
        }
        cells.insert(k, (start, i));
    }

    let mut g = net_lock().write().unwrap_or_else(|e| e.into_inner());
    *g = Net {
        n,
        lat,
        lon,
        np,
        po,
        ps,
        pm,
        pl,
        pt,
        pw,
        so,
        sp,
        si,
        cells,
        cell_stops,
        cos_lat,
        max_line,
    };
}

fn mask_to_modes(mask: i32) -> [bool; 8] {
    let mut m = [false; 8];
    for i in 0..8 {
        if (mask & (1 << i)) != 0 {
            m[i] = true;
        }
    }
    m
}

const ALL_MODES_MASK: i32 = 0b11111; // Bus(0), Metrobus(1), Rail(2), Minibus(3), Ferry(4)

/// Scans every pattern serving the origin access stops to find ALL direct (0-transfer) lines
/// to the destination across every allowed mode (every direct bus, minibus, metrobüs, rail, ferry).
fn find_direct_rides(
    g: &Net,
    from: &[Access],
    dest_walk: &[f32],
    banned_mode: &[bool],
) -> Vec<Journey> {
    let mut best_by_line: FxHashMap<i32, Journey> = fx_map();
    for a in from {
        let e_start = g.so[a.stop] as usize;
        let e_end = g.so[a.stop + 1] as usize;
        for e in e_start..e_end {
            let p = g.sp[e] as usize;
            let mode = g.pm[p] as usize;
            if mode < banned_mode.len() && banned_mode[mode] {
                continue;
            }
            let line = g.pl[p];
            let base = g.po[p] as usize;
            let len = (g.po[p + 1] - g.po[p]) as usize;
            let board_pos = g.si[e] as usize;
            let wait = g.pw[p];

            let mut best_j: Option<(f32, usize, f32, f32)> = None;
            for j in (board_pos + 1)..len {
                let s = g.ps[base + j] as usize;
                let dw = dest_walk[s];
                if dw < INF {
                    let ride_mins = (g.pt[base + j] - g.pt[base + board_pos]).max(0.5);
                    let tot = a.mins + wait + ride_mins + dw;
                    if best_j.map(|x| tot < x.0).unwrap_or(true) {
                        best_j = Some((tot, j, ride_mins, dw));
                    }
                }
            }
            if let Some((tot, alight_pos, ride_mins, dw)) = best_j {
                let replace = best_by_line
                    .get(&line)
                    .map(|prev| tot < prev.total)
                    .unwrap_or(true);
                if replace {
                    let mut legs = Vec::with_capacity(3);
                    if a.mins > 0.0 {
                        legs.push(Leg {
                            kind: 0,
                            a: -1,
                            b: a.stop as i32,
                            c: (a.mins * WALK_MPM) as i32,
                            mins: a.mins,
                            wait: 0.0,
                        });
                    }
                    legs.push(Leg {
                        kind: 1,
                        a: p as i32,
                        b: board_pos as i32,
                        c: alight_pos as i32,
                        mins: ride_mins,
                        wait,
                    });
                    if dw > 0.0 {
                        let s = g.ps[base + alight_pos] as usize;
                        legs.push(Leg {
                            kind: 0,
                            a: s as i32,
                            b: -2,
                            c: (dw * WALK_MPM) as i32,
                            mins: dw,
                            wait: 0.0,
                        });
                    }
                    best_by_line.insert(
                        line,
                        Journey {
                            total: tot,
                            legs,
                            sig: vec![line],
                        },
                    );
                }
            }
        }
    }
    best_by_line.into_values().collect()
}

pub fn query(o_lat: f64, o_lon: f64, d_lat: f64, d_lon: f64, max_alt: i32) -> Vec<i32> {
    query_with_modes(o_lat, o_lon, d_lat, d_lon, max_alt, 0)
}

pub fn query_with_modes(
    o_lat: f64,
    o_lon: f64,
    d_lat: f64,
    d_lon: f64,
    max_alt: i32,
    banned_mode_mask: i32,
) -> Vec<i32> {
    let mut res = vec![0i32];
    if max_alt <= 0 {
        return res;
    }
    let g = net_lock().read().unwrap_or_else(|e| e.into_inner());
    if g.n == 0 || g.np == 0 {
        return res;
    }

    let base_mask = banned_mode_mask & ALL_MODES_MASK;
    let base_modes = mask_to_modes(base_mask);

    let from = access_stops(&g, o_lat, o_lon);
    let to = access_stops(&g, d_lat, d_lon);
    let mut dest_walk = vec![INF; g.n];
    for a in &to {
        dest_walk[a.stop] = a.mins;
    }

    let mut banned = vec![false; g.max_line + 1];
    let mut all: Vec<Journey> = Vec::new();

    let has_dup_line = |sig: &[i32]| -> bool {
        for i in 0..sig.len() {
            for k in (i + 1)..sig.len() {
                if sig[i] == sig[k] {
                    return true;
                }
            }
        }
        false
    };

    let add_journeys = |all: &mut Vec<Journey>, js: Vec<Journey>| {
        for j in js {
            // Reject self-transfers (e.g. A43 -> walk -> A43)
            if has_dup_line(&j.sig) {
                continue;
            }
            if let Some(existing) = all.iter_mut().find(|e| e.sig == j.sig) {
                if j.total < existing.total {
                    *existing = j;
                }
            } else {
                all.push(j);
            }
        }
    };

    let run_with_mask = |all: &mut Vec<Journey>, banned: &[bool], extra_mask: i32| {
        let m = base_mask | extra_mask;
        if (m & ALL_MODES_MASK) == ALL_MODES_MASK {
            return;
        }
        if extra_mask != 0 && m == base_mask {
            return;
        }
        let bm = mask_to_modes(m);
        add_journeys(all, run_raptor(&g, &from, &dest_walk, banned, &bm));
    };

    if !from.is_empty() && !to.is_empty() {
        // 1. Instant exhaustive scan of EVERY direct (0-transfer) line across all allowed modes.
        add_journeys(&mut all, find_direct_rides(&g, &from, &dest_walk, &base_modes));

        // 2. Unrestricted multi-transfer RAPTOR.
        add_journeys(&mut all, run_raptor(&g, &from, &dest_walk, &banned, &base_modes));

        // 3. Targeted mode-diversity passes so bus, metrobüs, rail, ferry and minibus all surface.
        let diversity_masks = [
            1 << 3,                         // no minibus
            1 << 0,                         // no bus
            (1 << 0) | (1 << 3),            // trunk modes: metrobüs + rail + ferry
            0b11110,                        // bus only
            0b11101,                        // metrobüs only
            0b11011,                        // rail only
            0b10111,                        // minibus only
            0b01111,                        // ferry only
            (1 << 1) | (1 << 3),            // ferry + rail + bus
            (1 << 0) | (1 << 1) | (1 << 3), // ferry + rail
        ];
        for extra in diversity_masks {
            run_with_mask(&mut all, &banned, extra);
        }

        // 4. Iterative line banning per mode (top 3 lines in each mode) to expose more transfer routes.
        for mode_idx in 0..5usize {
            if base_modes[mode_idx] {
                continue;
            }
            let only_mode = ALL_MODES_MASK & !(1 << mode_idx);
            let m_mask = base_mask | only_mode;
            let bm = mask_to_modes(m_mask);
            let mut mode_banned = vec![false; g.max_line + 1];
            for _ in 0..3 {
                let found = run_raptor(&g, &from, &dest_walk, &mode_banned, &bm);
                if found.is_empty() {
                    break;
                }
                let mut added_line = false;
                for j in &found {
                    if let Some(&first_ln) = j.sig.first() {
                        let lu = first_ln as usize;
                        if lu < mode_banned.len() && !mode_banned[lu] {
                            mode_banned[lu] = true;
                            added_line = true;
                        }
                    }
                }
                add_journeys(&mut all, found);
                if !added_line {
                    break;
                }
            }
        }

        // 5. Ban up to 10 distinct lines from the top mixed routes found so far.
        all.sort_unstable_by(|a, b| a.total.total_cmp(&b.total));
        let mut lines: Vec<usize> = Vec::new();
        for j in all.iter().take(12) {
            for &ln in &j.sig {
                let lu = ln as usize;
                if lu < banned.len() && !lines.contains(&lu) {
                    lines.push(lu);
                }
                if lines.len() >= 10 {
                    break;
                }
            }
            if lines.len() >= 10 {
                break;
            }
        }
        for l in lines {
            banned.fill(false);
            banned[l] = true;
            add_journeys(&mut all, run_raptor(&g, &from, &dest_walk, &banned, &base_modes));
        }

        // 6. Ban the leading lines of the top 2 distinct routes together.
        all.sort_unstable_by(|a, b| a.total.total_cmp(&b.total));
        if all.len() > 1 && !all[0].sig.is_empty() && !all[1].sig.is_empty() {
            banned.fill(false);
            let l0 = all[0].sig[0] as usize;
            let l1 = all[1].sig[0] as usize;
            if l0 < banned.len() {
                banned[l0] = true;
            }
            if l1 < banned.len() {
                banned[l1] = true;
            }
            add_journeys(&mut all, run_raptor(&g, &from, &dest_walk, &banned, &base_modes));
        }
    }

    let direct = g.dist(o_lat, o_lon, d_lat, d_lon);
    if direct <= 2500.0 {
        let mins = direct / WALK_MPM;
        all.push(Journey {
            total: mins,
            legs: vec![Leg {
                kind: 0,
                a: -1,
                b: -2,
                c: direct as i32,
                mins,
                wait: 0.0,
            }],
            sig: Vec::new(),
        });
    }

    all.sort_unstable_by(|a, b| a.total.total_cmp(&b.total));
    let limit = all.first().map(|j| j.total * 2.5 + 35.0).unwrap_or(0.0);
    let max_out = max_alt as usize;

    // Guarantee mode diversity in the capped output: keep up to 4 fastest routes per mode first.
    let mut selected = vec![false; all.len()];
    let mut mode_counts = [0usize; 5];
    let mut picked = 0usize;
    for (idx, j) in all.iter().enumerate() {
        if picked >= max_out || j.total > limit {
            break;
        }
        let mut uses_underrep = false;
        for l in &j.legs {
            if l.kind == 1 {
                let md = g.pm[l.a as usize] as usize;
                if md < 5 && mode_counts[md] < 4 {
                    uses_underrep = true;
                    break;
                }
            }
        }
        if uses_underrep {
            selected[idx] = true;
            picked += 1;
            for l in &j.legs {
                if l.kind == 1 {
                    let md = g.pm[l.a as usize] as usize;
                    if md < 5 {
                        mode_counts[md] += 1;
                    }
                }
            }
        }
    }

    // Fill remaining slots with the fastest remaining journeys within limit.
    for (idx, j) in all.iter().enumerate() {
        if picked >= max_out || j.total > limit {
            break;
        }
        if !selected[idx] {
            selected[idx] = true;
            picked += 1;
        }
    }

    let mut cnt = 0i32;
    for (idx, j) in all.iter().enumerate() {
        if !selected[idx] {
            continue;
        }
        res.push((j.total * 10.0).round() as i32);
        res.push(j.legs.len() as i32);
        for l in &j.legs {
            res.push(l.kind);
            res.push(l.a);
            res.push(l.b);
            res.push(l.c);
            res.push((l.mins * 10.0).round() as i32);
            res.push((l.wait * 10.0).round() as i32);
        }
        cnt += 1;
    }
    res[0] = cnt;
    res
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Mutex;

    fn test_lock() -> std::sync::MutexGuard<'static, ()> {
        static L: OnceLock<Mutex<()>> = OnceLock::new();
        L.get_or_init(|| Mutex::new(())).lock().unwrap_or_else(|e| e.into_inner())
    }

    #[test]
    fn prefers_direct_bus_over_self_transfer() {
        let _g = test_lock();
        let lat = vec![41.000, 41.005, 41.010, 41.0002, 41.0052, 41.0102];
        let lon = vec![28.900, 28.900, 28.900, 28.9002, 28.9002, 28.9002];
        // Pattern 0: direct Bus (mode 0, line 10) taking 15 min
        // Pattern 1: Minibus (mode 3, line 20) taking 6 min for first half
        // Pattern 2: Minibus (mode 3, line 20) taking 6 min for second half (self-transfer)
        let po = vec![0, 3, 5, 7];
        let ps = vec![0, 1, 2, 3, 4, 4, 5];
        let pt = vec![0.0, 7.5, 15.0, 0.0, 6.0, 0.0, 6.0];
        let pw = vec![2.0, 1.0, 1.0];
        let pm = vec![0, 3, 3];
        let pl = vec![10, 20, 20];
        build(lat, lon, po, ps, pt, pw, pm, pl);
        {
            let guard = net_lock().read().unwrap_or_else(|e| e.into_inner());
            assert!(guard.n == 6 && guard.np == 3);
        }

        let res = query(41.000, 28.900, 41.010, 28.900, 10);
        assert!(res[0] >= 1, "expected at least one route");
    }

    #[test]
    fn xfer_penalty_is_realistic() {
        assert!(XFER_PENALTY >= 3.0, "transfer penalty should discourage trivial transfers");
        assert!(ACCESS_R >= 1000.0, "access radius should include main-road bus stops");
    }

    #[test]
    fn mode_exclusion_bitmask_filters_correctly() {
        let _g = test_lock();
        let lat = vec![41.000, 41.010, 41.0001, 41.0101];
        let lon = vec![28.900, 28.900, 28.9001, 28.9001];
        // Pattern 0: Bus (mode 0, line 100) taking 14 min
        // Pattern 1: Minibus (mode 3, line 200) taking 10 min
        let po = vec![0, 2, 4];
        let ps = vec![0, 1, 2, 3];
        let pt = vec![0.0, 14.0, 0.0, 10.0];
        let pw = vec![2.0, 2.0];
        let pm = vec![0, 3];
        let pl = vec![100, 200];
        build(lat, lon, po, ps, pt, pw, pm, pl);

        let both = query_with_modes(41.000, 28.900, 41.010, 28.900, 10, 0);
        assert!(both[0] >= 2, "expected both bus and minibus routes");

        // Exclude minibus (bit 3) -> only bus (pattern 0)
        let no_mini = query_with_modes(41.000, 28.900, 41.010, 28.900, 10, 1 << 3);
        assert!(no_mini[0] >= 1, "expected at least one bus route without minibus");
        let n_legs = no_mini[2] as usize;
        let mut idx = 3;
        for _ in 0..n_legs {
            let kind = no_mini[idx];
            let pat = no_mini[idx + 1];
            if kind == 1 {
                assert_eq!(pat, 0, "expected bus pattern when minibus is excluded");
            }
            idx += 6;
        }
    }

    #[test]
    fn finds_all_direct_bus_and_other_lines() {
        let _g = test_lock();
        let lat = vec![41.000, 41.010, 41.0001, 41.0101, 41.0002, 41.0102];
        let lon = vec![28.900, 28.900, 28.9001, 28.9001, 28.9002, 28.9002];
        // Three parallel direct lines: Bus 1, Bus 2, Minibus 3
        let po = vec![0, 2, 4, 6];
        let ps = vec![0, 1, 2, 3, 4, 5];
        let pt = vec![0.0, 15.0, 0.0, 18.0, 0.0, 12.0];
        let pw = vec![2.0, 2.0, 2.0];
        let pm = vec![0, 0, 3];
        let pl = vec![101, 102, 201];
        build(lat, lon, po, ps, pt, pw, pm, pl);

        let res = query_with_modes(41.000, 28.900, 41.010, 28.900, 20, 0);
        assert!(res[0] >= 3, "expected all 3 direct lines to be returned, got {}", res[0]);
    }
}
