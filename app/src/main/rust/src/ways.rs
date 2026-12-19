use std::cmp::Ordering;
use std::collections::BinaryHeap;
use std::f64::consts::PI;

use crate::hash::{fx_map, FxHashMap};

const K_RAD: f64 = PI / 180.0;
const RAILS: i32 = 1;

#[inline]
fn metres_k(la1: f64, lo1: f64, la2: f64, lo2: f64, kx: f64) -> f64 {
    let x = (lo2 - lo1) * kx;
    let y = (la2 - la1) * 110_540.0;
    (x * x + y * y).sqrt()
}

#[inline]
fn metres(la1: f64, lo1: f64, la2: f64, lo2: f64) -> f64 {
    metres_k(la1, lo1, la2, lo2, 111_320.0 * (la1 * K_RAD).cos())
}

#[derive(Clone, Copy)]
struct Snap {
    a: u32,
    b: u32,
    lat: f64,
    lon: f64,
    off: f64,
}

#[derive(Clone, Copy)]
struct HeapItem {
    est: f64,
    node: u32,
}

impl PartialEq for HeapItem {
    fn eq(&self, other: &Self) -> bool {
        self.est.to_bits() == other.est.to_bits() && self.node == other.node
    }
}

impl Eq for HeapItem {}

impl PartialOrd for HeapItem {
    fn partial_cmp(&self, other: &Self) -> Option<Ordering> {
        Some(self.cmp(other))
    }
}

impl Ord for HeapItem {
    fn cmp(&self, other: &Self) -> Ordering {
        // Min-heap: reverse comparison
        other.est.total_cmp(&self.est).then_with(|| self.node.cmp(&other.node))
    }
}

struct Graph {
    lat: Vec<i32>,
    lon: Vec<i32>,
    edges: Vec<(u32, u32)>,
    head: Vec<u32>,
    adj_to: Vec<u32>,
    adj_next: Vec<u32>,
    ids: FxHashMap<i64, u32>,
}

impl Graph {
    fn with_capacity(est: usize) -> Self {
        let mut ids = fx_map();
        ids.reserve(est);
        let adj_cap = est.saturating_mul(4);
        Self {
            lat: Vec::with_capacity(est),
            lon: Vec::with_capacity(est),
            edges: Vec::with_capacity(est.saturating_mul(2)),
            head: Vec::with_capacity(est),
            adj_to: Vec::with_capacity(adj_cap),
            adj_next: Vec::with_capacity(adj_cap),
            ids,
        }
    }

    #[inline]
    fn node(&mut self, la: i32, lo: i32) -> u32 {
        let key = ((la as i64) << 32) | (lo as u32 as i64);
        if let Some(&id) = self.ids.get(&key) {
            return id;
        }
        let id = self.lat.len() as u32;
        self.lat.push(la);
        self.lon.push(lo);
        self.head.push(u32::MAX);
        self.ids.insert(key, id);
        id
    }

    #[inline]
    fn add_dir(&mut self, from: u32, to: u32) {
        let e = self.adj_to.len() as u32;
        let fi = from as usize;
        self.adj_to.push(to);
        self.adj_next.push(self.head[fi]);
        self.head[fi] = e;
    }

    #[inline]
    fn join(&mut self, a: u32, b: u32) {
        if a != b {
            self.add_dir(a, b);
            self.add_dir(b, a);
            self.edges.push((a, b));
        }
    }
}

#[inline]
fn next_zigzag(bytes: &[u8], pos: &mut usize) -> Option<i32> {
    let mut r = 0u64;
    let mut shift = 0u32;
    loop {
        if *pos >= bytes.len() || shift >= 64 {
            return None;
        }
        let x = bytes[*pos];
        *pos += 1;
        r |= ((x & 0x7F) as u64) << shift;
        if x < 0x80 {
            break;
        }
        shift += 7;
    }
    let decoded = ((r >> 1) as i64) ^ (-((r & 1) as i64));
    Some(decoded as i32)
}

