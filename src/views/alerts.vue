<template>
  <div class="alerts-page">
    <div class="page-head">
      <div>
        <h1>情绪与危机预警中心</h1>
        <p>自动捕获高危自伤与强焦虑失眠对话，支持上下文核查与跟进闭环管理</p>
      </div>
      <div class="head-actions">
        <el-button :loading="simulating" plain type="warning" @click="simulateAlert">
          ⚡ 模拟触发测试预警
        </el-button>
        <el-button :icon="Refresh" :loading="loading" @click="loadAlerts">刷新</el-button>
      </div>
    </div>

    <!-- 4 张预警状态卡 -->
    <div class="kpi-grid">
      <div class="kpi-card rose">
        <span>待处理预警</span>
        <strong>{{ summary.pendingCount }}</strong>
        <small>需人工关注确认</small>
      </div>
      <div class="kpi-card crimson">
        <span>高危危机待处理</span>
        <strong>{{ summary.highPendingCount }}</strong>
        <small>自伤 / 极度绝望关键词</small>
      </div>
      <div class="kpi-card teal">
        <span>已跟进闭环</span>
        <strong>{{ summary.followedCount }}</strong>
        <small>已核查并记录处置意见</small>
      </div>
      <div class="kpi-card slate">
        <span>已忽略归档</span>
        <strong>{{ summary.ignoredCount }}</strong>
        <small>经核实无紧急风险</small>
      </div>
    </div>

    <section class="table-card">
      <div class="toolbar">
        <el-radio-group v-model="statusFilter" size="default" @change="loadAlerts">
          <el-radio-button value="ALL">全部</el-radio-button>
          <el-radio-button value="PENDING">待处理</el-radio-button>
          <el-radio-button value="FOLLOWED">已跟进</el-radio-button>
          <el-radio-button value="IGNORED">已忽略</el-radio-button>
        </el-radio-group>

        <el-select
          v-model="riskFilter"
          placeholder="全部等级"
          style="width: 135px"
          @change="loadAlerts"
        >
          <el-option label="全部等级" value="ALL" />
          <el-option label="高危危机" value="HIGH" />
          <el-option label="情绪风险" value="MEDIUM" />
        </el-select>

        <el-input
          v-model="keyword"
          clearable
          :prefix-icon="Search"
          placeholder="搜索用户名或触发语句…"
          style="width: 240px"
          @input="debouncedLoad"
          @clear="loadAlerts"
        />
      </div>

      <el-table v-loading="loading" :data="records" class="clean-table" empty-text="当前筛选条件下暂无预警记录">
        <el-table-column label="风险等级" width="118">
          <template #default="{ row }">
            <span class="risk-pill" :class="row.riskLevel === 'HIGH' ? 'high' : 'medium'">
              {{ row.riskLevel === 'HIGH' ? '高危危机' : '情绪风险' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="用户与情绪" width="160">
          <template #default="{ row }">
            <div class="user-block">
              <strong>{{ row.username }}</strong>
              <small>{{ row.emotionLabel }}</small>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="触发原文摘录" min-width="290">
          <template #default="{ row }">
            <div class="trigger-box">
              <p class="trigger-text">{{ row.triggerMessage }}</p>
              <small v-if="row.adminNote" class="admin-note-inline">
                处置备注（{{ row.handledBy || 'admin' }}）：{{ row.adminNote }}
              </small>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="触发时间" width="152">
          <template #default="{ row }">
            <span class="time-cell">{{ formatDate(row.createdAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="102">
          <template #default="{ row }">
            <span class="status-dot-pill" :class="row.status.toLowerCase()">
              <i />{{ statusText(row.status) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="165" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button
                v-if="row.conversationId"
                link
                type="primary"
                @click="openContext(row)"
              >
                看上下文
              </el-button>
              <el-button link type="success" @click="openHandleDialog(row)">
                {{ row.status === 'PENDING' ? '核查处理' : '修改备注' }}
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <!-- 核查处理弹窗 -->
    <el-dialog v-model="handleVisible" title="核查与处置预警" width="520px" destroy-on-close>
      <div v-if="activeAlert" class="handle-preview">
        <div class="handle-meta">
          <span class="risk-pill" :class="activeAlert.riskLevel === 'HIGH' ? 'high' : 'medium'">
            {{ activeAlert.riskLevel === 'HIGH' ? '高危危机' : '情绪风险' }}
          </span>
          <strong>{{ activeAlert.username }}</strong>
          <small>{{ formatDate(activeAlert.createdAt) }}</small>
        </div>
        <p class="handle-quote">“{{ activeAlert.triggerMessage }}”</p>
      </div>

      <el-form label-position="top">
        <el-form-item label="处置结果">
          <el-radio-group v-model="handleForm.status">
            <el-radio-button value="FOLLOWED">已跟进确认</el-radio-button>
            <el-radio-button value="IGNORED">无紧急风险（忽略）</el-radio-button>
            <el-radio-button value="PENDING">退回待处理</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="跟进记录 / 处置备注">
          <el-input
            v-model="handleForm.adminNote"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：已核查上下文，AI 已推送 24 小时危机援助热线，后续对话情绪平稳。"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingHandle" @click="submitHandle">保存处置</el-button>
      </template>
    </el-dialog>

    <!-- 对话上下文抽屉 -->
    <el-drawer v-model="contextVisible" title="关联会话上下文" size="min(640px, 94vw)" destroy-on-close>
      <el-skeleton v-if="contextLoading" :rows="6" animated />
      <template v-else-if="contextDetail">
        <div class="ctx-head">
          <span>用户：<b>{{ contextDetail.username }}</b></span>
          <span>消息数：<b>{{ contextDetail.messageCount }}</b> 条</span>
        </div>
        <div class="ctx-list">
          <div
            v-for="(m, idx) in contextDetail.messages"
            :key="idx"
            class="ctx-msg"
            :class="m.role === 'user' ? 'u' : 'a'"
          >
            <div class="ctx-msg-top">
              <strong>{{ m.role === 'user' ? contextDetail.username : '心晴 AI' }}</strong>
              <time>{{ formatDate(m.createdAt) }}</time>
            </div>
            <p>{{ m.content }}</p>
          </div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh, Search } from '@element-plus/icons-vue';
import { request } from '../utils/api';
import { refreshPendingAlerts } from '../utils/adminState';

const loading = ref(false);
const simulating = ref(false);
const statusFilter = ref('ALL');
const riskFilter = ref('ALL');
const keyword = ref('');
const records = ref([]);
const summary = reactive({
  pendingCount: 0,
  highPendingCount: 0,
  followedCount: 0,
  ignoredCount: 0,
});

const handleVisible = ref(false);
const savingHandle = ref(false);
const activeAlert = ref(null);
const handleForm = reactive({ status: 'FOLLOWED', adminNote: '' });

const contextVisible = ref(false);
const contextLoading = ref(false);
const contextDetail = ref(null);
let kwTimer = null;

function statusText(s) {
  return { PENDING: '待处理', FOLLOWED: '已跟进', IGNORED: '已忽略' }[s] || s;
}

function formatDate(val) {
  if (!val) return '—';
  return new Date(val)
    .toLocaleString('zh-CN', {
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
  kwTimer = window.setTimeout(loadAlerts, 280);
}

async function loadAlerts() {
  loading.value = true;
  try {
    const params = new URLSearchParams();
    if (statusFilter.value && statusFilter.value !== 'ALL') params.set('status', statusFilter.value);
    if (riskFilter.value && riskFilter.value !== 'ALL') params.set('riskLevel', riskFilter.value);
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim());
    const qs = params.toString();
    const data = await request(`/admin/alerts${qs ? `?${qs}` : ''}`);
    summary.pendingCount = data?.pendingCount || 0;
    summary.highPendingCount = data?.highPendingCount || 0;
    summary.followedCount = data?.followedCount || 0;
    summary.ignoredCount = data?.ignoredCount || 0;
    records.value = data?.records || [];
    refreshPendingAlerts();
  } catch (err) {
    ElMessage.error(err.message || '预警列表加载失败');
  } finally {
    loading.value = false;
  }
}

async function simulateAlert() {
  simulating.value = true;
  try {
    await request('/admin/alerts/simulate', { method: 'POST' });
    ElMessage.warning('已生成 1 条模拟高危预警，请留意顶部铃铛与列表红标');
    statusFilter.value = 'ALL';
    await loadAlerts();
  } catch (err) {
    ElMessage.error(err.message || '模拟触发失败');
  } finally {
    simulating.value = false;
  }
}

function openHandleDialog(row) {
  activeAlert.value = row;
  handleForm.status = row.status === 'PENDING' ? 'FOLLOWED' : row.status;
  handleForm.adminNote = row.adminNote || '';
  handleVisible.value = true;
}

async function submitHandle() {
  if (!activeAlert.value) return;
  savingHandle.value = true;
  try {
    await request(`/admin/alerts/${activeAlert.value.id}`, {
      method: 'PATCH',
      body: JSON.stringify({
        status: handleForm.status,
        adminNote: handleForm.adminNote,
      }),
    });
    ElMessage.success('处置结果已保存');
    handleVisible.value = false;
    await loadAlerts();
  } catch (err) {
    ElMessage.error(err.message || '保存失败');
  } finally {
    savingHandle.value = false;
  }
}

async function openContext(row) {
  contextVisible.value = true;
  contextLoading.value = true;
  contextDetail.value = null;
  try {
    contextDetail.value = await request(`/admin/conversations/${row.conversationId}`);
  } catch (err) {
    ElMessage.error(err.message || '关联会话加载失败');
    contextVisible.value = false;
  } finally {
    contextLoading.value = false;
  }
}

onMounted(loadAlerts);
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
.head-actions {
  display: flex;
  gap: 10px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 18px;
}
.kpi-card {
  padding: 18px 20px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
  position: relative;
  overflow: hidden;
}
.kpi-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
}
.kpi-card.rose::before {
  background: linear-gradient(90deg, #f97316, #fbbf24);
}
.kpi-card.crimson::before {
  background: linear-gradient(90deg, #ef4444, #f87171);
}
.kpi-card.teal::before {
  background: linear-gradient(90deg, #3a9486, #6ec7b8);
}
.kpi-card.slate::before {
  background: linear-gradient(90deg, #94a3b8, #cbd5e1);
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
.kpi-card.crimson strong {
  color: #dc2626;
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
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
}

.clean-table :deep(th.el-table__cell) {
  background: #f8fbfa;
  color: #6b8188;
  font-size: 12.5px;
  font-weight: 600;
}
.clean-table :deep(td.el-table__cell) {
  padding: 14px 0;
}

.risk-pill {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
}
.risk-pill.high {
  background: #fee2e2;
  color: #b91c1c;
}
.risk-pill.medium {
  background: #fef3c7;
  color: #b45309;
}

.user-block {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.user-block strong {
  font-size: 13.5px;
  color: #1c3138;
}
.user-block small {
  font-size: 11.5px;
  color: #7c9298;
}

.trigger-text {
  margin: 0;
  color: #294148;
  font-size: 13.5px;
  line-height: 1.6;
}
.admin-note-inline {
  display: block;
  margin-top: 5px;
  padding: 4px 8px;
  border-radius: 6px;
  background: #f2f8f6;
  color: #2c7167;
  font-size: 11.5px;
}
.time-cell {
  font-size: 12.5px;
  color: #7c9298;
  font-variant-numeric: tabular-nums;
}

.status-dot-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 500;
}
.status-dot-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.status-dot-pill.pending {
  color: #dc2626;
}
.status-dot-pill.pending i {
  background: #ef4444;
}
.status-dot-pill.followed {
  color: #0e865a;
}
.status-dot-pill.followed i {
  background: #10b981;
}
.status-dot-pill.ignored {
  color: #8a9ea4;
}
.status-dot-pill.ignored i {
  background: #cbd5e1;
}

.row-actions {
  display: flex;
  gap: 10px;
}
.row-actions :deep(.el-button) {
  margin: 0;
  padding: 0;
}

.handle-preview {
  padding: 14px 16px;
  margin-bottom: 18px;
  border-radius: 12px;
  background: #f8fbfa;
  border: 1px solid #e6eeec;
}
.handle-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.handle-meta small {
  margin-left: auto;
  color: #8ca0a6;
}
.handle-quote {
  margin: 0;
  color: #2f454c;
  font-size: 13.5px;
  line-height: 1.65;
}

.ctx-head {
  display: flex;
  gap: 18px;
  padding: 12px 14px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: #f5faf8;
  font-size: 13px;
  color: #6b8188;
}
.ctx-head b {
  color: #1c3138;
}
.ctx-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ctx-msg {
  padding: 12px 14px;
  border-radius: 12px;
  font-size: 13.5px;
  line-height: 1.7;
}
.ctx-msg.u {
  background: #f8faf9;
  border: 1px solid #eaeff0;
}
.ctx-msg.a {
  background: #eef7f5;
  border: 1px solid #d5eae5;
}
.ctx-msg-top {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
}
.ctx-msg-top strong {
  font-size: 12px;
  color: #246f65;
}
.ctx-msg-top time {
  font-size: 11px;
  color: #8fa3a9;
}
.ctx-msg p {
  margin: 0;
  white-space: pre-wrap;
}

@media (max-width: 960px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
