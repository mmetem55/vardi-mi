// Fast geo helpers for ~40k stops: grid index, k-nearest, viewport query, along-route ETA distance.
#include <jni.h>
#include <cmath>
#include <vector>
#include <unordered_map>
#include <algorithm>
#include <cstdint>
#include <shared_mutex>

namespace {
constexpr double kCell = 0.01; // ~1.1 km grid cell
constexpr double kR = 6371000.0;
constexpr double kRad = M_PI / 180.0;

std::shared_mutex gMu; // readers (queries) share it, the init calls that rebuild the globals own it
std::vector<double> gLat, gLon;
std::unordered_map<int64_t, std::vector<int>> gGrid;

inline int64_t key(int cx, int cy) { return ((int64_t)cx << 32) ^ (uint32_t)cy; }
inline int cellOf(double v) { return (int)std::floor(v / kCell); }

// equirectangular metres, fine at city scale
inline double dist(double la1, double lo1, double la2, double lo2) {
    double x = (lo2 - lo1) * kRad * std::cos((la1 + la2) * 0.5 * kRad);
    double y = (la2 - la1) * kRad;
    return std::sqrt(x * x + y * y) * kR;
}

// ---- traffic segments (İBB UYM): vertex grid for nearest-segment lookup ----
std::vector<int> gSegId, gSegOff, gVSeg;
std::vector<float> gVLat, gVLon;
std::unordered_map<int64_t, std::vector<int>> gVGrid;
constexpr double kVCell = 0.002; // ~220 m
inline int vcell(double v) { return (int)std::floor(v / kVCell); }

// nearest segment index within maxM metres of the point, or -1
int segNear(double lat, double lon, double maxM) {
    int cx = vcell(lat), cy = vcell(lon), best = -1; double bd = maxM;
    for (int dx = -1; dx <= 1; dx++)
        for (int dy = -1; dy <= 1; dy++) {
            auto it = gVGrid.find(key(cx + dx, cy + dy));
            if (it == gVGrid.end()) continue;
            for (int v : it->second) {
                double d = dist(lat, lon, gVLat[v], gVLon[v]);
                if (d < bd) { bd = d; best = gVSeg[v]; }
            }
        }
    return best;
}

// harmonic-mean traffic speed (km/h) along a leg, sampled every ~120 m; -1 when no data
double legSpeed(double la1, double lo1, double la2, double lo2, const float* spd, int nSeg, double len) {
    int n = std::max(1, (int)(len / 120.0)); double inv = 0; int k = 0;
    for (int i = 0; i <= n; i++) {
        double t = n == 0 ? 0 : (double)i / n;
        int s = segNear(la1 + (la2 - la1) * t, lo1 + (lo2 - lo1) * t, 45.0);
        if (s >= 0 && s < nSeg && spd[s] > 0) { inv += 1.0 / spd[s]; k++; }
    }
    return k ? k / inv : -1;
}
} // namespace

extern "C" {

JNIEXPORT void JNICALL Java_com_mmetem55_vardimi_Native_initStops(JNIEnv* env, jobject, jdoubleArray lat, jdoubleArray lon) {
    std::unique_lock<std::shared_mutex> lk(gMu);
    jsize n = env->GetArrayLength(lat);
    gLat.assign(n, 0); gLon.assign(n, 0); gGrid.clear();
    env->GetDoubleArrayRegion(lat, 0, n, gLat.data());
    env->GetDoubleArrayRegion(lon, 0, n, gLon.data());
    for (int i = 0; i < n; i++) gGrid[key(cellOf(gLat[i]), cellOf(gLon[i]))].push_back(i);
}

// k nearest stop indices (ascending distance). Expands ring by ring.
JNIEXPORT jintArray JNICALL Java_com_mmetem55_vardimi_Native_nearest(JNIEnv* env, jobject, jdouble lat, jdouble lon, jint k) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    std::vector<std::pair<double, int>> c;
    int cx = cellOf(lat), cy = cellOf(lon);
    for (int r = 0; r <= 40; r++) {
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -r; dy <= r; dy++) {
                if (std::max(std::abs(dx), std::abs(dy)) != r) continue;
                auto it = gGrid.find(key(cx + dx, cy + dy));
                if (it == gGrid.end()) continue;
                for (int i : it->second) c.emplace_back(dist(lat, lon, gLat[i], gLon[i]), i);
            }
        // ring r fully covers radius r*cell*~100km/deg*0.9
        if ((int)c.size() >= k && r >= 1) {
            std::partial_sort(c.begin(), c.begin() + k, c.end());
            if (c[k - 1].first <= (r * kCell * 111000.0 * 0.7)) break;
        }
    }
    int m = std::min<int>(k, (int)c.size());
    std::partial_sort(c.begin(), c.begin() + m, c.end());
    jintArray out = env->NewIntArray(m);
    std::vector<jint> tmp(m);
    for (int i = 0; i < m; i++) tmp[i] = c[i].second;
    env->SetIntArrayRegion(out, 0, m, tmp.data());
    return out;
}

