<template>
  <el-dialog
    v-model="visible"
    width="520px"
    :show-close="true"
    align-center
    class="breathing-dialog"
    @closed="stopSession"
  >
    <template #header>
      <div class="breath-header">
        <div>
          <h3>呼吸引导疗愈仪</h3>
          <p>把注意力轻轻收回到这一口气里</p>
        </div>
        <button
          class="chime-toggle"
          type="button"
          :class="{ active: chimeEnabled }"
          @click="chimeEnabled = !chimeEnabled"
        >
          {{ chimeEnabled ? '🔔 提示音已开' : '🔕 静音' }}
        </button>
      </div>
    </template>

    <div class="rhythm-tabs">
      <button
        v-for="item in RHYTHMS"
        :key="item.id"
        type="button"
        class="rhythm-pill"
        :class="{ active: selectedRhythmId === item.id }"
        @click="selectRhythm(item.id)"
      >
        <strong>{{ item.name }}</strong>
        <small>{{ item.desc }}</small>
      </button>
    </div>

    <div class="orb-stage">
      <div class="orb-ripple r1" :class="phaseClass" />
      <div class="orb-ripple r2" :class="phaseClass" />
      <div class="orb-ripple r3" :class="phaseClass" />

      <div
        class="breath-orb"
        :class="phaseClass"
        :style="{ transitionDuration: `${orbDuration}s` }"
      >
        <span class="phase-title">{{ running ? currentPhase.label : '准备好了吗' }}</span>
        <strong class="phase-timer">{{ running ? `${remainingSec}s` : currentRhythm.pattern }}</strong>
        <small class="phase-sub">{{
          running ? currentPhase.hint : '找一个舒服的坐姿，放松双肩'
        }}</small>
      </div>
    </div>

    <div class="breath-footer">
      <div class="cycle-stat">
        <span>已完成轮次</span>
        <b>{{ completedCycles }}</b>
      </div>
      <div class="breath-actions">
        <button v-if="!running" class="primary-btn" type="button" @click="startSession">
          开始呼吸练习
        </button>
        <button v-else class="secondary-btn" type="button" @click="stopSession">暂停结束</button>
      </div>
    </div>

    <transition name="fade-up">
      <p v-if="completedCycles >= 2 && !running" class="affirmation">
        ✨ 你已经完成了 {{ completedCycles }} 轮深呼吸，感受一下此刻慢慢平稳下来的心跳吧。
      </p>
    </transition>
  </el-dialog>
</template>

<script setup>
import { computed, onUnmounted, ref, watch } from 'vue';
import { soundscape } from '../utils/soundscape';

const props = defineProps({
  modelValue: { type: Boolean, default: false },
});
const emit = defineEmits(['update:modelValue']);

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
});

const RHYTHMS = [
  {
    id: '478',
    name: '4-7-8 助眠放松',
    desc: '快速安抚焦虑与失眠',
    pattern: '4 · 7 · 8',
    phases: [
      { key: 'inhale', label: '轻柔吸气', sec: 4, hint: '用鼻腔缓缓吸入清凉空气', chime: 432 },
      { key: 'hold', label: '温柔屏息', sec: 7, hint: '让氧气在胸腔安静停留', chime: 528 },
      { key: 'exhale', label: '彻底呼气', sec: 8, hint: '像吹散蒲公英一样慢慢吐出', chime: 396 },
    ],
  },
  {
    id: 'box',
    name: '4-4-4-4 方块减压',
    desc: '高压与紧张前快速稳心',
    pattern: '4 · 4 · 4 · 4',
    phases: [
      { key: 'inhale', label: '平稳吸气', sec: 4, hint: '感受腹部微微鼓起', chime: 432 },
      { key: 'hold', label: '静止屏息', sec: 4, hint: '觉察肩颈慢慢松弛', chime: 528 },
      { key: 'exhale', label: '平稳呼气', sec: 4, hint: '把紧绷感随着气息带走', chime: 396 },
      { key: 'rest', label: '片刻留白', sec: 4, hint: '享受呼气后的宁静停顿', chime: 360 },
    ],
  },
  {
    id: 'mindful',
    name: '5-2-5 正念平息',
    desc: '日常正念 · 温和回神',
    pattern: '5 · 2 · 5',
    phases: [
      { key: 'inhale', label: '深深吸气', sec: 5, hint: '感受光线洒进呼吸里', chime: 432 },
      { key: 'hold', label: '轻停片刻', sec: 2, hint: '温柔觉察当下的自己', chime: 528 },
      { key: 'exhale', label: '缓缓呼气', sec: 5, hint: '松开眉头与下巴', chime: 396 },
    ],
  },
];

