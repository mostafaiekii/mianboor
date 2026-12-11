"use client";

import { useEffect, useRef, type ReactNode } from "react";

/**
 * ظاهرشدن نرم محتوا هنگام اسکرول (آستانه‌ای با IntersectionObserver).
 * بدون جاوااسکریپت یا با prefers-reduced-motion، محتوا بلافاصله و بدون انیمیشن دیده می‌شود.
 * کلاس‌ها روی خود DOM جابه‌جا می‌شوند تا رندر اضافی در React رقم نخورد.
 */
export function Reveal({
  children,
  delay = 0,
  className = "",
}: {
  children: ReactNode;
  delay?: number;
  className?: string;
}) {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;

    // اگر همین حالا در دید است، انیمیشن ورود لازم نیست
    if (el.getBoundingClientRect().top < window.innerHeight * 0.9) return;

    // پنهان‌کردن بدون فلش (بدون setState — فقط کلاس DOM)
    el.style.transition = "none";
    el.classList.add("opacity-0", "translate-y-8");
    void el.offsetHeight; // reflow تا کلاس پنهان قبل از مشاهده‌گر بنشیند
    el.style.transition = "";

    const io = new IntersectionObserver(
      ([e]) => {
        if (e.isIntersecting) {
          if (delay) el.style.transitionDelay = `${delay}ms`;
          el.classList.remove("opacity-0", "translate-y-8");
          io.disconnect();
        }
      },
      { threshold: 0.12 },
    );
    io.observe(el);
    return () => io.disconnect();
  }, [delay]);

  return (
    <div
      ref={ref}
      className={`${className} transition-all duration-700 ease-out will-change-transform`}
    >
      {children}
    </div>
  );
}
