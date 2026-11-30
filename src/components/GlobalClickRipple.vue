<template>
  <div class="global-click-layer" aria-hidden="true">
    <span
      v-for="ring in rings"
      :key="ring.id"
      class="click-ring"
      :style="{ left: `${ring.x}px`, top: `${ring.y}px` }"
    />
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue';

const rings = ref([]);
let nextId = 1;
const timers = new Map();

function onPointerDown(event) {
  if (event.button !== 0) return;
  if (
    window.matchMedia &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    return;
  }
  const id = nextId++;
  rings.value.push({ id, x: event.clientX, y: event.clientY });
  if (rings.value.length > 8) {
    const removed = rings.value.shift();
    if (removed && timers.has(removed.id)) {
      window.clearTimeout(timers.get(removed.id));
      timers.delete(removed.id);
    }
  }
  const t = window.setTimeout(() => {
    rings.value = rings.value.filter((item) => item.id !== id);
    timers.delete(id);
  }, 540);
  timers.set(id, t);
}

onMounted(() => {
  window.addEventListener('pointerdown', onPointerDown, { passive: true });
});

onUnmounted(() => {
  window.removeEventListener('pointerdown', onPointerDown);
  timers.forEach((t) => window.clearTimeout(t));
  timers.clear();
});
</script>

<style scoped>
.global-click-layer {
  position: fixed;
  inset: 0;
  pointer-events: none;
  z-index: 9999;
  overflow: hidden;
}

.click-ring {
  position: fixed;
  width: 14px;
  height: 14px;
  margin-left: -7px;
  margin-top: -7px;
  border-radius: 50%;
  border: 1.5px solid rgba(58, 148, 134, 0.52);
  background: radial-gradient(circle, rgba(58, 148, 134, 0.16) 0%, rgba(230, 166, 55, 0.06) 60%, transparent 100%);
  animation: xqClickHalo 0.52s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}

@keyframes xqClickHalo {
  0% {
    transform: scale(0.4);
    opacity: 0.9;
  }
  60% {
    opacity: 0.42;
  }
  100% {
    transform: scale(3.4);
    opacity: 0;
  }
}
</style>
