<template>
  <div class="analysis-page">
    <!-- 顶部欢迎与操作区 -->
    <div class="page-head">
      <div>
        <h1>运营数据概览</h1>
        <p>聚合平台用户、AI 咨询、全站情绪光谱与 24 小时活跃分布</p>
      </div>
      <div class="head-actions">
        <el-button :icon="Refresh" :loading="loading" @click="refresh">刷新数据</el-button>
        <el-button type="primary" @click="router.push('/back/articles')">管理知识库</el-button>
      </div>
    </div>

    <!-- 待处理危机预警轻提示条 -->
    <div v-if="(overview?.pendingAlerts || 0) > 0" class="alert-strip" @click="router.push('/back/alerts')">
      <div class="alert-strip-left">
        <span class="pulse-dot" />
        <strong>当前有 {{ overview.pendingAlerts }} 条情绪/危机预警待核查</strong>
        <span>建议及时查看对话上下文并完成跟进闭环</span>
      </div>
      <span class="alert-go">立即处理 →</span>
    </div>

    <el-alert
      v-if="error"
      class="load-error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
    />

    <!-- 4 张多层次渐变徽章 KPI 卡 -->
    <div class="stat-grid">
      <div
        v-for="(item, idx) in stats"
        :key="item.label"
        v-tilt="{ max: 3.8, scale: 1.015 }"
        class="stat-card"
        :class="item.tone"
        :style="{ '--stagger': `${idx * 65}ms` }"
      >
        <div class="stat-top">
          <span class="stat-label">{{ item.label }}</span>
          <div class="stat-badge" :class="item.tone">
            <el-icon><component :is="item.icon" /></el-icon>
          </div>
        </div>
        <div class="stat-value">
          <CountUpNumber :value="item.rawValue" :decimals="item.decimals" />{{ item.suffix }}
        </div>
        <div class="stat-foot">
          <span class="trend-pill" :class="{ down: item.down }">{{ item.trend }}</span>
          <span class="trend-note">{{ item.trendLabel }}</span>
        </div>
      </div>
    </div>

    <!-- Bento 第 2 行：咨询趋势折线图 + 全站情绪光谱环形图 -->
    <div class="bento-row-2">
      <section v-loading="loading" class="card trend-card">
        <div class="card-head">
          <div>
            <h2>咨询趋势</h2>
            <p class="card-sub">
              {{ range }}累计 <b>{{ trendTotal }}</b> 次 · 日均 <b>{{ dailyAvg }}</b> 次 · 峰值
              <b>{{ peakCount }}</b> 次
            </p>
          </div>
          <div class="card-head-right">
            <span v-if="hoveredPoint" class="hover-chip">
              {{ hoveredPoint.date }} · {{ hoveredPoint.count }} 次
            </span>
            <el-radio-group v-model="range" size="small">
              <el-radio-button value="近7天">近7天</el-radio-button>
              <el-radio-button value="近30天">近30天</el-radio-button>
            </el-radio-group>
          </div>
        </div>

        <div class="chart">
          <div class="y-axis">
            <span v-for="tick in yTicks" :key="tick">{{ tick }}</span>
          </div>
          <div class="chart-body">
            <div class="grid-lines"><i v-for="n in 5" :key="n" /></div>
            <svg viewBox="0 0 700 190" preserveAspectRatio="none" class="line-chart">
              <defs>
                <linearGradient id="adminChartFill2" x1="0" x2="0" y1="0" y2="1">
                  <stop offset="0%" stop-color="#3a9486" stop-opacity="0.28" />
                  <stop offset="100%" stop-color="#3a9486" stop-opacity="0" />
                </linearGradient>
              </defs>
              <path :d="areaPath" fill="url(#adminChartFill2)" class="chart-area-fade" />
              <path
                :key="`${range}-${trendTotal}`"
                :d="linePath"
                fill="none"
                stroke="#3a9486"
                stroke-width="2.8"
                stroke-linecap="round"
                class="chart-line-draw"
              />
              <g v-for="(pt, idx) in chartPoints" :key="idx">
                <circle
                  :cx="pt.x"
                  :cy="pt.y"
                  :r="hoveredIndex === idx ? 5.5 : 3.5"
                  fill="#3a9486"
                  stroke="#fff"
                  stroke-width="2"
                  class="chart-dot"
                  @mouseenter="hoveredIndex = idx"
                  @mouseleave="hoveredIndex = -1"
                />
              </g>
            </svg>
            <div class="x-axis">
              <span v-for="(point, index) in trendPoints" :key="point.date">
                {{ showXLabel(index) ? point.label : '' }}
              </span>
            </div>
          </div>
        </div>
      </section>

      <!-- 全站情绪光谱环形图 -->
      <section v-loading="loading" class="card mood-card">
        <div class="card-head">
          <div>
            <h2>全站情绪光谱</h2>
            <p class="card-sub">来自用户情绪手账实时汇总</p>
          </div>
          <span class="mini-tag">{{ moodTotalCount }} 条打卡</span>
        </div>

        <div v-if="donutSegments.length" class="donut-layout">
          <div class="donut-wrap">
            <svg viewBox="0 0 180 180" class="donut-svg">
              <circle cx="90" cy="90" r="64" fill="none" stroke="#eff4f2" stroke-width="20" />
              <circle
                v-for="seg in donutSegments"
                :key="seg.code"
                cx="90"
                cy="90"
                r="64"
                fill="none"
                :stroke="seg.color"
                :stroke-width="hoveredMood === seg.code ? 24 : 20"
                :stroke-dasharray="`${seg.dash} ${seg.gap}`"
                :stroke-dashoffset="seg.offset"
                transform="rotate(-90 90 90)"
                class="donut-seg"
                @mouseenter="hoveredMood = seg.code"
                @mouseleave="hoveredMood = ''"
              />
            </svg>
            <div class="donut-center">
              <template v-if="activeMoodSlice">
                <strong>{{ activeMoodSlice.percentage }}%</strong>
                <small>{{ activeMoodSlice.label }}</small>
              </template>
              <template v-else>
                <strong>{{ moodTotalCount }}</strong>
                <small>情绪记录</small>
              </template>
            </div>
          </div>

          <div class="mood-legend">
            <div
              v-for="seg in donutSegments"
              :key="seg.code"
              class="legend-row"
              :class="{ active: hoveredMood === seg.code }"
              @mouseenter="hoveredMood = seg.code"
              @mouseleave="hoveredMood = ''"
            >
              <span class="legend-dot" :style="{ background: seg.color }" />
              <span class="legend-name">{{ seg.label }}</span>
              <span class="legend-val">{{ seg.count }} 次 ({{ seg.percentage }}%)</span>
            </div>
          </div>
        </div>
        <el-empty v-else description="暂无情绪打卡数据" :image-size="68" />
      </section>
    </div>

    <!-- Bento 第 3 行：24 小时咨询高峰分布 + 实时最新会话动态 -->
    <div class="bento-row-3">
      <section v-loading="loading" class="card hourly-card">
        <div class="card-head">
          <div>
            <h2>24 小时咨询活跃分布</h2>
            <p class="card-sub">
              高峰时段 <b>{{ peakHourText }}</b> · 深夜时段（22:00-04:00）占比
              <b>{{ nightRatio }}%</b>
            </p>
          </div>
          <span v-if="hoveredHour" class="hover-chip">
            {{ hoveredHour.label }} · {{ hoveredHour.count }} 条消息
          </span>
        </div>

        <div class="bar-chart">
          <div
            v-for="item in hourlyActivity"
            :key="item.hour"
            class="bar-col"
            @mouseenter="hoveredHour = item"
            @mouseleave="hoveredHour = null"
          >
            <div class="bar-track">
              <div
                class="bar-fill"
                :class="{
                  night: item.hour >= 22 || item.hour < 5,
                  peak: item.count > 0 && item.count === hourlyMax,
                }"
                :style="{
                  height: `${hourlyMax ? Math.max(item.count > 0 ? 10 : 4, Math.round((item.count / hourlyMax) * 100)) : 4}%`,
                  '--bar-delay': `${item.hour * 18}ms`,
                }"
              />
            </div>
            <small>{{ item.hour % 3 === 0 ? `${String(item.hour).padStart(2, '0')}` : '' }}</small>
          </div>
        </div>
        <div class="hourly-legend">
          <span><i class="dot-day" /> 日间时段</span>
          <span><i class="dot-night" /> 深夜失眠高发时段 (22:00-05:00)</span>
          <span><i class="dot-peak" /> 活跃峰值</span>
        </div>
      </section>

      <!-- 实时最新会话 + 快捷入口 -->
      <section v-loading="loading" class="card recent-card">
        <div class="card-head">
          <div>
            <h2>最新咨询动态</h2>
            <p class="card-sub">点击任意会话快速预览对话内容</p>
          </div>
          <button class="text-link" type="button" @click="router.push('/back/consultations')">
            查看全部 →
          </button>
        </div>

        <div v-if="recentSessions.length" class="session-list">
          <div
            v-for="item in recentSessions"
            :key="item.conversationId"
            class="session-row"
            @click="previewSession(item.conversationId)"
          >
            <span class="session-avatar">{{ (item.username || 'U').slice(0, 1).toUpperCase() }}</span>
            <div class="session-copy">
              <div class="session-title-row">
                <strong>{{ item.username }}</strong>
                <span class="session-status" :class="item.status === '进行中' ? 'live' : 'done'">
                  {{ item.status }}
                </span>
              </div>
              <p>{{ item.title }}</p>
            </div>
            <div class="session-meta">
              <b>{{ item.messageCount }} 条</b>
              <small>{{ formatShortTime(item.updatedAt) }}</small>
            </div>
          </div>
        </div>
        <el-empty v-else description="暂无会话记录" :image-size="60" />

        <div class="quick-links">
          <button type="button" @click="router.push('/back/alerts')">🛡️ 预警中心</button>
          <button type="button" @click="router.push('/back/articles?tab=categories')">🏷️ 分类管理</button>
          <button type="button" @click="router.push('/back/users')">👥 用户管理</button>
        </div>
      </section>
    </div>

    <!-- 会话快速预览抽屉 -->
    <el-drawer v-model="previewVisible" title="会话快速预览" size="min(620px, 94vw)" destroy-on-close>
      <el-skeleton v-if="previewLoading" :rows="6" animated />
      <template v-else-if="previewDetail">
        <div class="preview-meta">
          <span>用户：<b>{{ previewDetail.username }}</b></span>
          <span>消息数：<b>{{ previewDetail.messageCount }}</b> 条</span>
          <span>开始时间：<b>{{ formatShortTime(previewDetail.startedAt) }}</b></span>
        </div>
        <div class="preview-msgs">
          <div
            v-for="(m, idx) in previewDetail.messages"
            :key="idx"
            class="p-msg"
            :class="m.role === 'user' ? 'u' : 'a'"
          >
            <strong>{{ m.role === 'user' ? previewDetail.username : '心晴 AI' }}</strong>
            <p>{{ m.content }}</p>
          </div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ChatDotRound, Document, Refresh, TrendCharts, User } from '@element-plus/icons-vue';
