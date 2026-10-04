<template>
  <el-aside width="248px" class="sidebar-fixed">
    <div class="brand">
      <div class="brand-mark"><img src="/logo.jpg" alt="心晴助手 Logo" /></div>
      <div class="brand-copy">
        <strong>心理健康AI助手</strong>
        <span>管理后台</span>
      </div>
    </div>
    <el-menu
      router
      active-text-color="#2f80c9"
      background-color="transparent"
      class="side-menu"
      default-active="/back/analysis"
      text-color="#64748b"
    >
      <el-menu-item index="/back/analysis">
        <el-icon><data-analysis /></el-icon>
        <span>数据分析</span>
      </el-menu-item>
      <el-menu-item index="/back/articles">
        <el-icon><document /></el-icon>
        <span>知识文章</span>
      </el-menu-item>
      <el-menu-item index="/back/consultations">
        <el-icon><chat-dot-square /></el-icon>
        <span>咨询记录</span>
      </el-menu-item>
    </el-menu>
    <div class="sidebar-footer">
      <el-button text type="danger" class="logout-btn" @click="logout">
        <el-icon><switch-button /></el-icon>
        <span>退出登录</span>
      </el-button>
    </div>
  </el-aside>
</template>

<script setup>
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { DataAnalysis, Document, ChatDotSquare, SwitchButton } from '@element-plus/icons-vue';
import { logout as logoutRequest } from '../utils/api';

const router = useRouter();
async function logout() {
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
.sidebar-fixed {
  position: fixed;
  left: 0;
  top: 0;
  height: 100vh;
  z-index: 100;
  box-sizing: border-box;
  padding: 0 12px;
  background: #fff;
  border-right: 1px solid #dce3e8;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 96px;
  padding: 0 10px;
  border-bottom: 1px solid #e3e8ec;
}
.brand-mark {
  display: grid;
  width: 48px;
  height: 48px;
  place-items: center;
  border-radius: 50%;
  color: #2584bd;
  background: #e8f5fc;
  border: 3px solid #2584bd;
  font-size: 27px;
  line-height: 1;
}
.brand-mark img {
  width: 100%;
  height: 100%;
  border-radius: 12px;
  object-fit: cover;
}
.brand-mark span {
  transform: rotate(45deg);
}
.brand-copy {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 5px;
}
.brand-copy strong {
  color: #18232d;
  font-size: 19px;
  white-space: nowrap;
}
.brand-copy span {
  color: #7c8790;
  font-size: 14px;
  white-space: nowrap;
}
.side-menu {
  border-right: 0;
}
.sidebar-footer {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: 16px 12px;
  border-top: 1px solid #e3e8ec;
}
.logout-btn {
  width: 100%;
  justify-content: flex-start;
  font-size: 14px;
  gap: 8px;
}
.side-menu :deep(.el-menu-item) {
  height: 56px;
  margin: 6px 0;
  border-radius: 4px;
  font-size: 16px;
}
.side-menu :deep(.el-menu-item.is-active) {
  color: #2f80c9 !important;
  background: #eaf5fc;
  font-weight: 600;
}
.side-menu :deep(.el-icon) {
  margin-right: 12px;
  font-size: 21px;
}
@media (max-width: 800px) {
  .sidebar-fixed {
    width: 76px !important;
    padding: 22px 10px;
  }
  .brand {
    justify-content: center;
    padding: 0 0 28px;
  }
  .brand-copy {
    display: none;
  }
  .side-menu :deep(.el-menu-item) {
    justify-content: center;
    padding: 0 !important;
  }
  .side-menu :deep(.el-menu-item span) {
    display: none;
  }
}
</style>