// stop indices inside viewport box, at most max (uniform thinning not needed: caller gates by zoom)
JNIEXPORT jintArray JNICALL Java_com_mmetem55_vardimi_Native_inBox(JNIEnv* env, jobject, jdouble s, jdouble w, jdouble n, jdouble e, jint max) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    std::vector<jint> out;
    for (int cx = cellOf(s); cx <= cellOf(n) && (int)out.size() < max; cx++)
        for (int cy = cellOf(w); cy <= cellOf(e) && (int)out.size() < max; cy++) {
            auto it = gGrid.find(key(cx, cy));
            if (it == gGrid.end()) continue;
            for (int i : it->second)
                if (gLat[i] >= s && gLat[i] <= n && gLon[i] >= w && gLon[i] <= e) {
                    out.push_back(i);
                    if ((int)out.size() >= max) break;
                }
        }
    jintArray a = env->NewIntArray((jsize)out.size());
    env->SetIntArrayRegion(a, 0, (jsize)out.size(), out.data());
    return a;
}

// Metres a vehicle still has to drive along the stop polyline to reach `target`.
// Returns -1 when the vehicle already passed the stop. hint = index of nearest stop reported by API (or -1).
JNIEXPORT jdouble JNICALL Java_com_mmetem55_vardimi_Native_routeDistance(JNIEnv* env, jobject, jdoubleArray rlat, jdoubleArray rlon,
                                                                          jint target, jdouble blat, jdouble blon, jint hint) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    jsize n = env->GetArrayLength(rlat);
    if (n < 2 || target < 0 || target >= n) return -1;
    std::vector<double> la(n), lo(n), cum(n, 0);
    env->GetDoubleArrayRegion(rlat, 0, n, la.data());
    env->GetDoubleArrayRegion(rlon, 0, n, lo.data());
    for (int i = 1; i < n; i++) cum[i] = cum[i - 1] + dist(la[i - 1], lo[i - 1], la[i], lo[i]);
    int j0 = 0, j1 = n - 2;
    if (hint >= 0) { j0 = std::max(0, hint - 4); j1 = std::min(n - 2, hint + 3); }
    double best = 1e18, bestS = 0;
    for (int j = j0; j <= j1; j++) {
        double cl = std::cos(la[j] * kRad);
        double ax = lo[j] * kRad * cl, ay = la[j] * kRad;
        double bx = lo[j + 1] * kRad * cl, by = la[j + 1] * kRad;
        double px = blon * kRad * cl, py = blat * kRad;
        double vx = bx - ax, vy = by - ay, len2 = vx * vx + vy * vy;
        double t = len2 > 0 ? ((px - ax) * vx + (py - ay) * vy) / len2 : 0;
        t = std::max(0.0, std::min(1.0, t));
        double dx = px - (ax + t * vx), dy = py - (ay + t * vy);
        double d = std::sqrt(dx * dx + dy * dy) * kR;
        if (d < best) { best = d; bestS = cum[j] + t * (cum[j + 1] - cum[j]); }
    }
    double left = cum[target] - bestS;
    if (left < -120) return -1;
    return std::max(0.0, left);
}


JNIEXPORT void JNICALL Java_com_mmetem55_vardimi_Native_initSegments(JNIEnv* env, jobject, jintArray ids, jintArray offs, jfloatArray lat, jfloatArray lon) {
    std::unique_lock<std::shared_mutex> lk(gMu);
    jsize n = env->GetArrayLength(ids), nv = env->GetArrayLength(lat);
    gSegId.assign(n, 0); gSegOff.assign(n + 1, 0); gVLat.assign(nv, 0); gVLon.assign(nv, 0); gVSeg.assign(nv, 0); gVGrid.clear();
    env->GetIntArrayRegion(ids, 0, n, gSegId.data());
    env->GetIntArrayRegion(offs, 0, n + 1, gSegOff.data());
    env->GetFloatArrayRegion(lat, 0, nv, gVLat.data());
    env->GetFloatArrayRegion(lon, 0, nv, gVLon.data());
    for (int s = 0; s < n; s++)
        for (int v = gSegOff[s]; v < gSegOff[s + 1]; v++) { gVSeg[v] = s; gVGrid[key(vcell(gVLat[v]), vcell(gVLon[v]))].push_back(v); }
}

// segment indices touching the box (deduplicated, capped)
JNIEXPORT jintArray JNICALL Java_com_mmetem55_vardimi_Native_segmentsInBox(JNIEnv* env, jobject, jdouble s, jdouble w, jdouble n, jdouble e, jint max) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    std::vector<jint> out; std::vector<char> seen(gSegId.size(), 0);
    for (int cx = vcell(s); cx <= vcell(n) && (int)out.size() < max; cx++)
        for (int cy = vcell(w); cy <= vcell(e) && (int)out.size() < max; cy++) {
            auto it = gVGrid.find(key(cx, cy));
            if (it == gVGrid.end()) continue;
            for (int v : it->second) { int sg = gVSeg[v]; if (!seen[sg]) { seen[sg] = 1; out.push_back(sg); if ((int)out.size() >= max) break; } }
        }
    jintArray a = env->NewIntArray((jsize)out.size());
    env->SetIntArrayRegion(a, 0, (jsize)out.size(), out.data());
    return a;
}

