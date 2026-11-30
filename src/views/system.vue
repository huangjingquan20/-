<template>
  <div class="system-page">
    <!-- 顶部页头 -->
    <div class="page-head">
      <div>
        <h1>系统与缓存监控</h1>
        <p>实时观测 Redis 内存水位、4 大业务缓存域、脱敏 Key 生命周期与核心基础设施健康度</p>
      </div>
      <div class="head-actions">
        <label class="auto-refresh-toggle">
          <el-switch v-model="autoRefresh" size="small" />
          <span>15s 自动巡检</span>
        </label>
        <el-button :icon="Refresh" :loading="loading" @click="loadMonitor(true)">立即刷新</el-button>
        <el-button
          type="primary"
          plain
          :loading="flushingDomain === 'business'"
          :disabled="!engine?.connected"
          @click="handleFlushDomain('business', '全部业务缓存（知识库 + 管理统计）')"
        >
          清空业务缓存
        </el-button>
      </div>
    </div>

    <!-- 降级运行提示条 -->
    <div v-if="engine && !engine.connected" class="degraded-banner">
      <div class="degraded-left">
        <span class="amber-dot" />
        <strong>当前处于优雅降级模式（{{ engine.mode }}）</strong>
        <span>{{ engine.message }}</span>
      </div>
      <code>docker compose up -d redis</code>
    </div>

    <el-alert
      v-if="error"
      class="load-error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
    />

    <!-- 1. 引擎健康概览（4 张轻量化指标卡） -->
    <div class="kpi-grid">
      <!-- 卡 1：运行模式与延迟 -->
      <div v-tilt="{ max: 3.6, scale: 1.012 }" class="kpi-card" :class="engine?.connected ? 'teal' : 'amber'">
        <div class="kpi-top">
          <span class="kpi-label">引擎运行模式</span>
          <span class="status-pill" :class="engine?.connected ? 'online' : 'degraded'">
            <i />
            {{ engine?.connected ? 'Redis 正常' : engine?.mode === 'DISABLED' ? '缓存关闭' : 'MySQL 降级' }}
          </span>
        </div>
        <div class="kpi-value">
          <template v-if="engine?.connected">
            <CountUpNumber :value="engine.latencyMs ?? 1" /><small>ms</small>
          </template>
          <template v-else>兜底中</template>
        </div>
        <div class="kpi-foot">
          <span v-if="engine?.connected">
            Redis {{ engine.redisVersion || '7.x' }} · 已运行 {{ formatUptime(engine.uptimeSeconds) }}
          </span>
          <span v-else>累计自动降级 {{ engine?.fallbackCount ?? 0 }} 次</span>
        </div>
      </div>

      <!-- 卡 2：内存水位 -->
      <div v-tilt="{ max: 3.6, scale: 1.012 }" class="kpi-card sky">
        <div class="kpi-top">
          <span class="kpi-label">内存水位</span>
          <span class="kpi-chip"><CountUpNumber :value="engine?.memoryUsagePercent ?? 0" :decimals="1" />%</span>
        </div>
        <div class="kpi-value">
          {{ engine?.connected ? engine.usedMemoryHuman || '0B' : '--' }}
          <small>/ {{ engine?.maxMemoryHuman || '128.0 MB' }}</small>
        </div>
        <div class="mem-bar-wrap">
          <div class="mem-track">
            <div
              class="mem-fill"
              :class="memoryTone"
              :style="{ width: `${Math.min(100, Math.max(engine?.connected ? 2 : 0, engine?.memoryUsagePercent ?? 0))}%` }"
            />
          </div>
          <span class="mem-note">
            {{ engine?.maxMemoryConfigured ? '实例已配置 maxmemory' : '按 128 MB 推荐上限核算' }}
          </span>
        </div>
      </div>

      <!-- 卡 3：缓存命中率 -->
      <div v-tilt="{ max: 3.6, scale: 1.012 }" class="kpi-card violet">
        <div class="kpi-top">
          <span class="kpi-label">业务缓存命中率</span>
          <span class="kpi-chip violet">
            {{ (engine?.cacheHits ?? 0) + (engine?.cacheMisses ?? 0) }} 次读
          </span>
        </div>
        <div class="kpi-value">
          <CountUpNumber :value="engine?.hitRate ?? 0" :decimals="1" /><small>%</small>
        </div>
        <div class="kpi-foot">
          <span>命中 <b>{{ engine?.cacheHits ?? 0 }}</b></span>
          <span class="sep">·</span>
          <span>未命中 <b>{{ engine?.cacheMisses ?? 0 }}</b></span>
        </div>
      </div>

      <!-- 卡 4：当前业务 Key 总数 -->
      <div v-tilt="{ max: 3.6, scale: 1.012 }" class="kpi-card amber">
        <div class="kpi-top">
          <span class="kpi-label">当前业务 Key 总数</span>
          <span class="kpi-chip amber">xq:*</span>
        </div>
        <div class="kpi-value">
          <CountUpNumber :value="engine?.totalAppKeys ?? 0" /><small>个</small>
        </div>
        <div class="kpi-foot">
          <span>认证 {{ domains?.auth?.keyCount ?? 0 }}</span>
          <span class="sep">·</span>
          <span>限流 {{ domains?.rateLimit?.keyCount ?? 0 }}</span>
          <span class="sep">·</span>
          <span>知识 {{ domains?.knowledge?.keyCount ?? 0 }}</span>
          <span class="sep">·</span>
          <span>统计 {{ domains?.admin?.keyCount ?? 0 }}</span>
        </div>
      </div>
    </div>

    <!-- 2. 4 大业务域看板 + 精准操作 -->
    <div class="section-title-row">
      <h2>4 大业务域看板</h2>
      <span>直接映射后端 <code>RedisKeys.java</code> 命名空间，支持细粒度运维管控</span>
    </div>

    <div class="domain-grid">
      <!-- 域 1：认证与防爆破 -->
      <section v-loading="loading" class="domain-card">
        <div class="domain-head">
          <div class="domain-title">
            <span class="domain-badge teal">认证与防爆破</span>
            <code>xq:auth:*</code>
          </div>
          <button type="button" class="link-btn" @click="jumpToDomain('auth')">
            查看 Keys ({{ domains?.auth?.keyCount ?? 0 }}) →
          </button>
        </div>

        <div class="domain-metrics">
          <div class="mini-stat">
            <span>在线用户</span>
            <strong>{{ domains?.auth?.onlineUserCount ?? 0 }}</strong>
          </div>
          <div class="mini-stat">
            <span>活跃会话令牌</span>
            <strong>{{ domains?.auth?.activeTokenCount ?? 0 }}</strong>
          </div>
          <div class="mini-stat">
            <span>锁定 / 失败记录</span>
            <strong :class="{ warn: (domains?.auth?.lockedAccounts?.length || 0) > 0 }">
              {{ domains?.auth?.lockedAccounts?.length ?? 0 }}
            </strong>
          </div>
        </div>

        <div class="domain-list-wrap">
          <div class="sub-head">
            <span>防爆破监控（连续输错 {{ domains?.auth?.maxFailures ?? 5 }} 次锁定 15 分钟）</span>
          </div>
          <div v-if="domains?.auth?.lockedAccounts?.length" class="ops-list">
            <div
              v-for="item in domains.auth.lockedAccounts"
              :key="item.username"
              class="ops-row"
            >
              <div class="ops-info">
                <div class="ops-name-row">
                  <strong>{{ item.username }}</strong>
                  <span class="mini-pill" :class="item.locked ? 'danger' : 'warn'">
                    {{ item.locked ? '已锁定' : '失败预警' }} {{ item.failures }}/{{ item.maxFailures }}
                  </span>
                  <span class="source-tag">{{ item.source }}</span>
                </div>
                <small>剩余 {{ formatTtl(calcRemainingTtl(item.ttlSeconds)) }}</small>
              </div>
              <el-button
                size="small"
                type="primary"
                plain
                :loading="unlockingUser === item.username"
                @click="handleUnlock(item.username)"
              >
                一键解锁
              </el-button>
            </div>
          </div>
          <div v-else class="calm-empty">
            当前无异常登录锁定账号 · 认证域受保护，清缓存不会踢出在线用户
          </div>
        </div>
      </section>

      <!-- 域 2：AI 对话限流 -->
      <section v-loading="loading" class="domain-card">
        <div class="domain-head">
          <div class="domain-title">
            <span class="domain-badge rose">AI 对话限流</span>
            <code>xq:ratelimit:*</code>
          </div>
          <button type="button" class="link-btn" @click="jumpToDomain('ratelimit')">
            查看 Keys ({{ domains?.rateLimit?.keyCount ?? 0 }}) →
          </button>
        </div>

        <div class="rule-pills">
          <div class="rule-pill">
            <span>AI 流式对话</span>
            <b>{{ domains?.rateLimit?.chatPerMinute ?? 20 }} 次 / 分钟</b>
          </div>
          <div class="rule-pill">
            <span>心灵洞察胶囊</span>
            <b>{{ domains?.rateLimit?.insightPerMinute ?? 6 }} 次 / 分钟</b>
          </div>
        </div>

        <div class="domain-list-wrap">
          <div class="sub-head">
            <span>当前 60s 活跃频控窗口</span>
          </div>
          <div v-if="domains?.rateLimit?.activeUsers?.length" class="ops-list">
            <div
              v-for="item in domains.rateLimit.activeUsers"
              :key="`${item.scope}-${item.userId}`"
              class="ops-row"
            >
              <div class="ops-info">
                <div class="ops-name-row">
                  <strong>用户 #{{ item.userId }}</strong>
                  <span class="mini-pill" :class="item.throttled ? 'danger' : 'teal'">
                    {{ item.scopeLabel }} · {{ item.count }}/{{ item.limit }}
                  </span>
                </div>
                <small>
                  {{ item.throttled ? '已触发 429 限流' : '正常调用中' }} · 窗口剩余
                  {{ formatTtl(calcRemainingTtl(item.ttlSeconds)) }}
                </small>
              </div>
              <el-button
                size="small"
                plain
                :loading="resettingKey === `${item.scope}-${item.userId}`"
                @click="handleResetRateLimit(item)"
              >
                重置窗口
              </el-button>
            </div>
          </div>
          <div v-else class="calm-empty">
            当前无活跃限流窗口或触发频控的用户（Lua 原子窗口实时守护 DeepSeek 额度）
          </div>
        </div>
      </section>

      <!-- 域 3：知识库缓存 -->
      <section v-loading="loading" class="domain-card compact">
        <div class="domain-head">
          <div class="domain-title">
            <span class="domain-badge amber">知识库缓存</span>
            <code>xq:kb:*</code>
          </div>
          <span class="count-chip">{{ domains?.knowledge?.keyCount ?? 0 }} Keys</span>
        </div>
        <p class="domain-desc">
          {{ domains?.knowledge?.description || '已发布文章列表、文章详情、分类树及 AI 检索语料' }}
        </p>
        <div class="domain-meta-line">
          <span>TTL：文章 10 分钟 · 分类树 30 分钟</span>
          <span>策略：后台增删改自动失效</span>
        </div>
        <div class="domain-actions">
          <el-button
            size="small"
            plain
            :loading="flushingDomain === 'kb'"
            :disabled="!engine?.connected"
            @click="handleFlushDomain('kb', '知识库缓存 (xq:kb:*)')"
          >
            单独清理知识库缓存
          </el-button>
          <button type="button" class="link-btn" @click="jumpToDomain('kb')">
            浏览 Key →
          </button>
        </div>
      </section>

      <!-- 域 4：管理统计缓存 -->
      <section v-loading="loading" class="domain-card compact">
        <div class="domain-head">
          <div class="domain-title">
            <span class="domain-badge sky">管理统计缓存</span>
            <code>xq:admin:*</code>
          </div>
          <span class="count-chip">{{ domains?.admin?.keyCount ?? 0 }} Keys</span>
        </div>
        <p class="domain-desc">
          {{ domains?.admin?.description || '运营数据概览多维聚合结果与顶栏待处理预警计数' }}
        </p>
        <div class="domain-meta-line">
          <span>TTL：大盘 60 秒 · 预警计数 30 秒</span>
          <span>策略：新预警/跟进操作即时失效</span>
        </div>
        <div class="domain-actions">
          <el-button
            size="small"
            plain
            :loading="flushingDomain === 'admin'"
            :disabled="!engine?.connected"
            @click="handleFlushDomain('admin', '管理统计缓存 (xq:admin:*)')"
          >
            单独清理统计缓存
          </el-button>
          <button type="button" class="link-btn" @click="jumpToDomain('admin')">
            浏览 Key →
          </button>
        </div>
      </section>
    </div>

    <!-- 3. 脱敏 Key 实时浏览器 -->
    <section ref="browserRef" class="browser-card">
      <div class="browser-head">
        <div>
          <h2>脱敏 Key 实时浏览器</h2>
          <p class="browser-sub">
            通过非阻塞 <code>SCAN</code> 查看 <code>xq:*</code> 键空间，Token 指纹已自动脱敏，TTL 每秒实时递减
          </p>
        </div>
        <span class="mask-tip">🔒 仅读监控 · 不污染业务命中率</span>
      </div>

      <div class="browser-toolbar">
        <div class="domain-tabs">
          <button
            v-for="tab in DOMAIN_TABS"
            :key="tab.value"
            type="button"
            class="tab-pill"
            :class="{ active: activeDomain === tab.value }"
            @click="selectDomain(tab.value)"
          >
            {{ tab.label }}
          </button>
        </div>
        <div class="browser-search">
          <el-input
            v-model="searchKeyword"
            placeholder="按 Key 关键词筛选…"
            clearable
            size="small"
            @input="debouncedLoadKeys"
            @clear="loadKeys"
          />
          <el-button size="small" :loading="keysLoading" @click="loadKeys">刷新列表</el-button>
        </div>
      </div>

      <el-table
        v-loading="keysLoading"
        :data="displayKeys"
        stripe
        class="keys-table"
        empty-text="当前筛选条件下暂无缓存 Key（访问前台知识库或数据概览后将自动生成）"
      >
        <el-table-column label="Key（已脱敏）" min-width="260">
          <template #default="{ row }">
            <div class="key-cell">
              <span class="domain-dot" :class="row.domain" />
              <code class="key-text">{{ row.displayKey }}</code>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="业务域" width="124">
          <template #default="{ row }">
            <span class="table-domain-tag" :class="row.domain">{{ row.domainLabel }}</span>
          </template>
        </el-table-column>

        <el-table-column label="类型" width="84" align="center">
          <template #default="{ row }">
            <span class="type-pill">{{ row.type }}</span>
          </template>
        </el-table-column>

        <el-table-column label="剩余 TTL" width="126">
          <template #default="{ row }">
            <span class="ttl-text" :class="ttlClass(row.remainingTtl)">
              {{ formatTtl(row.remainingTtl) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="脱敏值预览" min-width="280">
          <template #default="{ row }">
            <div class="preview-cell">
              <span class="preview-text">{{ row.preview }}</span>
              <small v-if="row.sizeBytes > 0" class="size-tag">{{ formatBytes(row.sizeBytes) }}</small>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <!-- 4. 底部依赖健康状态条（MySQL / Redis / AI 引擎） -->
    <section class="deps-section">
      <div class="deps-head">
        <h2>核心基础设施健康状态</h2>
        <span>上次巡检：{{ lastCheckedText }}</span>
      </div>
      <div class="deps-grid">
        <div
          v-for="dep in dependencies"
          :key="dep.id"
          v-tilt="{ max: 2.8, scale: 1.01 }"
          class="dep-card"
          :class="depStatusClass(dep.status)"
        >
          <div class="dep-top">
            <div class="dep-name-wrap">
              <span class="dep-dot" :class="depStatusClass(dep.status)" />
              <strong>{{ dep.name }}</strong>
            </div>
            <span class="dep-status-pill" :class="depStatusClass(dep.status)">
              {{ depStatusText(dep.status) }}
            </span>
          </div>
          <div class="dep-meta">
            <span class="dep-version">{{ dep.versionOrModel }}</span>
            <span v-if="dep.latencyMs !== null && dep.latencyMs !== undefined" class="dep-latency">
              {{ dep.latencyMs }} ms
            </span>
          </div>
          <p class="dep-detail">{{ dep.detail }}</p>
        </div>
      </div>
    </section>

    <!-- 5. 近期安全审计记录 -->
    <section class="audit-section">
      <div class="deps-head">
        <div>
          <h2>近期安全审计记录</h2>
          <p class="audit-sub">自动记录登录锁定、强制下线、角色变更、解锁账号、清缓存与隐私会话查阅</p>
        </div>
        <el-button size="small" text :loading="auditLoading" @click="loadAuditLogs">刷新审计</el-button>
      </div>
      <el-table
        v-loading="auditLoading"
        :data="auditLogs"
        stripe
        size="small"
        empty-text="暂无安全审计记录"
      >
        <el-table-column label="时间" width="152">
          <template #default="{ row }">
            <span class="audit-time">{{ formatAuditTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="事件类型" width="132">
          <template #default="{ row }">
            <span class="audit-pill" :class="auditEventTone(row.eventType)">
              {{ auditEventLabel(row.eventType) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="actor" label="操作者" width="110" />
        <el-table-column prop="target" label="目标对象" width="136" />
        <el-table-column prop="clientIp" label="来源 IP" width="124" />
        <el-table-column prop="detail" label="审计详情" min-width="220" show-overflow-tooltip />
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Refresh } from '@element-plus/icons-vue';
import { request } from '../utils/api';
import CountUpNumber from '../components/CountUpNumber.vue';

const DOMAIN_TABS = [
  { value: 'all', label: '全部 xq:*' },
  { value: 'auth', label: '认证与防爆破' },
  { value: 'ratelimit', label: 'AI 限流' },
  { value: 'kb', label: '知识库缓存' },
  { value: 'admin', label: '管理统计' },
];

const loading = ref(false);
const keysLoading = ref(false);
const error = ref('');
const autoRefresh = ref(false);
const lastCheckedAt = ref(null);
const elapsedSeconds = ref(0);

const engine = ref(null);
const domains = ref(null);
const rawKeys = ref([]);
const dependencies = ref([]);
const auditLogs = ref([]);
const auditLoading = ref(false);

const activeDomain = ref('all');
const searchKeyword = ref('');
const flushingDomain = ref('');
const unlockingUser = ref('');
const resettingKey = ref('');
const browserRef = ref(null);

const memoryTone = computed(() => {
  const pct = engine.value?.memoryUsagePercent ?? 0;
  if (pct >= 80) return 'danger';
  if (pct >= 55) return 'warn';
  return 'normal';
});

const lastCheckedText = computed(() => {
  if (!lastCheckedAt.value) return '尚未巡检';
  return lastCheckedAt.value.toLocaleTimeString('zh-CN', { hour12: false });
});

const displayKeys = computed(() =>
  rawKeys.value.map((item) => ({
    ...item,
    remainingTtl: calcRemainingTtl(item.ttlSeconds),
  }))
);

function calcRemainingTtl(initialTtl) {
  if (initialTtl === null || initialTtl === undefined || initialTtl < 0) {
    return -1;
  }
  return Math.max(0, initialTtl - elapsedSeconds.value);
}

function formatTtl(seconds) {
  if (seconds < 0) return '永不过期';
  if (seconds === 0) return '已过期';
  if (seconds < 60) return `${seconds}s`;
  const mins = Math.floor(seconds / 60);
  const secs = seconds % 60;
  if (mins < 60) return `${mins}m ${String(secs).padStart(2, '0')}s`;
  const hours = Math.floor(mins / 60);
  const remMins = mins % 60;
  if (hours < 24) return `${hours}h ${remMins}m`;
  const days = Math.floor(hours / 24);
  const remHours = hours % 24;
  return `${days}d ${remHours}h`;
}

function ttlClass(seconds) {
  if (seconds < 0) return 'perm';
  if (seconds === 0) return 'expired';
  if (seconds <= 30) return 'soon';
  return 'active';
}

function formatUptime(seconds) {
  if (seconds === null || seconds === undefined || seconds < 0) return '--';
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const mins = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days}天 ${hours}小时`;
  if (hours > 0) return `${hours}小时 ${mins}分`;
  return `${Math.max(1, mins)}分钟`;
}

function formatBytes(bytes) {
  if (!bytes || bytes < 1024) return `${bytes || 0} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
}

function depStatusClass(status) {
  if (status === 'UP') return 'up';
  if (status === 'DEGRADED' || status === 'WARN') return 'warn';
  return 'down';
}

function depStatusText(status) {
  if (status === 'UP') return '运行正常';
  if (status === 'DEGRADED') return '优雅降级';
  if (status === 'WARN') return '需检查配置';
  if (status === 'DISABLED') return '已关闭';
  return '连接异常';
}

function auditEventLabel(type) {
  const map = {
    LOGIN_SUCCESS: '登录成功',
    LOGIN_LOCKED: '防爆破锁定',
    REGISTER: '用户注册',
    ADMIN_FORCE_LOGOUT: '强制下线',
    ADMIN_ROLE_CHANGE: '角色变更',
    ADMIN_UNLOCK_ACCOUNT: '解锁账号',
    ADMIN_FLUSH_CACHE: '清理缓存',
    ADMIN_RESET_RATELIMIT: '重置限流',
    ADMIN_VIEW_CONVERSATION: '查阅咨询',
  };
  return map[type] || type;
}

function auditEventTone(type) {
  if (type === 'LOGIN_LOCKED' || type === 'ADMIN_FORCE_LOGOUT' || type === 'ADMIN_ROLE_CHANGE') {
    return 'danger';
  }
  if (type === 'ADMIN_FLUSH_CACHE' || type === 'ADMIN_UNLOCK_ACCOUNT' || type === 'ADMIN_VIEW_CONVERSATION') {
    return 'amber';
  }
  return 'teal';
}

function formatAuditTime(val) {
  if (!val) return '—';
  return new Date(val).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  });
}

async function loadAuditLogs() {
  auditLoading.value = true;
  try {
    auditLogs.value = (await request('/admin/system/audit-logs?limit=15')) || [];
  } catch {
    auditLogs.value = [];
  } finally {
    auditLoading.value = false;
  }
}

async function loadMonitor(showToast = false) {
  loading.value = true;
  error.value = '';
  try {
    const params = new URLSearchParams({ domain: activeDomain.value });
    if (searchKeyword.value.trim()) {
      params.set('keyword', searchKeyword.value.trim());
    }
    const data = await request(`/admin/system/monitor?${params.toString()}`);
    engine.value = data.engine;
    domains.value = data.domains;
    rawKeys.value = data.keys || [];
    dependencies.value = data.dependencies || [];
    lastCheckedAt.value = new Date();
    elapsedSeconds.value = 0;
    loadAuditLogs();
    if (showToast) {
      ElMessage.success('系统与缓存巡检已更新');
    }
  } catch (err) {
    error.value = err.message || '系统监控数据加载失败';
  } finally {
    loading.value = false;
  }
}

async function loadKeys() {
  keysLoading.value = true;
  try {
    const params = new URLSearchParams({ domain: activeDomain.value });
    if (searchKeyword.value.trim()) {
      params.set('keyword', searchKeyword.value.trim());
    }
    rawKeys.value = (await request(`/admin/system/redis/keys?${params.toString()}`)) || [];
    elapsedSeconds.value = 0;
  } catch (err) {
    ElMessage.error(err.message || 'Key 列表加载失败');
  } finally {
    keysLoading.value = false;
  }
}

let searchTimer = null;
function debouncedLoadKeys() {
  window.clearTimeout(searchTimer);
  searchTimer = window.setTimeout(() => {
    loadKeys();
  }, 240);
}

function selectDomain(domain) {
  if (activeDomain.value === domain) return;
  activeDomain.value = domain;
  loadKeys();
}

function jumpToDomain(domain) {
  activeDomain.value = domain;
  loadKeys();
  browserRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

async function handleFlushDomain(domain, label) {
  try {
    await ElMessageBox.confirm(
      `确认清空「${label}」吗？在线用户登录态与限流规则不受影响。`,
      '按域清理缓存',
      {
        type: 'warning',
        confirmButtonText: '确认清理',
        cancelButtonText: '取消',
      }
    );
  } catch {
    return;
  }
  flushingDomain.value = domain;
  try {
    const res = await request('/admin/system/redis/flush-domain', {
      method: 'POST',
      body: JSON.stringify({ domain }),
    });
    ElMessage.success(`已精准清理 ${res?.deletedKeys ?? 0} 个 Key`);
    await loadMonitor(false);
  } catch (err) {
    ElMessage.error(err.message || '清理缓存失败');
  } finally {
    flushingDomain.value = '';
  }
}

async function handleUnlock(username) {
  unlockingUser.value = username;
  try {
    await request('/admin/system/auth/unlock', {
      method: 'POST',
      body: JSON.stringify({ username }),
    });
    ElMessage.success(`已解锁账号「${username}」`);
    await loadMonitor(false);
  } catch (err) {
    ElMessage.error(err.message || '解锁账号失败');
  } finally {
    unlockingUser.value = '';
  }
}

async function handleResetRateLimit(item) {
  const key = `${item.scope}-${item.userId}`;
  resettingKey.value = key;
  try {
    await request('/admin/system/ratelimit/reset', {
      method: 'POST',
      body: JSON.stringify({ scope: item.scope, userId: Number(item.userId) }),
    });
    ElMessage.success(`已重置用户 #${item.userId} 的${item.scopeLabel}频控窗口`);
    await loadMonitor(false);
  } catch (err) {
    ElMessage.error(err.message || '重置限流失败');
  } finally {
    resettingKey.value = '';
  }
}

let ttlTimer = null;
let autoRefreshTimer = null;

watch(autoRefresh, (enabled) => {
  window.clearInterval(autoRefreshTimer);
  autoRefreshTimer = null;
  if (enabled) {
    autoRefreshTimer = window.setInterval(() => {
      loadMonitor(false);
    }, 15000);
  }
});

onMounted(() => {
  loadMonitor(false);
  ttlTimer = window.setInterval(() => {
    elapsedSeconds.value += 1;
  }, 1000);
});

onUnmounted(() => {
  window.clearInterval(ttlTimer);
  window.clearInterval(autoRefreshTimer);
  window.clearTimeout(searchTimer);
});
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
  flex-wrap: wrap;
}
.page-head h1 {
  margin: 0 0 6px;
  font-size: 23px;
  font-weight: 700;
  color: #182b32;
  letter-spacing: -0.4px;
}
.page-head p {
  margin: 0;
  font-size: 13px;
  color: #7c9298;
}
.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.auto-refresh-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 11px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid #e6eeec;
  font-size: 12.5px;
  color: #5b7279;
  cursor: pointer;
}

.degraded-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  margin-bottom: 18px;
  border-radius: 14px;
  background: linear-gradient(135deg, #fffbeb 0%, #fff7ed 100%);
  border: 1px solid #fde68a;
  flex-wrap: wrap;
}
.degraded-left {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
  font-size: 13px;
  color: #92400e;
}
.amber-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #f59e0b;
  box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.2);
}
.degraded-banner code {
  padding: 4px 10px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #fcd34d;
  color: #92400e;
  font-size: 12px;
}