const selectedRhythmId = ref('478');
const running = ref(false);
const phaseIndex = ref(0);
const remainingSec = ref(4);
const completedCycles = ref(0);
const chimeEnabled = ref(true);
let ticker = null;

const currentRhythm = computed(
  () => RHYTHMS.find((r) => r.id === selectedRhythmId.value) || RHYTHMS[0]
);
const currentPhase = computed(
  () => currentRhythm.value.phases[phaseIndex.value] || currentRhythm.value.phases[0]
);

const phaseClass = computed(() => {
  if (!running.value) return 'idle';
  return currentPhase.value.key;
});

const orbDuration = computed(() => {
  if (!running.value) return 0.7;
  return Math.max(1, currentPhase.value.sec);
});

function selectRhythm(id) {
  selectedRhythmId.value = id;
  if (running.value) {
    stopSession();
    startSession();
  }
}

function enterPhase(idx) {
  phaseIndex.value = idx;
  const phase = currentRhythm.value.phases[idx];
  remainingSec.value = phase.sec;
  if (chimeEnabled.value) {
    soundscape.playChime(phase.chime, 1.3);
  }
}

function startSession() {
  stopTimer();
  running.value = true;
  enterPhase(0);
  ticker = window.setInterval(() => {
    if (remainingSec.value > 1) {
      remainingSec.value -= 1;
      return;
    }
    const nextIdx = (phaseIndex.value + 1) % currentRhythm.value.phases.length;
    if (nextIdx === 0) {
      completedCycles.value += 1;
    }
    enterPhase(nextIdx);
  }, 1000);
}

function stopTimer() {
  if (ticker) {
    window.clearInterval(ticker);
    ticker = null;
  }
}

function stopSession() {
  stopTimer();
  running.value = false;
  phaseIndex.value = 0;
}

watch(visible, (open) => {
  if (!open) stopSession();
});

onUnmounted(stopTimer);
</script>

