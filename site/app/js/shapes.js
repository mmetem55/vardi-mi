/* Pure JS decoder for prebuilt repo shapes.bin (matches app/src/main/rust/src/shapes.rs) */

let buf = null;
let byHat = new Map();
let loadPromise = null;
const decodedCache = new Map();
const RX = /^(.+)_([GD])_D(\d+)$/;

function readI32LE(dv, off) {
  return dv.getInt32(off, true);
}

function readU16LE(dv, off) {
  return dv.getUint16(off, true);
}

export function loadShapes() {
  if (loadPromise) return loadPromise;
  loadPromise = (async () => {
    const res = await fetch("data/shapes.bin");
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const ab = await res.arrayBuffer();
    const u8 = new Uint8Array(ab);
    const dv = new DataView(ab);
    if (u8.length < 8) throw new Error("Invalid shapes.bin");
    const magic = String.fromCharCode(u8[0], u8[1], u8[2], u8[3]);
    if (magic !== "VSH1") throw new Error("Unsupported shapes.bin header");

    const td = new TextDecoder("utf-8");
    const n = readI32LE(dv, 4);
    const map = new Map();
    let p = 8;

    for (let i = 0; i < n; i++) {
      if (p >= u8.length) break;
      const cl = u8[p++];
      const code = td.decode(u8.subarray(p, p + cl));
      p += cl;
      const nl = readU16LE(dv, p);
      p += 2;
      const name = td.decode(u8.subarray(p, p + nl));
      p += nl;
      const length = readI32LE(dv, p);
      const dl = readI32LE(dv, p + 4);
      p += 8;

      const m = RX.exec(code);
      if (m) {
        const v = { code, hat: m[1], dir: m[2], no: Number(m[3]), name, length, off: p, len: dl };
        let list = map.get(v.hat);
        if (!list) { list = []; map.set(v.hat, list); }
        list.push(v);
      }
      p += dl;
    }

    buf = u8;
    byHat = map;
    return true;
  })().catch((err) => {
    loadPromise = null;
    throw err;
  });
  return loadPromise;
}

export function getVariants(hat, dir) {
  const list = byHat.get(hat) || [];
  return list.filter((v) => v.dir === dir).sort((a, b) => a.no - b.no);
}

export function pickVariant(hat, dir, code = null) {
  const list = getVariants(hat, dir);
  if (!list.length) return null;
  if (code) {
    const exact = list.find((v) => v.code === code);
    if (exact) return exact;
  }
  return list.find((v) => v.no === 0) || list.reduce((a, b) => (b.length > a.length ? b : a), list[0]);
}

export function decodeVariant(variant) {
  if (!variant || !buf || variant.off < 0 || variant.len < 4) return [];
  if (decodedCache.has(variant.code)) return decodedCache.get(variant.code);

  const start = variant.off;
  const end = start + variant.len;
  if (end > buf.length) return [];
  const dv = new DataView(buf.buffer, buf.byteOffset + start, variant.len);
  const n = dv.getInt32(0, true);
  if (n <= 0 || n > 500000) return [];

  const coords = new Array(n);
  let p = start + 4;
  let la = 0;
  let lo = 0;

  for (let i = 0; i < n; i++) {
    let r = 0n, s = 0n;
    while (true) {
      if (p >= end || s >= 64n) return [];
      const x = BigInt(buf[p++]);
      r |= (x & 0x7fn) << s;
      if (x < 0x80n) break;
      s += 7n;
    }
    la += Number((r >> 1n) ^ -(r & 1n));

    r = 0n; s = 0n;
    while (true) {
      if (p >= end || s >= 64n) return [];
      const x = BigInt(buf[p++]);
      r |= (x & 0x7fn) << s;
      if (x < 0x80n) break;
      s += 7n;
    }
    lo += Number((r >> 1n) ^ -(r & 1n));

    coords[i] = [la / 1e6, lo / 1e6];
  }

  if (decodedCache.size > 40) {
    const first = decodedCache.keys().next().value;
    decodedCache.delete(first);
  }
  decodedCache.set(variant.code, coords);
  return coords;
}
