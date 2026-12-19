use std::sync::{OnceLock, RwLock};

// Draw order of the map matching PlaceIndex.kt RANK array
const RANK: [i8; 21] = [
    -1, -1, 9, 8, 4, 3, 6, 5, 11, 7, 12, 10, 1, 0, 2, 13, 14, 15, 0, 16, 17,
];

struct PlaceStore {
    lat: Vec<i32>,
    lon: Vec<i32>,
    types: Vec<i8>,
    /// Byte offsets into `folded` (length = n + 1).
    offsets: Vec<u32>,
    /// All place names pre-folded once at init (Turkish -> ASCII lowercase).
    /// Eliminates per-query UTF-8 decoding, char folding, and heap allocations.
    folded: Vec<u8>,
}

impl PlaceStore {
    fn empty() -> Self {
        Self {
            lat: Vec::new(),
            lon: Vec::new(),
            types: Vec::new(),
            offsets: Vec::new(),
            folded: Vec::new(),
        }
    }

    #[inline]
    fn name_bytes(&self, i: usize) -> &[u8] {
        let s = self.offsets[i] as usize;
        let e = self.offsets[i + 1] as usize;
        &self.folded[s..e]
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
fn fold_into(src: &str, out: &mut Vec<u8>) {
    for c in src.chars() {
        match c {
            'a'..='z' | '0'..='9' | ' ' | '-' | '.' | '/' => out.push(c as u8),
            'I' | 'İ' | 'ı' => out.push(b'i'),
            'A'..='Z' => out.push((c as u8) + 32),
            'Ş' | 'ş' => out.push(b's'),
            'Ğ' | 'ğ' => out.push(b'g'),
            'Ü' | 'ü' => out.push(b'u'),
            'Ö' | 'ö' => out.push(b'o'),
            'Ç' | 'ç' => out.push(b'c'),
            c if c.is_ascii() => out.push((c as u8).to_ascii_lowercase()),
            _ => {
                let mut buf = [0u8; 4];
                for lc in c.to_lowercase() {
                    let s = lc.encode_utf8(&mut buf);
                    out.extend_from_slice(s.as_bytes());
                }
            }
        }
    }
}

#[inline]
fn find_subslice(hay: &[u8], needle: &[u8]) -> Option<usize> {
    let nlen = needle.len();
    if nlen == 0 {
        return Some(0);
    }
    if hay.len() < nlen {
        return None;
    }
    let first = needle[0];
    let limit = hay.len() - nlen;
    let mut i = 0usize;
    while i <= limit {
        if hay[i] == first {
            if nlen == 1 || &hay[i..i + nlen] == needle {
                return Some(i);
            }
        }
        i += 1;
    }
    None
}

pub fn init(lat: Vec<i32>, lon: Vec<i32>, types: Vec<i8>, offsets: Vec<i32>, names: Vec<u8>) {
    let n = lat.len().min(lon.len()).min(types.len());
    if offsets.len() <= n {
        return;
    }
    // Pre-fold every name ONCE into compact lowercase ASCII/UTF-8 bytes.
    let mut folded = Vec::with_capacity(names.len());
    let mut f_offs = Vec::with_capacity(n + 1);
    f_offs.push(0u32);
    for i in 0..n {
        let s = offsets[i].max(0) as usize;
        let e = (offsets[i + 1].max(s as i32) as usize).min(names.len());
        if let Ok(raw) = std::str::from_utf8(&names[s..e]) {
            fold_into(raw, &mut folded);
        }
        f_offs.push(folded.len() as u32);
    }
    folded.shrink_to_fit();
    f_offs.shrink_to_fit();

    let mut st = store().write().unwrap_or_else(|e| e.into_inner());
    *st = PlaceStore {
        lat,
        lon,
        types,
        offsets: f_offs,
        folded,
    };
}

/// Returns matching place indices ordered by:
/// group 0: neighbourhood prefix, group 1: other prefix, group 2: substring.
/// Within each group, nearest to `(near_lat, near_lon)` if `has_near` is true.
pub fn search(query: &str, has_near: bool, near_lat: f64, near_lon: f64, limit: i32) -> Vec<i32> {
    if limit <= 0 {
        return Vec::new();
    }
    let trimmed = query.trim();
    if trimmed.chars().count() < 2 {
        return Vec::new();
    }
    let mut q_bytes = Vec::with_capacity(trimmed.len());
    fold_into(trimmed, &mut q_bytes);
    if q_bytes.len() < 2 {
        return Vec::new();
    }

    let st = store().read().unwrap_or_else(|e| e.into_inner());
    let n = st.lat.len().min(st.lon.len()).min(st.types.len());
    if n == 0 || st.offsets.len() <= n {
        return Vec::new();
    }

    let mut groups: [Vec<i32>; 3] = [Vec::new(), Vec::new(), Vec::with_capacity(64)];
    let q = q_bytes.as_slice();
    let mut off_s = st.offsets[0] as usize;
    for i in 0..n {
        let off_e = st.offsets[i + 1] as usize;
        let hay = &st.folded[off_s..off_e];
        off_s = off_e;
        if let Some(pos) = find_subslice(hay, q) {
            let g = if pos == 0 {
                if st.types[i] == 0 { 0 } else { 1 }
            } else {
                2
            };
            groups[g].push(i as i32);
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
