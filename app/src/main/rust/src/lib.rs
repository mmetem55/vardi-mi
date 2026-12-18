mod geo;
mod hash;
mod router;

use jni::objects::{JDoubleArray, JFloatArray, JIntArray, JObject};
use jni::sys::{jdouble, jint, jintArray, jsize};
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
