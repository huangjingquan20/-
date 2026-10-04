<template>
  <main class="login-page">
    <section class="login-card">
      <div class="login-brand">
        <img src="/logo.jpg" alt="心晴助手 Logo" /><strong>心晴</strong>
      </div>
      <div class="login-heading">
        <h1>欢迎回来</h1>
        <p>登录后，继续你的心理陪伴之旅</p>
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
          class="login-button"
          size="large"
          type="primary"
          native-type="submit"
          :loading="loading"
          >登录
        </el-button>
      </el-form>
      <div class="back">
        没有账号？ <router-link to="/register">立即注册</router-link>
      </div>
      <p class="demo-tip">
        <span>演示账号：user/123456</span>
        <span>管理员：admin/admin123</span>
      </p>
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
          : '/';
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
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 24px;
  background:
    radial-gradient(circle at 20% 20%, #eef2ff, transparent 34%),
    linear-gradient(135deg, #f8fafc, #f5f3ff);
}

.login-card {
  width: min(100%, 410px);
  padding: 42px 40px 32px;
  border: 1px solid #e8edf5;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 24px 70px rgba(79, 70, 229, 0.12);
}

.login-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 36px;
  color: #1e293b;
  font-size: 19px;
}

.login-brand img {
  width: 40px;
  height: 40px;
  border-radius: 13px;
  object-fit: cover;
}

.login-heading h1 {
  margin: 0 0 8px;
  color: #1e293b;
  font-size: 27px;
}

.login-heading p {
  margin: 0 0 28px;
  color: #94a3b8;
  font-size: 13px;
}

.login-card :deep(.el-form-item) {
  margin-bottom: 16px;
}

.login-button {
  width: 100%;
  margin-top: 18px;
  border-radius: 9px;
}

.back {
  margin-top: 22px;
  color: #a1aab8;
  text-align: center;
  font-size: 12px;
}

.back a {
  color: #4f46e5;
  text-decoration: none;
}

.demo-tip {
  margin: 22px 0 0;
  color: #a1aab8;
  text-align: center;
  font-size: 10px;
  line-height: 1.7;
}

.demo-tip span:first-child {
  margin-right: 16px;
}
@media (max-width: 480px) {
  .login-card {
    padding: 32px 24px 26px;
  }
}
</style>
