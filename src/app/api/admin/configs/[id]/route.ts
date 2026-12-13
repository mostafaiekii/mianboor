import { NextResponse, after } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { isAdminReq } from "@/lib/admin-auth";
import { fcmKickSync } from "@/lib/fcm";
import { syncRev } from "@/lib/sync-rev";

/** فعال/غیرفعال کردن کانفیگ (و تغییر پرچم premium یا کشور — مثلاً "gift") */
export async function PATCH(
  req: Request,
  { params }: { params: Promise<{ id: string }> }
) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  const { id } = await params;
  await ensureDb();
  try {
    const { active, premium, country } = await req.json();
    const data: { active?: boolean; premium?: boolean; country?: string } = {};
    if (active !== undefined) data.active = Boolean(active);
    if (premium !== undefined) data.premium = Boolean(premium);
    if (country !== undefined) data.country = String(country).trim() || "نامشخص";
    if (Object.keys(data).length === 0) {
      return NextResponse.json({ ok: false, error: "چیزی برای تغییر نیست" }, { status: 400 });
    }
    const updated = await db.vpnConfig.update({
      where: { id },
      data,
    });
    after(async () => {
      fcmKickSync(await syncRev().catch(() => ""));
    });
    return NextResponse.json({ ok: true, config: updated });
  } catch {
    return NextResponse.json({ ok: false, error: "کانفیگ پیدا نشد" }, { status: 404 });
  }
}

/** حذف کانفیگ */
export async function DELETE(
  req: Request,
  { params }: { params: Promise<{ id: string }> }
) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  const { id } = await params;
  await ensureDb();
  try {
    await db.vpnConfig.delete({ where: { id } });
    after(async () => {
      fcmKickSync(await syncRev().catch(() => ""));
    });
    return NextResponse.json({ ok: true });
  } catch {
    return NextResponse.json({ ok: false, error: "کانفیگ پیدا نشد" }, { status: 404 });
  }
}
