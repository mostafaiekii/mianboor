import { NextResponse } from "next/server";

/**
 * v2.34 — آینهٔ استخر اینترنت رایگان اپ میان‌بر (Mianboor free-net pool mirror)
 *
 * چرا؟ روی چند اپراتور ایران، raw.githubusercontent گرم می‌شود و اپ نمی‌تواند
 * استخر را بگیرد — ولی دامنهٔ خود اپ (mianboor.vercel.app) در دسترس است.
 * این روت همان استخر عمومی را سمت سرور می‌گیرد، با سهمیهٔ هر پروتکل پالایش
 * می‌کند و به‌صورت text/plain برمی‌گرداند — دقیقاً با همان فرمتی که FreeNet
 * انتظار دارد (هر لینک یک خط). هیچ کانفیگ شخصی‌ای اینجا نیست؛ فقط آینهٔ
 * سورس‌های عمومی با کش چندساعته.
 *
 * فراخوانی: GET /api/free/pool  →  text/plain
 */

export const revalidate = 21600; // کش ۶ ساعته — هم‌زمان با سقف fetch خود اپ
export const maxDuration = 60;

// همان سهمیهٔ پروتکل‌ها در اپ (FreeNet.PROTO_QUOTA) — کمی سبک‌تر برای سرعت
const QUOTA: Record<string, number> = {
  vless: 90, vmess: 90, trojan: 70, ss: 80,
  hysteria2: 70, hy2: 70, tuic: 20, anytls: 20,
  socks: 100, socks5: 100, http: 100,
};

// ۶ سورس پوشش‌دهندهٔ همهٔ خانواده‌ها — موازی با سقف زمان کوتاه
const SOURCES = [
  "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs.txt",
  "https://raw.githubusercontent.com/patterniha/Free-Configs/main/configs.txt",
  "https://raw.githubusercontent.com/v2FreeHub/v2hub-configs/refs/heads/main/Sub-AutoUpdate",
  "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list_raw.txt",
  "https://raw.githubusercontent.com/MohammadBahemmat/V2ray-Collector/main/servers/tuic_servers.txt",
  "https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/all/data.txt",
];

const LINK_RE =
  /(?:vless|vmess|trojan|ss|hysteria2|hy2|tuic|anytls|socks5|socks|http|naive\+https|naive|snell|ssh|shadowtls):\/\/[^\s"'<>|]+/g;
const DOMAIN_RE = /^[A-Za-z0-9._-]+$/;

function extractLinks(body: string): string[] {
  const raw = body.trim();
  let text = raw;
  if (!raw.includes("://")) {
    try {
      text = Buffer.from(raw, "base64").toString("utf8");
    } catch {
      /* متن خام می‌ماند */
    }
  }
  const hits = text.match(LINK_RE) ?? [];
  // socks/http فقط وقتی «پروکسی» هستند که authority پورت عددی دارد
  return hits.filter((h) => {
    const scheme = h.split("://")[0];
    if (scheme !== "http" && scheme !== "socks" && scheme !== "socks5") return true;
    const auth = h.split("://")[1].split("/")[0];
    const hostPart = auth.split("@").pop() ?? "";
    const noPort = hostPart.split(":").slice(0, -1).join(":");
    return /:[0-9]{1,5}$/.test(hostPart) && (auth.includes("@") || (DOMAIN_RE.test(noPort) && noPort.includes(".")));
  });
}

async function fetchSource(url: string): Promise<string> {
  try {
    const ctrl = new AbortController();
    const t = setTimeout(() => ctrl.abort(), 6000);
    const res = await fetch(url, { signal: ctrl.signal, cache: "no-store" });
    clearTimeout(t);
    if (!res.ok) return "";
    return await res.text();
  } catch {
    return "";
  }
}

export async function GET() {
  const texts = await Promise.all(SOURCES.map(fetchSource));
  const counts = new Map<string, number>();
  const kept: string[] = [];
  const seen = new Set<string>();
  for (const text of texts) {
    if (!text) continue;
    for (const link of extractLinks(text)) {
      const proto = link.split("://")[0];
      const quota = QUOTA[proto];
      if (!quota) continue;
      const used = counts.get(proto) ?? 0;
      if (used >= quota) continue;
      // حذف تکراری ساده روی خود لینک
      if (seen.has(link)) continue;
      seen.add(link);
      counts.set(proto, used + 1);
      kept.push(link);
    }
  }
  if (kept.length === 0) {
    return new NextResponse("", { status: 200, headers: { "content-type": "text/plain; charset=utf-8" } });
  }
  return new NextResponse(kept.join("\n") + "\n", {
    status: 200,
    headers: {
      "content-type": "text/plain; charset=utf-8",
      "cache-control": "public, max-age=21600, stale-while-revalidate=86400",
      "x-pool-links": String(kept.length),
    },
  });
}
