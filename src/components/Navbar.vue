<template>
  <header class="admin-topbar">
    <div class="topbar-left">
      <span class="crumb-root">心晴控制台</span>
      <span class="crumb-sep">/</span>
      <strong class="crumb-current">{{ currentMeta.title }}</strong>
      <span class="crumb-desc">{{ currentMeta.desc }}</span>
    </div>

    <div class="topbar-right">
      <!-- Ctrl+K 快捷命令入口 -->
      <button class="cmd-trigger" type="button" @click="paletteVisible = true">
        <el-icon><search /></el-icon>
        <span>快捷跳转或操作…</span>
        <kbd>Ctrl K</kbd>
      </button>

      <!-- 危机预警铃铛 -->
      <button
        class="bell-btn"
        type="button"
        :class="{ 'has-alert': pendingAlertsCount > 0 }"
        title="查看情绪与危机预警"
        @click="router.push('/back/alerts')"
      >
        <el-icon><bell /></el-icon>
        <span v-if="pendingAlertsCount > 0" class="bell-count">{{
          pendingAlertsCount > 9 ? '9+' : pendingAlertsCount
        }}</span>
      </button>

      <!-- 管理员菜单 -->
      <el-dropdown trigger="click" @command="handleUserCommand">
        <button class="user-trigger" type="button">
          <span class="user-avatar">{{ avatarText }}</span>
          <div class="user-info">
            <strong>{{ userName }}</strong>
            <small>系统管理员</small>
          </div>
          <el-icon class="caret"><arrow-down /></el-icon>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="analysis">数据概览</el-dropdown-item>
            <el-dropdown-item command="alerts">危机预警中心</el-dropdown-item>
            <el-dropdown-item command="system">系统与缓存监控</el-dropdown-item>
            <el-dropdown-item command="logout" divided>
              <span style="color: #dc2626">退出登录</span>
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 快捷命令面板 -->
    <el-dialog
      v-model="paletteVisible"
      width="500px"
      :show-close="false"
      class="cmd-dialog"
      align-center
    >
      <div class="cmd-input-wrap">
        <el-icon><search /></el-icon>
        <input
          ref="cmdInputRef"
          v-model="cmdQuery"
          type="text"
          placeholder="输入页面或操作关键词，回车直达…"
          @keydown.enter.prevent="runFirstCommand"
        />
        <kbd>ESC</kbd>
      </div>
      <div class="cmd-list">
        <button
          v-for="item in filteredCommands"
          :key="item.id"
          type="button"
          class="cmd-item"
          @click="executeCommand(item)"
        >
          <span class="cmd-badge" :class="item.tone">{{ item.tag }}</span>
          <div class="cmd-copy">
            <strong>{{ item.title }}</strong>
            <small>{{ item.subtitle }}</small>
          </div>
          <span class="cmd-go">↵</span>
        </button>
        <p v-if="!filteredCommands.length" class="cmd-empty">没有找到匹配的快捷入口</p>
      </div>
    </el-dialog>
  </header>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ArrowDown, Bell, Search } from '@element-plus/icons-vue';
import { getAuth, logout as logoutRequest } from '../utils/api';
import { pendingAlertsCount, refreshPendingAlerts } from '../utils/adminState';

const route = useRoute();
const router = useRouter();

const PAGE_META = {
  analysis: { title: '数据概览', desc: '全站运营与情绪脉冲' },
  alerts: { title: '情绪与危机预警', desc: '高风险对话守护闭环' },
  articles: { title: '知识管理', desc: '科普文章与分类维护' },
  consultations: { title: '咨询记录', desc: '历史会话回溯与导出' },
  users: { title: '用户管理', desc: '账号画像与在线状态' },
  system: { title: '系统与缓存监控', desc: 'Redis 业务域、脱敏 Key 与依赖巡检' },
};

const currentMeta = computed(() => PAGE_META[route.name] || PAGE_META.analysis);
const userName = computed(() => getAuth()?.username || 'admin');
const avatarText = computed(() => userName.value.slice(0, 1).toUpperCase());

const paletteVisible = ref(false);
const cmdQuery = ref('');
const cmdInputRef = ref(null);

const COMMANDS = [
  { id: 'analysis', tag: '概览', tone: 'teal', title: '前往数据概览', subtitle: '查看 KPI、咨询趋势、情绪光谱与 24h 热力', path: '/back/analysis' },
  { id: 'alerts', tag: '安全', tone: 'rose', title: '情绪与危机预警中心', subtitle: '处理待跟进高风险对话或触发模拟测试', path: '/back/alerts' },
  { id: 'articles', tag: '内容', tone: 'amber', title: '知识文章列表', subtitle: '新增、编辑、发布或下线心理科普文章', path: '/back/articles' },
  { id: 'categories', tag: '分类', tone: 'sky', title: '知识分类管理', subtitle: '管理文章分类名称与展示排序', path: '/back/articles?tab=categories' },
  { id: 'consultations', tag: '会话', tone: 'teal', title: '咨询记录与导出', subtitle: '检索用户对话记录并导出 CSV', path: '/back/consultations' },
  { id: 'users', tag: '用户', tone: 'violet', title: '用户管理与画像', subtitle: '查看在线状态、强制下线与角色权限', path: '/back/users' },
  { id: 'system', tag: '运维', tone: 'sky', title: '系统与缓存监控', subtitle: '查看 Redis 内存水位、4 大业务域、脱敏 Key 与依赖健康', path: '/back/system' },
];

const filteredCommands = computed(() => {
  const q = cmdQuery.value.trim().toLowerCase();
  if (!q) return COMMANDS;
  return COMMANDS.filter((c) => `${c.title} ${c.subtitle} ${c.tag}`.toLowerCase().includes(q));
});

