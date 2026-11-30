<template>
  <div class="route-progress-track" :class="{ visible }" aria-hidden="true">
    <div class="route-progress-fill" :style="{ width: `${progress}%` }" />
  </div>
</template>

<script setup>
import { onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';

const router = useRouter();
const visible = ref(false);
const progress = ref(0);

let trickleTimer = null;
let hideTimer = null;

function start() {
  window.clearTimeout(hideTimer);
  window.clearInterval(trickleTimer);
  visible.value = true;
  progress.value = 18;
  trickleTimer = window.setInterval(() => {
    if (progress.value < 86) {
      progress.value += (90 - progress.value) * 0.24;
    }
  }, 90);
}

function finish() {
  window.clearInterval(trickleTimer);
  progress.value = 100;
  hideTimer = window.setTimeout(() => {
    visible.value = false;
    progress.value = 0;
  }, 240);
}

const removeBefore = router.beforeEach((to, from) => {
  if (to.path !== from.path) {
    start();
  }
});
const removeAfter = router.afterEach(() => {
  finish();
});
const removeError = router.onError(() => {
  finish();
});

onUnmounted(() => {
  removeBefore();
  removeAfter();
  removeError();
  window.clearInterval(trickleTimer);
  window.clearTimeout(hideTimer);
});
</script>

<style scoped>
.route-progress-track {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  height: 2.5px;
  z-index: 10000;
  pointer-events: none;
  opacity: 0;
  transition: opacity 0.22s ease;
}

.route-progress-track.visible {
  opacity: 1;
}

.route-progress-fill {
  height: 100%;
  background: linear-gradient(90deg, #3a9486 0%, #5ec4b3 55%, #e6a637 100%);
  box-shadow: 0 0 10px rgba(58, 148, 134, 0.55);
  transition: width 0.2s cubic-bezier(0.22, 1, 0.36, 1);
}
</style>
