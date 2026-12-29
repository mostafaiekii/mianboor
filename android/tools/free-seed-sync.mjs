#!/usr/bin/env node
/**
 * Mianboor free-net seed sync — runs in CI (daily) to keep the embedded
 * seed pool genuinely alive.
 *
 * Pipeline:
 *   1. Fetch public config sources (parallel, 25s cap each).
 *   2. Parse every vless/vmess/trojan/ss link (mirrors XrayConfigBuilder).
 *      v2.35 — the sing-box core left the APK, so only the Xray families
 *      are pooled and tested; sing-box-only links never enter the pool.
 *   3. Spin a REAL Xray core per config (socks inbound) and make a REAL
 *      HTTPS request (cp.cloudflare.com/generate_204) through the tunnel.
 *      Anything that does not pass = dead = dropped. No fake numbers.
 *   4. Classify survivors into per-family sections (one section per free
 *      tile family so every tile starts with real, fresh candidates even
 *      before the first in-app pool fetch), dedupe by endpoint, sort by
 *      real delay, write android/app/src/main/assets/free_seed.txt.
 *
 * Usage: node free-seed-sync.mjs [--max N]
 * Requires: node >= 18, curl, ./xray (downloaded by the workflow).
 */
import { spawn } from "child_process";
import fs from "fs";
import net from "net";
import path from "path";
import { fileURLToPath } from "url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ASSETS = path.resolve(HERE, "../app/src/main/assets");
const WORK = fs.mkdtempSync(path.join("/tmp", "mbseed-"));
const XRAY = path.resolve(HERE, "xray");
const CONC = 14;
const TEST_TIMEOUT = 9000;
const SOURCES = [
  "https://raw.githubusercontent.com/patterniha/Free-Configs/main/configs.txt",
  "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs.txt",
  "https://raw.githubusercontent.com/itsyebekhe/PSG/main/subscriptions/xray/mix",
  "https://raw.githubusercontent.com/roosterkid/openproxylist/main/V2RAY_RAW.txt",
  "https://raw.githubusercontent.com/mahsanet/MahsaFreeConfig/refs/heads/main/mtn/sub_1.txt",
  "https://raw.githubusercontent.com/4n0nymou3/multi-proxy-config-fetcher/refs/heads/main/configs/proxy_configs_tested.txt",
  "https://raw.githubusercontent.com/luxxuria/harvester/refs/heads/main/speed_tested.txt",
  "https://raw.githubusercontent.com/v2FreeHub/v2hub-configs/refs/heads/main/Sub-AutoUpdate",
  "https://raw.githubusercontent.com/Mahdi0024/ProxyCollector/master/sub/proxies.txt",
  "https://raw.githubusercontent.com/MatinGhanbari/v2ray-configs/main/subscriptions/v2ray/all_sub.txt",
  "https://raw.githubusercontent.com/arshiacomplus/v2rayExtractor/refs/heads/main/mix/sub.html",
  "https://raw.githubusercontent.com/SoliSpirit/v2ray-configs/refs/heads/main/all_configs.txt",
  // v2.35 — NoMoreWalls می‌ماند (vless/ss/trojan فراوان دارد)؛ لینک‌های
  // غیر-xray آن توسط extractLinks پالایش می‌شوند
  "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list_raw.txt",
];