import { request } from '../utils/api';
import { refreshPendingAlerts } from '../utils/adminState';
import CountUpNumber from '../components/CountUpNumber.vue';

const router = useRouter();
const CHART_WIDTH = 700;
const CHART_HEIGHT = 190;
const CHART_TOP = 10;
const CHART_BOTTOM = 182;

const MOOD_COLORS = {
  sunny: '#e6a637',
  calm: '#3a9486',
  cloudy: '#6b8ba4',
  anxious: '#4f7fc8',
  tired: '#d98a4e',
  rainy: '#8076be',
};

const range = ref('近7天');
const loading = ref(false);
const error = ref('');
const overview = ref(null);
const hoveredIndex = ref(-1);
const hoveredMood = ref('');
const hoveredHour = ref(null);

const previewVisible = ref(false);
const previewLoading = ref(false);
const previewDetail = ref(null);

const trendPoints = computed(() => {
  if (!overview.value) return [];
  return range.value === '近30天' ? overview.value.trend30d : overview.value.trend7d;
});
const hoveredPoint = computed(() =>
  hoveredIndex.value >= 0 ? trendPoints.value[hoveredIndex.value] : null
);
const trendTotal = computed(() =>
  trendPoints.value.reduce((sum, point) => sum + point.count, 0)
);
const peakCount = computed(() =>
  trendPoints.value.reduce((top, point) => Math.max(top, point.count), 0)
);
const dailyAvg = computed(() =>
  trendPoints.value.length ? (trendTotal.value / trendPoints.value.length).toFixed(1) : '0.0'
);
const yMax = computed(() => {
  const max = peakCount.value;
  return max <= 4 ? 4 : Math.ceil(max / 4) * 4;
});
const yTicks = computed(() =>
  [1, 0.75, 0.5, 0.25, 0].map((r) => Math.round(yMax.value * r))
);
const chartPoints = computed(() => {
  const points = trendPoints.value;
  const step = points.length > 1 ? CHART_WIDTH / (points.length - 1) : 0;
  const scale = (CHART_BOTTOM - CHART_TOP) / yMax.value;
  return points.map((point, index) => ({
    x: points.length > 1 ? index * step : CHART_WIDTH / 2,
    y: CHART_BOTTOM - point.count * scale,
  }));
});
const linePath = computed(() => smoothPath(chartPoints.value));
const areaPath = computed(() =>
  chartPoints.value.length
    ? `${linePath.value} L${CHART_WIDTH},${CHART_HEIGHT} L0,${CHART_HEIGHT} Z`
    : ''
);

