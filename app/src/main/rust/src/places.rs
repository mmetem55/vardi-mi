use std::sync::{OnceLock, RwLock};

// Draw order of the map matching PlaceIndex.kt RANK array
const RANK: [i8; 21] = [
    -1, -1, 9, 8, 4, 3, 6, 5, 11, 7, 12, 10, 1, 0, 2, 13, 14, 15, 0, 16, 17,
];

struct PlaceStore {
    lat: Vec<i32>,
    lon: Vec<i32>,
    types: Vec<i8>,
    offsets: Vec<i32>,
    names: Vec<u8>,
}

impl PlaceStore {
    fn empty() -> Self {
        Self {
            lat: Vec::new(),
            lon: Vec::new(),
            types: Vec::new(),
            offsets: Vec::new(),
            names: Vec::new(),
        }
    }

    #[inline]
    fn name_bytes(&self, i: usize) -> &[u8] {
        let s = self.offsets[i].max(0) as usize;
        let e = self.offsets[i + 1].max(s as i32) as usize;
        if e <= self.names.len() {
            &self.names[s..e]
        } else {
            &[]
        }
    }

    #[inline]
    fn far(&self, i: usize, la: i32, lo: i32) -> i64 {
        let y = (self.lat[i] - la) as i64;
        let x = (self.lon[i] - lo) as i64 * 3 / 4;
        x * x + y * y
    }
}

fn store() -> &'static RwLock<PlaceStore> {
    static STORE: OnceLock<RwLock<PlaceStore>> = OnceLock::new();
    STORE.get_or_init(|| RwLock::new(PlaceStore::empty()))
}

#[inline]
fn fold_char(c: char) -> char {
    match c {
        'a'..='z' | '0'..='9' => c,
        'I' | 'İ' | 'ı' => 'i',
        'A'..='Z' => ((c as u8) + 32) as char,
        'Ş' | 'ş' => 's',
        'Ğ' | 'ğ' => 'g',
        'Ü' | 'ü' => 'u',
        'Ö' | 'ö' => 'o',
        'Ç' | 'ç' => 'c',
        _ => c.to_lowercase().next().unwrap_or(c),
    }
}

/// Returns char position of folded `q` inside UTF-8 `hay`, reusing `buf` to avoid allocations.
fn find_folded(hay: &str, q: &[char], buf: &mut Vec<char>) -> Option<usize> {
    if q.is_empty() {
        return Some(0);
    }
    let first = q[0];
    let q_len = q.len();
    buf.clear();
    buf.extend(hay.chars().map(fold_char));
    if buf.len() < q_len {
        return None;
    }
    let end = buf.len() - q_len;
    for i in 0..=end {
        if buf[i] != first {
            continue;
        }
        let mut ok = true;
        for k in 1..q_len {
            if buf[i + k] != q[k] {
                ok = false;
                break;
            }
        }
        if ok {
            return Some(i);
        }
    }
    None
}

pub fn init(lat: Vec<i32>, lon: Vec<i32>, types: Vec<i8>, offsets: Vec<i32>, names: Vec<u8>) {
    let n = lat.len().min(lon.len()).min(types.len());
    if offsets.len() <= n {
        return;
    }
    let mut st = store().write().unwrap_or_else(|e| e.into_inner());
    *st = PlaceStore {
        lat,
        lon,
        types,
        offsets,
        names,
    };
}

/// Returns matching place indices ordered by:
/// group 0: neighbourhood prefix, group 1: other prefix, group 2: substring.
/// Within each group, nearest to `(near_lat, near_lon)` if `has_near` is true.
pub fn search(query: &str, has_near: bool, near_lat: f64, near_lon: f64, limit: i32) -> Vec<i32> {
    if limit <= 0 {
        return Vec::new();
    }
    let q_chars: Vec<char> = query.trim().chars().map(fold_char).collect();
    if q_chars.len() < 2 {
        return Vec::new();
    }
    let st = store().read().unwrap_or_else(|e| e.into_inner());
    let n = st.lat.len().min(st.lon.len()).min(st.types.len());
    if n == 0 || st.offsets.len() <= n {
        return Vec::new();
    }

    let mut groups: [Vec<i32>; 3] = [Vec::new(), Vec::new(), Vec::new()];
    let mut scratch: Vec<char> = Vec::with_capacity(128);
    for i in 0..n {
        if let Ok(name) = std::str::from_utf8(st.name_bytes(i)) {
            if let Some(pos) = find_folded(name, &q_chars, &mut scratch) {
                let g = if pos == 0 {
                    if st.types[i] == 0 { 0 } else { 1 }
                } else {
                    2
                };
                groups[g].push(i as i32);
            }
        }
    }

    let lim = limit as usize;
    let mut out = Vec::with_capacity(lim);
    let la = (near_lat * 1e5) as i32;
    let lo = (near_lon * 1e5) as i32;

    for mut g in groups {
        if out.len() >= lim {
            break;
        }
        let need = lim - out.len();
        if has_near && g.len() > 1 {
            if g.len() > need {
                g.select_nth_unstable_by_key(need - 1, |&idx| st.far(idx as usize, la, lo));
                g.truncate(need);
            }
            g.sort_unstable_by_key(|&idx| st.far(idx as usize, la, lo));
        } else if g.len() > need {
            g.truncate(need);
        }
        out.extend_from_slice(&g);
    }
    out
}

/// Fast native viewport filter for map place icons (replaces scanning 150k places in Kotlin).
pub fn in_view(south: f64, west: f64, north: f64, east: f64, top_rank: i32, limit: i32) -> Vec<i32> {
    if limit <= 0 || top_rank < 0 {
        return Vec::new();
    }
    let st = store().read().unwrap_or_else(|e| e.into_inner());
    let n = st.lat.len().min(st.lon.len()).min(st.types.len());
    if n == 0 {
        return Vec::new();
    }
    let s = (south * 1e5) as i32;
    let nn = (north * 1e5) as i32;
    let w = (west * 1e5) as i32;
    let e = (east * 1e5) as i32;
    let max_r = (top_rank as usize).min(17);

    let mut ranked: Vec<Vec<i32>> = vec![Vec::new(); max_r + 1];
    for i in 0..n {
        let la = st.lat[i];
        if la < s || la > nn {
            continue;
        }
        let lo = st.lon[i];
        if lo < w || lo > e {
            continue;
        }
        let ty = st.types[i] as usize;
        if ty >= RANK.len() {
            continue;
        }
        let r = RANK[ty];
        if r < 0 || (r as usize) > max_r {
            continue;
        }
        ranked[r as usize].push(i as i32);
    }

    let lim = limit as usize;
    let mut out = Vec::with_capacity(lim);
    for bucket in ranked {
        if out.len() >= lim {
            break;
        }
        let take = (lim - out.len()).min(bucket.len());
        out.extend_from_slice(&bucket[..take]);
    }
    out
}