function executeCommand(item) {
  paletteVisible.value = false;
  cmdQuery.value = '';
  router.push(item.path);
}

function runFirstCommand() {
  if (filteredCommands.value.length) {
    executeCommand(filteredCommands.value[0]);
  }
}

function onKeydown(e) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault();
    paletteVisible.value = !paletteVisible.value;
  }
}

watch(paletteVisible, (open) => {
  if (open) {
    cmdQuery.value = '';
    nextTick(() => cmdInputRef.value?.focus());
  }
});

async function handleUserCommand(command) {
  if (command === 'analysis') {
    router.push('/back/analysis');
    return;
  }
  if (command === 'alerts') {
    router.push('/back/alerts');
    return;
  }
  if (command === 'system') {
    router.push('/back/system');
    return;
  }
  if (command === 'logout') {
    try {
      await ElMessageBox.confirm('确定要退出管理后台吗？', '退出登录', {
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
}

let pollTimer = null;
onMounted(() => {
  window.addEventListener('keydown', onKeydown);
  if (getAuth()?.token) {
    refreshPendingAlerts();
  }
  pollTimer = window.setInterval(() => {
    if (!getAuth()?.token) {
      window.clearInterval(pollTimer);
      pollTimer = null;
      return;
    }
    refreshPendingAlerts();
  }, 45000);
});
onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown);
  window.clearInterval(pollTimer);
});
</script>

<style scoped>
.admin-topbar {
  position: sticky;
  top: 0;
  z-index: 40;
  height: 62px;
  padding: 0 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(16px);
  border-bottom: 1px solid #e7efed;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.crumb-root {
  font-size: 13px;
  color: #8aa0a6;
}
.crumb-sep {
  color: #c5d4d8;
}
.crumb-current {
  font-size: 14.5px;
  color: #182b32;
  font-weight: 700;
}
.crumb-desc {
  margin-left: 6px;
  padding-left: 10px;
  border-left: 1px solid #e3ecea;
  font-size: 12.5px;
  color: #879da3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.cmd-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 0 10px 0 12px;
  border-radius: 10px;
  border: 1px solid #e2ece9;
  background: #f7faf9;
  color: #7c9298;
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.18s;
}
.cmd-trigger:hover {
  background: #fff;
  border-color: #b7d7d0;
  color: #294148;
}
.cmd-trigger kbd {
  margin-left: 12px;
  padding: 2px 6px;
  border-radius: 5px;
  background: #fff;
  border: 1px solid #dde7e4;
  font-family: inherit;
  font-size: 10.5px;
  color: #7e949a;
}

.bell-btn {
  position: relative;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  border: 1px solid #e5eeec;
  background: #fff;
  color: #546c73;
  display: grid;
  place-items: center;
  font-size: 16px;
  cursor: pointer;
  transition: all 0.18s;
}
.bell-btn:hover {
  border-color: #b8d8d1;
  color: #237065;
}
.bell-btn.has-alert {
  border-color: #fecaca;
  background: #fff5f5;
  color: #dc2626;
}
.bell-count {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: 999px;
  background: #ef4444;
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: grid;
  place-items: center;
  border: 2px solid #fff;
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 4px 8px 4px 5px;
  border: 1px solid transparent;
  border-radius: 11px;
  background: transparent;
  cursor: pointer;
  transition: background 0.16s, border-color 0.16s;
}
.user-trigger:hover {
  background: #f4f9f8;
  border-color: #e5eeec;
}
.user-avatar {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #3a9486, #276e64);
  color: #fff;
  font-size: 13px;
  font-weight: 700;
}
.user-info {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.2;
}
.user-info strong {
  font-size: 13px;
  color: #1c3138;
}
.user-info small {
  font-size: 10.5px;
  color: #889ea4;
}
.caret {
  font-size: 12px;
  color: #8aa0a6;
}

/* 快捷命令面板 */
.cmd-input-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px 14px;
  border-bottom: 1px solid #edf3f1;
  color: #7c9298;
}
.cmd-input-wrap input {
  flex: 1;
  border: 0;
  outline: 0;
  font-size: 14.5px;
  color: #1c3138;
}
.cmd-input-wrap kbd {
  padding: 2px 6px;
  border-radius: 5px;
  border: 1px solid #e2ebe8;
  font-size: 10.5px;
  color: #8aa0a6;
}
.cmd-list {
  padding-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.cmd-item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s;
}
.cmd-item:hover {
  background: #f2f8f6;
}
.cmd-badge {
  padding: 3px 8px;
  border-radius: 7px;
  font-size: 11px;
  font-weight: 600;
}
.cmd-badge.teal {
  background: #e6f5f2;
  color: #216f64;
}
.cmd-badge.rose {
  background: #fee2e2;
  color: #b91c1c;
}
.cmd-badge.amber {
  background: #fef3c7;
  color: #b45309;
}
.cmd-badge.sky {
  background: #e0f2fe;
  color: #0369a1;
}
.cmd-badge.violet {
  background: #ede9fe;
  color: #6d28d9;
}
.cmd-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.cmd-copy strong {
  font-size: 13.5px;
  color: #1c3138;
}
.cmd-copy small {
  font-size: 11.5px;
  color: #869ca2;
}
.cmd-go {
  margin-left: auto;
  color: #a4b7bc;
  font-size: 13px;
}
.cmd-empty {
  text-align: center;
  color: #8aa0a6;
  font-size: 13px;
  padding: 20px 0;
}

@media (max-width: 960px) {
  .crumb-desc,
  .cmd-trigger span,
  .cmd-trigger kbd {
    display: none;
  }
}
@media (max-width: 860px) {
  .admin-topbar {
    padding: 0 16px;
  }
  .user-info {
    display: none;
  }
}
</style>
