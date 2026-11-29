<template>
  <div class="users-page">
    <div class="page-head">
      <div>
        <h1>用户管理</h1>
        <p>查看注册用户活跃画像、实时在线会话，支持强制下线与权限角色维护</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadUsers">刷新列表</el-button>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card teal">
        <span>注册用户总数</span>
        <strong>{{ stats.totalCount }}</strong>
        <small>全部系统账号</small>
      </div>
      <div class="kpi-card mint">
        <span>当前在线账号</span>
        <strong>{{ stats.onlineCount }}</strong>
        <small>持有未过期有效 Token</small>
      </div>
      <div class="kpi-card violet">
        <span>管理员账号</span>
        <strong>{{ stats.adminCount }}</strong>
        <small>拥有后台控制台权限</small>
      </div>
    </div>

    <section class="table-card">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          clearable
          :prefix-icon="Search"
          placeholder="搜索用户名、昵称或邮箱…"
          style="width: 260px"
          @input="debouncedLoad"
          @clear="loadUsers"
        />
        <el-select v-model="roleFilter" style="width: 140px" @change="loadUsers">
          <el-option label="全部角色" value="ALL" />
          <el-option label="普通用户" value="USER" />
          <el-option label="管理员" value="ADMIN" />
        </el-select>
      </div>

      <el-table v-loading="loading" :data="users" class="clean-table" empty-text="暂无匹配用户">
        <el-table-column label="用户" min-width="210">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="u-avatar" :class="{ admin: isAdminRole(row.role) }">
                {{ (row.username || 'U').slice(0, 1).toUpperCase() }}
              </span>
              <div class="u-copy">
                <div class="u-name-row">
                  <strong>{{ row.username }}</strong>
                  <span v-if="row.id === currentUserId" class="self-tag">当前账号</span>
                </div>
                <small>{{ row.nickname || row.email }}</small>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="角色" width="104">
          <template #default="{ row }">
            <span class="role-pill" :class="isAdminRole(row.role) ? 'admin' : 'user'">
              {{ isAdminRole(row.role) ? '管理员' : '普通用户' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="在线状态" width="102">
          <template #default="{ row }">
            <span class="online-pill" :class="{ online: row.online }">
              <i />{{ row.online ? '在线' : '离线' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="互动活跃度" width="210">
          <template #default="{ row }">
            <div class="metrics-inline">
              <span><b>{{ row.conversationCount }}</b> 会话</span>
              <span><b>{{ row.messageCount }}</b> 消息</span>
              <span><b>{{ row.moodCount }}</b> 心情</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="最近活跃" width="150">
          <template #default="{ row }">
            <span class="muted-cell">{{ formatDate(row.lastActiveAt || row.createdAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="215" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="openProfile(row)">查看画像</el-button>
              <el-button
                link
                type="warning"
                :disabled="!row.online || row.id === currentUserId"
                @click="forceLogout(row)"
              >
                强制下线
              </el-button>
              <el-button
                link
                :type="isAdminRole(row.role) ? 'info' : 'success'"
                :disabled="row.id === currentUserId"
                @click="toggleRole(row)"
              >
                {{ isAdminRole(row.role) ? '降为用户' : '设为管理' }}
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <!-- 用户画像滑出抽屉 -->
    <el-drawer v-model="profileVisible" title="用户全景画像" size="min(600px, 94vw)" destroy-on-close>
      <el-skeleton v-if="profileLoading" :rows="6" animated />
      <template v-else-if="profile">
        <div class="profile-hero">
          <span class="p-avatar">{{ profile.user.username.slice(0, 1).toUpperCase() }}</span>
          <div>
            <h3>
              {{ profile.user.username }}
              <span class="role-pill" :class="isAdminRole(profile.user.role) ? 'admin' : 'user'">
                {{ isAdminRole(profile.user.role) ? '管理员' : '普通用户' }}
              </span>
            </h3>
            <p>{{ profile.user.email }} · 注册于 {{ formatDate(profile.user.createdAt) }}</p>
          </div>
        </div>

        <div class="profile-stats">
          <div><b>{{ profile.user.conversationCount }}</b><small>累计会话</small></div>
          <div><b>{{ profile.user.messageCount }}</b><small>互动消息</small></div>
          <div><b>{{ profile.user.moodCount }}</b><small>情绪打卡</small></div>
        </div>

        <div class="profile-section">
          <h4>近期咨询会话</h4>
          <div v-if="profile.recentConversations?.length" class="mini-list">
            <div v-for="c in profile.recentConversations" :key="c.conversationId" class="mini-row">
              <strong>{{ c.title }}</strong>
              <small>{{ c.messageCount }} 条 · {{ formatDate(c.updatedAt) }}</small>
            </div>
          </div>
          <p v-else class="empty-soft">暂无咨询记录</p>
        </div>

        <div class="profile-section">
          <h4>近期心情晴雨记录</h4>
          <div v-if="profile.recentMoods?.length" class="mini-list">
            <div v-for="m in profile.recentMoods" :key="m.id" class="mini-mood">
              <div class="mini-mood-top">
                <span class="mood-tag">{{ m.moodLabel }} · 强度 {{ m.intensity }}</span>
                <small>{{ formatDate(m.createdAt) }}</small>
              </div>
              <p v-if="m.note">{{ m.note }}</p>
            </div>
          </div>
          <p v-else class="empty-soft">暂无情绪打卡记录</p>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Refresh, Search } from '@element-plus/icons-vue';
import { getAuth, request } from '../utils/api';

const currentUserId = getAuth()?.userId;
const loading = ref(false);
const keyword = ref('');
const roleFilter = ref('ALL');
const users = ref([]);
const stats = reactive({ totalCount: 0, onlineCount: 0, adminCount: 0 });

const profileVisible = ref(false);
const profileLoading = ref(false);
const profile = ref(null);
let kwTimer = null;

const isAdminRole = (role) => String(role || '').toUpperCase() === 'ADMIN';

function formatDate(val) {
  if (!val) return '—';
  return new Date(val)
    .toLocaleString('zh-CN', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    })
    .replaceAll('/', '-');
}

function debouncedLoad() {
  window.clearTimeout(kwTimer);
  kwTimer = window.setTimeout(loadUsers, 280);
}

async function loadUsers() {
  loading.value = true;
  try {
    const params = new URLSearchParams();
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim());
    if (roleFilter.value && roleFilter.value !== 'ALL') params.set('role', roleFilter.value);
    const qs = params.toString();
    const data = await request(`/admin/users${qs ? `?${qs}` : ''}`);
    stats.totalCount = data?.totalCount || 0;
    stats.onlineCount = data?.onlineCount || 0;
    stats.adminCount = data?.adminCount || 0;
    users.value = data?.users || [];
  } catch (err) {
    ElMessage.error(err.message || '用户列表加载失败');
  } finally {
    loading.value = false;
  }
}

async function openProfile(row) {
  profileVisible.value = true;
  profileLoading.value = true;
  profile.value = null;
  try {
    profile.value = await request(`/admin/users/${row.id}/profile`);
  } catch (err) {
    ElMessage.error(err.message || '用户画像加载失败');
    profileVisible.value = false;
  } finally {
    profileLoading.value = false;
  }
}

async function forceLogout(row) {
  try {
    await ElMessageBox.confirm(
      `确定强制下线用户「${row.username}」吗？其当前登录态将立即失效。`,
      '强制下线',
      { type: 'warning', confirmButtonText: '确认下线', cancelButtonText: '取消' }
    );
    await request(`/admin/users/${row.id}/force-logout`, { method: 'POST' });
    ElMessage.success(`已吊销「${row.username}」的全部在线会话`);
    await loadUsers();
  } catch (err) {
    if (err?.message) ElMessage.error(err.message);
  }
}

async function toggleRole(row) {
  const nextRole = isAdminRole(row.role) ? 'USER' : 'ADMIN';
  const label = nextRole === 'ADMIN' ? '管理员' : '普通用户';
  try {
    await ElMessageBox.confirm(
      `确定将「${row.username}」的角色变更为「${label}」吗？变更后对方需重新登录。`,
      '变更角色',
      { type: 'warning', confirmButtonText: '确认变更', cancelButtonText: '取消' }
    );
    await request(`/admin/users/${row.id}/role`, {
      method: 'PATCH',
      body: JSON.stringify({ role: nextRole }),
    });
    ElMessage.success(`已将「${row.username}」变更为${label}`);
    await loadUsers();
  } catch (err) {
    if (err?.message) ElMessage.error(err.message);
  }
}

onMounted(loadUsers);
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}
.page-head h1 {
  margin: 0 0 6px;
  font-size: 23px;
  font-weight: 700;
  color: #182b32;
}
.page-head p {
  margin: 0;
  font-size: 13px;
  color: #7c9298;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-bottom: 18px;
}
.kpi-card {
  position: relative;
  overflow: hidden;
  padding: 18px 22px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
}
.kpi-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
}
.kpi-card.teal::before {
  background: linear-gradient(90deg, #3a9486, #74cfc0);
}
.kpi-card.mint::before {
  background: linear-gradient(90deg, #10b981, #6ee7b7);
}
.kpi-card.violet::before {
  background: linear-gradient(90deg, #7c6fe0, #c4b5fd);
}
.kpi-card span {
  display: block;
  font-size: 12.5px;
  color: #6b8188;
}
.kpi-card strong {
  display: block;
  margin: 8px 0 4px;
  font-size: 28px;
  color: #182b32;
  font-variant-numeric: tabular-nums;
}
.kpi-card small {
  font-size: 11.5px;
  color: #93a6ac;
}

.table-card {
  padding: 20px 22px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
}
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 18px;
}
.clean-table :deep(th.el-table__cell) {
  background: #f8fbfa;
  color: #6b8188;
  font-size: 12.5px;
  font-weight: 600;
}
.clean-table :deep(td.el-table__cell) {
  padding: 13px 0;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 11px;
}
.u-avatar {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: #e8f5f2;
  color: #237065;
  font-size: 13.5px;
  font-weight: 700;
  flex-shrink: 0;
}
.u-avatar.admin {
  background: #ede9fe;
  color: #6d28d9;
}
.u-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
}
.u-copy strong {
  font-size: 13.5px;
  color: #1c3138;
}
.u-copy small {
  display: block;
  font-size: 11.5px;
  color: #8ca0a6;
}
.self-tag {
  padding: 1px 6px;
  border-radius: 5px;
  background: #fef3c7;
  color: #b45309;
  font-size: 10px;
  font-weight: 600;
}

.role-pill {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
}
.role-pill.admin {
  background: #ede9fe;
  color: #6d28d9;
}
.role-pill.user {
  background: #edf6f4;
  color: #257065;
}

.online-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #8a9ea4;
}
.online-pill i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #cbd5e1;
}
.online-pill.online {
  color: #0e865a;
  font-weight: 500;
}
.online-pill.online i {
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.2);
}

