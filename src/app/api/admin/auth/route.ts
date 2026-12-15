import { NextResponse } from "next/server";
import {
  checkPassword,
  adminToken,
  clientIp,
  loginLockedSeconds,
  registerLoginFail,
  registerLoginSuccess,
} from "@/lib/admin-auth";

export async function POST(req: Request) {
  try {
    const ip = clientIp(req);

    // v2.30.1 — ضد brute-force: ۵ رمز اشتباه ⇒ قفل ۱۰ دقیقه
    const lockSec = loginLockedSeconds(ip);
    if (lockSec > 0) {
      return NextResponse.json(
        { ok: false, error: `تلاش‌های زیاد — ${Math.ceil(lockSec / 60)} دقیقه دیگر دوباره امتحان کنید` },
        { status: 429 }
      );
    }

    const { password } = await req.json();
    if (!checkPassword(password ?? "")) {
      registerLoginFail(ip);
      // تأخیر کوتاه روی خطا — موج‌های سریع را ناامیدکننده‌تر می‌کند
      await new Promise((r) => setTimeout(r, 600));
      return NextResponse.json(
        { ok: false, error: "رمز مدیر اشتباه است" },
        { status: 401 }
      );
    }
    registerLoginSuccess(ip);

    const res = NextResponse.json({ ok: true });
    res.cookies.set("mb_admin", adminToken(), {
      httpOnly: true,
      sameSite: "lax",
      path: "/",
      maxAge: 60 * 60 * 8, // ۸ ساعت
    });
    return res;
  } catch {
    return NextResponse.json(
      { ok: false, error: "درخواست نامعتبر" },
      { status: 400 }
    );
  }
}
