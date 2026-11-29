<template>
  <el-dialog
    v-model="visible"
    width="540px"
    align-center
    class="dissolver-dialog"
    @closed="resetState"
  >
    <template #header>
      <div class="dissolver-head">
        <h3>✨ 烦恼粉碎机 · 化作星光</h3>
        <p>把压在心口的那件事写下来，亲眼看它碎成星尘飘向夜空</p>
      </div>
    </template>

    <div class="dissolver-stage" :class="{ releasing: phase === 'releasing', done: phase === 'done' }">
      <canvas ref="canvasRef" class="particle-canvas" />

      <transition name="slip-dissolve">
        <div v-if="phase === 'input'" class="worry-slip">
          <span class="slip-label">此刻压在心头的烦恼</span>
          <textarea
            v-model="worryText"
            rows="4"
            maxlength="200"
            placeholder="例如：一直担心明天的汇报搞砸、害怕让别人失望、脑子停不下来..."
          />
          <div class="slip-foot">
            <small>{{ worryText.length }} / 200 · 内容不会上传，仅在本地化作星光</small>
            <button
              class="release-btn"
              type="button"
              :disabled="!worryText.trim()"
              @click="releaseWorry"
            >
              ✨ 化作星光放飞
            </button>
          </div>
        </div>
      </transition>

      <div v-if="phase === 'releasing'" class="releasing-caption">
        <span>正在将沉重化作微光… 深吸一口气，看着它慢慢飘远</span>
      </div>

      <transition name="quote-bloom">
        <div v-if="phase === 'done'" class="afterglow-card">
          <span class="afterglow-badge">{{ blessing.title }}</span>
          <p class="afterglow-quote">“{{ blessing.text }}”</p>
          <small>—— {{ blessing.author }}</small>
          <div class="afterglow-actions">
            <button type="button" class="again-btn" @click="resetState">再放飞一件</button>
            <button type="button" class="close-btn" @click="visible = false">收下这份轻盈</button>
          </div>
        </div>
      </transition>
    </div>
  </el-dialog>
</template>

<script setup>
import { computed, onUnmounted, ref } from 'vue';
import { HEALING_QUOTES } from '../utils/sanctuaryData';
import { soundscape } from '../utils/soundscape';

const props = defineProps({
  modelValue: { type: Boolean, default: false },
});
const emit = defineEmits(['update:modelValue']);

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
});

const worryText = ref('');
const phase = ref('input'); // input | releasing | done
const canvasRef = ref(null);
const blessing = ref(HEALING_QUOTES[0]);
let rafId = null;
let chimeTimer = null;

function stopAnimation() {
  if (rafId) {
    window.cancelAnimationFrame(rafId);
    rafId = null;
  }
  if (chimeTimer) {
    window.clearTimeout(chimeTimer);
    chimeTimer = null;
  }
}

function resetState() {
  stopAnimation();
  phase.value = 'input';
  worryText.value = '';
  const canvas = canvasRef.value;
  if (canvas) {
    const ctx = canvas.getContext('2d');
    ctx?.clearRect(0, 0, canvas.width, canvas.height);
  }
}