.metrics-inline {
  display: flex;
  gap: 12px;
  font-size: 12.5px;
  color: #7c9298;
}
.metrics-inline b {
  color: #1f333a;
}
.muted-cell {
  font-size: 12.5px;
  color: #7c9298;
  font-variant-numeric: tabular-nums;
}
.row-actions {
  display: flex;
  gap: 10px;
}
.row-actions :deep(.el-button) {
  margin: 0;
  padding: 0;
}

/* 画像抽屉 */
.profile-hero {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 18px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f3faf8, #ffffff);
  border: 1px solid #e6eeec;
  margin-bottom: 16px;
}
.p-avatar {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #3a9486, #276e64);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
}
.profile-hero h3 {
  margin: 0 0 4px;
  font-size: 16px;
  color: #182b32;
  display: flex;
  align-items: center;
  gap: 8px;
}
.profile-hero p {
  margin: 0;
  font-size: 12.5px;
  color: #7c9298;
}

.profile-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-bottom: 22px;
}
.profile-stats > div {
  padding: 14px;
  border-radius: 12px;
  background: #f7faf9;
  border: 1px solid #eaf1ef;
  text-align: center;
}
.profile-stats b {
  display: block;
  font-size: 22px;
  color: #216f64;
}
.profile-stats small {
  font-size: 11.5px;
  color: #849a9f;
}

.profile-section {
  margin-bottom: 22px;
}
.profile-section h4 {
  margin: 0 0 10px;
  font-size: 14px;
  color: #182b32;
}
.mini-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.mini-row,
.mini-mood {
  padding: 11px 14px;
  border-radius: 11px;
  background: #fafdfb;
  border: 1px solid #ebf1ef;
}
.mini-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.mini-row strong {
  font-size: 13px;
  color: #243b42;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.mini-row small,
.mini-mood-top small {
  font-size: 11.5px;
  color: #8ea3a8;
  flex-shrink: 0;
}
.mini-mood-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}
.mood-tag {
  padding: 2px 9px;
  border-radius: 999px;
  background: #e9f5f2;
  color: #237065;
  font-size: 11.5px;
  font-weight: 600;
}
.mini-mood p {
  margin: 4px 0 0;
  font-size: 12.5px;
  color: #4f676e;
  line-height: 1.6;
}
.empty-soft {
  margin: 0;
  color: #93a6ac;
  font-size: 12.5px;
}

@media (max-width: 720px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
