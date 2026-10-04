<template>
  <div>
    <div class="page-heading">
      <el-button :icon="Refresh" plain :loading="loading" @click="refresh">刷新数据</el-button>
    </div>

    <el-alert
      v-if="error"
      class="load-error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
    />

    <div class="stat-grid">
      <div v-for="item in stats" :key="item.label" class="stat-card">
        <div class="stat-icon" :class="item.color">
          <el-icon><component :is="item.icon" /></el-icon>
        </div>
        <div class="stat-label">{{ item.label }}</div>
        <div class="stat-value">{{ item.value }}</div>
        <div class="stat-trend" :class="{ down: item.down }">
          {{ item.trend }} <span>{{ item.trendLabel }}</span>
        </div>
      </div>
    </div>

    <div class="content-grid">
      <section v-loading="loading" class="panel trend-panel">
        <div class="panel-title">
          <span>咨询趋势</span
          ><el-radio-group v-model="range" size="small"
            ><el-radio-button label="近7天" /><el-radio-button label="近30天"
          /></el-radio-group>
        </div>
        <div class="chart">
          <div class="y-axis">
            <span v-for="tick in yTicks" :key="tick">{{ tick }}</span>
          </div>
          <div class="chart-body">
            <div class="grid-lines"><i v-for="n in 5" :key="n" /></div>
            <svg viewBox="0 0 700 190" preserveAspectRatio="none" class="line-chart">
              <defs>
                <linearGradient id="fill" x1="0" x2="0" y1="0" y2="1">
                  <stop offset="0%" stop-color="#6366f1" stop-opacity=".25" />
                  <stop offset="100%" stop-color="#6366f1" stop-opacity="0" />
                </linearGradient>
              </defs>
              <path :d="areaPath" fill="url(#fill)" />
              <path :d="linePath" fill="none" stroke="#6366f1" stroke-width="3" />
            </svg>
            <div class="x-axis">
              <span v-for="(point, index) in trendPoints" :key="point.date">
                {{ showXLabel(index) ? point.label : '' }}
              </span>
            </div>
          </div>
        </div>
        <p v-if="trendPoints.length && trendTotal === 0" class="empty-hint">
          {{ range }}内暂无咨询记录
        </p>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { ChatDotRound, User, Document, TrendCharts, Refresh } from '@element-plus/icons-vue';
import { request } from '../utils/api';

// 图表沿用原来的 700 x 190 坐标系，纵向留出 6px 顶部、6px 底部的间距
const CHART_WIDTH = 700;
const CHART_HEIGHT = 190;
const CHART_TOP = 6;
const CHART_BOTTOM = 184;

const range = ref('近7天');
const loading = ref(false);
const error = ref('');
const overview = ref(null);

const trendPoints = computed(() => {
  if (!overview.value) return [];
  return range.value === '近30天' ? overview.value.trend30d : overview.value.trend7d;
});

const trendTotal = computed(() =>
  trendPoints.value.reduce((sum, point) => sum + point.count, 0)
);

const yMax = computed(() => {
  const max = trendPoints.value.reduce((top, point) => Math.max(top, point.count), 0);
  return max <= 4 ? 4 : Math.ceil(max / 4) * 4;
});