// ETA along the stop polyline using live traffic speeds.
JNIEXPORT jint JNICALL Java_com_mmetem55_vardimi_Native_etaTraffic(JNIEnv* env, jobject, jdoubleArray rlat, jdoubleArray rlon, jint target, jdouble blat, jdouble blon,
                                                                    jint hint, jfloatArray speeds, jdouble schedMinPerKm, jdoubleArray out) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    jsize n = env->GetArrayLength(rlat);
    if (n < 2 || target < 1 || target >= n) return -1;
    std::vector<double> la(n), lo(n), cum(n, 0);
    env->GetDoubleArrayRegion(rlat, 0, n, la.data());
    env->GetDoubleArrayRegion(rlon, 0, n, lo.data());
    for (int i = 1; i < n; i++) cum[i] = cum[i - 1] + dist(la[i - 1], lo[i - 1], la[i], lo[i]);
    jsize ns = speeds ? env->GetArrayLength(speeds) : 0;
    std::vector<float> spd(ns);
    if (ns) env->GetFloatArrayRegion(speeds, 0, ns, spd.data());
    int j0 = 0, j1 = n - 2;
    if (hint >= 0) { j0 = std::max(0, hint - 4); j1 = std::min(n - 2, hint + 3); }
    double best = 1e18, bestT = 0; int bj = j0;
    for (int j = j0; j <= j1; j++) {
        double cl = std::cos(la[j] * kRad);
        double ax = lo[j] * kRad * cl, ay = la[j] * kRad, bx = lo[j + 1] * kRad * cl, by = la[j + 1] * kRad;
        double px = blon * kRad * cl, py = blat * kRad, vx = bx - ax, vy = by - ay, l2 = vx * vx + vy * vy;
        double t = l2 > 0 ? ((px - ax) * vx + (py - ay) * vy) / l2 : 0; t = std::max(0.0, std::min(1.0, t));
        double dx = px - (ax + t * vx), dy = py - (ay + t * vy), d = std::sqrt(dx * dx + dy * dy) * kR;
        if (d < best) { best = d; bestT = t; bj = j; }
    }
    double busS = cum[bj] + bestT * (cum[bj + 1] - cum[bj]);
    if (cum[target] - busS < -120) return -1;
    double meters = 0, sched = 0, traffic = 0, known = 0;
    for (int k = bj; k < target; k++) {
        double len = cum[k + 1] - cum[k], part = (k == bj) ? (1 - bestT) * len : len;
        if (part <= 0) continue;
        double v = ns ? legSpeed(la[k], lo[k], la[k + 1], lo[k + 1], spd.data(), ns, len) : -1;
        double sMin = part / 1000.0 * schedMinPerKm;
        double tMin;
        if (v > 0) { double vb = std::max(6.0, std::min(60.0, v * 0.8)); tMin = part / (vb / 3.6) / 60.0; known += part; }
        else tMin = sMin;
        if (k + 1 < target) { tMin += 20.0 / 60.0; sMin += 20.0 / 60.0; } // dwell at intermediate stops
        meters += part; sched += sMin; traffic += tMin;
    }
    jdouble o[4] = {meters, sched, traffic, meters > 0 ? known / meters : 0};
    env->SetDoubleArrayRegion(out, 0, 4, o);
    return 0;
}


// Position of a vehicle along the stop polyline as leg + fraction (e.g.
JNIEXPORT jdouble JNICALL Java_com_mmetem55_vardimi_Native_locateOnRoute(JNIEnv* env, jobject, jdoubleArray rlat, jdoubleArray rlon, jdouble blat, jdouble blon, jint hint) {
    std::shared_lock<std::shared_mutex> lk(gMu);
    jsize n = env->GetArrayLength(rlat);
    if (n < 2) return -1;
    std::vector<double> la(n), lo(n);
    env->GetDoubleArrayRegion(rlat, 0, n, la.data());
    env->GetDoubleArrayRegion(rlon, 0, n, lo.data());
    int j0 = 0, j1 = n - 2;
    if (hint >= 0) { j0 = std::max(0, hint - 5); j1 = std::min(n - 2, hint + 4); }
    double best = 1e18, bt = 0; int bj = j0;
    for (int j = j0; j <= j1; j++) {
        double cl = std::cos(la[j] * kRad);
        double ax = lo[j] * kRad * cl, ay = la[j] * kRad, bx = lo[j + 1] * kRad * cl, by = la[j + 1] * kRad;
        double px = blon * kRad * cl, py = blat * kRad, vx = bx - ax, vy = by - ay, l2 = vx * vx + vy * vy;
        double t = l2 > 0 ? ((px - ax) * vx + (py - ay) * vy) / l2 : 0; t = std::max(0.0, std::min(1.0, t));
        double dx = px - (ax + t * vx), dy = py - (ay + t * vy), d = std::sqrt(dx * dx + dy * dy) * kR;
        if (d < best) { best = d; bt = t; bj = j; }
    }
    return bj + bt;
}

} // extern "C"
