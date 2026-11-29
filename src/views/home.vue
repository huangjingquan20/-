<template>
  <div class="home-page">
    <!-- 全屏铺满背景轮播 -->
    <div class="hero-backdrop" aria-hidden="true">
      <div
        v-for="(image, index) in bannerImages"
        :key="image"
        class="hero-slide"
        :class="{ active: activeBanner === index }"
        :style="{ backgroundImage: `url(${image})` }"
      />
      <div class="hero-shade" />
    </div>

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
        <p class="eyebrow">陪伴每一个需要被倾听的时刻</p>
        <h1>让心情被看见<br /><em>让生活更晴朗</em></h1>
        <p class="hero-desc">
          这里有温柔的 AI 陪伴与可靠的心理健康知识，<br />愿每一次停驻与对话，都能带来一点平静。
        </p>
        <div class="hero-actions">
          <button class="btn-primary" type="button" @click="openChat">开始倾诉</button>
          <button class="btn-secondary" type="button" @click="$router.push('/knowledge')">
            浏览知识库
          </button>
        </div>
      </div>

      <!-- 右下角极简轮播指示器 -->
      <div class="hero-dots" aria-label="背景切换">
        <button
          v-for="(_, index) in bannerImages"
          :key="index"
          type="button"
          :class="{ active: activeBanner === index }"
          :aria-label="`切换到第 ${index + 1} 张背景`"
          @click="selectBanner(index)"
        />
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
import { onMounted, onUnmounted, ref } from 'vue';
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
const bannerImages = ['/admin-slide-1.png', '/admin-slide-2.png', '/admin-slide-3.png'];
const easterEggVisible = ref(false);

let bannerTimer = null;
let logoTapCount = 0;
let logoTapTimer = null;

function startCarousel() {
  window.clearInterval(bannerTimer);
  bannerTimer = window.setInterval(() => {
    activeBanner.value = (activeBanner.value + 1) % bannerImages.length;
  }, 6000);
}

function selectBanner(index) {
  activeBanner.value = index;
  startCarousel();
}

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

onMounted(startCarousel);
onUnmounted(() => {
  window.clearInterval(bannerTimer);
  window.clearTimeout(logoTapTimer);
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

/* 全屏满幅背景轮播 */
.hero-backdrop {
  position: absolute;
  inset: 0;
  z-index: 0;
  overflow: hidden;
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
  animation: xqRiseIn 0.7s ease;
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
  border: 0;
  color: #fff;
  background: #3a9486;
  box-shadow: 0 10px 26px rgba(58, 148, 134, 0.28);
}

.btn-primary:hover {
  background: #2f7e72;
  transform: translateY(-1px);
  box-shadow: 0 14px 30px rgba(58, 148, 134, 0.34);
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
  width: 24px;
  height: 4px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.55);
  cursor: pointer;
  transition: all 0.3s ease;
}

.hero-dots button.active {
  width: 36px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.14);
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
