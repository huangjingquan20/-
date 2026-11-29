<template>
  <teleport to="body">
    <div v-if="active" class="starlight-overlay" @click.self="close">
      <canvas ref="canvasRef" class="starlight-canvas" />
      <div class="oracle-card">
        <span class="oracle-tag">✨ 心晴隐藏彩蛋 · 今日心晴签</span>
        <h3>{{ quote.title }}</h3>
        <p class="oracle-text">“{{ quote.text }}”</p>
        <small>—— {{ quote.author }}</small>
        <div class="oracle-actions">
          <button type="button" class="redraw-btn" @click="drawAnother">再抽一签</button>
          <button type="button" class="ok-btn" @click="close">收进心里</button>
        </div>
      </div>
    </div>
  </teleport>
</template>

<script setup>
import { nextTick, onUnmounted, ref, watch } from 'vue';
import { HEALING_QUOTES } from '../utils/sanctuaryData';
import { soundscape } from '../utils/soundscape';

const props = defineProps({
  active: { type: Boolean, default: false },
});
const emit = defineEmits(['close']);

const canvasRef = ref(null);
const quote = ref(HEALING_QUOTES[0]);
let rafId = null;

function drawAnother() {
  const next = HEALING_QUOTES[Math.floor(Math.random() * HEALING_QUOTES.length)];
  quote.value = next;
  soundscape.playChime(587.33, 1.4);
}

function close() {
  stop();
  emit('close');
}

function stop() {
  if (rafId) {
    window.cancelAnimationFrame(rafId);
    rafId = null;
  }
}

function startShower() {
  stop();
  const canvas = canvasRef.value;
  if (!canvas || !props.active) return;
  const w = (canvas.width = window.innerWidth);
  const h = (canvas.height = window.innerHeight);
  const ctx = canvas.getContext('2d');

  const fireflies = Array.from({ length: 72 }, () => ({
    x: Math.random() * w,
    y: Math.random() * h,
    vx: (Math.random() - 0.5) * 0.7,
    vy: -(0.3 + Math.random() * 0.9),
    r: 1.5 + Math.random() * 3.2,
    phase: Math.random() * Math.PI * 2,
    color: Math.random() > 0.45 ? '#ffe39f' : '#8ef0dc',
  }));

  const meteors = Array.from({ length: 5 }, (_, idx) => ({
    x: Math.random() * w * 0.8 + w * 0.2,
    y: -idx * 120,
    speed: 7 + Math.random() * 5,
    len: 90 + Math.random() * 60,
  }));

  const frame = () => {
    ctx.clearRect(0, 0, w, h);

    for (const f of fireflies) {
      f.phase += 0.04;
      f.x += f.vx;
      f.y += f.vy;
      if (f.y < -10) f.y = h + 10;
      if (f.x < -10) f.x = w + 10;
      if (f.x > w + 10) f.x = -10;
      ctx.save();
      ctx.globalAlpha = 0.4 + Math.sin(f.phase) * 0.4;
      ctx.shadowBlur = 12;
      ctx.shadowColor = f.color;
      ctx.fillStyle = f.color;
      ctx.beginPath();
      ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    for (const m of meteors) {
      m.x -= m.speed;
      m.y += m.speed * 0.65;
      if (m.y > h + 120 || m.x < -120) {
        m.x = Math.random() * w + 160;
        m.y = -60;
      }
      const grad = ctx.createLinearGradient(m.x, m.y, m.x + m.len, m.y - m.len * 0.65);
      grad.addColorStop(0, 'rgba(255, 245, 210, 0.95)');
      grad.addColorStop(1, 'rgba(255, 245, 210, 0)');
      ctx.strokeStyle = grad;
      ctx.lineWidth = 2.2;
      ctx.beginPath();
      ctx.moveTo(m.x, m.y);
      ctx.lineTo(m.x + m.len, m.y - m.len * 0.65);
      ctx.stroke();
    }

    rafId = window.requestAnimationFrame(frame);
  };

  rafId = window.requestAnimationFrame(frame);
}

watch(
  () => props.active,
  async (val) => {
    stop();
    if (val) {
      drawAnother();
      await nextTick();
      if (props.active) startShower();
    }
  }
);

onUnmounted(stop);
</script>

<style scoped>
.starlight-overlay {
  position: fixed;
  inset: 0;
  z-index: 4000;
  display: grid;
  place-items: center;
  background: radial-gradient(circle at 50% 40%, rgba(20, 56, 62, 0.84), rgba(10, 22, 32, 0.92));
  backdrop-filter: blur(8px);
}
.starlight-canvas {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.oracle-card {
  position: relative;
  z-index: 2;
  width: min(92vw, 440px);
  padding: 34px 30px 28px;
  border-radius: 26px;
  text-align: center;
  color: #fff;
  background: linear-gradient(155deg, rgba(255, 255, 255, 0.14), rgba(255, 255, 255, 0.06));
  border: 1px solid rgba(255, 255, 255, 0.24);
  box-shadow: 0 28px 80px rgba(0, 0, 0, 0.45);
  animation: xqRiseIn 0.55s ease;
}
.oracle-tag {
  display: inline-block;
  padding: 5px 14px;
  border-radius: 999px;
  background: rgba(255, 220, 140, 0.16);
  color: #ffe299;
  font-size: 12px;
}
.oracle-card h3 {
  margin: 18px 0 12px;
  font-size: 24px;
  letter-spacing: 1px;
}
.oracle-text {
  margin: 0 0 12px;
  font-size: 16.5px;
  line-height: 1.85;
  color: rgba(255, 255, 255, 0.94);
}
.oracle-card small {
  color: rgba(255, 255, 255, 0.65);
  font-size: 12px;
}
.oracle-actions {
  margin-top: 24px;
  display: flex;
  justify-content: center;
  gap: 12px;
}
.redraw-btn,
.ok-btn {
  padding: 9px 20px;
  border-radius: 999px;
  border: 0;
  font-size: 13.5px;
  cursor: pointer;
}
.redraw-btn {
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
}
.ok-btn {
  background: linear-gradient(135deg, #54bca9, #338a7c);
  color: #fff;
  font-weight: 600;
}
</style>