fn read_cell(bytes: &[u8], g: &mut Graph) {
    let mut pos = 0usize;
    let Some(way_count) = next_zigzag(bytes, &mut pos) else {
        return;
    };
    if way_count <= 0 {
        return;
    }
    for _ in 0..way_count {
        let Some(pt_count) = next_zigzag(bytes, &mut pos) else {
            return;
        };
        if pt_count <= 0 {
            continue;
        }
        let mut la = 0i32;
        let mut lo = 0i32;
        let mut prev: Option<u32> = None;
        for _ in 0..pt_count {
            let (Some(dla), Some(dlo)) = (next_zigzag(bytes, &mut pos), next_zigzag(bytes, &mut pos)) else {
                return;
            };
            la = la.wrapping_add(dla);
            lo = lo.wrapping_add(dlo);
            let n = g.node(la, lo);
            if let Some(p) = prev {
                g.join(p, n);
            }
            prev = Some(n);
        }
    }
}

fn snaps(g: &Graph, lat: f64, lon: f64, reach: f64) -> Vec<Snap> {
    let kx = 111_320.0 * (lat * K_RAD).cos();
    let ky = 110_540.0;
    let mut found: Vec<Snap> = Vec::new();
    for &(a, b) in &g.edges {
        let ai = a as usize;
        let bi = b as usize;
        let ax = (g.lon[ai] as f64 / 1e5 - lon) * kx;
        let ay = (g.lat[ai] as f64 / 1e5 - lat) * ky;
        let dx = (g.lon[bi] - g.lon[ai]) as f64 / 1e5 * kx;
        let dy = (g.lat[bi] - g.lat[ai]) as f64 / 1e5 * ky;
        let n = dx * dx + dy * dy;
        let t = if n == 0.0 {
            0.0
        } else {
            (-(ax * dx + ay * dy) / n).clamp(0.0, 1.0)
        };
        let px = ax + t * dx;
        let py = ay + t * dy;
        let d2 = px * px + py * py;
        if d2 <= reach * reach {
            let off = d2.sqrt();
            found.push(Snap {
                a,
                b,
                lat: lat + py / ky,
                lon: lon + px / kx,
                off,
            });
        }
    }
    if found.is_empty() {
        return found;
    }
    found.sort_unstable_by(|x, y| x.off.total_cmp(&y.off));
    let max_off = found[0].off + 90.0;
    found.truncate(24);
    found.retain(|s| s.off <= max_off);
    found
}

