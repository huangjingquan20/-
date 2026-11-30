<template>
  <div class="home-page" @pointermove="onHeroPointerMove" @pointerleave="resetHeroParallax">
    <!-- 全屏铺满背景轮播 + 微距景深视差 -->
    <div class="hero-backdrop" :style="parallaxStyle" aria-hidden="true">
      <div
        v-for="(image, index) in bannerImages"
        :key="image"
        class="hero-slide"
        :class="{ active: activeBanner === index }"
        :style="{ backgroundImage: `url(${image})` }"
      />
      <div class="hero-shade" />
    </div>

    <!-- 极淡半透明晨光浮尘粒子层（不遮挡画面，不拦截点击） -->
    <canvas ref="dustCanvasRef" class="sun-dust-canvas" aria-hidden="true" />

    <!-- 极简悬浮顶栏 -->
    <header class="public-header">
      <router-link to="/" class="brand" @click="handleLogoSecretTap">
        <img src="/logo.jpg" alt="心晴助手 Logo" />
        <strong>心晴助手</strong>
      </router-link>
      <nav>
        <router-link to="/">首页</router-link>
        <router-link to="/knowledge">知识库</router-link>
        <a v-if="auth" href="#" @click.prevent="openChat">AI 咨询</a>
        <router-link v-if="auth" to="/mood">情绪手账</router-link>
        <template v-if="auth">
          <button class="logout" type="button" @click="logout">退出登录</button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link class="register" to="/register">注册</router-link>
        </template>
      </nav>
    </header>

    <!-- 全屏主视觉 -->
    <main class="hero-content">
      <div class="hero-copy-block">
        <p class="eyebrow stagger-1">陪伴每一个需要被倾听的时刻</p>
        <h1 class="stagger-2">让心情被看见<br /><em>让生活更晴朗</em></h1>
        <p class="hero-desc stagger-3">
          这里有温柔的 AI 陪伴与可靠的心理健康知识，<br />愿每一次停驻与对话，都能带来一点平静。
        </p>
        <div class="hero-actions stagger-4">
          <button v-ripple class="btn-primary shimmer-btn" type="button" @click="openChat">
            <span>开始倾诉</span>
          </button>
          <button v-ripple class="btn-secondary" type="button" @click="$router.push('/knowledge')">
            浏览知识库
          </button>
        </div>
      </div>

      <!-- 右下角极简轮播流光进度指示器 -->
      <div class="hero-dots" aria-label="背景切换">
        <button
          v-for="(_, index) in bannerImages"
          :key="`${index}-${activeBanner === index ? bannerCycle : 0}`"
          type="button"
          :class="{ active: activeBanner === index }"
          :aria-label="`切换到第 ${index + 1} 张背景`"
          @click="selectBanner(index)"
        >
          <i v-if="activeBanner === index" class="dot-progress" />
        </button>
      </div>
    </main>

    <!-- 底部极简透光特性条 -->
    <footer class="features-bar">
      <div class="feature-item">
        <b>倾听与陪伴</b>
        <span>随时和 AI 说说你的心事</span>
      </div>
      <div class="feature-divider" />
      <div class="feature-item">
        <b>专业知识</b>
        <span>了解情绪与心理健康</span>
      </div>
      <div class="feature-divider" />
      <div class="feature-item">
        <b>安心私密</b>
        <span>你的对话值得被好好保护</span>
      </div>
    </footer>

    <StarlightEasterEgg :active="easterEggVisible" @close="easterEggVisible = false" />
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { clearAuth, getAuth, logout as logoutRequest } from '../utils/api';
import StarlightEasterEgg from '../components/StarlightEasterEgg.vue';

const router = useRouter();
const storedAuth = getAuth();
const auth = ref(storedAuth?.token ? storedAuth : null);
if (storedAuth && !storedAuth.token) {
  clearAuth();
}

