use std::sync::{OnceLock, RwLock};

fn store() -> &'static RwLock<Vec<u8>> {
    static STORE: OnceLock<RwLock<Vec<u8>>> = OnceLock::new();
    STORE.get_or_init(|| RwLock::new(Vec::new()))
}

/// Stores shapes.bin once in native Rust memory so route decoding never copies 6 MB over JNI.
pub fn init(buf: Vec<u8>) {
    let mut st = store().write().unwrap_or_else(|e| e.into_inner());
    *st = buf;
}

/// Decodes a shapes.bin zigzag-varint segment at [off..off+len] into interleaved [lat0, lon0, ...].
pub fn decode_shape(buf: &[u8], off: i32, len: i32) -> Option<Vec<f64>> {
    if off < 0 || len < 4 {
        return None;
    }
    let start = off as usize;
    let end = start.checked_add(len as usize)?;
    if end > buf.len() {
        return None;
    }
    let data = &buf[start..end];
    let n = i32::from_le_bytes([data[0], data[1], data[2], data[3]]);
    if n <= 0 || n > 500_000 {
        return None;
    }
    let n_u = n as usize;
    let mut out = Vec::with_capacity(n_u * 2);
    let mut p = 4usize;
    let mut la = 0i64;
    let mut lo = 0i64;

    for _ in 0..n_u {
        let mut r = 0u64;
        let mut s = 0u32;
        loop {
            if p >= data.len() || s >= 64 {
                return None;
            }
            let x = data[p];
            p += 1;
            r |= ((x & 0x7F) as u64) << s;
            if x < 0x80 {
                break;
            }
            s += 7;
        }
        la += ((r >> 1) as i64) ^ (-((r & 1) as i64));

        r = 0;
        s = 0;
        loop {
            if p >= data.len() || s >= 64 {
                return None;
            }
            let x = data[p];
            p += 1;
            r |= ((x & 0x7F) as u64) << s;
            if x < 0x80 {
                break;
            }
            s += 7;
        }
        lo += ((r >> 1) as i64) ^ (-((r & 1) as i64));

        out.push(la as f64 / 1e6);
        out.push(lo as f64 / 1e6);
    }
    Some(out)
}

/// Zero-copy decode directly from the resident native shapes.bin buffer.
pub fn decode_at(off: i32, len: i32) -> Option<Vec<f64>> {
    let st = store().read().unwrap_or_else(|e| e.into_inner());
    decode_shape(&st, off, len)
}