/// Decodes inflated ways.bin cell buffers, builds the local graph, and runs A* in Rust.
/// Returns interleaved [lat0, lon0, lat1, lon1, ...] or None if no sensible way exists.
pub fn route(
    cells_data: &[u8],
    cell_lens: &[i32],
    layer: i32,
    from_lat: f64,
    from_lon: f64,
    to_lat: f64,
    to_lon: f64,
) -> Option<Vec<f64>> {
    let direct = metres(from_lat, from_lon, to_lat, to_lon);
    if direct < 15.0 {
        return Some(vec![from_lat, from_lon, to_lat, to_lon]);
    }
    if direct > 12_000.0 {
        return None;
    }

    let est = (cells_data.len() / 5).clamp(2048, 65536);
    let mut g = Graph::with_capacity(est);
    let mid_lat = (from_lat + to_lat) * 0.5;
    let kx = 111_320.0 * (mid_lat * K_RAD).cos();
    let mut off = 0usize;
    for &len_i in cell_lens {
        if len_i <= 0 {
            continue;
        }
        let len = len_i as usize;
        let end = off.checked_add(len)?;
        if end > cells_data.len() {
            return None;
        }
        read_cell(&cells_data[off..end], &mut g);
        off = end;
    }
    if g.lat.is_empty() {
        return None;
    }

    let reach = if layer == RAILS { 350.0 } else { 250.0 };
    let starts = snaps(&g, from_lat, from_lon, reach);
    let ends = snaps(&g, to_lat, to_lon, reach);
    if starts.is_empty() || ends.is_empty() {
        return None;
    }

    let size = g.lat.len();
    let mut cost = vec![f64::INFINITY; size];
    let mut back = vec![u32::MAX; size];
    let mut seed: Vec<Option<Snap>> = vec![None; size];
    let mut heap: BinaryHeap<HeapItem> = BinaryHeap::with_capacity(size.max(64));

    let node_lat = |i: usize| g.lat[i] as f64 / 1e5;
    let node_lon = |i: usize| g.lon[i] as f64 / 1e5;
    let heur = |i: usize| metres_k(node_lat(i), node_lon(i), to_lat, to_lon, kx);

    for sn in &starts {
        for &v in &[sn.a, sn.b] {
            let vi = v as usize;
            let c = sn.off * 3.0 + metres_k(sn.lat, sn.lon, node_lat(vi), node_lon(vi), kx);
            if c < cost[vi] {
                cost[vi] = c;
                seed[vi] = Some(*sn);
                heap.push(HeapItem {
                    est: c + heur(vi),
                    node: v,
                });
            }
        }
    }

    let mut exit_idx: Vec<u16> = vec![u16::MAX; size];
    for (si, sn) in ends.iter().enumerate() {
        let sidx = si as u16;
        for &v in &[sn.a, sn.b] {
            let vi = v as usize;
            let cur = exit_idx[vi];
            if cur == u16::MAX || ends[cur as usize].off > sn.off {
                exit_idx[vi] = sidx;
            }
        }
    }

    let mut best: Option<u32> = None;
    let mut best_cost = f64::INFINITY;

    while let Some(item) = heap.pop() {
        let v = item.node;
        let vi = v as usize;
        if item.est >= best_cost + 1.0 {
            break;
        }
        if item.est > cost[vi] + heur(vi) + 0.01 {
            continue;
        }
        let ex = exit_idx[vi];
        if ex != u16::MAX {
            let sn = &ends[ex as usize];
            let total = cost[vi] + metres_k(node_lat(vi), node_lon(vi), sn.lat, sn.lon, kx) + sn.off * 3.0;
            if total < best_cost {
                best_cost = total;
                best = Some(v);
            }
        }
        let vlat = node_lat(vi);
        let vlon = node_lon(vi);
        let mut e = g.head[vi];
        while e != u32::MAX {
            let ei = e as usize;
            let u = g.adj_to[ei];
            e = g.adj_next[ei];
            let ui = u as usize;
            let c = cost[vi] + metres_k(vlat, vlon, node_lat(ui), node_lon(ui), kx);
            if c < cost[ui] {
                cost[ui] = c;
                back[ui] = v;
                seed[ui] = None;
                heap.push(HeapItem {
                    est: c + heur(ui),
                    node: u,
                });
            }
        }
    }

    let best_node = best?;
    let exit = ends[exit_idx[best_node as usize] as usize];

    let mut pts: Vec<(f64, f64)> = Vec::with_capacity(64);
    pts.push((to_lat, to_lon));
    pts.push((exit.lat, exit.lon));
    let mut v = best_node;
    loop {
        let vi = v as usize;
        pts.push((node_lat(vi), node_lon(vi)));
        if back[vi] == u32::MAX {
            break;
        }
        v = back[vi];
    }
    if let Some(sn) = seed[v as usize] {
        pts.push((sn.lat, sn.lon));
    }
    pts.push((from_lat, from_lon));
    pts.reverse();

    let mut length = 0.0f64;
    for w in pts.windows(2) {
        length += metres(w[0].0, w[0].1, w[1].0, w[1].1);
    }
    if length >= direct * 4.0 + 600.0 {
        return None;
    }

    let mut out = Vec::with_capacity(pts.len() * 2);
    for (la, lo) in pts {
        out.push(la);
        out.push(lo);
    }
    Some(out)
}