const activeBanner = ref(0);
const bannerCycle = ref(0);
const bannerImages = ['/admin-slide-1.png', '/admin-slide-2.png', '/admin-slide-3.png'];
const easterEggVisible = ref(false);
const dustCanvasRef = ref(null);

const parallaxX = ref(0);
const parallaxY = ref(0);
const parallaxStyle = computed(() => ({
  '--px': `${parallaxX.value}px`,
  '--py': `${parallaxY.value}px`,
}));

let bannerTimer = null;
let logoTapCount = 0;
let logoTapTimer = null;
let dustRaf = 0;

function onHeroPointerMove(e) {
  if (e.pointerType === 'touch') return;
  const rx = e.clientX / window.innerWidth - 0.5;
  const ry = e.clientY / window.innerHeight - 0.5;
  parallaxX.value = Number((-rx * 16).toFixed(1));
  parallaxY.value = Number((-ry * 10).toFixed(1));
}

function resetHeroParallax() {
  parallaxX.value = 0;
  parallaxY.value = 0;
}

function startCarousel() {
  window.clearInterval(bannerTimer);
  bannerCycle.value += 1;
  bannerTimer = window.setInterval(() => {
    activeBanner.value = (activeBanner.value + 1) % bannerImages.length;
    bannerCycle.value += 1;
  }, 6000);
}

function selectBanner(index) {
  activeBanner.value = index;
  startCarousel();
}

/** 极淡晨光浮尘粒子（低不透明度柔和飘浮，绝不喧宾夺主）。 */
function initSunDust() {
  const canvas = dustCanvasRef.value;
  if (!canvas) return;
  if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    return;
  }
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  const resize = () => {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = window.innerWidth * dpr;
    canvas.height = window.innerHeight * dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  };
  resize();
  window.addEventListener('resize', resize);

  const count = 28;
  const motes = Array.from({ length: count }, () => ({
    x: Math.random() * window.innerWidth,
    y: Math.random() * window.innerHeight,
    r: 1.2 + Math.random() * 2.6,
    vy: -0.14 - Math.random() * 0.26,
    vx: (Math.random() - 0.5) * 0.18,
    phase: Math.random() * Math.PI * 2,
    warm: Math.random() > 0.42,
  }));

  const render = () => {
    const w = window.innerWidth;
    const h = window.innerHeight;
    ctx.clearRect(0, 0, w, h);

    for (const m of motes) {
      m.phase += 0.012;
      m.x += m.vx + Math.sin(m.phase) * 0.16;
      m.y += m.vy;
      if (m.y < -10) {
        m.y = h + 10;
        m.x = Math.random() * w;
      }
      if (m.x < -10) m.x = w + 10;
      if (m.x > w + 10) m.x = -10;

      const alpha = 0.22 + (Math.sin(m.phase * 1.4) + 1) * 0.16;
      const grad = ctx.createRadialGradient(m.x, m.y, 0, m.x, m.y, m.r * 3.4);
      if (m.warm) {
        grad.addColorStop(0, `rgba(255, 244, 214, ${alpha.toFixed(3)})`);
        grad.addColorStop(1, 'rgba(255, 244, 214, 0)');
      } else {
        grad.addColorStop(0, `rgba(210, 248, 240, ${alpha.toFixed(3)})`);
        grad.addColorStop(1, 'rgba(210, 248, 240, 0)');
      }
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.arc(m.x, m.y, m.r * 3.4, 0, Math.PI * 2);
      ctx.fill();
    }
    dustRaf = window.requestAnimationFrame(render);
  };
  dustRaf = window.requestAnimationFrame(render);

  return () => {
    window.cancelAnimationFrame(dustRaf);
    window.removeEventListener('resize', resize);
  };
}

let disposeDust = null;

function handleLogoSecretTap(event) {
  logoTapCount += 1;
  window.clearTimeout(logoTapTimer);
  if (logoTapCount >= 5) {
    event.preventDefault();
    logoTapCount = 0;
    easterEggVisible.value = true;
    return;
  }
  logoTapTimer = window.setTimeout(() => {
    logoTapCount = 0;
  }, 1500);
}

