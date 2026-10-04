<script setup>
import { onMounted, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { clearAuth, getAuth, logout as logoutRequest } from '../utils/api';

const router = useRouter();
const storedAuth = getAuth();
const auth = ref(storedAuth?.token ? storedAuth : null);
if (storedAuth && !storedAuth.token) {
  clearAuth();
}
const activeBanner = ref(0);
const bannerImages = ['/admin-slide-1.png', '/admin-slide-2.png', '/admin-slide-3.png'];
let bannerTimer;
onMounted(() => {
  bannerTimer = window.setInterval(() => {
    activeBanner.value = (activeBanner.value + 1) % bannerImages.length;
  }, 4000);
});
onUnmounted(() => window.clearInterval(bannerTimer));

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
</script>
<template>
  <div class="public-page">
    <header class="public-header">
      <router-link to="/" class="brand"
        ><img src="/logo.jpg" alt="心晴助手 Logo" /><strong>心晴助手</strong></router-link
      >
      <nav>
        <router-link to="/">首页</router-link>
        <router-link to="/knowledge">知识库</router-link>
        <a v-if="auth" href="#" @click.prevent="openChat">AI 咨询</a>
        <template v-if="auth">
          <button class="logout" type="button" @click="logout">退出登录</button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link class="register" to="/register">注册</router-link>
        </template>
      </nav>
    </header>
    <main class="hero">
      <div>
        <p class="eyebrow">陪伴每一个需要被倾听的时刻</p>
        <h1>让心情被看见<br /><em>让生活更晴朗</em></h1>
        <p class="hero-copy">
          这里有温柔的 AI 陪伴和可靠的心理健康知识，愿每一次对话都能带来一点平静。
        </p>
        <div class="hero-actions">
          <el-button type="primary" size="large" @click="openChat">开始倾诉</el-button>
          <el-button size="large" @click="$router.push('/knowledge')">浏览知识库</el-button>
        </div>
      </div>
      <div class="hero-art">
        <div
          v-for="(image, index) in bannerImages"
          :key="image"
          class="hero-slide"
          :class="{ active: activeBanner === index }"
          :style="{ backgroundImage: `url(${image})` }"
        />
        <div class="hero-slide-shade" />
        <div class="hero-dots">
          <button
            v-for="(_, index) in bannerImages"
            :key="index"
            :class="{ active: activeBanner === index }"
            @click="activeBanner = index"
          />
        </div>
      </div>
    </main>
    <section class="features">
      <div><b>倾听与陪伴</b><span>随时和 AI 说说你的心事</span></div>
      <div><b>专业知识</b><span>了解情绪与心理健康</span></div>
      <div><b>安心私密</b><span>你的对话值得被好好保护</span></div>
    </section>
  </div>
</template>
<style scoped>
.public-page {
  position: relative;
  min-height: 100vh;
  color: #243746;
  background: #f8fcfb;
}

.public-header {
  position: absolute;
  z-index: 3;
  top: 0;
  right: 0;
  left: 0;
  height: 76px;
  padding: 0 max(7vw, 28px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.9), rgba(255, 255, 255, 0.2));
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #243746;
  text-decoration: none;
  font-size: 22px;
}

.brand img {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  object-fit: cover;
}

.public-header nav {
  display: flex;
  align-items: center;
  gap: 34px;
}

.public-header nav a {
  color: #40565c;
  text-decoration: none;
  text-shadow: 0 1px 8px rgba(255, 255, 255, 0.7);
}

.public-header nav a.router-link-active {
  color: #2e8277;
}

.public-header .register {
  padding: 10px 22px;
  border-radius: 6px;
  color: #fff;
  background: #4b9f91;
  text-shadow: none;
}

.logout {
  padding: 10px 18px;
  border: 0;
  border-radius: 6px;
  color: #40565c;
  background: rgba(255, 255, 255, 0.65);
  cursor: pointer;
  font: inherit;
}

.hero {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 100vh;
  margin: 0;
  padding: 110px max(8vw, 30px) 150px;
  overflow: hidden;
}

.hero > div:first-child {
  position: relative;
  z-index: 1;
  max-width: 550px;
}

.eyebrow {
  color: #4b9f91;
  letter-spacing: 2px;
}

.hero h1 {
  margin: 18px 0;
  color: #263a43;
  font-size: 62px;
  line-height: 1.25;
}

.hero h1 em {
  color: #e8ae38;
  font-style: normal;
}

.hero-copy {
  max-width: 460px;
  color: #789096;
  font-size: 18px;
  line-height: 1.8;
}

.hero-actions {
  display: flex;
  gap: 14px;
  margin-top: 30px;
}

.hero-actions :deep(.el-button) {
  padding: 13px 26px;
}

.hero-art {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #dff1eb;
}

.hero-slide {
  position: absolute;
  inset: 0;
  opacity: 0;
  background-position: center;
  background-size: cover;
  transition: opacity 0.7s ease;
}

.hero-slide.active {
  opacity: 1;
}

.hero-slide-shade {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    90deg,
    rgba(247, 252, 250, 0.96) 0%,
    rgba(247, 252, 250, 0.82) 27%,
    rgba(247, 252, 250, 0.38) 53%,
    rgba(247, 252, 250, 0.1) 100%
  );
}

.hero-dots {
  position: absolute;
  right: 8vw;
  bottom: 115px;
  display: flex;
  gap: 7px;
}

.hero-dots button {
  width: 22px;
  height: 4px;
  padding: 0;
  border: 0;
  border-radius: 4px;
  background: #fff9;
  cursor: pointer;
}

.hero-dots button.active {
  background: #fff;
}

.features {
  position: absolute;
  z-index: 2;
  right: 0;
  bottom: 0;
  left: 0;
  display: flex;
  justify-content: center;
  gap: 100px;
  padding: 28px max(30px, 8vw);
  background: linear-gradient(0deg, rgba(255, 255, 255, 0.9), rgba(255, 255, 255, 0.18));
}

.features div {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.features b {
  color: #263a43;
}

.features span {
  color: #667d82;
  font-size: 13px;
}

@media (max-width: 700px) {
  .public-header nav {
    gap: 12px;
  }

  .hero {
    min-height: 100vh;
    padding: 105px 22px 160px;
  }

  .hero h1 {
    font-size: 46px;
  }

  .hero-copy {
    font-size: 15px;
  }

  .hero-slide-shade {
    background: linear-gradient(90deg, rgba(247, 252, 250, 0.94), rgba(247, 252, 250, 0.62));
  }

  .hero-dots {
    right: 22px;
    bottom: 125px;
  }

  .features {
    gap: 20px;
    flex-wrap: wrap;
    justify-content: flex-start;
  }

  .features div {
    min-width: 140px;
  }
}
</style>
