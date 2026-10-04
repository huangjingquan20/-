<template>
  <el-header class="topbar">
    <div class="navbar">
      <div class="navbar-left">
        <span class="navbar-title">{{ pageTitle }}</span>
      </div>
      <el-dropdown trigger="click" @command="handleCommand">
        <span class="navbar-user">
          <span class="admin-avatar">{{ avatarText }}</span>
          <span class="admin-name">{{ userName }}</span>
          <span class="chevron">⌄</span>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="logout" :icon="SwitchButton">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </el-header>
</template>

<script setup>
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { SwitchButton } from '@element-plus/icons-vue';
import { getAuth, logout as logoutRequest } from '../utils/api';

const route = useRoute();
const router = useRouter();
const titles = {
  analysis: '数据分析',
  articles: '知识文章',
  consultations: '咨询记录',
};
const pageTitle = computed(() => titles[route.name] || '数据分析');
const userName = computed(() => getAuth()?.username || '管理员');
const avatarText = computed(() => userName.value.slice(0, 1).toUpperCase());

async function handleCommand(command) {
  if (command !== 'logout') return;
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '退出登录', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  await logoutRequest();
  ElMessage.success('已退出登录');
  router.replace('/login');
}
</script>

<style scoped>
.topbar {
  height: 96px;
  padding: 0;
  background: #fff;
  border-bottom: 1px solid #dce3e8;
}
.navbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 100%;
  padding: 0 18px;
}
.navbar-left {
  display: flex;
  align-items: center;
  gap: 24px;
}
.navbar-title {
  font-size: 30px;
  font-weight: 700;
  color: #18232d;
}
.navbar-user {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #4b5560;
  cursor: pointer;
  outline: none;
}
.admin-avatar {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  border-radius: 50%;
  color: #38546c;
  background: #dcecf6;
  font-size: 22px;
  font-weight: 600;
}
.admin-name {
  font-size: 16px;
}
.chevron {
  color: #68737b;
  font-size: 18px;
}
@media (max-width: 800px) {
  .navbar {
    padding: 0 12px;
  }
  .admin-name {
    display: none;
  }
}
</style>