const yTicks = computed(() =>
  [1, 0.75, 0.5, 0.25, 0].map((ratioValue) => Math.round(yMax.value * ratioValue))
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

const stats = computed(() => {
  const data = overview.value;
  return [
    {
      label: '累计用户',
      value: data ? formatCount(data.totalUsers.value) : '--',
      trend: formatGrowth(data?.totalUsers.growth),
      down: (data?.totalUsers.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: User,
      color: 'purple',
    },
    {
      label: '本月咨询',
      value: data ? formatCount(data.monthConversations.value) : '--',
      trend: formatGrowth(data?.monthConversations.growth),
      down: (data?.monthConversations.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: ChatDotRound,
      color: 'blue',
    },
    {
      label: '知识文章',
      value: data ? formatCount(data.publishedArticles.value) : '--',
      trend: formatGrowth(data?.publishedArticles.growth),
      down: (data?.publishedArticles.growth ?? 0) < 0,
      trendLabel: '较上月',
      icon: Document,
      color: 'orange',
    },
    {
      label: '活跃率',
      value: data ? `${data.activeRate.value.toFixed(1)}%` : '--',
      trend: formatGrowth(data?.activeRate.growth, 'pt'),
      down: (data?.activeRate.growth ?? 0) < 0,
      trendLabel: '较上期',
      icon: TrendCharts,
      color: 'green',
    },
  ];
});

function formatCount(value) {
  return Number(value).toLocaleString('zh-CN');
}

function formatGrowth(growth, unit = '%') {
  if (growth === undefined || growth === null) return '--';
  const sign = growth > 0 ? '+' : '';
  return `${sign}${growth.toFixed(1)}${unit}`;
}

// 用中点控制点做平滑曲线，点太少时也不会出现夸张的弧度
function smoothPath(points) {
  if (!points.length) return '';
  const round = (value) => Math.round(value * 10) / 10;
  let path = `M${round(points[0].x)},${round(points[0].y)}`;
  for (let index = 1; index < points.length; index += 1) {
    const previous = points[index - 1];
    const current = points[index];
    const middle = round((previous.x + current.x) / 2);
    path += ` C${middle},${round(previous.y)} ${middle},${round(current.y)} ${round(current.x)},${round(current.y)}`;
  }
  return path;
}

function showXLabel(index) {
  const total = trendPoints.value.length;
  return total <= 7 || index % 5 === 0 || index === total - 1;
}

async function loadOverview() {
  loading.value = true;
  error.value = '';
  try {
    overview.value = await request('/admin/analysis/overview');
  } catch (requestError) {
    error.value = requestError.message || '数据加载失败';
  } finally {
    loading.value = false;
  }
}

async function refresh() {
  await loadOverview();
  if (!error.value) ElMessage.success('数据已更新');
}

onMounted(loadOverview);
</script>

<style scoped>
.page-heading {
  margin-bottom: 20px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}
.stat-card {
  position: relative;
  padding: 20px;
  border: 1px solid #e8edf5;
  border-radius: 14px;
  background: #fff;
}
.stat-icon {
  display: grid;
  width: 36px;
  height: 36px;
  margin-bottom: 14px;
  place-items: center;
  border-radius: 10px;
  font-size: 18px;
}
.purple {
  color: #6366f1;
  background: #eef2ff;
}
.blue {
  color: #0284c7;
  background: #e0f2fe;
}
.orange {
  color: #ea580c;
  background: #ffedd5;
}
.green {
  color: #059669;
  background: #d1fae5;
}
.stat-label {
  color: #64748b;
  font-size: 13px;
}
.stat-value {
  margin: 5px 0 8px;
  color: #1e293b;
  font-size: 25px;
  font-weight: 700;
}
.stat-trend {
  color: #10b981;
  font-size: 12px;
  font-weight: 600;
}
.stat-trend.down {
  color: #f97316;
}
.stat-trend span {
  margin-left: 4px;
  color: #94a3b8;
  font-weight: 400;
}
.content-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 20px;
  margin-bottom: 20px;
}
.chart {
  display: flex;
  height: 245px;
}
.y-axis {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 4px 12px 28px 0;
  color: #94a3b8;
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
  border-top: 1px dashed #e8edf5;
}
.line-chart {
  position: absolute;
  inset: 4px 0 28px;
  width: 100%;
  height: calc(100% - 32px);
  overflow: visible;
}
.x-axis {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  display: flex;
  justify-content: space-between;
  color: #94a3b8;
  font-size: 11px;
}
.empty-hint {
  margin: 12px 0 0;
  color: #94a3b8;
  font-size: 12px;
  text-align: center;
}
.load-error {
  margin-bottom: 20px;
}
@media (max-width: 1000px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 500px) {
  .stat-grid {
    gap: 10px;
  }
  .stat-card {
    padding: 14px;
  }
  .stat-value {
    font-size: 20px;
  }
}
</style>
