mod geo;
mod hash;
mod live;
mod places;
mod router;
mod shapes;
mod vault;
mod ways;

use jni::objects::{JByteArray, JDoubleArray, JFloatArray, JIntArray, JObject, JString};
use jni::sys::{jboolean, jbyteArray, jdouble, jdoubleArray, jint, jintArray, jlong, jsize, jstring};
use jni::JNIEnv;

fn read_doubles(env: &JNIEnv, arr: &JDoubleArray) -> Vec<f64> {
    if arr.is_null() {
        return Vec::new();
    }
    let len = env.get_array_length(arr).unwrap_or(0).max(0) as usize;
    let mut out = vec![0.0f64; len];
    if len > 0 {
        let _ = env.get_double_array_region(arr, 0, &mut out);
    }
    out
}

fn read_floats(env: &JNIEnv, arr: &JFloatArray) -> Vec<f32> {
    if arr.is_null() {
        return Vec::new();
    }
    let len = env.get_array_length(arr).unwrap_or(0).max(0) as usize;
    let mut out = vec![0.0f32; len];
    if len > 0 {
        let _ = env.get_float_array_region(arr, 0, &mut out);
    }
    out
}

fn read_ints(env: &JNIEnv, arr: &JIntArray) -> Vec<i32> {
    if arr.is_null() {
        return Vec::new();
    }
    let len = env.get_array_length(arr).unwrap_or(0).max(0) as usize;
    let mut out = vec![0i32; len];
    if len > 0 {
        let _ = env.get_int_array_region(arr, 0, &mut out);
    }
    out
}

fn read_bytes(env: &JNIEnv, arr: &JByteArray) -> Vec<u8> {
    if arr.is_null() {
        return Vec::new();
    }
    env.convert_byte_array(arr).unwrap_or_default()
}

