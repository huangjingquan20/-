<template>
  <main class="register-page">
    <div class="aurora-bg" aria-hidden="true">
      <span class="orb o1" />
      <span class="orb o2" />
    </div>

    <section class="register-card">
      <router-link to="/" class="login-brand">
        <img src="/logo.jpg" alt="心晴助手 Logo" />
        <div>
          <strong>心晴助手</strong>
          <small>Healing Sanctuary</small>
        </div>
      </router-link>

      <div class="login-heading">
        <h1>开启你的心晴档案</h1>
        <p>注册后即可拥有私密 AI 陪伴对话与 14 天情绪手账</p>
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
        <div class="two-col">
          <el-form-item label="昵称">
            <el-input v-model="form.nickname" size="large" placeholder="可选" autocomplete="nickname" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" size="large" placeholder="可选" autocomplete="tel" />
          </el-form-item>
        </div>
        <el-form-item label="密码" required>
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="8~64 位，须同时包含字母和数字"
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
        <el-button
          v-ripple
          class="register-button"
          size="large"
          type="primary"
          native-type="submit"
          :loading="loading"
        >
          立即注册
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
  const phone = form.phone.trim();
  if (phone && !/^1[3-9]\d{9}$/.test(phone)) {
    error.value = '请输入正确的 11 位手机号';
    return;
  }
  if (!/^(?=.*[A-Za-z])(?=.*\d).{8,64}$/.test(form.password)) {
    error.value = '密码需为 8~64 位，且同时包含字母和数字';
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
  opacity: 0.6;
  animation: xqAuraDrift 16s ease-in-out infinite;
}
.o1 {
  width: 420px;
  height: 420px;
  top: -120px;
  right: -80px;
  background: #b7eae0;
}
.o2 {
  width: 360px;
  height: 360px;
  left: -80px;
  bottom: -100px;
  background: #fde3b4;
}

.register-card {
  position: relative;
  z-index: 2;
  width: min(100%, 450px);
  padding: 36px 36px 28px;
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
  margin-bottom: 20px;
  color: var(--xq-ink);
  text-decoration: none;
}
.login-brand img {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  object-fit: cover;
}
.login-brand strong {
  display: block;
  font-size: 17px;
}
.login-brand small {
  font-size: 10px;
  color: var(--xq-muted);
}

.login-heading h1 {
  margin: 0 0 6px;
  color: var(--xq-ink);
  font-size: 24px;
}
.login-heading p {
  margin: 0 0 20px;
  color: var(--xq-ink-soft);
  font-size: 13px;
}
.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.register-card :deep(.el-form-item) {
  margin-bottom: 14px;
}
.register-button {
  width: 100%;
  margin-top: 12px;
  height: 44px;
  border-radius: 12px;
  font-weight: 600;
  background: linear-gradient(135deg, #43a192, #2b7b70);
  border: 0;
}
.back {
  margin-top: 18px;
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