<style scoped>
.breath-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-right: 26px;
}
.breath-header h3 {
  margin: 0;
  font-size: 18px;
  color: var(--xq-ink);
}
.breath-header p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--xq-muted);
}
.chime-toggle {
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid var(--xq-border);
  background: var(--xq-teal-tint);
  color: var(--xq-ink-soft);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.chime-toggle.active {
  background: var(--xq-teal-soft);
  color: var(--xq-teal-deep);
  border-color: rgba(58, 148, 134, 0.3);
}

.rhythm-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 18px;
}
.rhythm-pill {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px 8px;
  border-radius: 14px;
  border: 1px solid var(--xq-border);
  background: #fafdfb;
  cursor: pointer;
  text-align: center;
  transition: all 0.25s;
}
.rhythm-pill strong {
  font-size: 12.5px;
  color: var(--xq-ink);
}
.rhythm-pill small {
  font-size: 10.5px;
  color: var(--xq-muted);
}
.rhythm-pill.active {
  background: linear-gradient(135deg, #e7f6f3, #f3faf8);
  border-color: var(--xq-teal);
  box-shadow: 0 6px 16px rgba(58, 148, 134, 0.14);
}
.rhythm-pill.active strong {
  color: var(--xq-teal-deep);
}

.orb-stage {
  position: relative;
  height: 264px;
  display: grid;
  place-items: center;
  border-radius: 22px;
  overflow: hidden;
  background: radial-gradient(circle at 50% 45%, #e6f5f2 0%, #f5fbf9 58%, #fbfdfb 100%);
  border: 1px solid rgba(58, 148, 134, 0.1);
}

.orb-ripple {
  position: absolute;
  width: 150px;
  height: 150px;
  border-radius: 50%;
  border: 1.5px solid rgba(58, 148, 134, 0.25);
  pointer-events: none;
  transition:
    transform 3.6s ease-in-out,
    opacity 1.6s ease;
}
.orb-ripple.r1.inhale,
.orb-ripple.r1.hold {
  transform: scale(1.58);
  opacity: 0.55;
}
.orb-ripple.r2.inhale,
.orb-ripple.r2.hold {
  transform: scale(1.86);
  opacity: 0.35;
}
.orb-ripple.r3.inhale,
.orb-ripple.r3.hold {
  transform: scale(2.12);
  opacity: 0.18;
}
.orb-ripple.exhale,
.orb-ripple.rest,
.orb-ripple.idle {
  transform: scale(0.92);
  opacity: 0.2;
}

.breath-orb {
  position: relative;
  z-index: 2;
  width: 158px;
  height: 158px;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 16px;
  color: #fff;
  background: radial-gradient(circle at 30% 25%, #67bfb1 0%, #3a9486 58%, #256f64 100%);
  box-shadow:
    0 18px 46px rgba(42, 130, 118, 0.32),
    inset 0 2px 14px rgba(255, 255, 255, 0.4);
  transition-property: transform, box-shadow, filter;
  transition-timing-function: cubic-bezier(0.37, 0, 0.63, 1);
}
.breath-orb.inhale {
  transform: scale(1.36);
  box-shadow:
    0 24px 64px rgba(42, 130, 118, 0.44),
    inset 0 4px 18px rgba(255, 255, 255, 0.55);
}
.breath-orb.hold {
  transform: scale(1.38);
  filter: brightness(1.06);
}
.breath-orb.exhale {
  transform: scale(0.84);
  box-shadow:
    0 10px 26px rgba(42, 130, 118, 0.22),
    inset 0 2px 10px rgba(255, 255, 255, 0.3);
}
.breath-orb.rest {
  transform: scale(0.82);
}

.phase-title {
  font-size: 13px;
  opacity: 0.92;
  letter-spacing: 1px;
}
.phase-timer {
  font-size: 26px;
  margin: 4px 0;
  font-weight: 700;
  letter-spacing: 1px;
}
.phase-sub {
  font-size: 10.5px;
  line-height: 1.4;
  opacity: 0.88;
}

.breath-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 18px;
}
.cycle-stat {
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--xq-ink-soft);
  font-size: 13px;
}
.cycle-stat b {
  font-size: 22px;
  color: var(--xq-teal-deep);
}
.primary-btn,
.secondary-btn {
  padding: 10px 24px;
  border-radius: 999px;
  border: 0;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: transform 0.15s, box-shadow 0.2s;
}
.primary-btn {
  color: #fff;
  background: linear-gradient(135deg, #43a192, #2b7b70);
  box-shadow: 0 8px 20px rgba(43, 123, 112, 0.28);
}
.primary-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 12px 26px rgba(43, 123, 112, 0.34);
}
.primary-btn:active {
  transform: scale(0.97);
}
.secondary-btn {
  color: var(--xq-teal-deep);
  background: var(--xq-teal-soft);
}

.affirmation {
  margin: 14px 0 0;
  padding: 10px 14px;
  border-radius: 12px;
  background: var(--xq-amber-soft);
  color: #8a5c14;
  font-size: 12.5px;
  text-align: center;
}
</style>
