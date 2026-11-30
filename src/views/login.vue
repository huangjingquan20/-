<template>
  <main class="login-page">
    <div class="aurora-bg" aria-hidden="true">
      <span class="orb o1" />
      <span class="orb o2" />
    </div>

    <section class="login-card">
      <router-link to="/" class="login-brand">
        <img src="/logo.jpg" alt="心晴助手 Logo" />
        <div>
          <strong>心晴助手</strong>
          <small>Healing Sanctuary</small>
        </div>
      </router-link>

      <div class="login-heading">
        <h1>欢迎回到心晴</h1>
        <p>登录之后，继续你的温柔心理陪伴与情绪手账之旅</p>
      </div>

      <el-form @submit.prevent="login">
        <el-form-item>
          <el-input
            v-model="username"
            size="large"
            placeholder="账号"
            :prefix-icon="User"
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="password"
            size="large"
            type="password"
            show-password
            placeholder="密码"
            :prefix-icon="Lock"
            autocomplete="current-password"
            @keyup.enter="login"
          />
        </el-form-item>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-button
          v-ripple
          class="login-button"
          size="large"
          type="primary"
          native-type="submit"
          :loading="loading"
        >
          进入心灵空间
        </el-button>
      </el-form>

      <div class="quick-demo">
        <span>一键填充体验账号：</span>
        <div class="demo-pills">
          <button type="button" @click="fillDemo('user', '123456')">🌿 普通用户 (user)</button>
          <button type="button" @click="fillDemo('admin', 'admin123')">🛡️ 管理员 (admin)</button>
        </div>
      </div>

      <div class="back">
        还没有账号？ <router-link to="/register">立即注册</router-link>
      </div>
    </section>
  </main>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { Lock, User } from '@element-plus/icons-vue';
import { request, saveAuth } from '../utils/api';

const router = useRouter();
const username = ref('');
const password = ref('');
const error = ref('');
const loading = ref(false);

function fillDemo(u, p) {
  username.value = u;
  password.value = p;
  error.value = '';
}

async function login() {
  error.value = '';
  if (!username.value.trim() || !password.value) {
    error.value = '请输入账号和密码';
    return;
  }
  loading.value = true;
  try {
    const data = await request('/user/login', {
      method: 'POST',
      body: JSON.stringify({ username: username.value.trim(), password: password.value }),
    });
    const role = String(data.role || data.userRole || '').toLowerCase();
    if (!data.token || !['admin', 'user'].includes(role)) {
      throw new Error('登录响应缺少有效的 token 或角色');
    }
    saveAuth({
      username: data.username || username.value.trim(),
      userId: data.userId || data.id,
      role,
      token: data.token || data.accessToken,
    });
    const redirect =
      typeof router.currentRoute.value.query.redirect === 'string'
        ? router.currentRoute.value.query.redirect
        : role === 'admin'
          ? '/back/analysis'
          : '/chat';
    router.replace(redirect);
  } catch (exception) {
    error.value = exception.message;
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 24px;
  overflow: hidden;
  background: linear-gradient(145deg, #ecf8f5 0%, #f8fbfa 52%, #fef6e4 100%);
}
.aurora-bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  opacity: 0.65;
  animation: xqAuraDrift 16s ease-in-out infinite;
}
.o1 {
  width: 420px;
  height: 420px;
  top: -120px;
  left: -80px;
  background: #b7eae0;
}
.o2 {
  width: 380px;
  height: 380px;
  right: -90px;
  bottom: -100px;
  background: #fde3b4;
  animation-delay: -6s;
}

.login-card {
  position: relative;
  z-index: 2;
  width: min(100%, 428px);
  padding: 40px 38px 32px;
  border: 1px solid rgba(58, 148, 134, 0.16);
  border-radius: 26px;
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(22px);
  box-shadow: var(--xq-shadow-lg);
  animation: xqRiseIn 0.5s ease;
}

.login-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 28px;
  color: var(--xq-ink);
  text-decoration: none;
}
.login-brand img {
  width: 42px;
  height: 42px;
  border-radius: 13px;
  object-fit: cover;
  box-shadow: 0 6px 16px rgba(42, 122, 112, 0.22);
}
.login-brand strong {
  display: block;
  font-size: 18px;
}
.login-brand small {
  font-size: 10px;
  color: var(--xq-muted);
}

.login-heading h1 {
  margin: 0 0 8px;
  color: var(--xq-ink);
  font-size: 26px;
}
.login-heading p {
  margin: 0 0 24px;
  color: var(--xq-ink-soft);
  font-size: 13px;
}

.login-card :deep(.el-form-item) {
  margin-bottom: 16px;
}
.login-button {
  width: 100%;
  margin-top: 14px;
  height: 44px;
  border-radius: 12px;
  font-weight: 600;
  background: linear-gradient(135deg, #43a192, #2b7b70);
  border: 0;
}

.quick-demo {
  margin-top: 20px;
  padding: 12px 14px;
  border-radius: 14px;
  background: var(--xq-teal-tint);
  text-align: center;
}
.quick-demo > span {
  display: block;
  font-size: 11.5px;
  color: var(--xq-muted);
  margin-bottom: 8px;
}
.demo-pills {
  display: flex;
  justify-content: center;
  gap: 8px;
}
.demo-pills button {
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid rgba(58, 148, 134, 0.22);
  background: #fff;
  color: var(--xq-teal-deep);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.demo-pills button:hover {
  background: var(--xq-teal-soft);
  border-color: var(--xq-teal);
}

.back {
  margin-top: 20px;
  color: var(--xq-muted);
  text-align: center;
  font-size: 12.5px;
}
.back a {
  color: var(--xq-teal-deep);
  font-weight: 600;
  text-decoration: none;
}
</style>
