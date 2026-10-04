<template>
  <main class="register-page">
    <section class="register-card">
      <div class="login-heading">
        <h1>创建您的账号</h1>
        <p>注册后开启你的心理陪伴之旅</p>
      </div>
      <el-form @submit.prevent="submit" label-position="top">
        <el-form-item label="用户名" required>
          <el-input
            v-model="form.username"
            size="large"
            placeholder="请输入用户名"
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item label="邮箱" required>
          <el-input v-model="form.email" size="large" placeholder="请输入邮箱" autocomplete="email" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" size="large" placeholder="请输入昵称（可选）" autocomplete="nickname" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" size="large" placeholder="请输入手机号（可选）" autocomplete="tel" />
        </el-form-item>
        <el-form-item label="密码" required>
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="请输入密码"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item label="确认密码" required>
          <el-input
            v-model="form.confirmPassword"
            size="large"
            type="password"
            show-password
            placeholder="请再次输入密码"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-button class="register-button" size="large" type="primary" native-type="submit" :loading="loading">
          注册
        </el-button>
      </el-form>
      <div class="back">
        已有账号？ <router-link to="/login">立即登录</router-link>
      </div>
    </section>
  </main>
</template>

<script setup>
import { reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { request } from '../utils/api';

const router = useRouter();
const loading = ref(false);
const error = ref('');

const form = reactive({
  username: '',
  email: '',
  nickname: '',
  phone: '',
  password: '',
  confirmPassword: '',
});

function validateEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

async function submit() {
  error.value = '';

  const username = form.username.trim();
  const email = form.email.trim();

  if (!username || !email || !form.password || !form.confirmPassword) {
    error.value = '请输入账号、邮箱和密码';
    return;
  }

  if (!validateEmail(email)) {
    error.value = '请输入正确的邮箱格式';
    return;
  }

  if (form.password.length < 6) {
    error.value = '密码长度不能少于 6 位';
    return;
  }

  if (form.password !== form.confirmPassword) {
    error.value = '两次输入的密码不一致';
    return;
  }

  loading.value = true;
  try {
    await request('/user/register', {
      method: 'POST',
      body: JSON.stringify({
        username,
        email,
        nickname: form.nickname.trim(),
        phone: form.phone.trim(),
        password: form.password,
        confirmPassword: form.confirmPassword,
      }),
    });
    ElMessage.success('注册成功，请登录');
    router.push('/login');
  } catch (err) {
    error.value = err.message;
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.register-page {
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 24px;
  background:
    radial-gradient(circle at 20% 20%, #eef2ff, transparent 34%),
    linear-gradient(135deg, #f8fafc, #f5f3ff);
}

.register-card {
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

.register-card :deep(.el-form-item) {
  margin-bottom: 16px;
}

.register-card :deep(.el-form-item__label) {
  font-size: 14px;
  color: #374151;
}

.register-card :deep(.el-input__wrapper) {
  border-radius: 8px;
  box-shadow: 0 0 0 1px #e5e7eb inset;
}

.register-card :deep(.el-input__inner) {
  font-size: 14px;
}

.register-card :deep(.el-input__inner::placeholder) {
  color: #a1aab8;
}

.register-button {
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

:deep(.el-alert) {
  margin-top: 8px;
  border-radius: 8px;
}

@media (max-width: 480px) {
  .register-card {
    padding: 32px 24px 26px;
  }
}
</style>