async function logout() {
  await logoutRequest();
  auth.value = null;
  router.replace('/');
}

function openChat() {
  if (!auth.value?.token) {
    router.push({ path: '/login', query: { redirect: '/chat' } });
    return;
  }
  router.push('/chat');
}

onMounted(() => {
  startCarousel();
  disposeDust = initSunDust();
});
onUnmounted(() => {
  window.clearInterval(bannerTimer);
  window.clearTimeout(logoTapTimer);
  disposeDust?.();
});
</script>

<style scoped>
.home-page {
  position: relative;
  width: 100%;
  height: 100vh;
  height: 100dvh;
  min-height: 620px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  color: #20343c;
  background: #e3f2ec;
}

/* 全屏满幅背景轮播 + 微距视差 */
.hero-backdrop {
  position: absolute;
  inset: -18px;
  z-index: 0;
  overflow: hidden;
  transform: translate3d(var(--px, 0px), var(--py, 0px), 0);
  transition: transform 0.65s cubic-bezier(0.22, 1, 0.36, 1);
  will-change: transform;
}

.sun-dust-canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  z-index: 1;
  pointer-events: none;
}

.hero-slide {
  position: absolute;
  inset: 0;
  opacity: 0;
  background-position: center center;
  background-size: cover;
  background-repeat: no-repeat;
  transform: scale(1.05);
  transition:
    opacity 1.3s ease,
    transform 7s ease-out;
}

.hero-slide.active {
  opacity: 1;
  transform: scale(1);
}

.hero-shade {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    95deg,
    rgba(247, 252, 250, 0.94) 0%,
    rgba(247, 252, 250, 0.8) 32%,
    rgba(247, 252, 250, 0.34) 60%,
    rgba(247, 252, 250, 0.06) 100%
  );
}

/* 顶栏 */
.public-header {
  position: relative;
  z-index: 3;
  height: 76px;
  padding: 0 max(6.5vw, 28px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.78), rgba(255, 255, 255, 0));
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #1f333a;
  text-decoration: none;
  font-size: 20px;
  letter-spacing: -0.2px;
}

.brand img {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  object-fit: cover;
  box-shadow: 0 4px 14px rgba(42, 118, 108, 0.16);
}

.public-header nav {
  display: flex;
  align-items: center;
  gap: 30px;
}

.public-header nav a {
  color: #3b535b;
  text-decoration: none;
  font-size: 14.5px;
  font-weight: 500;
  transition: color 0.2s;
}

.public-header nav a:hover,
.public-header nav a.router-link-active {
  color: #2b7f73;
}

.public-header .register {
  padding: 9px 22px;
  border-radius: 999px;
  color: #fff !important;
  background: #3a9486;
  box-shadow: 0 6px 18px rgba(58, 148, 134, 0.24);
  transition: background 0.2s, transform 0.15s;
}

.public-header .register:hover {
  background: #2f7d71;
  transform: translateY(-1px);
}

.logout {
  padding: 8px 18px;
  border: 1px solid rgba(58, 148, 134, 0.2);
  border-radius: 999px;
  color: #2e665f;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(8px);
  font-size: 13.5px;
  cursor: pointer;
  transition: background 0.2s;
}

.logout:hover {
  background: rgba(255, 255, 255, 0.95);
}

/* 中央主视觉内容 */
.hero-content {
  position: relative;
  z-index: 2;
  flex: 1;
  display: flex;
  align-items: center;
  padding: 0 max(6.5vw, 28px);
}

.hero-copy-block {
  max-width: 540px;
}