// ---------- link extraction / parsing (mirrors XrayConfigBuilder) ----------
function extractLinks(body) {
  let text = body.trim();
  if (!text.includes("://")) {
    try { text = Buffer.from(text, "base64").toString("utf8"); } catch { /* keep */ }
  }
  // v2.35 — فقط خانواده‌های xray؛ هستهٔ sing-box از APK خارج شد
  return text.match(/(?:vless|vmess|trojan|ss):\/\/[^\s"'<>|]+/g) || [];
}
const ub64 = (s) => {
  let t = s.replace(/-/g, "+").replace(/_/g, "/");
  while (t.length % 4) t += "=";
  return Buffer.from(t, "base64").toString("utf8");
};
function parseQuery(q) {
  const out = {};
  for (const kv of q.split("&")) {
    const i = kv.indexOf("=");
    if (i <= 0) continue;
    out[decodeURIComponent(kv.slice(0, i)).toLowerCase()] = decodeURIComponent(kv.slice(i + 1));
  }
  return out;
}
const splitHostPort = (hp) => {
  const clean = hp.trim().replace(/\/+$/, "");
  const i = clean.lastIndexOf(":");
  if (i <= 0) return null;
  const host = clean.slice(0, i).replace(/^\[|\]$/g, "");
  const port = parseInt(clean.slice(i + 1).replace(/[^0-9]/g, ""));
  if (!host || !port || port <= 0 || port > 65535) return null;
  return [host, port];
};
const LOCAL = new Set(["127.0.0.1", "::1", "localhost", "0.0.0.0"]);

function buildStream(net_, sec, q, host) {
  const stream = {};
  const s = (sec || "").toLowerCase();
  if (s === "tls" || s === "xtls") {
    const tls = { serverName: q.sni || q.host || host || "" };
    // v2.34 — allowInsecure فقط وقتی true نوشته می‌شود (هستهٔ 26.12.22 خودِ
    // وجود فیلد را رد می‌کند؛ پین به 26.11.9 زده شد اما سازنده آینده‌پذیر می‌ماند)
    if (["1", "true"].includes(q.allowinsecure)) tls.allowInsecure = true;
    if (q.alpn) tls.alpn = q.alpn.split(",").map((a) => a.trim()).filter(Boolean);
    if (q.fp) tls.fingerprint = q.fp;
    stream.security = "tls"; stream.tlsSettings = tls;
  } else if (s === "reality") {
    stream.security = "reality";
    stream.realitySettings = {
      serverName: q.sni || q.host || host || "",
      fingerprint: q.fp || "chrome", publicKey: q.pbk || "",
      shortId: q.sid || "", spiderX: q.spx || "/",
    };
  } else stream.security = "none";
  const n = net_ || "tcp";
  if (n === "ws") {
    const rawPath = q.path || "/";
    const ws = { path: rawPath.startsWith("/") ? rawPath : "/" + rawPath };
    if (q.host) ws.headers = { Host: q.host };
    const ed = parseInt(q.ed);
    if (ed > 0) { ws.maxEarlyData = ed; ws.earlyDataHeaderName = q.earlydataheadername || "Sec-WebSocket-Protocol"; }
    stream.network = "ws"; stream.wsSettings = ws;
  } else if (n === "grpc") {
    stream.network = "grpc";
    stream.grpcSettings = { serviceName: q.servicename || q.path || "" };
    if (q.mode === "multi") stream.grpcSettings.multiMode = true;
  } else if (n === "h2" || n === "http") {
    stream.network = "h2";
    stream.httpSettings = { path: q.path || "/" };
    if (q.host) stream.httpSettings.host = q.host.split(",").map((a) => a.trim()).filter(Boolean);
  } else if (n === "httpupgrade") {
    stream.network = "httpupgrade";
    stream.httpupgradeSettings = { path: q.path || "/", host: q.host || "" };
  } else if (n === "xhttp" || n === "splithttp") {
    stream.network = "xhttp";
    stream.xhttpSettings = { path: q.path || "/", host: q.host || "" };
    if (q.mode) stream.xhttpSettings.mode = q.mode;
  }
  return stream;
}

function parseLink(raw) {
  const link = raw.trim();
  try {
    if (link.startsWith("vmess://")) {
      const j = JSON.parse(ub64(link.slice(8)));
      const host = j.add, port = parseInt(j.port);
      if (!host || !port || LOCAL.has(host)) return null;
      return {
        link, proto: "vmess", net: j.net || "tcp", sec: (j.tls || "").toLowerCase(), fm: false,
        outbound: {
          protocol: "vmess",
          settings: { vnext: [{ address: host, port, users: [{ id: j.id, alterId: parseInt(j.aid || j.alterId || 0), security: j.scy || "auto", level: 0 }] }] },
          streamSettings: buildStream(j.net, j.tls, { security: j.tls, sni: j.sni, host: j.host, path: j.path, alpn: j.alpn, fp: j.fp }, host),
        },
      };
    }
    if (link.startsWith("vless://") || link.startsWith("trojan://")) {
      const proto = link.startsWith("vless://") ? "vless" : "trojan";
      let rest = link.slice(proto.length + 3);
      const hash = rest.indexOf("#");
      if (hash >= 0) rest = rest.slice(0, hash);
      const qi = rest.indexOf("?");
      const q = parseQuery(qi >= 0 ? rest.slice(qi + 1) : "");
      const authority = qi >= 0 ? rest.slice(0, qi) : rest;
      const at = authority.lastIndexOf("@");
      if (at <= 0) return null;
      const [host, port] = splitHostPort(authority.slice(at + 1)) || [];
      if (!host || !port || LOCAL.has(host)) return null;
      const sec = (q.security || (proto === "trojan" ? "tls" : "")).toLowerCase();
      const net_ = (q.type || "tcp").toLowerCase();
      const fm = link.includes("fm=") || /[?&]fragment=/.test(link);
      const secret = decodeURIComponent(authority.slice(0, at));
      const outbound = { protocol: proto };
      if (proto === "vless") {
        const user = { id: secret, encryption: "none", level: 0 };
        if (q.flow) user.flow = q.flow;
        outbound.settings = { vnext: [{ address: host, port, users: [user] }] };
      } else {
        outbound.settings = { servers: [{ address: host, port, password: secret }] };
      }
      outbound.streamSettings = buildStream(net_, sec, q, host);
      return { link, proto, net: net_, sec, fm, outbound };
    }
    if (link.startsWith("ss://")) {
      let rest = link.slice(5);
      const hash = rest.indexOf("#");
      if (hash >= 0) rest = rest.slice(0, hash);
      const qi = rest.indexOf("?");
      const main = qi >= 0 ? rest.slice(0, qi) : rest;
      const q = parseQuery(qi >= 0 ? rest.slice(qi + 1) : "");
      if (q.plugin) return null;
      const at = main.lastIndexOf("@");
      let decoded, hostPort;
      if (at > 0) {
        const userInfo = main.slice(0, at);
        hostPort = main.slice(at + 1);
        decoded = userInfo.includes(":") ? userInfo : ub64(userInfo);
      } else {
        decoded = ub64(main);
        hostPort = decoded.slice(decoded.lastIndexOf("@") + 1);
      }
      const c = decoded.indexOf(":");
      const [host, port] = splitHostPort(hostPort) || [];
      if (!host || !port || LOCAL.has(host)) return null;
      const method = decoded.slice(0, c);
      return {
        link, proto: "ss", net: "tcp", sec: "none", fm: false, ss2022: method.includes("2022"),
        outbound: {
          protocol: "shadowsocks",
          settings: { servers: [{ address: host, port, method, password: decoded.slice(c + 1) }] },
        },
      };
    }
  } catch { return null; }
  return null;
}

// ---------- fetch sources ----------
async function fetchAll() {
  const texts = await Promise.all(SOURCES.map(async (u) => {
    try {
      const r = spawn("curl", ["-sSL", "--max-time", "25", u]);
      let out = "";
      r.stdout.on("data", (d) => (out += d));
      const ok = await new Promise((res) => {
        const t = setTimeout(() => { r.kill("SIGKILL"); res(0); }, 28000);
        r.on("close", () => { clearTimeout(t); res(1); });
      });
      if (!ok) return "";
      console.log(`  source ${new URL(u).pathname.split("/").slice(-1)[0].slice(0, 26)}: ${out.length} bytes`);
      return out;
    } catch { return ""; }
  }));
  return texts.join("\n");
}

// ---------- tunnel test ----------
let portCursor = 20000;
function waitPort(port, timeoutMs) {
  const t0 = Date.now();
  return new Promise((res) => {
    (function poll() {
      const s = net.connect({ host: "127.0.0.1", port }, () => { s.destroy(); res(true); });
      s.on("error", () => {
        s.destroy();
        if (Date.now() - t0 > timeoutMs) res(false); else setTimeout(poll, 150);
      });
    })();
  });
}
async function probeSocks(port, timeoutMs) {
  const secs = Math.ceil(timeoutMs / 1000);
  const r = spawn("curl", ["--socks5", `127.0.0.1:${port}`, "-sS", "-o", "/dev/null", "-w", "%{http_code} %{time_total}",
    "--connect-timeout", String(secs), "--max-time", String(secs),
    "https://cp.cloudflare.com/generate_204"]);
  let out = "";
  r.stdout.on("data", (d) => (out += d));
  const closed = await new Promise((res) => {
    const t = setTimeout(() => { r.kill("SIGKILL"); res(0); }, timeoutMs + 1500);
    r.on("close", () => { clearTimeout(t); res(1); });
  });
  if (!closed) return null;
  const m = out.trim().match(/^(\d{3})\s+([\d.]+)$/);
  if (!m || !(m[1].startsWith("2") || m[1].startsWith("3"))) return null;
  return Math.round(parseFloat(m[2]) * 1000);
}
async function testOne(entry, timeoutMs) {
  const port = ++portCursor;
  const cfgPath = path.join(WORK, `cfg_${port}.json`);
  fs.writeFileSync(cfgPath, JSON.stringify({
    log: { loglevel: "warning" },
    inbounds: [{ tag: "t-in", port, listen: "127.0.0.1", protocol: "socks", settings: { auth: "noauth", udp: false } }],
    outbounds: [entry.outbound, { protocol: "freedom", tag: "direct" }],
  }));
  let proc = null;
  try {
    proc = spawn(XRAY, ["run", "-c", cfgPath], { stdio: "ignore" });
    if (!(await waitPort(port, 4000))) return null;
    return await probeSocks(port, timeoutMs);
  } catch { return null; }
  finally {
    if (proc) try { proc.kill("SIGKILL"); } catch { }
    try { fs.unlinkSync(cfgPath); } catch { }
  }
}

function familiesOf(meta) {
  const fams = [];
  const { net, sec, fm } = meta;
  if (net === "xhttp" || net === "splithttp") fams.push("masque");
  if (sec === "tls" && net === "ws") fams.push("lantern");
  if (["grpc", "httpupgrade", "xhttp", "h2"].includes(net)) fams.push("psiphon");
  if (fm || sec === "reality") fams.push("tor");
  fams.push("shard");
  return fams;
}

// ---------- main ----------
console.log("fetching sources…");
const body = await fetchAll();
// endpoint key — با @: بخش host؛ بدون @: کل authority
const epKeyOf = (link) => `${link.split("//")[0]}|${((link.split("@")[1] ?? link.split("//")[1]) ?? link).split(/[?#]/)[0]}`;
const all = [];
const seen = new Set();
for (const link of extractLinks(body)) {
  const meta = parseLink(link);
  if (!meta) continue;
  const key = epKeyOf(link);
  if (seen.has(key)) continue;
  seen.add(key);
  all.push(meta);
}
console.log(`parsed unique: ${all.length}`);
const perProtoCount = {};
for (const m of all) perProtoCount[m.proto] = (perProtoCount[m.proto] || 0) + 1;
console.log("by proto:", JSON.stringify(perProtoCount));
// per-family test caps — every family gets real coverage, none starves the pool
// (MB_CAP_SCALE shrinks the caps for quick manual runs; CI uses the full caps)
const CAP_SCALE = Math.max(0.1, parseFloat(process.env.MB_CAP_SCALE || "1"));
const caps = Object.fromEntries(
  Object.entries({ vless: 140, vmess: 90, trojan: 60, ss: 60 })
    .map(([p, c]) => [p, Math.max(6, Math.round(c * CAP_SCALE))]),
);
const byProto = {};
for (const m of all) (byProto[m.proto] ||= []).push(m);
const targets = Object.entries(caps).flatMap(([p, c]) => (byProto[p] || []).slice(0, c));
console.log(`testing ${targets.length} with ${CONC} parallel cores…`);

const alive = [];
let done = 0;
async function worker(queue) {
  while (queue.length) {
    const meta = queue.shift();
    const ms = await testOne(meta, TEST_TIMEOUT);
    done++;
    if (done % 40 === 0) console.log(`  ${done}/${targets.length}, alive ${alive.length}`);
    if (ms !== null) {
      alive.push({ meta, ms });
      console.log(`ALIVE ${ms}ms [xray] ${meta.proto} ${(meta.link.split("@")[1] || "").split(/[?#]/)[0]}`);
    }
  }
}
const queue = [...targets];
await Promise.all(Array.from({ length: CONC }, () => worker(queue)));

alive.sort((a, b) => a.ms - b.ms);
console.log(`\nalive: ${alive.length}`);

// classify + build seed — one section per tile family (v2.35: xray families only)
const fam = {
  shard: [], masque: [], lantern: [], psiphon: [], tor: [],
  vless: [], vmess: [], trojan: [], ss: [], ss2022: [],
};
const perEndpoint = new Map();
const PER_EP = 2;
const CAP = {
  masque: 12, lantern: 12, psiphon: 12, tor: 12, shard: 40,
  vless: 14, vmess: 10, trojan: 10, ss: 10, ss2022: 8,
};
for (const { meta, ms } of alive) {
  const epKey = epKeyOf(meta.link);
  if ((perEndpoint.get(epKey) || 0) >= PER_EP) continue;
  perEndpoint.set(epKey, (perEndpoint.get(epKey) || 0) + 1);
  let placed = false;
  // strict protocol families — the link's own protocol only
  if (meta.proto === "ss") {
    if (meta.ss2022) { if (fam.ss2022.length < CAP.ss2022) { fam.ss2022.push({ link: meta.link, ms }); placed = true; } }
    else if (fam.ss.length < CAP.ss) { fam.ss.push({ link: meta.link, ms }); placed = true; }
  } else if (["vless", "vmess", "trojan"].includes(meta.proto)) {
    const f = fam[meta.proto];
    if (f.length < CAP[meta.proto]) { f.push({ link: meta.link, ms }); placed = true; }
  }
  // engine-style families classify from transport
  for (const f of familiesOf(meta)) {
    if (f === "shard") continue;
    if (fam[f].length < CAP[f]) { fam[f].push({ link: meta.link, ms }); placed = true; }
  }
  if (!placed && fam.shard.length < CAP.shard) fam.shard.push({ link: meta.link, ms });
}
// shard: round-robin diversity from fastest
if (fam.shard.length < CAP.shard) {
  const cursor = new Map();
  for (const { meta, ms } of alive) {
    if (fam.shard.length >= CAP.shard) break;
    const epKey = epKeyOf(meta.link);
    const n = (cursor.get(epKey) || 0);
    if (n >= PER_EP) continue;
    cursor.set(epKey, n + 1);
    fam.shard.push({ link: meta.link, ms });
  }
}

const lines = [
  "# Mianboor free-net seed pool — real-tested.",
  "# Every line passed a real proxied HTTPS request (cp.cloudflare.com/generate_204)",
  "# through the actual Xray core (v26.11.9 — the same core the app ships).",
  `# Refreshed ${new Date().toISOString().slice(0, 10)} by .github/workflows/free-seed-sync.yml`,
  "# A dead node is dead, no fake numbers.",
];
let total = 0;
for (const f of ["shard", "masque", "lantern", "psiphon", "tor", "vless", "vmess", "trojan", "ss", "ss2022"]) {
  if (!fam[f].length) continue;
  lines.push(`# ---- ${f} ----`);
  for (const it of fam[f]) { lines.push(it.link); total++; }
}
fs.mkdirSync(ASSETS, { recursive: true });
fs.writeFileSync(path.join(ASSETS, "free_seed.txt"), lines.join("\n") + "\n");
fs.rmSync(WORK, { recursive: true, force: true });
console.log(`\nseed written: ${total} links`);
for (const f of Object.keys(fam)) console.log(`  ${f}: ${fam[f].length}`);
if (total < 20) {
  console.error("TOO FEW alive nodes — keeping previous seed intact is safer, failing the run.");
  process.exit(1);
}
