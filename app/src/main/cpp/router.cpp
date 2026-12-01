// Journey planner: RAPTOR over frequency-based patterns (bus, metrobüs, rail, minibus, ferry) with walking transfers.
//
// Alternatives that were considered and why this one was chosen:
//  - Direct-connection scan (the previous planner): no transfers, misses most real trips.
//  - Dijkstra on a stop-to-stop graph: needs a node per (stop, line) to charge boarding waits, 5-10x more nodes, no natural
//    transfer count, slower on 15k+ stops.
//  - Time-expanded graph: needs real timetables; only part of the network has them.
//  - RAPTOR: rounds = number of rides, so the best journey per transfer count falls out of the algorithm; patterns are scanned
//    once per round; works with expected waiting time (headway / 2) instead of timetables. Pareto set over rounds + diversified
//    re-runs (a line of the best journey is banned) give real alternatives.
#include <jni.h>
#include <algorithm>
#include <climits>
#include <cmath>
#include <cstdint>
#include <unordered_map>
#include <vector>

namespace {

constexpr float INF = 1e9f;
constexpr int K = 6;                 // most rides in one journey
constexpr float WALK_MPM = 62.f;     // metres per minute, detours included
constexpr float XFER_MAX_M = 350.f;  // longest walking transfer
constexpr float XFER_PENALTY = 0.7f; // minutes added to every walking transfer
constexpr float ACCESS_R = 1000.f;   // walk to the first stop / from the last stop
constexpr double CELL_LAT = 0.0035, CELL_LON = 0.0047;

struct Net {
    int n = 0;
    std::vector<double> lat, lon;
    int np = 0;
    std::vector<int> po, ps, pm, pl;  // pattern offsets, stops, mode, line group
    std::vector<float> pt, pw;        // minutes from pattern start per stop, expected wait per pattern
    std::vector<int> so, sp, si;      // per stop: (pattern, index) pairs
    std::unordered_map<int64_t, std::pair<int, int>> cells;
    std::vector<int> cellStops;
    double cosLat = 0.75;
    int maxLine = 0;
} G;

inline int64_t key(int ix, int iy) { return ((int64_t)(ix + 100000) << 32) | (uint32_t)(iy + 100000); }
inline int cx(double la) { return (int)std::floor(la / CELL_LAT); }
inline int cy(double lo) { return (int)std::floor(lo / CELL_LON); }

inline float dist(double aLat, double aLon, double bLat, double bLon) {
    double x = (bLon - aLon) * G.cosLat * 111320.0, y = (bLat - aLat) * 110574.0;
    return (float)std::sqrt(x * x + y * y);
}

template <class F> void around(double la, double lo, float radius, F f) {
    int rx = (int)std::ceil(radius / (CELL_LAT * 110574.0)), ry = (int)std::ceil(radius / (CELL_LON * G.cosLat * 111320.0));
    int bx = cx(la), by = cy(lo);
    for (int x = bx - rx; x <= bx + rx; x++)
        for (int y = by - ry; y <= by + ry; y++) {
            auto it = G.cells.find(key(x, y));
            if (it == G.cells.end()) continue;
            for (int i = it->second.first; i < it->second.second; i++) f(G.cellStops[i]);
        }
}

struct Pred { int8_t kind = 0, r = 0; int a = 0, b = 0, c = 0; };  // 1 access walk, 2 ride, 3 transfer walk
struct Leg { int kind, a, b, c; float mins, wait; };               // kind 0 walk (a from, b to, c metres), 1 ride (a pattern, b board pos, c alight pos)
struct Journey { float total = INF; std::vector<Leg> legs; std::vector<int> sig; };

struct Access { int stop; float mins; };

std::vector<Access> accessStops(double la, double lo) {
    std::vector<std::pair<float, int>> c;
    for (float r : {ACCESS_R, 2 * ACCESS_R}) {
        c.clear();
        around(la, lo, r, [&](int s) { float d = dist(la, lo, G.lat[s], G.lon[s]); if (d <= r) c.push_back({d, s}); });
        if (c.size() >= 3) break;
    }
    std::sort(c.begin(), c.end());
    if (c.size() > 80) c.resize(80);
    std::vector<Access> out;
    for (auto& p : c) out.push_back({p.second, p.first / WALK_MPM});
    return out;
}

// One RAPTOR run; returns the Pareto journeys (fewer rides vs less time).
std::vector<Journey> run(const std::vector<Access>& from, const std::vector<float>& destWalk, const std::vector<char>& banned, const std::vector<char>& bannedMode) {
    const int n = G.n;
    std::vector<std::vector<float>> tau(K + 1, std::vector<float>(n, INF));
    std::vector<std::vector<Pred>> pred(K + 1, std::vector<Pred>(n));
    std::vector<float> best(n, INF);
    std::vector<int> marked;
    std::vector<char> isMarked(n, 0);
    float bound = INF;
    auto improveBound = [&](int s, float arr) { if (destWalk[s] < INF) bound = std::min(bound, arr + destWalk[s]); };

    for (auto& a : from) {
        tau[0][a.stop] = a.mins; best[a.stop] = a.mins; pred[0][a.stop] = {1, 0, 0, 0, 0};
        marked.push_back(a.stop); improveBound(a.stop, a.mins);
    }
    std::vector<int> qmap(G.np, INT_MAX), qlist;
    std::vector<Journey> out;
    float bestTotal = INF;
    int lastRound = 0;

    for (int k = 1; k <= K && !marked.empty(); k++) {
        tau[k] = tau[k - 1]; pred[k] = pred[k - 1];
        qlist.clear();
        for (int s : marked)
            for (int e = G.so[s]; e < G.so[s + 1]; e++) {
                int p = G.sp[e];
                if (banned[G.pl[p]] || bannedMode[G.pm[p]]) continue;
                int idx = G.si[e];
                if (idx >= G.po[p + 1] - G.po[p] - 1) continue;
                if (qmap[p] == INT_MAX) qlist.push_back(p);
                qmap[p] = std::min(qmap[p], idx);
            }
        for (int s : marked) isMarked[s] = 0;
        marked.clear();
        std::vector<int> ridden;

        for (int p : qlist) {
            int base = G.po[p], len = G.po[p + 1] - base, bp = -1;
            float bt = INF;
            for (int j = qmap[p]; j < len; j++) {
                int s = G.ps[base + j];
                if (bp >= 0) {
                    float arr = bt + (G.pt[base + j] - G.pt[base + bp]);
                    if (arr < best[s] && arr < bound) {
                        tau[k][s] = arr; best[s] = arr; pred[k][s] = {2, (int8_t)k, p, bp, j};
                        if (!isMarked[s]) { isMarked[s] = 1; marked.push_back(s); ridden.push_back(s); }
                        improveBound(s, arr);
                    }
                }
                float prev = tau[k - 1][s];
                if (prev < INF) { float cand = prev + G.pw[p]; if (bp < 0 || cand < bt) { bp = j; bt = cand; } }
            }
            qmap[p] = INT_MAX;
        }
        // walking transfers from the stops reached by a ride in this round
        for (int s : ridden) {
            float base = tau[k][s];
            if (pred[k][s].kind != 2) continue;
            around(G.lat[s], G.lon[s], XFER_MAX_M, [&](int t) {
                if (t == s) return;
                float d = dist(G.lat[s], G.lon[s], G.lat[t], G.lon[t]);
                if (d > XFER_MAX_M) return;
                float cand = base + d / WALK_MPM + XFER_PENALTY;
                if (cand < best[t] && cand < bound) {
                    tau[k][t] = cand; best[t] = cand; pred[k][t] = {3, (int8_t)k, s, 0, 0};
                    if (!isMarked[t]) { isMarked[t] = 1; marked.push_back(t); }
                    improveBound(t, cand);
                }
            });
        }
        lastRound = k;
        // best journey that ends in this round
        int bs = -1; float bTot = INF;
        for (int s = 0; s < n; s++) if (destWalk[s] < INF && tau[k][s] < INF) { float t = tau[k][s] + destWalk[s]; if (t < bTot) { bTot = t; bs = s; } }
        if (bs < 0 || bTot > bestTotal - 0.9f) continue;
        bestTotal = bTot;
        Journey j; j.total = bTot;
        std::vector<Leg> rev;
        if (destWalk[bs] > 0.0f) rev.push_back({0, bs, -2, (int)(destWalk[bs] * WALK_MPM), destWalk[bs], 0});
        int cur = bs, r = k, guard = 0;
        while (guard++ < 40) {
            const Pred& pr = pred[r][cur];
            if (pr.kind == 1) { rev.push_back({0, -1, cur, (int)(tau[0][cur] * WALK_MPM), tau[0][cur], 0}); break; }
            if (pr.kind == 2) {
                int base = G.po[pr.a];
                rev.push_back({1, pr.a, pr.b, pr.c, G.pt[base + pr.c] - G.pt[base + pr.b], G.pw[pr.a]});
                cur = G.ps[base + pr.b]; r = pr.r - 1;
            } else if (pr.kind == 3) {
                float d = dist(G.lat[pr.a], G.lon[pr.a], G.lat[cur], G.lon[cur]);
                rev.push_back({0, pr.a, cur, (int)d, d / WALK_MPM + XFER_PENALTY, 0});
                cur = pr.a; r = pr.r;
            } else { rev.clear(); break; }
        }
        if (rev.empty()) continue;
        j.legs.assign(rev.rbegin(), rev.rend());
        for (auto& l : j.legs) if (l.kind == 1) j.sig.push_back(G.pl[l.a]);
        out.push_back(std::move(j));
    }
    (void)lastRound;
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT void JNICALL Java_com_mmetem55_vardimi_Native_routerBuild(JNIEnv* env, jobject, jdoubleArray lat, jdoubleArray lon, jintArray patOff, jintArray patStops,
                                                                      jfloatArray patTime, jfloatArray patWait, jintArray patMode, jintArray patLine) {
    G = Net();
    jsize n = env->GetArrayLength(lat), np = env->GetArrayLength(patMode);
    G.n = n; G.np = np;
    G.lat.resize(n); G.lon.resize(n);
    env->GetDoubleArrayRegion(lat, 0, n, G.lat.data()); env->GetDoubleArrayRegion(lon, 0, n, G.lon.data());
    G.po.resize(np + 1); env->GetIntArrayRegion(patOff, 0, np + 1, G.po.data());
    int tot = G.po[np];
    G.ps.resize(tot); env->GetIntArrayRegion(patStops, 0, tot, G.ps.data());
    G.pt.resize(tot); env->GetFloatArrayRegion(patTime, 0, tot, G.pt.data());
    G.pw.resize(np); env->GetFloatArrayRegion(patWait, 0, np, G.pw.data());
    G.pm.resize(np); env->GetIntArrayRegion(patMode, 0, np, G.pm.data());
    G.pl.resize(np); env->GetIntArrayRegion(patLine, 0, np, G.pl.data());
    for (int v : G.pl) G.maxLine = std::max(G.maxLine, v);
    double s = 0; for (int i = 0; i < n; i++) s += G.lat[i];
    G.cosLat = n ? std::cos(s / n * M_PI / 180.0) : 0.75;
    // per-stop pattern lists
    G.so.assign(n + 2, 0);
    for (int p = 0; p < np; p++) for (int j = G.po[p]; j < G.po[p + 1]; j++) G.so[G.ps[j] + 1]++;
    for (int i = 0; i < n; i++) G.so[i + 1] += G.so[i];
    G.sp.resize(tot); G.si.resize(tot);
    std::vector<int> fill(G.so.begin(), G.so.begin() + n);
    for (int p = 0; p < np; p++) for (int j = G.po[p]; j < G.po[p + 1]; j++) { int st = G.ps[j]; G.sp[fill[st]] = p; G.si[fill[st]] = j - G.po[p]; fill[st]++; }
    // spatial grid
    std::vector<std::pair<int64_t, int>> order(n);
    for (int i = 0; i < n; i++) order[i] = {key(cx(G.lat[i]), cy(G.lon[i])), i};
    std::sort(order.begin(), order.end());
    G.cellStops.resize(n);
    for (int i = 0; i < n;) {
        int j = i; while (j < n && order[j].first == order[i].first) { G.cellStops[j] = order[j].second; j++; }
        G.cells[order[i].first] = {i, j}; i = j;
    }
}

// Result: [count, then per journey: totalMinX10, legs, then per leg: kind, a, b, c, minX10, waitX10]
JNIEXPORT jintArray JNICALL Java_com_mmetem55_vardimi_Native_routerQuery(JNIEnv* env, jobject, jdouble oLat, jdouble oLon, jdouble dLat, jdouble dLon, jint maxAlt) {
    std::vector<int> res(1, 0);
    if (G.n > 0 && G.np > 0) {
        auto from = accessStops(oLat, oLon);
        auto to = accessStops(dLat, dLon);
        std::vector<float> destWalk(G.n, INF);
        for (auto& a : to) destWalk[a.stop] = a.mins;
        std::vector<char> banned(G.maxLine + 1, 0), noMode(8, 0);
        std::vector<Journey> all;
        auto add = [&](std::vector<Journey> js) {
            for (auto& j : js) {
                bool dup = false;
                for (auto& e : all) if (e.sig == j.sig) { dup = true; if (j.total < e.total) e = j; break; }
                if (!dup) all.push_back(std::move(j));
            }
        };
        if (!from.empty() && !to.empty()) add(run(from, destWalk, banned, noMode));
        if (!all.empty()) {
            // Diversify: the best journey's lines and modes are banned one at a time so genuinely different options surface.
            std::sort(all.begin(), all.end(), [](const Journey& a, const Journey& b) { return a.total < b.total; });
            Journey best = all[0];
            std::vector<int> lines, modes;
            for (auto& l : best.legs) if (l.kind == 1) {
                int ln = G.pl[l.a], md = G.pm[l.a];
                if (std::find(lines.begin(), lines.end(), ln) == lines.end()) lines.push_back(ln);
                if (std::find(modes.begin(), modes.end(), md) == modes.end()) modes.push_back(md);
            }
            for (int m : modes) { std::vector<char> bm(8, 0); bm[m] = 1; add(run(from, destWalk, banned, bm)); }
            if (lines.size() > 3) lines.resize(3);
            for (int l : lines) { std::fill(banned.begin(), banned.end(), 0); banned[l] = 1; add(run(from, destWalk, banned, noMode)); }
            // second level: ban the best line of the best alternative as well
            std::sort(all.begin(), all.end(), [](const Journey& a, const Journey& b) { return a.total < b.total; });
            if (all.size() > 1 && !all[1].sig.empty() && !best.sig.empty()) {
                std::fill(banned.begin(), banned.end(), 0); banned[best.sig[0]] = 1; banned[all[1].sig[0]] = 1;
                add(run(from, destWalk, banned, noMode));
            }
        }
        // walking the whole way
        float direct = dist(oLat, oLon, dLat, dLon);
        if (direct <= 2500.f) {
            Journey w; w.total = direct / WALK_MPM; w.legs.push_back({0, -1, -2, (int)direct, w.total, 0}); all.push_back(w);
        }
        std::sort(all.begin(), all.end(), [](const Journey& a, const Journey& b) { return a.total < b.total; });
        float limit = all.empty() ? 0 : all[0].total * 1.6f + 12.f;
        int cnt = 0;
        for (auto& j : all) {
            if (cnt >= maxAlt || j.total > limit) break;
            res.push_back((int)std::lround(j.total * 10)); res.push_back((int)j.legs.size());
            for (auto& l : j.legs) { res.push_back(l.kind); res.push_back(l.a); res.push_back(l.b); res.push_back(l.c); res.push_back((int)std::lround(l.mins * 10)); res.push_back((int)std::lround(l.wait * 10)); }
            cnt++;
        }
        res[0] = cnt;
    }
    jintArray out = env->NewIntArray((jsize)res.size());
    env->SetIntArrayRegion(out, 0, (jsize)res.size(), res.data());
    return out;
}

}  // extern "C"
