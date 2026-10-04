<template>
  <div>
    <div class="page-heading">
      <div>
        <h1>咨询记录</h1>
        <p>查看和管理用户与 AI 助手的咨询会话</p>
      </div>
      <el-button type="primary" :loading="exporting" @click="exportRecords">导出记录</el-button>
    </div>
    <section class="panel">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          clearable
          placeholder="搜索用户或会话主题"
          :prefix-icon="Search"
          style="max-width: 240px"
        />
        <el-select v-model="status" placeholder="全部状态" style="width: 130px">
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

      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="user" label="用户" width="190">
          <template #default="{ row }">
            <div class="user-cell">
              <span>{{ row.user.slice(0, 1) }}</span><strong>{{ row.user }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="topic" label="咨询主题" min-width="220" show-overflow-tooltip />
        <el-table-column prop="counselor" label="咨询师" width="130" />
        <el-table-column prop="duration" label="时长" width="100" />
        <el-table-column prop="date" label="咨询时间" width="150" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="tagType(row.status)" effect="light">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pagination"
        background
        layout="total, prev, pager, next"
        :total="total"
        :page-size="SIZE"
        :current-page="page"
        @current-change="handlePageChange"
      />
    </section>

    <el-dialog
      v-model="detailVisible"
      title="咨询会话详情"
      width="min(900px, 92vw)"
      class="detail-dialog"
      destroy-on-close
    >
      <el-skeleton v-if="detailLoading" :rows="5" animated />
      <el-alert
        v-else-if="detailError"
        :title="detailError"
        type="error"
        show-icon
        :closable="false"
      />
      <template v-else-if="detail">
        <div class="summary">
          <div>
            <b>用户：</b><span>{{ detail.username }}</span>
          </div>
          <div>
            <b>开始时间：</b><span>{{ formatDate(detail.startedAt) }}</span>
          </div>
          <div>
            <b>消息数：</b><span>{{ detail.messageCount }} 条</span>
          </div>
        </div>
        <h2>对话记录</h2>
        <div class="dialog-messages">
          <div
            v-for="(message, index) in detail.messages"
            :key="`${message.createdAt}-${index}`"
            class="dialog-message"
            :class="message.role === 'user' ? 'from-user' : 'from-ai'"
          >
            <div class="message-head">
              <strong>{{ message.role === 'user' ? '用户' : 'AI助手' }}</strong
              ><time>{{ formatDate(message.createdAt) }}</time>
            </div>
            <p>{{ message.content }}</p>
          </div>
        </div>
      </template>
      <template #footer><el-button @click="detailVisible = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue';
import { Search } from '@element-plus/icons-vue';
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
  if (keyword.value.trim()) {
    params.set('keyword', keyword.value.trim());
  }
  if (status.value === '进行中') {
    params.set('status', 'ACTIVE');
  } else if (status.value === '已完成') {
    params.set('status', 'CLOSED');
  }
  return params.toString();
}

function toRow(item) {
  return {
    id: item.conversationId,
    user: item.username || '未知用户',
    topic: item.title || '未命名会话',
    counselor: '心晴 AI',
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
      `咨询记录-${new Date().toISOString().slice(0, 10)}.csv`,
    );
    ElMessage.success('已开始下载导出文件');
  } catch (error) {
    ElMessage.error(error.message || '导出失败');
  } finally {
    exporting.value = false;
  }
}

function formatDuration(minutes) {
  if (minutes === null || minutes === undefined || minutes < 0) {
    return '—';
  }
  if (minutes === 0) {
    return '<1 分钟';
  }
  if (minutes < 60) {
    return `${minutes} 分钟`;
  }
  if (minutes < 60 * 24) {
    return `${Math.round(minutes / 60)} 小时`;
  }
  return `${Math.round(minutes / (60 * 24))} 天`;
}

const tagType = (value) => ({ 已完成: 'success', 进行中: 'warning' })[value];
const formatDate = (value) =>
  value ? new Date(value).toLocaleString('zh-CN', { hour12: false }).replaceAll('/', '-') : '—';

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
.list-error {
  margin-bottom: 16px;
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
  border-radius: 50%;
  color: #6366f1;
  background: #eef2ff;
  font-size: 12px;
}
.user-cell strong {
  color: #334155;
  font-size: 13px;
}
.pagination {
  justify-content: flex-end;
  margin-top: 22px;
}
.summary {
  display: grid;
  gap: 16px;
  padding: 26px 24px;
  border: 1px solid #e6eeef;
  border-radius: 12px;
  background: #f7faf9;
  color: #475569;
  font-size: 15px;
}
.summary b {
  display: inline-block;
  width: 90px;
  color: #334155;
}
.detail-dialog h2 {
  margin: 28px 0 18px;
  color: #334155;
  font-size: 20px;
  font-weight: 600;
}
.dialog-messages {
  max-height: 420px;
  overflow-y: auto;
  padding: 0 4px;
  border: 1px solid #edf0f2;
  border-radius: 10px;
}
.dialog-message {
  margin: 14px;
  padding: 15px 18px;
  border-radius: 10px;
}
.from-user {
  background: #eaf5fc;
}
.from-ai {
  background: #eff9ed;
}
.message-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  color: #334155;
}
.message-head time {
  color: #8a969e;
  font-size: 12px;
}
.dialog-message p {
  margin: 0;
  color: #59656d;
  white-space: pre-wrap;
  line-height: 1.7;
}
</style>