// 情绪光谱环形图计算
const moodDistribution = computed(() => overview.value?.moodDistribution || []);
const moodTotalCount = computed(() =>
  moodDistribution.value.reduce((sum, item) => sum + Number(item.count || 0), 0)
);
const donutSegments = computed(() => {
  const items = moodDistribution.value;
  const total = moodTotalCount.value;
  if (!total) return [];
  const circumference = 2 * Math.PI * 64;
  let acc = 0;
  return items.map((item) => {
    const ratio = item.count / total;
    const dash = Math.max(4, ratio * circumference - 2);
    const offset = -acc;
    acc += ratio * circumference;
    return {
      ...item,
      color: MOOD_COLORS[item.code] || '#3a9486',
      dash,
      gap: circumference - dash,
      offset,
    };
  });
});
const activeMoodSlice = computed(() =>
  donutSegments.value.find((s) => s.code === hoveredMood.value) || null
);

// 24 小时活跃分布
const hourlyActivity = computed(() => overview.value?.hourlyActivity || []);
const hourlyMax = computed(() =>
  hourlyActivity.value.reduce((m, i) => Math.max(m, Number(i.count || 0)), 0)
);
const peakHourText = computed(() => {
  if (!hourlyMax.value) return '暂无数据';
  const peak = hourlyActivity.value.find((i) => i.count === hourlyMax.value);
  return peak ? `${peak.label} (${peak.count}条)` : '暂无数据';
});
const nightRatio = computed(() => {
  const total = hourlyActivity.value.reduce((s, i) => s + Number(i.count || 0), 0);
  if (!total) return 0;
  const night = hourlyActivity.value
    .filter((i) => i.hour >= 22 || i.hour < 5)
    .reduce((s, i) => s + Number(i.count || 0), 0);
  return Math.round((night / total) * 100);
});

