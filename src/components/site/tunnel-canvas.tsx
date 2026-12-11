"use client";

import { useEffect, useRef } from "react";

/**
 * تونل سه‌بعدی WebGL — نماد «میانبر».
 *
 * با اسکرول صفحه، دوربین از داخل تونلِ تاریک به سمت هالهٔ نور در انتهای تونل
 * جلو می‌رود: هرچه کاربر بیشتر دنبال معنا باشد (بیشتر اسکرول کند)، سریع‌تر و
 * روشن‌تر به نور می‌رسد. کل صحنه در «یک» fragment shader تمام‌صفحه رندر می‌شود —
 * بدون هیچ کتابخانهٔ خارجی، بدون رَیمارچ سنگین — تا روی گوشی‌های معمول ایران هم
 * روان و کم‌مصرف بماند.
 *
 * اگر WebGL در دسترس نبود، canvas مخفی می‌شود و پس‌زمینهٔ CSS زیرین نمایش داده می‌شود.
 */

const VERT_SRC = `
attribute vec2 a_pos;
void main() {
  gl_Position = vec4(a_pos, 0.0, 1.0);
}
`;

const FRAG_SRC = `
precision highp float;

uniform vec2  u_res;
uniform float u_time;
uniform float u_progress;
uniform vec2  u_pointer;

float hash(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}

void main() {
  vec2 uv = (gl_FragCoord.xy * 2.0 - u_res) / u_res.y;

  // طول سفر تونل — پیشرفت اسکرولِ صفحه = پیشروی دوربین به سمت نور
  float total = 64.0;
  float drift = u_time * 0.5;   // حرکت آرام محیطی حتی بدون اسکرول
  float camZ  = total - u_progress * total - drift;

  // پارالاکس خفیف با ماوس (دسکتاپ)
  vec2 par = u_pointer * 0.07 * (1.0 - u_progress * 0.6);
  vec3 ro = vec3(sin(u_time * 0.4) * 0.05 + par.x,
                 cos(u_time * 0.31) * 0.04 + par.y,
                 camZ);
  vec3 rd = normalize(vec3(uv, -1.7));

  // چرخش خفیف دوربین — حس عمق واقعی سه‌بعدی
  float roll = u_progress * 0.7 + sin(u_time * 0.13) * 0.04;
  float cr = cos(roll), sr = sin(roll);
  rd.xy = mat2(cr, -sr, sr, cr) * rd.xy;
  ro.xy = mat2(cr, -sr, sr, cr) * ro.xy;

  // برخورد پرتو با جدارهٔ تونل — شعاع نزدیک خروجی کمی باز می‌شود (احساس رسیدن به بیرون)
  float li = smoothstep(0.04, 0.96, u_progress);
  float R = 1.7 + 0.5 * li;
  float a = max(dot(rd.xy, rd.xy), 1e-5);
  float t = R / sqrt(a);
  vec3 p = ro + rd * t;

  float ang = atan(p.y, p.x);
  float z   = p.z;

  // پنل‌های جداره + درزهای نورانی
  vec2 cell = vec2(ang / 6.28318 * 10.0, z / 2.4);
  vec2 f    = fract(cell) - 0.5;
  float edge = min(0.5 - abs(f.x), 0.5 - abs(f.y));
  float seam = smoothstep(0.05, 0.0, edge);

  // حلقه‌های تونل هر ۶.۴ واحد
  float ringD = 3.2 - abs(mod(z, 6.4) - 3.2);
  float ring  = smoothstep(0.30, 0.02, ringD);

  // چهار ریل طولی نورانی
  float railAng = abs(mod(ang, 1.5708) - 0.7854);
  float rail = smoothstep(0.028, 0.0, railAng);

  // بافت دیواره + جرقه‌های غبار معلق
  float n  = hash(floor(cell * 6.0));
  float n2 = hash(floor(cell * 23.0) + 7.0);
  float spark = step(0.992, hash(floor(cell * 34.0) + 3.0))
              * (0.5 + 0.5 * sin(u_time * 3.0 + n2 * 40.0));

  vec3 dark  = vec3(0.016, 0.015, 0.017);
  vec3 amber = vec3(1.0, 0.58, 0.16);
  vec3 warm  = vec3(1.0, 0.87, 0.65);

  vec3 col = dark;
  col += vec3(0.045, 0.042, 0.038) * n;
  col += vec3(0.020) * n2;
  col += amber * seam * (0.07 + 0.10 * u_progress);
  col += amber * ring * (0.24 + 0.50 * u_progress);
  col += amber * rail * 0.14;
  col += vec3(0.9, 0.8, 0.6) * spark * 0.35;

  // مهِ تاریکی با فاصله — عمق تونل
  col *= exp(-t * 0.16);

  // هالهٔ نورِ انتهای تونل — مقصد؛ سیلاب نور فقط در واپسین بخش سفر
  float end = smoothstep(0.72, 1.0, u_progress);
  float fwd = max(dot(rd, vec3(0.0, 0.0, -1.0)), 0.0);
  col += warm  * pow(fwd, 40.0) * (0.08 + 2.8 * li);
  col += amber * pow(fwd, 10.0) * (0.04 + 0.30 * li);
  col += warm  * pow(fwd, 6.0)  * end * 0.55;

  // درخشش مرکزی صفحه — فقط در ایستگاه پایانی
  float disc = smoothstep(0.60, 0.0, length(uv));
  col += warm * disc * disc * (0.05 + 0.75 * end);
  col += warm * 0.10 * end;
  // شکستن به سطح نور — مرکز صفحه در پایان سفر به سفیدیِ گرم می‌رود
  col = mix(col, vec3(1.0, 0.96, 0.88), disc * end * 0.6);

  // وینیت + گرین فیلم
  col *= 1.0 - 0.45 * dot(uv * 0.7, uv * 0.7);
  col += (hash(gl_FragCoord.xy + fract(u_time) * 13.0) - 0.5) * 0.02;

  // تون‌مپ و گاما
  col = col / (1.0 + col);
  col = pow(col, vec3(0.85));

  gl_FragColor = vec4(col, 1.0);
}
`;

