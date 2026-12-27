use std::collections::HashMap;
use std::hash::{BuildHasherDefault, Hasher};

/// Minimal Fx-style hasher for integer grid keys (avoids SipHash overhead).
#[derive(Default)]
pub struct FxHasher {
    hash: u64,
}

const K: u64 = 0x517c_c1b7_2722_0a95;

impl FxHasher {
    #[inline]
    fn add(&mut self, word: u64) {
        self.hash = (self.hash.rotate_left(5) ^ word).wrapping_mul(K);
    }
}

impl Hasher for FxHasher {
    #[inline]
    fn finish(&self) -> u64 {
        self.hash
    }

    #[inline]
    fn write(&mut self, bytes: &[u8]) {
        let mut i = 0;
        while i + 8 <= bytes.len() {
            let w = u64::from_ne_bytes([bytes[i], bytes[i + 1], bytes[i + 2], bytes[i + 3], bytes[i + 4], bytes[i + 5], bytes[i + 6], bytes[i + 7]]);
            self.add(w);
            i += 8;
        }
        if i < bytes.len() {
            let mut buf = [0u8; 8];
            buf[..bytes.len() - i].copy_from_slice(&bytes[i..]);
            self.add(u64::from_ne_bytes(buf));
        }
    }

    #[inline]
    fn write_i64(&mut self, i: i64) {
        self.add(i as u64);
    }

    #[inline]
    fn write_u64(&mut self, i: u64) {
        self.add(i);
    }

    #[inline]
    fn write_i32(&mut self, i: i32) {
        self.add(i as u64);
    }

    #[inline]
    fn write_u32(&mut self, i: u32) {
        self.add(i as u64);
    }
}

pub type FxHashMap<K, V> = HashMap<K, V, BuildHasherDefault<FxHasher>>;

#[inline]
pub fn fx_map<K, V>() -> FxHashMap<K, V> {
    HashMap::with_hasher(BuildHasherDefault::default())
}
