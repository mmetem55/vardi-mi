//! Lightweight zero-dependency authenticated encryption for on-device storage.
//!
//! Scheme: Encrypt-then-MAC using RFC 8439 ChaCha20 + HMAC-SHA256 (FIPS 180-4 / RFC 2104)
//! with domain-separated encryption and MAC subkeys, constant-time tag verification,
//! hard payload caps, and explicit subkey zeroing.
//!
//! Wire format: `version (1B = 0x01) || nonce (12B) || ciphertext (NB) || tag (32B)`.

use std::sync::atomic::{compiler_fence, Ordering};

const VERSION: u8 = 0x01;
const NONCE_LEN: usize = 12;
const KEY_LEN: usize = 32;
const TAG_LEN: usize = 32;
const HEADER_LEN: usize = 1 + NONCE_LEN;
const MAX_PLAINTEXT_LEN: usize = 4 * 1024 * 1024; // 4 MiB hard cap against OOM/DoS

const SHA256_K: [u32; 64] = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
];

#[inline]
fn zeroize(buf: &mut [u8]) {
    for b in buf.iter_mut() {
        *b = 0;
    }
    compiler_fence(Ordering::SeqCst);
}

#[inline]
fn ct_eq(a: &[u8; TAG_LEN], b: &[u8]) -> bool {
    if b.len() != TAG_LEN {
        return false;
    }
    let mut diff: u8 = 0;
    for i in 0..TAG_LEN {
        diff |= a[i] ^ b[i];
    }
    diff == 0
}

fn sha256(parts: &[&[u8]]) -> [u8; 32] {
    let mut h: [u32; 8] = [
        0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
        0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
    ];
    let mut total_len: u64 = 0;
    for p in parts {
        total_len = total_len.saturating_add(p.len() as u64);
    }

    let mut data = Vec::with_capacity(total_len as usize + 72);
    for p in parts {
        data.extend_from_slice(p);
    }
    data.push(0x80);
    while (data.len() % 64) != 56 {
        data.push(0);
    }
    let bit_len = total_len.wrapping_mul(8);
    data.extend_from_slice(&bit_len.to_be_bytes());

    let mut w = [0u32; 64];
    for chunk in data.chunks_exact(64) {
        for i in 0..16 {
            let j = i * 4;
            w[i] = u32::from_be_bytes([chunk[j], chunk[j + 1], chunk[j + 2], chunk[j + 3]]);
        }
        for i in 16..64 {
            let s0 = w[i - 15].rotate_right(7) ^ w[i - 15].rotate_right(18) ^ (w[i - 15] >> 3);
            let s1 = w[i - 2].rotate_right(17) ^ w[i - 2].rotate_right(19) ^ (w[i - 2] >> 10);
            w[i] = w[i - 16].wrapping_add(s0).wrapping_add(w[i - 7]).wrapping_add(s1);
        }
        let [mut a, mut b, mut c, mut d, mut e, mut f, mut g, mut hh] = h;
        for i in 0..64 {
            let s1 = e.rotate_right(6) ^ e.rotate_right(11) ^ e.rotate_right(25);
            let ch = (e & f) ^ ((!e) & g);
            let temp1 = hh.wrapping_add(s1).wrapping_add(ch).wrapping_add(SHA256_K[i]).wrapping_add(w[i]);
            let s0 = a.rotate_right(2) ^ a.rotate_right(13) ^ a.rotate_right(22);
            let maj = (a & b) ^ (a & c) ^ (b & c);
            let temp2 = s0.wrapping_add(maj);

            hh = g;
            g = f;
            f = e;
            e = d.wrapping_add(temp1);
            d = c;
            c = b;
            b = a;
            a = temp1.wrapping_add(temp2);
        }
        h[0] = h[0].wrapping_add(a);
        h[1] = h[1].wrapping_add(b);
        h[2] = h[2].wrapping_add(c);
        h[3] = h[3].wrapping_add(d);
        h[4] = h[4].wrapping_add(e);
        h[5] = h[5].wrapping_add(f);
        h[6] = h[6].wrapping_add(g);
        h[7] = h[7].wrapping_add(hh);
    }

    let mut out = [0u8; 32];
    for (i, word) in h.iter().enumerate() {
        out[i * 4..(i + 1) * 4].copy_from_slice(&word.to_be_bytes());
    }
    zeroize(&mut data);
    out
}

fn hmac_sha256(key: &[u8], parts: &[&[u8]]) -> [u8; 32] {
    let mut k_block = [0u8; 64];
    if key.len() > 64 {
        let hashed = sha256(&[key]);
        k_block[..32].copy_from_slice(&hashed);
    } else {
        k_block[..key.len()].copy_from_slice(key);
    }
    let mut ipad = [0x36u8; 64];
    let mut opad = [0x5cu8; 64];
    for i in 0..64 {
        ipad[i] ^= k_block[i];
        opad[i] ^= k_block[i];
    }
    let mut inner_parts: Vec<&[u8]> = Vec::with_capacity(parts.len() + 1);
    inner_parts.push(&ipad);
    for p in parts {
        inner_parts.push(p);
    }
    let inner = sha256(&inner_parts);
    let mac = sha256(&[&opad, &inner]);
    zeroize(&mut k_block);
    zeroize(&mut ipad);
    zeroize(&mut opad);
    mac
}