function releaseWorry() {
  if (!worryText.value.trim()) return;
  stopAnimation();
  blessing.value = HEALING_QUOTES[Math.floor(Math.random() * HEALING_QUOTES.length)];
  phase.value = 'releasing';
  soundscape.playChime(528, 2.2);
  chimeTimer = window.setTimeout(() => soundscape.playChime(660, 1.8), 320);

  const canvas = canvasRef.value;
  if (!canvas) {
    phase.value = 'done';
    return;
  }

  const rect = canvas.getBoundingClientRect();
  const dpr = window.devicePixelRatio || 1;
  canvas.width = rect.width * dpr;
  canvas.height = rect.height * dpr;
  const ctx = canvas.getContext('2d');
  ctx.scale(dpr, dpr);

  const w = rect.width;
  const h = rect.height;
  const colors = ['#ffd88a', '#7fe3d0', '#ffffff', '#f7b955', '#a5f3e2'];

  // 从中央纸笺区域炸裂生成 165 颗治愈星光粒子
  const particles = Array.from({ length: 165 }, () => {
    const px = w * 0.18 + Math.random() * (w * 0.64);
    const py = h * 0.25 + Math.random() * (h * 0.45);
    return {
      x: px,
      y: py,
      vx: (Math.random() - 0.5) * 1.4,
      vy: -(0.7 + Math.random() * 2.1),
      size: 1.8 + Math.random() * 4.2,
      alpha: 0.95,
      decay: 0.0055 + Math.random() * 0.006,
      wobble: Math.random() * Math.PI * 2,
      wobbleSpeed: 0.04 + Math.random() * 0.05,
      color: colors[Math.floor(Math.random() * colors.length)],
    };
  });

  const startedAt = performance.now();

  const render = (now) => {
    ctx.clearRect(0, 0, w, h);
    let alive = 0;

    for (const p of particles) {
      if (p.alpha <= 0.01) continue;
      alive += 1;
      p.wobble += p.wobbleSpeed;
      p.x += p.vx + Math.sin(p.wobble) * 0.65;
      p.y += p.vy;
      p.vy -= 0.006;
      p.alpha -= p.decay;

      ctx.save();
      ctx.globalAlpha = Math.max(0, p.alpha);
      ctx.shadowBlur = 14;
      ctx.shadowColor = p.color;
      ctx.fillStyle = p.color;
      ctx.beginPath();
      ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    if (now - startedAt > 2400 && phase.value === 'releasing') {
      phase.value = 'done';
    }

    if (alive > 0) {
      rafId = window.requestAnimationFrame(render);
    } else {
      stopAnimation();
    }
  };

  rafId = window.requestAnimationFrame(render);
}

onUnmounted(stopAnimation);
</script>

<style scoped>
.dissolver-head h3 {
  margin: 0;
  font-size: 18px;
  color: var(--xq-ink);
}
.dissolver-head p {
  margin: 4px 0 0;
  font-size: 12.5px;
  color: var(--xq-muted);
}

.dissolver-stage {
  position: relative;
  min-height: 290px;
  border-radius: 20px;
  padding: 22px;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: radial-gradient(circle at 50% 100%, #1d4e4f 0%, #17343e 56%, #0f1f2b 100%);
  transition: background 1s ease;
}
.dissolver-stage.done {
  background: radial-gradient(circle at 50% 25%, #235856 0%, #17333e 65%, #0f1f2b 100%);
}
.particle-canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

.worry-slip {
  position: relative;
  z-index: 2;
  width: 100%;
  padding: 18px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.24);
}
.slip-label {
  display: block;
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--xq-teal-deep);
}
.worry-slip textarea {
  width: 100%;
  border: 1px solid rgba(58, 148, 134, 0.18);
  border-radius: 12px;
  padding: 12px;
  resize: none;
  outline: 0;
  background: #f9fcfb;
  color: var(--xq-ink);
  font-size: 14px;
  line-height: 1.7;
}
.worry-slip textarea:focus {
  border-color: var(--xq-teal);
  box-shadow: 0 0 0 3px rgba(58, 148, 134, 0.14);
}
.slip-foot {
  margin-top: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.slip-foot small {
  font-size: 11px;
  color: var(--xq-muted);
}
.release-btn {
  padding: 9px 18px;
  border: 0;
  border-radius: 999px;
  color: #fff;
  background: linear-gradient(135deg, #e7a73b, #d8832a);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 8px 20px rgba(216, 131, 42, 0.35);
  transition: transform 0.15s;
}
.release-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.release-btn:not(:disabled):hover {
  transform: translateY(-1px);
}

.releasing-caption {
  position: relative;
  z-index: 2;
  color: rgba(255, 255, 255, 0.86);
  font-size: 13.5px;
  letter-spacing: 0.8px;
  text-align: center;
}

.afterglow-card {
  position: relative;
  z-index: 2;
  text-align: center;
  color: #fff;
  max-width: 400px;
  animation: xqRiseIn 0.7s ease;
}
.afterglow-badge {
  display: inline-block;
  padding: 4px 12px;
  border-radius: 999px;
  background: rgba(255, 216, 138, 0.18);
  border: 1px solid rgba(255, 216, 138, 0.4);
  color: #ffd88a;
  font-size: 12px;
}
.afterglow-quote {
  margin: 16px 0 10px;
  font-size: 17px;
  line-height: 1.8;
  font-weight: 500;
}
.afterglow-card small {
  color: rgba(255, 255, 255, 0.65);
  font-size: 12px;
}
.afterglow-actions {
  margin-top: 20px;
  display: flex;
  justify-content: center;
  gap: 10px;
}
.again-btn,
.close-btn {
  padding: 8px 18px;
  border-radius: 999px;
  border: 0;
  font-size: 13px;
  cursor: pointer;
}
.again-btn {
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
}
.close-btn {
  background: linear-gradient(135deg, #52b8a8, #358b7e);
  color: #fff;
  font-weight: 600;
}
</style>
