<template>
  <el-popover placement="bottom-end" :width="310" trigger="click" popper-class="soundscape-popper">
    <template #reference>
      <button class="sound-trigger" :class="{ playing: isAnyPlaying }" type="button" title="疗愈白噪音">
        <span v-if="isAnyPlaying" class="eq-bars" aria-hidden="true">
          <i /><i /><i />
        </span>
        <span v-else class="sound-icon">🎧</span>
        <span>{{ isAnyPlaying ? '声场疗愈中' : '白噪音' }}</span>
      </button>
    </template>

    <div class="mixer-panel">
      <div class="mixer-head">
        <div>
          <strong>林间疗愈声场</strong>
          <small>纯浏览器实时合成 · 零延迟</small>
        </div>
        <button v-if="isAnyPlaying" class="stop-all" type="button" @click="stopAll">静音</button>
      </div>

      <div class="presets">
        <button type="button" @click="applyPreset('rainNight')">🌧️ 雨夜助眠</button>
        <button type="button" @click="applyPreset('forestBreeze')">🌲 森林午后</button>
        <button type="button" @click="applyPreset('zenBowl')">🎵 冥想颂钵</button>
      </div>

      <div class="channels">
        <div v-for="ch in CHANNELS" :key="ch.key" class="channel-row">
          <div class="channel-meta">
            <span>{{ ch.emoji }} {{ ch.label }}</span>
            <small>{{ Math.round(levels[ch.key] * 100) }}%</small>
          </div>
          <input
            type="range"
            min="0"
            max="1"
            step="0.02"
            :value="levels[ch.key]"
            @input="onSlider(ch.key, $event.target.value)"
          />
        </div>
      </div>
    </div>
  </el-popover>
</template>

<script setup>
import { computed, reactive } from 'vue';
import { soundscape } from '../utils/soundscape';

const CHANNELS = [
  { key: 'rain', emoji: '🌧️', label: '细雨檐下' },
  { key: 'ocean', emoji: '🌊', label: '海浪轻拍' },
  { key: 'forest', emoji: '🌲', label: '林间微风' },
  { key: 'bowl', emoji: '🔔', label: '432Hz 颂钵' },
];

const PRESETS = {
  rainNight: { rain: 0.62, ocean: 0.18, forest: 0, bowl: 0.15 },
  forestBreeze: { rain: 0, ocean: 0.2, forest: 0.65, bowl: 0 },
  zenBowl: { rain: 0.16, ocean: 0.28, forest: 0, bowl: 0.56 },
};

const levels = reactive({
  rain: soundscape.volumes.rain,
  ocean: soundscape.volumes.ocean,
  forest: soundscape.volumes.forest,
  bowl: soundscape.volumes.bowl,
});

const isAnyPlaying = computed(() => Object.values(levels).some((v) => v > 0.01));

function onSlider(key, rawValue) {
  const val = Number(rawValue);
  levels[key] = val;
  soundscape.setVolume(key, val);
}

function applyPreset(name) {
  const preset = PRESETS[name];
  if (!preset) return;
  Object.keys(levels).forEach((key) => {
    levels[key] = preset[key] ?? 0;
  });
  soundscape.applyPreset(preset);
}

function stopAll() {
  Object.keys(levels).forEach((key) => {
    levels[key] = 0;
  });
  soundscape.stopAll();
}
</script>

<style scoped>
.sound-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid var(--xq-border);
  background: rgba(255, 255, 255, 0.72);
  color: var(--xq-ink-soft);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.2s;
}
.sound-trigger:hover {
  border-color: var(--xq-teal);
  color: var(--xq-teal-deep);
}
.sound-trigger.playing {
  background: linear-gradient(135deg, #e5f5f2, #f1faf8);
  border-color: var(--xq-teal);
  color: var(--xq-teal-deep);
  box-shadow: 0 4px 14px rgba(58, 148, 134, 0.16);
}
.eq-bars {
  display: inline-flex;
  align-items: flex-end;
  gap: 2px;
  height: 12px;
}
.eq-bars i {
  display: block;
  width: 2.5px;
  height: 100%;
  border-radius: 2px;
  background: var(--xq-teal);
  animation: xqEqBar 0.9s ease-in-out infinite;
}
.eq-bars i:nth-child(2) {
  animation-delay: 0.22s;
}
.eq-bars i:nth-child(3) {
  animation-delay: 0.44s;
}

.mixer-panel {
  padding: 4px 2px;
}
.mixer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.mixer-head strong {
  display: block;
  font-size: 14px;
  color: var(--xq-ink);
}
.mixer-head small {
  font-size: 11px;
  color: var(--xq-muted);
}
.stop-all {
  padding: 4px 10px;
  border: 0;
  border-radius: 999px;
  background: #fee2e2;
  color: #b91c1c;
  font-size: 11.5px;
  cursor: pointer;
}
.presets {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  margin-bottom: 14px;
}
.presets button {
  padding: 6px 4px;
  border-radius: 10px;
  border: 1px solid var(--xq-border);
  background: var(--xq-teal-tint);
  color: var(--xq-ink-soft);
  font-size: 11px;
  cursor: pointer;
  transition: all 0.2s;
}
.presets button:hover {
  background: var(--xq-teal-soft);
  color: var(--xq-teal-deep);
  border-color: var(--xq-teal);
}
.channels {
  display: flex;
  flex-direction: column;
  gap: 11px;
}
.channel-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12.5px;
  color: var(--xq-ink);
  margin-bottom: 4px;
}
.channel-meta small {
  color: var(--xq-muted);
}
.channel-row input[type='range'] {
  width: 100%;
  accent-color: var(--xq-teal);
  cursor: pointer;
}
</style>