#[inline]
fn quarter_round(s: &mut [u32; 16], a: usize, b: usize, c: usize, d: usize) {
    s[a] = s[a].wrapping_add(s[b]);
    s[d] = (s[d] ^ s[a]).rotate_left(16);
    s[c] = s[c].wrapping_add(s[d]);
    s[b] = (s[b] ^ s[c]).rotate_left(12);
    s[a] = s[a].wrapping_add(s[b]);
    s[d] = (s[d] ^ s[a]).rotate_left(8);
    s[c] = s[c].wrapping_add(s[d]);
    s[b] = (s[b] ^ s[c]).rotate_left(7);
}

fn chacha20_xor(key: &[u8; 32], nonce: &[u8; 12], counter: u32, input: &[u8]) -> Vec<u8> {
    let mut state = [0u32; 16];
    state[0] = 0x61707865;
    state[1] = 0x3320646e;
    state[2] = 0x79622d32;
    state[3] = 0x6b206574;
    for i in 0..8 {
        let j = i * 4;
        state[4 + i] = u32::from_le_bytes([key[j], key[j + 1], key[j + 2], key[j + 3]]);
    }
    state[12] = counter;
    state[13] = u32::from_le_bytes([nonce[0], nonce[1], nonce[2], nonce[3]]);
    state[14] = u32::from_le_bytes([nonce[4], nonce[5], nonce[6], nonce[7]]);
    state[15] = u32::from_le_bytes([nonce[8], nonce[9], nonce[10], nonce[11]]);

    let mut out = Vec::with_capacity(input.len());
    let mut block_idx: u32 = counter;
    for chunk in input.chunks(64) {
        state[12] = block_idx;
        let mut work = state;
        for _ in 0..10 {
            quarter_round(&mut work, 0, 4, 8, 12);
            quarter_round(&mut work, 1, 5, 9, 13);
            quarter_round(&mut work, 2, 6, 10, 14);
            quarter_round(&mut work, 3, 7, 11, 15);
            quarter_round(&mut work, 0, 5, 10, 15);
            quarter_round(&mut work, 1, 6, 11, 12);
            quarter_round(&mut work, 2, 7, 8, 13);
            quarter_round(&mut work, 3, 4, 9, 14);
        }
        let mut stream = [0u8; 64];
        for i in 0..16 {
            let v = work[i].wrapping_add(state[i]);
            stream[i * 4..(i + 1) * 4].copy_from_slice(&v.to_le_bytes());
        }
        for (i, &b) in chunk.iter().enumerate() {
            out.push(b ^ stream[i]);
        }
        zeroize(&mut stream);
        block_idx = block_idx.wrapping_add(1);
    }
    out
}

pub fn seal(master_key: &[u8], nonce: &[u8], plaintext: &[u8]) -> Option<Vec<u8>> {
    if master_key.len() != KEY_LEN || nonce.len() != NONCE_LEN || plaintext.len() > MAX_PLAINTEXT_LEN {
        return None;
    }
    let mut n = [0u8; NONCE_LEN];
    n.copy_from_slice(nonce);

    let mut enc_key = hmac_sha256(master_key, &[b"vardi-vault-enc-v1"]);
    let mut mac_key = hmac_sha256(master_key, &[b"vardi-vault-mac-v1"]);

    let ct = chacha20_xor(&enc_key, &n, 1, plaintext);
    let hdr = [VERSION];
    let tag = hmac_sha256(&mac_key, &[&hdr, &n, &ct]);

    zeroize(&mut enc_key);
    zeroize(&mut mac_key);

    let mut sealed = Vec::with_capacity(HEADER_LEN + ct.len() + TAG_LEN);
    sealed.push(VERSION);
    sealed.extend_from_slice(&n);
    sealed.extend_from_slice(&ct);
    sealed.extend_from_slice(&tag);
    Some(sealed)
}

pub fn open(master_key: &[u8], sealed: &[u8]) -> Option<Vec<u8>> {
    if master_key.len() != KEY_LEN
        || sealed.len() < HEADER_LEN + TAG_LEN
        || sealed.len() > HEADER_LEN + MAX_PLAINTEXT_LEN + TAG_LEN
        || sealed[0] != VERSION
    {
        return None;
    }
    let body_end = sealed.len() - TAG_LEN;
    let body = &sealed[..body_end];
    let tag_in = &sealed[body_end..];

    let mut mac_key = hmac_sha256(master_key, &[b"vardi-vault-mac-v1"]);
    let expected = hmac_sha256(&mac_key, &[body]);
    zeroize(&mut mac_key);

    if !ct_eq(&expected, tag_in) {
        return None;
    }

    let mut n = [0u8; NONCE_LEN];
    n.copy_from_slice(&sealed[1..HEADER_LEN]);
    let ct = &sealed[HEADER_LEN..body_end];

    let mut enc_key = hmac_sha256(master_key, &[b"vardi-vault-enc-v1"]);
    let pt = chacha20_xor(&enc_key, &n, 1, ct);
    zeroize(&mut enc_key);
    Some(pt)
}
