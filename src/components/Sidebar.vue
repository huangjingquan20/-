<template>
  <aside class="admin-sidebar">
    <div class="brand">
      <img src="/logo.jpg" alt="心晴助手" />
      <div class="brand-copy">
        <div class="brand-title-row">
          <strong>心晴助手</strong>
          <span class="console-tag">PRO</span>
        </div>
        <span>心理陪伴管理中台</span>
      </div>
    </div>

    <div class="nav-scroll">
      <div class="nav-section">
        <p class="nav-section-label">数据与安全</p>
        <router-link
          to="/back/analysis"
          class="nav-item"
          :class="{ active: route.path === '/back/analysis' }"
        >
          <el-icon class="nav-icon"><data-analysis /></el-icon>
          <span class="nav-label">数据概览</span>
        </router-link>

        <router-link
          to="/back/alerts"
          class="nav-item"
          :class="{ active: route.path === '/back/alerts' }"
        >
          <el-icon class="nav-icon"><bell /></el-icon>
          <span class="nav-label">情绪与危机预警</span>
          <span v-if="pendingAlertsCount > 0" class="alert-badge">{{
            pendingAlertsCount > 99 ? '99+' : pendingAlertsCount
          }}</span>
        </router-link>
      </div>

      <div class="nav-section">
        <p class="nav-section-label">内容与运营</p>
        <router-link
          to="/back/articles"
          class="nav-item"
          :class="{ active: route.path === '/back/articles' }"
        >
          <el-icon class="nav-icon"><document /></el-icon>
          <span class="nav-label">知识管理</span>
        </router-link>

        <router-link
          to="/back/consultations"
          class="nav-item"
          :class="{ active: route.path === '/back/consultations' }"
        >
          <el-icon class="nav-icon"><chat-dot-square /></el-icon>
          <span class="nav-label">咨询记录</span>
        </router-link>

        <router-link
          to="/back/users"
          class="nav-item"
          :class="{ active: route.path === '/back/users' }"
        >
          <el-icon class="nav-icon"><user /></el-icon>
          <span class="nav-label">用户管理</span>
        </router-link>
      </div>

      <div class="nav-section">
        <p class="nav-section-label">系统运维</p>
        <router-link
          to="/back/system"
          class="nav-item"
          :class="{ active: route.path === '/back/system' }"
        >
          <el-icon class="nav-icon"><monitor /></el-icon>
          <span class="nav-label">系统与缓存监控</span>
        </router-link>
      </div>
    </div>

    <router-link to="/back/system" class="sidebar-status">
      <span class="status-dot" />
      <div class="status-copy">
        <strong>服务运行正常</strong>
        <small>Redis · AI · MySQL 巡检</small>
      </div>
    </router-link>
  </aside>
</template>

<script setup>
import { useRoute } from 'vue-router';
import { Bell, ChatDotSquare, DataAnalysis, Document, Monitor, User } from '@element-plus/icons-vue';
import { pendingAlertsCount } from '../utils/adminState';

const route = useRoute();
</script>

<style scoped>
.admin-sidebar {
  position: fixed;
  top: 0;
  left: 0;
  bottom: 0;
  width: 232px;
  z-index: 100;
  display: flex;
  flex-direction: column;
  padding: 18px 14px 16px;
  background: #fff;
  border-right: 1px solid #e7efed;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 4px 8px 18px;
  margin-bottom: 12px;
  border-bottom: 1px solid #eff4f2;
}
.brand img {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  object-fit: cover;
  flex-shrink: 0;
  box-shadow: 0 4px 12px rgba(42, 118, 108, 0.16);
}
.brand-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.brand-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
}
.brand-copy strong {
  color: #182b32;
  font-size: 15.5px;
  font-weight: 700;
}
.console-tag {
  padding: 1px 6px;
  border-radius: 5px;
  background: linear-gradient(135deg, #e5f5f2, #fef5e2);
  color: #257065;
  font-size: 9.5px;
  font-weight: 700;
  letter-spacing: 0.5px;
}
.brand-copy > span {
  color: #889ea4;
  font-size: 11px;
  margin-top: 2px;
}

.nav-scroll {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.nav-section {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.nav-section-label {
  margin: 0 10px 6px;
  font-size: 11px;
  font-weight: 600;
  color: #9bb0b5;
  letter-spacing: 0.6px;
}
.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 40px;
  padding: 0 11px;
  border-radius: 10px;
  color: #546c73;
  text-decoration: none;
  font-size: 13.5px;
  font-weight: 500;
  transition: all 0.16s ease;
}
.nav-item:hover {
  background: #f3f8f7;
  color: #1a2d34;
}
.nav-item.active {
  background: linear-gradient(135deg, #eaf6f3 0%, #f2faf8 100%);
  color: #206d62;
  font-weight: 600;
  box-shadow: inset 0 0 0 1px rgba(58, 148, 134, 0.14);
}
.nav-icon {
  font-size: 16.5px;
  flex-shrink: 0;
}
.alert-badge {
  margin-left: auto;
  min-width: 20px;
  height: 19px;
  padding: 0 6px;
  border-radius: 999px;
  background: linear-gradient(135deg, #ef4444, #f97316);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  display: grid;
  place-items: center;
}

.sidebar-status {
  margin-top: auto;
  padding: 11px 12px;
  border-radius: 12px;
  background: linear-gradient(135deg, #f4faf8 0%, #fafcfb 100%);
  border: 1px solid #e7f0ee;
  display: flex;
  align-items: center;
  gap: 10px;
  text-decoration: none;
  transition: border-color 0.16s, background 0.16s;
}
.sidebar-status:hover {
  border-color: #bfe0d8;
  background: #edf7f5;
}
.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.16);
  flex-shrink: 0;
}
.status-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.status-copy strong {
  font-size: 12px;
  color: #1f333a;
}
.status-copy small {
  font-size: 10.5px;
  color: #889ea4;
}

@media (max-width: 860px) {
  .admin-sidebar {
    width: 68px;
    padding: 16px 10px;
    align-items: center;
  }
  .brand {
    padding: 0 0 14px;
    justify-content: center;
  }
  .brand-copy,
  .nav-section-label,
  .nav-label,
  .alert-badge,
  .status-copy {
    display: none;
  }
  .nav-item {
    justify-content: center;
    padding: 0;
    width: 44px;
  }
  .sidebar-status {
    justify-content: center;
    padding: 10px;
  }
}
</style>