fn make_byte_array(env: &JNIEnv, data: &[u8]) -> jbyteArray {
    match env.byte_array_from_slice(data) {
        Ok(arr) => arr.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn make_int_array(env: &JNIEnv, data: &[i32]) -> jintArray {
    match env.new_int_array(data.len() as jsize) {
        Ok(arr) => {
            if !data.is_empty() {
                let _ = env.set_int_array_region(&arr, 0, data);
            }
            arr.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

fn make_double_array(env: &JNIEnv, data: &[f64]) -> jdoubleArray {
    match env.new_double_array(data.len() as jsize) {
        Ok(arr) => {
            if !data.is_empty() {
                let _ = env.set_double_array_region(&arr, 0, data);
            }
            arr.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_initStops(
    env: JNIEnv,
    _this: JObject,
    lat: JDoubleArray,
    lon: JDoubleArray,
) {
    geo::init_stops(read_doubles(&env, &lat), read_doubles(&env, &lon));
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_nearest(
    env: JNIEnv,
    _this: JObject,
    lat: jdouble,
    lon: jdouble,
    k: jint,
) -> jintArray {
    let out = geo::nearest(lat, lon, k);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_inBox(
    env: JNIEnv,
    _this: JObject,
    s: jdouble,
    w: jdouble,
    n: jdouble,
    e: jdouble,
    max: jint,
) -> jintArray {
    let out = geo::in_box(s, w, n, e, max);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_stopsGeoJson(
    env: JNIEnv,
    _this: JObject,
    lat: JDoubleArray,
    lon: JDoubleArray,
    codes: JIntArray,
) -> jstring {
    let la = read_doubles(&env, &lat);
    let lo = read_doubles(&env, &lon);
    let cd = read_ints(&env, &codes);
    let json = geo::stops_geojson(&la, &lo, &cd);
    match env.new_string(json) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_routeDistance(
    env: JNIEnv,
    _this: JObject,
    rlat: JDoubleArray,
    rlon: JDoubleArray,
    target: jint,
    blat: jdouble,
    blon: jdouble,
    hint: jint,
) -> jdouble {
    let la = read_doubles(&env, &rlat);
    let lo = read_doubles(&env, &rlon);
    geo::route_distance(&la, &lo, target, blat, blon, hint)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_initSegments(
    env: JNIEnv,
    _this: JObject,
    ids: JIntArray,
    offs: JIntArray,
    lat: JFloatArray,
    lon: JFloatArray,
) {
    geo::init_segments(
        read_ints(&env, &ids),
        read_ints(&env, &offs),
        read_floats(&env, &lat),
        read_floats(&env, &lon),
    );
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_segmentsInBox(
    env: JNIEnv,
    _this: JObject,
    s: jdouble,
    w: jdouble,
    n: jdouble,
    e: jdouble,
    max: jint,
) -> jintArray {
    let out = geo::segments_in_box(s, w, n, e, max);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_etaTraffic(
    env: JNIEnv,
    _this: JObject,
    rlat: JDoubleArray,
    rlon: JDoubleArray,
    target: jint,
    blat: jdouble,
    blon: jdouble,
    hint: jint,
    speeds: JFloatArray,
    sched_min_per_km: jdouble,
    out: JDoubleArray,
) -> jint {
    let la = read_doubles(&env, &rlat);
    let lo = read_doubles(&env, &rlon);
    let spd = read_floats(&env, &speeds);
    match geo::eta_traffic(&la, &lo, target, blat, blon, hint, &spd, sched_min_per_km) {
        Some(vals) => {
            if !out.is_null() {
                let _ = env.set_double_array_region(&out, 0, &vals);
            }
            0
        }
        None => -1,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_locateOnRoute(
    env: JNIEnv,
    _this: JObject,
    rlat: JDoubleArray,
    rlon: JDoubleArray,
    blat: jdouble,
    blon: jdouble,
    hint: jint,
) -> jdouble {
    let la = read_doubles(&env, &rlat);
    let lo = read_doubles(&env, &rlon);
    geo::locate_on_route(&la, &lo, blat, blon, hint)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_routerBuild(
    env: JNIEnv,
    _this: JObject,
    lat: JDoubleArray,
    lon: JDoubleArray,
    pat_off: JIntArray,
    pat_stops: JIntArray,
    pat_time: JFloatArray,
    pat_wait: JFloatArray,
    pat_mode: JIntArray,
    pat_line: JIntArray,
) {
    router::build(
        read_doubles(&env, &lat),
        read_doubles(&env, &lon),
        read_ints(&env, &pat_off),
        read_ints(&env, &pat_stops),
        read_floats(&env, &pat_time),
        read_floats(&env, &pat_wait),
        read_ints(&env, &pat_mode),
        read_ints(&env, &pat_line),
    );
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_routerQuery(
    env: JNIEnv,
    _this: JObject,
    o_lat: jdouble,
    o_lon: jdouble,
    d_lat: jdouble,
    d_lon: jdouble,
    max_alt: jint,
) -> jintArray {
    let out = router::query(o_lat, o_lon, d_lat, d_lon, max_alt);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_routerQueryFiltered(
    env: JNIEnv,
    _this: JObject,
    o_lat: jdouble,
    o_lon: jdouble,
    d_lat: jdouble,
    d_lon: jdouble,
    max_alt: jint,
    banned_mode_mask: jint,
) -> jintArray {
    let out = router::query_with_modes(o_lat, o_lon, d_lat, d_lon, max_alt, banned_mode_mask);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_decodeShape(
    env: JNIEnv,
    _this: JObject,
    buf: JByteArray,
    off: jint,
    len: jint,
) -> jdoubleArray {
    let data = read_bytes(&env, &buf);
    match shapes::decode_shape(&data, off, len) {
        Some(coords) => make_double_array(&env, &coords),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_placesInit(
    env: JNIEnv,
    _this: JObject,
    lat: JIntArray,
    lon: JIntArray,
    types: JByteArray,
    offsets: JIntArray,
    utf8_names: JByteArray,
) {
    let t_raw = read_bytes(&env, &types);
    let types_i8: Vec<i8> = t_raw.into_iter().map(|b| b as i8).collect();
    places::init(
        read_ints(&env, &lat),
        read_ints(&env, &lon),
        types_i8,
        read_ints(&env, &offsets),
        read_bytes(&env, &utf8_names),
    );
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_placesSearch(
    mut env: JNIEnv,
    _this: JObject,
    query: JString,
    has_near: jboolean,
    near_lat: jdouble,
    near_lon: jdouble,
    limit: jint,
) -> jintArray {
    let q: String = match env.get_string(&query) {
        Ok(s) => s.into(),
        Err(_) => return make_int_array(&env, &[]),
    };
    let out = places::search(&q, has_near != 0, near_lat, near_lon, limit);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_placesInView(
    env: JNIEnv,
    _this: JObject,
    south: jdouble,
    west: jdouble,
    north: jdouble,
    east: jdouble,
    top_rank: jint,
    limit: jint,
) -> jintArray {
    let out = places::in_view(south, west, north, east, top_rank, limit);
    make_int_array(&env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_trafficGeoJson(
    env: JNIEnv,
    _this: JObject,
    s: jdouble,
    w: jdouble,
    n: jdouble,
    e: jdouble,
    zoom: jdouble,
    cong: JByteArray,
    major: JByteArray,
) -> jstring {
    let cg_u8 = read_bytes(&env, &cong);
    let cg_i8: Vec<i8> = cg_u8.into_iter().map(|b| b as i8).collect();
    let mj = read_bytes(&env, &major);
    let json = geo::traffic_geojson(s, w, n, e, zoom, &cg_i8, &mj);
    match env.new_string(json) {
        Ok(st) => st.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_wayRoute(
    env: JNIEnv,
    _this: JObject,
    cells_data: JByteArray,
    cell_lens: JIntArray,
    layer: jint,
    from_lat: jdouble,
    from_lon: jdouble,
    to_lat: jdouble,
    to_lon: jdouble,
) -> jdoubleArray {
    let data = read_bytes(&env, &cells_data);
    let lens = read_ints(&env, &cell_lens);
    match ways::route(&data, &lens, layer, from_lat, from_lon, to_lat, to_lon) {
        Some(coords) => make_double_array(&env, &coords),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_extractSoapResult(
    mut env: JNIEnv,
    _this: JObject,
    xml: JString,
    method: JString,
) -> jstring {
    let xml_s: String = match env.get_string(&xml) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let method_s: String = match env.get_string(&method) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let out = live::extract_soap_result(&xml_s, &method_s);
    match env.new_string(out) {
        Ok(st) => st.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_parseVehicles(
    mut env: JNIEnv,
    _this: JObject,
    json: JString,
    hat_filter: JString,
    now_ms: jlong,
) -> jstring {
    let json_s: String = match env.get_string(&json) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let hat_s: String = match env.get_string(&hat_filter) {
        Ok(s) => s.into(),
        Err(_) => String::new(),
    };
    let out = live::parse_vehicles(&json_s, &hat_s, now_ms as i64);
    match env.new_string(out) {
        Ok(st) => st.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_shapesInit(
    env: JNIEnv,
    _this: JObject,
    buf: JByteArray,
) {
    shapes::init(read_bytes(&env, &buf));
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_decodeShapeAt(
    env: JNIEnv,
    _this: JObject,
    off: jint,
    len: jint,
) -> jdoubleArray {
    match shapes::decode_at(off, len) {
        Some(coords) => make_double_array(&env, &coords),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_vaultSeal(
    env: JNIEnv,
    _this: JObject,
    key: JByteArray,
    nonce: JByteArray,
    plain: JByteArray,
) -> jbyteArray {
    let k = read_bytes(&env, &key);
    let n = read_bytes(&env, &nonce);
    let p = read_bytes(&env, &plain);
    match vault::seal(&k, &n, &p) {
        Some(sealed) => make_byte_array(&env, &sealed),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_mmetem55_vardimi_Native_vaultOpen(
    env: JNIEnv,
    _this: JObject,
    key: JByteArray,
    sealed: JByteArray,
) -> jbyteArray {
    let k = read_bytes(&env, &key);
    let s = read_bytes(&env, &sealed);
    match vault::open(&k, &s) {
        Some(plain) => make_byte_array(&env, &plain),
        None => std::ptr::null_mut(),
    }
}