.load-error {
  margin-bottom: 16px;
}

/* 4 KPI 卡 */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 22px;
}
.kpi-card {
  position: relative;
  overflow: hidden;
  padding: 18px 20px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.kpi-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  opacity: 0.78;
}
.kpi-card.teal::before {
  background: linear-gradient(90deg, #3a9486, #78cfc0);
}
.kpi-card.sky::before {
  background: linear-gradient(90deg, #0ea5e9, #7dd3fc);
}
.kpi-card.violet::before {
  background: linear-gradient(90deg, #7c6fe0, #c4b5fd);
}
.kpi-card.amber::before {
  background: linear-gradient(90deg, #e6a637, #fcd34d);
}
.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.kpi-label {
  font-size: 12.5px;
  font-weight: 500;
  color: #6b8188;
}
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}
.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.status-pill.online {
  background: #e3f7f1;
  color: #13795b;
}
.status-pill.online i {
  background: #10b981;
}
.status-pill.degraded {
  background: #fef3c7;
  color: #b45309;
}
.status-pill.degraded i {
  background: #f59e0b;
}
.kpi-chip {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  background: #e0f2fe;
  color: #0369a1;
}
.kpi-chip.violet {
  background: #ede9fe;
  color: #6d28d9;
}
.kpi-chip.amber {
  background: #fef3c7;
  color: #b45309;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.kpi-value {
  margin: 12px 0 8px;
  font-size: 26px;
  font-weight: 700;
  color: #16282f;
  font-variant-numeric: tabular-nums;
}
.kpi-value small {
  margin-left: 4px;
  font-size: 13px;
  font-weight: 500;
  color: #7e949a;
}
.kpi-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  color: #849a9f;
}
.kpi-foot b {
  color: #243b42;
}
.kpi-foot .sep {
  color: #cbd8dc;
}
.mem-bar-wrap {
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.mem-track {
  height: 6px;
  border-radius: 999px;
  background: #edf3f2;
  overflow: hidden;
}
.mem-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 0.35s ease;
}
.mem-fill.normal {
  background: linear-gradient(90deg, #3a9486, #22c55e);
}
.mem-fill.warn {
  background: linear-gradient(90deg, #f59e0b, #fbbf24);
}
.mem-fill.danger {
  background: linear-gradient(90deg, #ef4444, #f97316);
}
.mem-note {
  font-size: 11.5px;
  color: #8aa0a6;
}

/* 4 大业务域 */
.section-title-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.section-title-row h2 {
  margin: 0;
  font-size: 15.5px;
  font-weight: 700;
  color: #182b32;
}
.section-title-row span {
  font-size: 12px;
  color: #849a9f;
}
.section-title-row code {
  padding: 1px 6px;
  border-radius: 5px;
  background: #edf5f3;
  color: #216f64;
  font-size: 11.5px;
}

.domain-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}
.domain-card {
  padding: 18px 20px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.domain-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.domain-title {
  display: flex;
  align-items: center;
  gap: 8px;
}
.domain-title code {
  font-size: 12px;
  color: #6b8288;
  background: #f4f8f7;
  padding: 2px 7px;
  border-radius: 6px;
}
.domain-badge {
  padding: 3px 10px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 600;
}
.domain-badge.teal {
  background: #e5f5f2;
  color: #1f6d62;
}
.domain-badge.rose {
  background: #fee2e2;
  color: #b91c1c;
}
.domain-badge.amber {
  background: #fef3c7;
  color: #b45309;
}
.domain-badge.sky {
  background: #e0f2fe;
  color: #0369a1;
}
.link-btn {
  border: 0;
  background: transparent;
  color: #2b7b70;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}
.link-btn:hover {
  color: #1c574f;
}
.count-chip {
  padding: 2px 9px;
  border-radius: 999px;
  background: #f2f7f6;
  color: #466067;
  font-size: 11.5px;
  font-weight: 600;
}

.domain-metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}
.mini-stat {
  padding: 10px 12px;
  border-radius: 11px;
  background: #f8fbfa;
  border: 1px solid #edf3f1;
}
.mini-stat span {
  display: block;
  font-size: 11.5px;
  color: #7d9399;
  margin-bottom: 4px;
}
.mini-stat strong {
  font-size: 18px;
  color: #182b32;
  font-variant-numeric: tabular-nums;
}
.mini-stat strong.warn {
  color: #dc2626;
}

.rule-pills {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}
.rule-pill {
  padding: 10px 12px;
  border-radius: 11px;
  background: #f8fbfa;
  border: 1px solid #edf3f1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  color: #667d84;
}
.rule-pill b {
  color: #1b3138;
}

.domain-list-wrap {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.sub-head {
  font-size: 12px;
  color: #7d9399;
}
.ops-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 180px;
  overflow-y: auto;
}
.ops-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 12px;
  border-radius: 11px;
  background: #fafcfb;
  border: 1px solid #eaf1ef;
}
.ops-name-row {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}
.ops-name-row strong {
  font-size: 13px;
  color: #1b3138;
}
.ops-info small {
  display: block;
  margin-top: 3px;
  font-size: 11.5px;
  color: #82979d;
}
.mini-pill {
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}
.mini-pill.danger {
  background: #fee2e2;
  color: #b91c1c;
}
.mini-pill.warn {
  background: #fef3c7;
  color: #b45309;
}
.mini-pill.teal {
  background: #e5f5f2;
  color: #1f6d62;
}
.source-tag {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  background: #eef2f6;
  color: #64748b;
}
.calm-empty {
  padding: 14px 12px;
  border-radius: 11px;
  background: #f8fbfa;
  border: 1px dashed #dce8e5;
  font-size: 12.5px;
  color: #7c9298;
  text-align: center;
}

.domain-desc {
  margin: 0;
  font-size: 13px;
  color: #4f666d;
  line-height: 1.55;
}
.domain-meta-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 10px;
  background: #f8fbfa;
  font-size: 12px;
  color: #7c9298;
}
.domain-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
}

/* 脱敏 Key 实时浏览器 */
.browser-card {
  padding: 20px 22px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
  margin-bottom: 20px;
}
.browser-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.browser-head h2 {
  margin: 0 0 4px;
  font-size: 15.5px;
  color: #182b32;
}
.browser-sub {
  margin: 0;
  font-size: 12.5px;
  color: #849a9f;
}
.browser-sub code {
  padding: 1px 5px;
  border-radius: 5px;
  background: #f1f6f5;
  color: #216f64;
  font-size: 11.5px;
}
.mask-tip {
  padding: 4px 10px;
  border-radius: 999px;
  background: #edf6f4;
  color: #236e63;
  font-size: 11.5px;
  font-weight: 600;
}
.browser-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.domain-tabs {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.tab-pill {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid #e4ecea;
  background: #f8fbfa;
  color: #5b7279;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s;
}
.tab-pill:hover {
  border-color: #b7d8d0;
  color: #1f6d62;
}
.tab-pill.active {
  background: #2b7b70;
  border-color: #2b7b70;
  color: #fff;
}
.browser-search {
  display: flex;
  align-items: center;
  gap: 8px;
}
.browser-search .el-input {
  width: 210px;
}

.key-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.domain-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}
.domain-dot.auth {
  background: #3a9486;
}
.domain-dot.ratelimit {
  background: #ef4444;
}
.domain-dot.kb {
  background: #e6a637;
}
.domain-dot.admin {
  background: #0ea5e9;
}
.key-text {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  color: #1b3138;
  word-break: break-all;
}
.table-domain-tag {
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 600;
}
.table-domain-tag.auth {
  background: #e5f5f2;
  color: #1f6d62;
}
.table-domain-tag.ratelimit {
  background: #fee2e2;
  color: #b91c1c;
}
.table-domain-tag.kb {
  background: #fef3c7;
  color: #b45309;
}
.table-domain-tag.admin {
  background: #e0f2fe;
  color: #0369a1;
}
.type-pill {
  padding: 1px 7px;
  border-radius: 5px;
  background: #f1f5f9;
  color: #475569;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11px;
}
.ttl-text {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  font-weight: 600;
}
.ttl-text.active {
  color: #216f64;
}
.ttl-text.soon {
  color: #d97706;
}
.ttl-text.expired {
  color: #94a3b8;
  text-decoration: line-through;
}
.ttl-text.perm {
  color: #64748b;
}
.preview-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.preview-text {
  font-size: 12px;
  color: #4f666d;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.size-tag {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 5px;
  background: #f3f7f6;
  color: #7d9399;
  font-size: 11px;
}

/* 底部依赖健康状态条 */
.deps-section {
  padding: 18px 20px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
}
.deps-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.deps-head h2 {
  margin: 0;
  font-size: 15px;
  color: #182b32;
}
.deps-head span {
  font-size: 12px;
  color: #849a9f;
}
.deps-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}
.dep-card {
  padding: 14px 16px;
  border-radius: 13px;
  background: #f9fcfb;
  border: 1px solid #e7efed;
}
.dep-card.warn {
  background: #fffdf5;
  border-color: #f6e0a8;
}
.dep-card.down {
  background: #fff6f6;
  border-color: #fecaca;
}
.dep-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.dep-name-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dep-name-wrap strong {
  font-size: 14px;
  color: #182b32;
}
.dep-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.dep-dot.up {
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}
.dep-dot.warn {
  background: #f59e0b;
  box-shadow: 0 0 0 3px rgba(245, 158, 11, 0.18);
}
.dep-dot.down {
  background: #ef4444;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.18);
}
.dep-status-pill {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}
.dep-status-pill.up {
  background: #e3f7f1;
  color: #13795b;
}
.dep-status-pill.warn {
  background: #fef3c7;
  color: #b45309;
}
.dep-status-pill.down {
  background: #fee2e2;
  color: #b91c1c;
}
.dep-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  font-size: 12px;
}
.dep-version {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: #216f64;
  font-weight: 600;
}
.dep-latency {
  color: #5b7279;
  font-variant-numeric: tabular-nums;
}
.dep-detail {
  margin: 0;
  font-size: 12px;
  color: #7c9298;
  line-height: 1.5;
}

/* 安全审计日志 */
.audit-section {
  margin-top: 20px;
  padding: 18px 20px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
}
.audit-sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: #849a9f;
}
.audit-time {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11.5px;
  color: #6b8188;
}
.audit-pill {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}
.audit-pill.teal {
  background: #e5f5f2;
  color: #1f6d62;
}
.audit-pill.amber {
  background: #fef3c7;
  color: #b45309;
}
.audit-pill.danger {
  background: #fee2e2;
  color: #b91c1c;
}

@media (max-width: 1160px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .domain-grid,
  .deps-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 600px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
