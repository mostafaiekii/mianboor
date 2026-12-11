import type { Metadata } from "next";
import { Geist, Geist_Mono, Manrope, Vazirmatn } from "next/font/google";
import "./globals.css";
import { Toaster } from "@/components/ui/toaster";

const geistSans = Geist({
  variable: "--font-geist-sans",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

const vazir = Vazirmatn({
  variable: "--font-vazir",
  subsets: ["arabic"],
});

const manrope = Manrope({
  variable: "--font-manrope",
  subsets: ["latin"],
});

export const metadata: Metadata = {
  title: "میانبر — اپ VPN اندروید با هستهٔ Xray",
  description:
    "میانبر، میان‌بُرِ تو از تاریکی به نور است: دانلود آخرین نسخهٔ اپ VPN اندروید با هستهٔ Xray؛ اتصال یک‌لمسی، انتخاب خودکار سریع‌ترین سرور، پوش نوتیفیکیشن و آپدیت خودکار بدون نیاز به گیت‌هاب.",
  keywords: ["VPN", "میانبر", "Mianbar", "اندروید", "Xray", "اتصال امن"],
  authors: [{ name: "Mianbar VPN" }],
  icons: {
    icon: "/logo-512.png",
    apple: "/logo-512.png",
  },
  openGraph: {
    title: "میانبر — اپ VPN اندروید",
    description:
      "اتصال یک‌لمسی، سریع‌ترین سرور به‌صورت خودکار و دانلود مستقیم آخرین نسخه از سرور خودمان.",
    type: "website",
  },
  twitter: {
    card: "summary",
    title: "میانبر — اپ VPN اندروید",
    description: "دانلود مستقیم آخرین نسخهٔ اپ VPN میانبر برای اندروید",
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="fa" dir="rtl" suppressHydrationWarning>
      <body
        className={`${vazir.variable} ${manrope.variable} ${geistSans.variable} ${geistMono.variable} font-sans antialiased bg-background text-foreground`}
      >
        {children}
        <Toaster />
      </body>
    </html>
  );
}