.stagger-1 {
  animation: xqRiseIn 0.58s cubic-bezier(0.22, 1, 0.36, 1) both;
}
.stagger-2 {
  animation: xqRiseIn 0.68s cubic-bezier(0.22, 1, 0.36, 1) 0.08s both;
}
.stagger-3 {
  animation: xqRiseIn 0.74s cubic-bezier(0.22, 1, 0.36, 1) 0.16s both;
}
.stagger-4 {
  animation: xqRiseIn 0.78s cubic-bezier(0.22, 1, 0.36, 1) 0.24s both;
}

.eyebrow {
  margin: 0;
  color: #3a9486;
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 2.2px;
}

.hero-copy-block h1 {
  margin: 18px 0 20px;
  color: #1f333b;
  font-size: clamp(44px, 5.2vw, 64px);
  font-weight: 700;
  line-height: 1.22;
  letter-spacing: -1px;
}

.hero-copy-block h1 em {
  color: #e4a635;
  font-style: normal;
}

.hero-desc {
  margin: 0;
  color: #5e777f;
  font-size: 16.5px;
  line-height: 1.85;
}

.hero-actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 34px;
}

.btn-primary,
.btn-secondary {
  height: 46px;
  padding: 0 28px;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-primary {
  position: relative;
  overflow: hidden;
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, #3f9f90 0%, #318276 100%);
  box-shadow: 0 10px 26px rgba(58, 148, 134, 0.28);
}

.shimmer-btn::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  width: 44%;
  background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.34), transparent);
  animation: xqBtnShimmer 4.6s ease-in-out infinite;
  pointer-events: none;
}

.btn-primary:hover {
  background: linear-gradient(135deg, #358f81 0%, #277065 100%);
  transform: translateY(-2px);
  box-shadow: 0 14px 30px rgba(58, 148, 134, 0.36);
}

.btn-secondary {
  border: 1px solid rgba(31, 51, 59, 0.14);
  color: #2f4750;
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(8px);
}

.btn-secondary:hover {
  background: #fff;
  border-color: rgba(58, 148, 134, 0.4);
  color: #28756a;
  transform: translateY(-1px);
}

/* 轮播指示条 */
.hero-dots {
  position: absolute;
  right: max(6.5vw, 28px);
  bottom: 24px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.hero-dots button {
  position: relative;
  overflow: hidden;
  width: 24px;
  height: 4px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  transition: all 0.3s ease;
}

.hero-dots button.active {
  width: 44px;
  background: rgba(255, 255, 255, 0.35);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.14);
}

.dot-progress {
  position: absolute;
  inset: 0 auto 0 0;
  display: block;
  width: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #fff 0%, #fef3c7 100%);
  transform-origin: left center;
  animation: xqDotFill 6s linear forwards;
}

@keyframes xqDotFill {
  from {
    transform: scaleX(0);
  }
  to {
    transform: scaleX(1);
  }
}

/* 底部极简特性栏 */
.features-bar {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 56px;
  padding: 22px max(6.5vw, 28px);
  background: linear-gradient(0deg, rgba(255, 255, 255, 0.86) 0%, rgba(255, 255, 255, 0.42) 100%);
  backdrop-filter: blur(12px);
  border-top: 1px solid rgba(255, 255, 255, 0.6);
}

.feature-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.feature-item b {
  color: #20343c;
  font-size: 14.5px;
  font-weight: 600;
}

.feature-item span {
  color: #667e85;
  font-size: 12.5px;
}

.feature-divider {
  width: 1px;
  height: 28px;
  background: rgba(32, 52, 60, 0.12);
}

@media (max-width: 760px) {
  .public-header {
    padding: 0 18px;
  }
  .public-header nav {
    gap: 14px;
    font-size: 13px;
  }
  .hero-content {
    padding: 0 22px;
  }
  .hero-shade {
    background: linear-gradient(180deg, rgba(247, 252, 250, 0.92), rgba(247, 252, 250, 0.65));
  }
  .features-bar {
    gap: 18px;
    flex-wrap: wrap;
    justify-content: flex-start;
    padding: 16px 22px;
  }
  .feature-divider {
    display: none;
  }
}
</style>
