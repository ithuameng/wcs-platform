<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue";

const canvas = ref<HTMLCanvasElement | null>(null);
let animId = 0;
let observer: ResizeObserver | null = null;

interface Particle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  r: number;
  alpha: number;
  breath: number;
}

const particles: Particle[] = [];
const PARTICLE_COUNT = 50;
const CONNECT_DIST = 130;
const MOUSE_INFLUENCE = 120;
const mouse = { x: -9999, y: -9999 };

function randomBetween(a: number, b: number) {
  return a + Math.random() * (b - a);
}

function initParticles(w: number, h: number) {
  particles.length = 0;
  for (let i = 0; i < PARTICLE_COUNT; i++) {
    particles.push({
      x: Math.random() * w,
      y: Math.random() * h,
      vx: randomBetween(-0.3, 0.3),
      vy: randomBetween(-0.3, 0.3),
      r: randomBetween(1.2, 2.8),
      alpha: randomBetween(0.15, 0.4),
      breath: randomBetween(0, Math.PI * 2),
    });
  }
}

function isDark(): boolean {
  return document.documentElement.getAttribute("data-theme") === "dark";
}

function colors() {
  return isDark()
    ? { dot: "106,174,212", line: "106,174,212", bg: "#0b0f1a" }
    : { dot: "37,99,235", line: "37,99,235", bg: "#eef1f6" };
}

function draw() {
  const c = canvas.value;
  if (!c) return;
  const ctx = c.getContext("2d");
  if (!ctx) return;

  const w = c.width;
  const h = c.height;
  const col = colors();

  ctx.clearRect(0, 0, w, h);

  // connect lines
  for (let i = 0; i < particles.length; i++) {
    for (let j = i + 1; j < particles.length; j++) {
      const a = particles[i];
      const b = particles[j];
      const dx = a.x - b.x;
      const dy = a.y - b.y;
      const dist = Math.sqrt(dx * dx + dy * dy);
      if (dist < CONNECT_DIST) {
        const opacity = (1 - dist / CONNECT_DIST) * 0.18;
        ctx.beginPath();
        ctx.moveTo(a.x, a.y);
        ctx.lineTo(b.x, b.y);
        ctx.strokeStyle = `rgba(${col.line},${opacity})`;
        ctx.lineWidth = 0.6;
        ctx.stroke();
      }
    }
  }

  // update + draw dots
  for (const p of particles) {
    // mouse repel
    const mx = mouse.x - p.x;
    const my = mouse.y - p.y;
    const md = Math.sqrt(mx * mx + my * my);
    if (md < MOUSE_INFLUENCE && md > 0) {
      const force = (MOUSE_INFLUENCE - md) / MOUSE_INFLUENCE * 0.6;
      p.vx -= (mx / md) * force;
      p.vy -= (my / md) * force;
    }

    // friction
    p.vx *= 0.999;
    p.vy *= 0.999;

    p.x += p.vx;
    p.y += p.vy;

    // wrap edges
    if (p.x < -20) p.x = w + 20;
    if (p.x > w + 20) p.x = -20;
    if (p.y < -20) p.y = h + 20;
    if (p.y > h + 20) p.y = -20;

    p.breath += 0.008;
    const breatheAlpha = p.alpha + Math.sin(p.breath) * 0.08;

    ctx.beginPath();
    ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
    ctx.fillStyle = `rgba(${col.dot},${breatheAlpha})`;
    ctx.fill();
  }

  animId = requestAnimationFrame(draw);
}

function resize() {
  const c = canvas.value;
  if (!c) return;
  const dpr = window.devicePixelRatio || 1;
  c.width = window.innerWidth * dpr;
  c.height = window.innerHeight * dpr;
  c.style.width = window.innerWidth + "px";
  c.style.height = window.innerHeight + "px";
  const ctx = c.getContext("2d");
  if (ctx) ctx.scale(dpr, dpr);
  initParticles(window.innerWidth, window.innerHeight);
}

function onMouseMove(e: MouseEvent) {
  mouse.x = e.clientX;
  mouse.y = e.clientY;
}

function onMouseLeave() {
  mouse.x = -9999;
  mouse.y = -9999;
}

onMounted(() => {
  resize();
  draw();
  window.addEventListener("mousemove", onMouseMove);
  window.addEventListener("mouseleave", onMouseLeave);
  observer = new ResizeObserver(resize);
  observer.observe(document.documentElement);

  // 监听主题切换
  const mo = new MutationObserver(() => {});
  mo.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme"] });
});

onUnmounted(() => {
  cancelAnimationFrame(animId);
  window.removeEventListener("mousemove", onMouseMove);
  window.removeEventListener("mouseleave", onMouseLeave);
  observer?.disconnect();
});
</script>

<template>
  <canvas ref="canvas" class="particle-canvas" />
</template>

<style scoped>
.particle-canvas {
  position: fixed;
  inset: 0;
  z-index: 0;
  pointer-events: none;
}
</style>