export function TunnelCanvas() {
  const canvasRef = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    const gl = canvas.getContext("webgl", {
      antialias: false,
      alpha: false,
      depth: false,
      stencil: false,
      powerPreference: "high-performance",
    });
    if (!gl) {
      // فال‌بک: پس‌زمینهٔ CSS زیرین می‌ماند
      canvas.style.display = "none";
      return;
    }

    const compile = (type: number, src: string) => {
      const sh = gl.createShader(type)!;
      gl.shaderSource(sh, src);
      gl.compileShader(sh);
      return sh;
    };

    const prog = gl.createProgram()!;
    gl.attachShader(prog, compile(gl.VERTEX_SHADER, VERT_SRC));
    gl.attachShader(prog, compile(gl.FRAGMENT_SHADER, FRAG_SRC));
    gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
      canvas.style.display = "none";
      return;
    }
    gl.useProgram(prog);

    // یک مثلث بزرگ که کل صفحه را می‌پوشاند
    const buf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    const loc = gl.getAttribLocation(prog, "a_pos");
    gl.enableVertexAttribArray(loc);
    gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);

    const uRes = gl.getUniformLocation(prog, "u_res");
    const uTime = gl.getUniformLocation(prog, "u_time");
    const uProgress = gl.getUniformLocation(prog, "u_progress");
    const uPointer = gl.getUniformLocation(prog, "u_pointer");

    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    const resize = () => {
      // DPR سقف‌دار — سبک برای موبایل
      const dpr = Math.min(window.devicePixelRatio || 1, 1.5);
      canvas.width = Math.max(1, Math.floor(canvas.clientWidth * dpr));
      canvas.height = Math.max(1, Math.floor(canvas.clientHeight * dpr));
      gl.viewport(0, 0, canvas.width, canvas.height);
    };
    resize();
    window.addEventListener("resize", resize);

    // پیشرفت اسکرول صفحه
    let target = 0;
    const readScroll = () => {
      const doc = document.documentElement;
      const max = doc.scrollHeight - window.innerHeight;
      target = max > 0 ? Math.min(1, Math.max(0, window.scrollY / max)) : 0;
    };
    readScroll();
    window.addEventListener("scroll", readScroll, { passive: true });

    // پارالاکس ماوس (فقط دسکتاپ معنا دارد)
    const pointer = { x: 0, y: 0 };
    const onPointer = (e: PointerEvent) => {
      pointer.x = (e.clientX / window.innerWidth) * 2 - 1;
      pointer.y = -((e.clientY / window.innerHeight) * 2 - 1);
    };
    window.addEventListener("pointermove", onPointer, { passive: true });

    let cur = target;
    let lastCur = -1;
    let lastDraw = 0;
    let raf = 0;
    const t0 = performance.now();

    const draw = (now: number) => {
      raf = requestAnimationFrame(draw);
      // سقف ~۴۰ فریم بر ثانیه — نصف مصرف GPU باتری موبایل
      if (now - lastDraw < 25) return;
      lastDraw = now;

      const time = reduced ? 0 : (now - t0) / 1000;
      cur += (target - cur) * (reduced ? 1 : 0.08);
      if (Math.abs(target - cur) < 0.0005) cur = target;

      // در حالت reduced-motion فقط وقتی اسکرول عوض شده رندر کن
      if (reduced && Math.abs(cur - lastCur) < 0.0005) return;
      lastCur = cur;

      gl.uniform2f(uRes, canvas.width, canvas.height);
      gl.uniform1f(uTime, time);
      gl.uniform1f(uProgress, cur);
      gl.uniform2f(uPointer, pointer.x, pointer.y);
      gl.drawArrays(gl.TRIANGLES, 0, 3);

      // نشانگر سفر (از تاریکی به نور) با CSS var
      document.documentElement.style.setProperty("--tunnel-progress", cur.toFixed(4));
    };
    raf = requestAnimationFrame(draw);

    const onVis = () => {
      if (document.hidden) {
        cancelAnimationFrame(raf);
      } else {
        raf = requestAnimationFrame(draw);
      }
    };
    document.addEventListener("visibilitychange", onVis);

    return () => {
      cancelAnimationFrame(raf);
      window.removeEventListener("resize", resize);
      window.removeEventListener("scroll", readScroll);
      window.removeEventListener("pointermove", onPointer);
      document.removeEventListener("visibilitychange", onVis);
      gl.getExtension("WEBGL_lose_context")?.loseContext();
      document.documentElement.style.removeProperty("--tunnel-progress");
    };
  }, []);

  return <canvas ref={canvasRef} aria-hidden="true" className="fixed inset-0 h-full w-full" />;
}
