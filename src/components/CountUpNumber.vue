<template>
  <span class="xq-countup">{{ formatted }}</span>
</template>

<script setup>
import { computed, onUnmounted, ref, watch } from 'vue';

const props = defineProps({
  value: { type: [Number, String], default: null },
  decimals: { type: Number, default: 0 },
  duration: { type: Number, default: 680 },
  locale: { type: Boolean, default: true },
  placeholder: { type: String, default: '--' },
});

const displayValue = ref(null);
let rafId = 0;

function animateTo(target) {
  if (rafId) window.cancelAnimationFrame(rafId);
  const num = Number(target);
  if (target === null || target === undefined || Number.isNaN(num)) {
    displayValue.value = null;
    return;
  }

  const reduced =
    typeof window !== 'undefined' &&
    window.matchMedia &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduced) {
    displayValue.value = num;
    return;
  }

  const from = displayValue.value === null ? 0 : displayValue.value;
  if (Math.abs(num - from) < 0.0001) {
    displayValue.value = num;
    return;
  }

  const start = performance.now();
  const duration = Math.max(200, props.duration);

  const step = (now) => {
    const progress = Math.min(1, (now - start) / duration);
    // easeOutExpo：起手利落、收尾柔和
    const eased = progress === 1 ? 1 : 1 - Math.pow(2, -10 * progress);
    displayValue.value = from + (num - from) * eased;
    if (progress < 1) {
      rafId = window.requestAnimationFrame(step);
    } else {
      displayValue.value = num;
      rafId = 0;
    }
  };
  rafId = window.requestAnimationFrame(step);
}

watch(
  () => props.value,
  (val) => animateTo(val),
  { immediate: true }
);

const formatted = computed(() => {
  if (displayValue.value === null) return props.placeholder;
  if (props.decimals > 0) {
    return displayValue.value.toFixed(props.decimals);
  }
  const rounded = Math.round(displayValue.value);
  return props.locale ? rounded.toLocaleString('zh-CN') : String(rounded);
});

onUnmounted(() => {
  if (rafId) window.cancelAnimationFrame(rafId);
});
</script>

<style scoped>
.xq-countup {
  font-variant-numeric: tabular-nums;
}
</style>
