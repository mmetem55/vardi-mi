/// Decodes a zigzag-varint delta-encoded polyline segment from `shapes.bin`
/// into an interleaved `[lat0, lon0, lat1, lon1, ...]` Vec<f64>.
pub fn decode_shape(buf: &[u8], off: i32, len: i32) -> Option<Vec<f64>> {
    if off < 0 || len < 4 {
        return None;
    }
    let start = off as usize;
    let end = start.checked_add(len as usize)?;
    if end > buf.len() {
        return None;
    }
    let slice = &buf[start..end];
    let n = u32::from_le_bytes([slice[0], slice[1], slice[2], slice[3]]) as usize;
    if n == 0 {
        return Some(Vec::new());
    }
    // Sanity bound against corrupt headers (a single route never has > 500k points)
    if n > 500_000 {
        return None;
    }

    let mut out = Vec::with_capacity(n * 2);
    let mut p = 4usize;
    let mut a: i64 = 0;
    let mut o: i64 = 0;

    #[inline]
    fn read_varint(data: &[u8], pos: &mut usize) -> Option<i64> {
        let mut r: u64 = 0;
        let mut s: u32 = 0;
        loop {
            let x = *data.get(*pos)?;
            *pos += 1;
            r |= ((x & 0x7F) as u64) << s;
            if x < 0x80 {
                break;
            }
            s += 7;
            if s >= 64 {
                return None;
            }
        }
        let val = (r >> 1) as i64 ^ -((r & 1) as i64);
        Some(val)
    }

    for _ in 0..n {
        let da = read_varint(slice, &mut p)?;
        let do_ = read_varint(slice, &mut p)?;
        a = a.wrapping_add(da);
        o = o.wrapping_add(do_);
        out.push(a as f64 / 1e6);
        out.push(o as f64 / 1e6);
    }
    Some(out)
}