const recentSessions = computed(() => overview.value?.recentSessions || []);

const stats = computed(() => {
  const data = overview.value;
  return [
    {
      label: '累计用户',
      rawValue: data ? data.totalUsers.value : null,
      decimals: 0,
      suffix: '',
      trend: formatGrowth(data?.totalUsers.growth),
      down: (data?.totalUsers.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: User,
      tone: 'teal',
    },
    {
      label: '本月咨询',
      rawValue: data ? data.monthConversations.value : null,
      decimals: 0,
      suffix: '',
      trend: formatGrowth(data?.monthConversations.growth),
      down: (data?.monthConversations.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: ChatDotRound,
      tone: 'sky',
    },
    {
      label: '已发布文章',
      rawValue: data ? data.publishedArticles.value : null,
      decimals: 0,
      suffix: '',
      trend: formatGrowth(data?.publishedArticles.growth),
      down: (data?.publishedArticles.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: Document,
      tone: 'amber',
    },
    {
      label: '用户活跃率',
      rawValue: data ? data.activeRate.value : null,
      decimals: 1,
      suffix: data ? '%' : '',
      trend: formatGrowth(data?.activeRate.growth, 'pt'),
      down: (data?.activeRate.growth ?? 0) < 0,
      trendLabel: '较上期',
      icon: TrendCharts,
      tone: 'violet',
    },
  ];
});

function formatCount(v) {
  return Number(v).toLocaleString('zh-CN');
}
function formatGrowth(g, unit = '%') {
  if (g === undefined || g === null) return '--';
  return `${g > 0 ? '+' : ''}${g.toFixed(1)}${unit}`;
}
function formatShortTime(val) {
  if (!val) return '—';
  return new Date(val).toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
}
function smoothPath(points) {
  if (!points.length) return '';
  const r = (v) => Math.round(v * 10) / 10;
  let path = `M${r(points[0].x)},${r(points[0].y)}`;
  for (let i = 1; i < points.length; i += 1) {
    const p = points[i - 1];
    const c = points[i];
    const mid = r((p.x + c.x) / 2);
    path += ` C${mid},${r(p.y)} ${mid},${r(c.y)} ${r(c.x)},${r(c.y)}`;
  }
  return path;
}
function showXLabel(index) {
  const total = trendPoints.value.length;
  return total <= 7 || index % 5 === 0 || index === total - 1;
}

async function previewSession(id) {
  previewVisible.value = true;
  previewLoading.value = true;
  previewDetail.value = null;
  try {
    previewDetail.value = await request(`/admin/conversations/${id}`);
  } catch (err) {
    ElMessage.error(err.message || '会话详情加载失败');
    previewVisible.value = false;
  } finally {
    previewLoading.value = false;
  }
}

async function loadOverview() {
  loading.value = true;
  error.value = '';
  try {
    overview.value = await request('/admin/analysis/overview');
    refreshPendingAlerts();
  } catch (requestError) {
    error.value = requestError.message || '数据加载失败';
  } finally {
    loading.value = false;
  }
}

async function refresh() {
  await loadOverview();
  if (!error.value) ElMessage.success('数据已刷新');
}

onMounted(loadOverview);
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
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
  gap: 10px;
}

.alert-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 18px;
  margin-bottom: 18px;
  border-radius: 14px;
  background: linear-gradient(135deg, #fff5f5 0%, #fffaf0 100%);
  border: 1px solid #fecaca;
  cursor: pointer;
  transition: transform 0.16s, box-shadow 0.16s;
}
.alert-strip:hover {
  transform: translateY(-1px);
  box-shadow: 0 8px 20px rgba(220, 38, 38, 0.08);
}
.alert-strip-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.pulse-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #ef4444;
  box-shadow: 0 0 0 4px rgba(239, 68, 68, 0.2);
}
.alert-strip strong {
  color: #991b1b;
  font-size: 13.5px;
}
.alert-strip span:not(.pulse-dot):not(.alert-go) {
  color: #b45309;
  font-size: 12.5px;
}
.alert-go {
  color: #dc2626;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.load-error {
  margin-bottom: 16px;
}

/* 4 KPI 卡 */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 18px;
}
.stat-card {
  position: relative;
  overflow: hidden;
  padding: 20px 22px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
  transition: transform 0.18s, box-shadow 0.18s;
}
.stat-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  opacity: 0.75;
}
.stat-card.teal::before {
  background: linear-gradient(90deg, #3a9486, #78cfc0);
}
.stat-card.sky::before {
  background: linear-gradient(90deg, #0ea5e9, #7dd3fc);
}
.stat-card.amber::before {
  background: linear-gradient(90deg, #e6a637, #fcd34d);
}
.stat-card.violet::before {
  background: linear-gradient(90deg, #7c6fe0, #c4b5fd);
}
.stat-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 12px 28px rgba(24, 58, 53, 0.06);
}
.stat-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.stat-label {
  color: #6b8188;
  font-size: 13px;
  font-weight: 500;
}
.stat-badge {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  font-size: 17px;
}
.stat-badge.teal {
  color: #217166;
  background: linear-gradient(135deg, #e2f5f1, #f2fbf9);
}
.stat-badge.sky {
  color: #0369a1;
  background: linear-gradient(135deg, #e0f2fe, #f0f9ff);
}
.stat-badge.amber {
  color: #b45309;
  background: linear-gradient(135deg, #fef3c7, #fffbeb);
}
.stat-badge.violet {
  color: #6d28d9;
  background: linear-gradient(135deg, #ede9fe, #f5f3ff);
}
.stat-value {
  margin: 12px 0 10px;
  color: #16282f;
  font-size: 28px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.stat-foot {
  display: flex;
  align-items: center;
  gap: 8px;
}
.trend-pill {
  padding: 2px 8px;
  border-radius: 999px;
  background: #e6f7f0;
  color: #0d8a5e;
  font-size: 11.5px;
  font-weight: 600;
}
.trend-pill.down {
  background: #fff2e8;
  color: #d96b1f;
}
.trend-note {
  color: #93a6ac;
  font-size: 12px;
}

/* Bento 卡片网格 */
.bento-row-2 {
  display: grid;
  grid-template-columns: 1.65fr 1fr;
  gap: 18px;
  margin-bottom: 18px;
}
.bento-row-3 {
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  gap: 18px;
}
.card {
  padding: 22px 24px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e6eeec;
}
.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
}
.card-head h2 {
  margin: 0 0 4px;
  font-size: 15.5px;
  color: #182b32;
}
.card-sub {
  margin: 0;
  font-size: 12px;
  color: #849a9f;
}
.card-sub b {
  color: #257065;
}
.card-head-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.hover-chip,
.mini-tag {
  padding: 4px 10px;
  border-radius: 999px;
  background: #edf6f4;
  color: #236e63;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

/* 折线图 */
.chart {
  display: flex;
  height: 230px;
}
.y-axis {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 4px 12px 28px 0;
  color: #95a8ae;
  font-size: 11px;
}
.chart-body {
  position: relative;
  flex: 1;
}
.grid-lines {
  position: absolute;
  inset: 4px 0 28px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.grid-lines i {
  border-top: 1px dashed #ebf2f0;
}
.line-chart {
  position: absolute;
  inset: 4px 0 28px;
  width: 100%;
  height: calc(100% - 32px);
  overflow: visible;
}
.chart-dot {
  cursor: pointer;
  transition: r 0.15s;
}
.chart-line-draw {
  stroke-dasharray: 1600;
  stroke-dashoffset: 1600;
  animation: xqDrawPath 1.05s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
.chart-area-fade {
  animation: xqRiseIn 0.85s ease both;
}
.bar-fill {
  transform-origin: bottom center;
  animation: xqBarGrow 0.68s cubic-bezier(0.22, 1, 0.36, 1) var(--bar-delay, 0ms) both;
}
.x-axis {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  display: flex;
  justify-content: space-between;
  color: #95a8ae;
  font-size: 11px;
}

/* 情绪环形图 */
.donut-layout {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}
.donut-wrap {
  position: relative;
  width: 166px;
  height: 166px;
}
.donut-svg {
  width: 100%;
  height: 100%;
}
.donut-seg {
  cursor: pointer;
  transition: stroke-width 0.18s;
}
.donut-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.donut-center strong {
  font-size: 24px;
  color: #182b32;
}
.donut-center small {
  font-size: 11.5px;
  color: #849a9f;
}
.mood-legend {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.legend-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px;
  border-radius: 8px;
  font-size: 12.5px;
  cursor: pointer;
  transition: background 0.15s;
}
.legend-row:hover,
.legend-row.active {
  background: #f4f9f8;
}
.legend-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
.legend-name {
  color: #294148;
  font-weight: 500;
}
.legend-val {
  margin-left: auto;
  color: #7c9298;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

/* 24 小时活跃柱状图 */
.bar-chart {
  height: 196px;
  display: grid;
  grid-template-columns: repeat(24, 1fr);
  gap: 5px;
  align-items: end;
  padding-top: 8px;
}
.bar-col {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  cursor: pointer;
}
.bar-track {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  border-radius: 6px;
  background: #f3f7f6;
  overflow: hidden;
}
.bar-fill {
  width: 100%;
  border-radius: 6px 6px 2px 2px;
  background: linear-gradient(180deg, #5eb8a9, #3a9486);
  transition: height 0.4s ease, filter 0.15s;
}
.bar-fill.night {
  background: linear-gradient(180deg, #8b83d6, #645bb8);
}
.bar-fill.peak {
  background: linear-gradient(180deg, #f3b549, #de8c23);
}
.bar-col:hover .bar-fill {
  filter: brightness(1.08);
}
.bar-col small {
  height: 14px;
  font-size: 10px;
  color: #94a7ad;
}
.hourly-legend {
  margin-top: 12px;
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: #7c9298;
}
.hourly-legend i {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 2px;
  margin-right: 5px;
}
.dot-day {
  background: #3a9486;
}
.dot-night {
  background: #6f67c2;
}
.dot-peak {
  background: #e5992e;
}

/* 最新动态 & 快捷入口 */
.text-link {
  border: 0;
  background: transparent;
  color: #3a9486;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}
.session-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.session-row {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 10px 12px;
  border-radius: 12px;
  border: 1px solid #eef4f2;
  background: #fafdfb;
  cursor: pointer;
  transition: all 0.16s;
}
.session-row:hover {
  background: #f1f8f6;
  border-color: #cde3de;
}
.session-avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: #e8f5f2;
  color: #237065;
  display: grid;
  place-items: center;
  font-size: 13px;
  font-weight: 700;
  flex-shrink: 0;
}
.session-copy {
  flex: 1;
  min-width: 0;
}
.session-title-row {
  display: flex;
  align-items: center;
  gap: 7px;
}
.session-title-row strong {
  font-size: 13px;
  color: #1c3138;
}
.session-status {
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
}
.session-status.live {
  background: #fef3c7;
  color: #b45309;
}
.session-status.done {
  background: #e6f6ef;
  color: #0e865a;
}
.session-copy p {
  margin: 3px 0 0;
  font-size: 12px;
  color: #6c8289;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.session-meta {
  text-align: right;
  flex-shrink: 0;
}
.session-meta b {
  display: block;
  font-size: 12px;
  color: #294148;
}
.session-meta small {
  font-size: 10.5px;
  color: #93a6ac;
}

.quick-links {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid #eef3f2;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.quick-links button {
  padding: 8px 6px;
  border-radius: 10px;
  border: 1px solid #e6eeec;
  background: #f8fbfa;
  color: #365057;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s;
}
.quick-links button:hover {
  background: #eaf5f3;
  border-color: #b9dad3;
  color: #216f64;
}

/* 预览抽屉 */
.preview-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border-radius: 10px;
  background: #f5faf8;
  font-size: 13px;
  color: #687f86;
}
.preview-meta b {
  color: #1c3138;
}
.preview-msgs {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.p-msg {
  padding: 12px 14px;
  border-radius: 12px;
  font-size: 13.5px;
  line-height: 1.7;
}
.p-msg.u {
  background: #f7faf9;
  border: 1px solid #ebf1ef;
}
.p-msg.a {
  background: #eef7f5;
  border: 1px solid #d5eae5;
}
.p-msg strong {
  display: block;
  font-size: 12px;
  color: #246f65;
  margin-bottom: 4px;
}
.p-msg p {
  margin: 0;
  white-space: pre-wrap;
  color: #2d434a;
}

@media (max-width: 1120px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .bento-row-2,
  .bento-row-3 {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 560px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
