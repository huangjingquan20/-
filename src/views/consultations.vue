<template>
  <div class="consultations-page">
    <div class="admin-head">
      <div>
        <h1>咨询记录</h1>
        <p>查看、检索与导出用户和 AI 助手的历史咨询会话</p>
      </div>
      <el-button type="primary" :icon="Download" :loading="exporting" @click="exportRecords">
        导出 CSV
      </el-button>
    </div>

    <section class="table-card">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          clearable
          placeholder="搜索用户名或会话主题…"
          :prefix-icon="Search"
          style="width: 250px"
        />
        <el-select v-model="status" placeholder="全部状态" style="width: 135px">
          <el-option
            v-for="option in statusOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
      </div>

      <el-alert
        v-if="listError"
        class="list-error"
        :title="listError"
        type="error"
        show-icon
        :closable="false"
      />

      <el-table v-loading="loading" :data="records" class="clean-table" empty-text="暂无咨询记录">
        <el-table-column prop="user" label="用户" width="180">
          <template #default="{ row }">
            <div class="user-cell">
              <span>{{ row.user.slice(0, 1).toUpperCase() }}</span>
              <strong>{{ row.user }}</strong>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="topic" label="咨询主题" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="topic-text">{{ row.topic }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="messageCount" label="消息数" width="90" align="right">
          <template #default="{ row }">
            <span class="num-cell">{{ row.messageCount ?? 0 }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="duration" label="持续时长" width="105">
          <template #default="{ row }">
            <span class="muted-cell">{{ row.duration }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="date" label="最近互动" width="165">
          <template #default="{ row }">
            <span class="muted-cell">{{ row.date }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === '进行中' ? 'active' : 'closed'">
              <i />{{ row.status }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-foot">
        <span class="foot-total">共 {{ total }} 条会话</span>
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="SIZE"
          :current-page="page"
          @current-change="handlePageChange"
        />
      </div>
    </section>

    <!-- 简洁滑出式会话详情抽屉 -->
    <el-drawer
      v-model="detailVisible"
      title="咨询会话详情"
      size="min(680px, 94vw)"
      destroy-on-close
    >
      <el-skeleton v-if="detailLoading" :rows="6" animated />
      <el-alert
        v-else-if="detailError"
        :title="detailError"
        type="error"
        show-icon
        :closable="false"
      />
      <template v-else-if="detail">
        <div class="summary-strip">
          <div>
            <small>用户</small>
            <strong>{{ detail.username }}</strong>
          </div>
          <div>
            <small>开始时间</small>
            <strong>{{ formatDate(detail.startedAt) }}</strong>
          </div>
          <div>
            <small>消息总数</small>
            <strong>{{ detail.messageCount }} 条</strong>
          </div>
        </div>

        <div class="transcript-list">
          <div
            v-for="(message, index) in detail.messages"
            :key="`${message.createdAt}-${index}`"
            class="msg-item"
            :class="message.role === 'user' ? 'from-user' : 'from-ai'"
          >
            <div class="msg-head">
              <strong>{{ message.role === 'user' ? detail.username : '心晴 AI' }}</strong>
              <time>{{ formatDate(message.createdAt) }}</time>
            </div>
            <p class="msg-body">{{ message.content }}</p>
            <div v-if="message.references?.length" class="msg-ref">
              <span>推荐阅读：</span>
              <span v-for="refItem in message.references" :key="refItem.id" class="ref-tag">
                《{{ refItem.title }}》
              </span>
            </div>
          </div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue';
import { Download, Search } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { downloadCsv, request } from '../utils/api';

const SIZE = 10;
const STATUS_TEXT = { ACTIVE: '进行中', CLOSED: '已完成' };
const statusOptions = [
  { label: '全部状态', value: '全部状态' },
  { label: '进行中', value: '进行中' },
  { label: '已完成', value: '已完成' },
];

const keyword = ref('');
const status = ref('全部状态');
const page = ref(1);
const total = ref(0);
const records = ref([]);
const loading = ref(false);
const exporting = ref(false);
const listError = ref('');

const detailVisible = ref(false);
const detailLoading = ref(false);
const detailError = ref('');
const detail = ref(null);

let keywordTimer;
watch(keyword, () => {
  window.clearTimeout(keywordTimer);
  keywordTimer = window.setTimeout(() => {
    page.value = 1;
    loadRecords();
  }, 300);
});
watch(status, () => {
  page.value = 1;
  loadRecords();
});

function buildQuery(targetPage, size) {
  const params = new URLSearchParams({ page: String(targetPage), size: String(size) });
  if (keyword.value.trim()) params.set('keyword', keyword.value.trim());
  if (status.value === '进行中') params.set('status', 'ACTIVE');
  else if (status.value === '已完成') params.set('status', 'CLOSED');
  return params.toString();
}

function toRow(item) {
  return {
    id: item.conversationId,
    user: item.username || '未知用户',
    topic: item.title || '未命名会话',
    duration: formatDuration(item.durationMinutes),
    date: formatDate(item.updatedAt || item.startedAt),
    status: STATUS_TEXT[item.status] || '已完成',
    messageCount: item.messageCount,
  };
}

async function loadRecords() {
  loading.value = true;
  listError.value = '';
  try {
    const data = await request(`/admin/conversations?${buildQuery(page.value, SIZE)}`);
    records.value = (data?.records || []).map(toRow);
    total.value = data?.total || 0;
    if (!records.value.length && page.value > 1) {
      page.value = page.value - 1;
      await loadRecords();
    }
  } catch (error) {
    listError.value = error.message || '咨询记录加载失败';
    records.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function handlePageChange(value) {
  page.value = value;
  loadRecords();
}

async function exportRecords() {
  exporting.value = true;
  try {
    const params = new URLSearchParams();
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim());
    if (status.value === '进行中') params.set('status', 'ACTIVE');
    else if (status.value === '已完成') params.set('status', 'CLOSED');
    const query = params.toString();
    await downloadCsv(
      `/admin/conversations/export${query ? `?${query}` : ''}`,
      `咨询记录-${new Date().toISOString().slice(0, 10)}.csv`
    );
    ElMessage.success('已开始下载 CSV 文件');
  } catch (error) {
    ElMessage.error(error.message || '导出失败');
  } finally {
    exporting.value = false;
  }
}

function formatDuration(minutes) {
  if (minutes === null || minutes === undefined || minutes < 0) return '—';
  if (minutes === 0) return '< 1 分钟';
  if (minutes < 60) return `${minutes} 分钟`;
  if (minutes < 60 * 24) return `${Math.round(minutes / 60)} 小时`;
  return `${Math.round(minutes / (60 * 24))} 天`;
}

const formatDate = (value) =>
  value
    ? new Date(value)
        .toLocaleString('zh-CN', {
          year: 'numeric',
          month: '2-digit',
          day: '2-digit',
          hour: '2-digit',
          minute: '2-digit',
          hour12: false,
        })
        .replaceAll('/', '-')
    : '—';

async function openDetail(row) {
  detailVisible.value = true;
  detailLoading.value = true;
  detailError.value = '';
  detail.value = null;
  try {
    detail.value = await request(`/admin/conversations/${row.id}`);
  } catch (exception) {
    detailError.value = exception.message;
  } finally {
    detailLoading.value = false;
  }
}

onMounted(loadRecords);
</script>

<style scoped>
.admin-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}
.admin-head h1 {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 700;
  color: #192d34;
  letter-spacing: -0.4px;
}
.admin-head p {
  margin: 0;
  font-size: 13.5px;
  color: #7c9298;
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
.list-error {
  margin-bottom: 16px;
}

.clean-table :deep(th.el-table__cell) {
  background: #f8fbfa;
  color: #6b8188;
  font-size: 12.5px;
  font-weight: 600;
  border-bottom: 1px solid #eaf1ef;
}
.clean-table :deep(td.el-table__cell) {
  padding: 13px 0;
  border-bottom: 1px solid #f0f5f4;
}
.clean-table :deep(.el-table__row:hover > td.el-table__cell) {
  background: #f8fbfa !important;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.user-cell span {
  display: grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 9px;
  color: #257065;
  background: #e9f5f2;
  font-size: 12px;
  font-weight: 700;
}
.user-cell strong {
  color: #1f333a;
  font-size: 13.5px;
  font-weight: 600;
}
.topic-text {
  color: #2e454c;
  font-size: 13.5px;
}
.num-cell,
.muted-cell {
  color: #6c8289;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 500;
}
.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.status-pill.active {
  color: #d97706;
}
.status-pill.active i {
  background: #f59e0b;
}
.status-pill.closed {
  color: #0f8a5f;
}
.status-pill.closed i {
  background: #10b981;
}

.table-foot {
  margin-top: 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.foot-total {
  font-size: 12.5px;
  color: #8aa0a6;
}

/* 抽屉详情 */
.summary-strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 16px 18px;
  margin-bottom: 20px;
  border-radius: 12px;
  background: #f6faf8;
  border: 1px solid #e6eeec;
}
.summary-strip small {
  display: block;
  font-size: 11.5px;
  color: #879da3;
  margin-bottom: 4px;
}
.summary-strip strong {
  font-size: 13.5px;
  color: #1d3138;
}

.transcript-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.msg-item {
  padding: 14px 16px;
  border-radius: 12px;
  border: 1px solid #ebf1ef;
}
.msg-item.from-user {
  background: #f7faf9;
}
.msg-item.from-ai {
  background: #eff8f6;
  border-color: #d6ebe6;
}
.msg-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.msg-head strong {
  font-size: 12.5px;
  color: #246f65;
}
.from-user .msg-head strong {
  color: #3a5259;
}
.msg-head time {
  font-size: 11.5px;
  color: #93a6ac;
}
.msg-body {
  margin: 0;
  color: #2d434a;
  font-size: 13.5px;
  line-height: 1.75;
  white-space: pre-wrap;
}
.msg-ref {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #d5e7e2;
  font-size: 12px;
  color: #5c7a76;
}
.ref-tag {
  font-weight: 600;
  color: #257065;
}
</style>
