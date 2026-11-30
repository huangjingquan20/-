<template>
  <div class="mood-page">
    <div class="ambient-mesh" aria-hidden="true">
      <span class="orb orb-1" />
      <span class="orb orb-2" />
    </div>

    <header class="sanctuary-header">
      <router-link to="/" class="brand">
        <img src="/logo.jpg" alt="心晴助手" />
        <div>
          <strong>心晴助手</strong>
          <small>心灵晴雨手账</small>
        </div>
      </router-link>
      <nav>
        <router-link to="/">首页</router-link>
        <router-link to="/knowledge">知识库</router-link>
        <router-link to="/chat">AI 咨询</router-link>
        <router-link class="active" to="/mood">情绪手账</router-link>
        <button class="logout-btn" type="button" @click="logout">退出登录</button>
      </nav>
    </header>

    <main class="mood-main">
      <section class="hero-strip">
        <div>
          <span class="eyebrow">EMOTION WEATHER JOURNAL</span>
          <h1>记录每一次心跳与晴雨</h1>
          <p>把情绪具象成天气，你会更早看见自己的疲惫，也更容易珍藏那些微小的晴朗。</p>
        </div>
        <div class="kpi-strip">
          <div v-tilt="{ max: 4.5, scale: 1.02 }" class="kpi-pill">
            <span>连续打卡</span>
            <strong><CountUpNumber :value="overview?.streakDays ?? 0" /> <small>天</small></strong>
          </div>
          <div v-tilt="{ max: 4.5, scale: 1.02 }" class="kpi-pill">
            <span>近14天晴朗值</span>
            <strong><CountUpNumber :value="overview?.averageEnergy ?? null" /></strong>
          </div>
          <div v-tilt="{ max: 4.5, scale: 1.02 }" class="kpi-pill">
            <span>主导天气</span>
            <strong>{{ overview?.dominantMoodLabel || '尚未记录' }}</strong>
          </div>
          <div v-tilt="{ max: 4.5, scale: 1.02 }" class="kpi-pill">
            <span>累计心迹</span>
            <strong><CountUpNumber :value="overview?.totalCount ?? 0" /></strong>
          </div>
        </div>
      </section>

      <div class="mood-grid">
        <!-- 左侧：今日情绪打卡 -->
        <section class="glass-card checkin-card">
          <div class="card-head">
            <h2>此刻的心情像哪种天气？</h2>
            <span class="sub-badge">即时同步至个人心晴档案</span>
          </div>

          <div class="mood-selector">
            <button
              v-for="item in MOOD_OPTIONS"
              :key="item.code"
              v-tilt="{ max: 6, scale: 1.03 }"
              v-ripple
              type="button"
              class="mood-tile"
              :class="{ selected: form.moodCode === item.code }"
              :style="form.moodCode === item.code ? { background: item.bg, borderColor: item.color } : {}"
              @click="selectMood(item)"
            >
              <span class="tile-emoji">{{ item.emoji }}</span>
              <strong>{{ item.label }}</strong>
            </button>
          </div>

          <div class="intensity-row">
            <div class="field-label">
              <span>感受浓度</span>
              <b>{{ intensityText }}（{{ form.intensity }} / 5）</b>
            </div>
            <div class="intensity-dots">
              <button
                v-for="level in 5"
                :key="level"
                type="button"
                class="level-dot"
                :class="{ active: level <= form.intensity }"
                @click="form.intensity = level"
              >
                {{ level }}
              </button>
            </div>
          </div>

          <div class="tags-block">
            <span class="field-label">是什么影响了此刻的你？（可多选）</span>
            <div class="tag-pool">
              <button
                v-for="tag in MOOD_TAGS"
                :key="tag"
                type="button"
                class="tag-chip"
                :class="{ active: selectedTags.includes(tag) }"
                @click="toggleTag(tag)"
              >
                {{ tag }}
              </button>
            </div>
          </div>

          <div class="note-block">
            <span class="field-label">写一句给自己的心情随笔（可选）</span>
            <textarea
              v-model="form.note"
              rows="3"
              maxlength="500"
              placeholder="此刻发生了什么？或者想对自己说一句什么温柔的话..."
            />
          </div>

          <div class="checkin-actions">
            <button
              ref="submitBtnRef"
              v-ripple
              class="submit-mood-btn"
              type="button"
              :disabled="submitting"
              @click="submitMood"
            >
              {{ submitting ? '保存中…' : '✨ 记录此刻心情' }}
            </button>
            <button v-ripple class="chat-link-btn" type="button" @click="talkAboutCurrentMood">
              带着此刻心情去聊一聊 →
            </button>
          </div>

          <!-- 打卡庆祝微粒子层 -->
          <div class="spark-layer" aria-hidden="true">
            <span
              v-for="sp in sparks"
              :key="sp.id"
              class="mood-spark"
              :style="{
                left: `${sp.x}px`,
                top: `${sp.y}px`,
                '--tx': `${sp.tx}px`,
                '--ty': `${sp.ty}px`,
                background: sp.color,
              }"
            />
          </div>
        </section>

        <!-- 右侧：14天情绪晴朗星图 + 分布 -->
        <section class="right-column">
          <div class="glass-card chart-card">
            <div class="card-head">
              <div>
                <h2>近 14 天心灵晴朗曲线</h2>
                <p class="card-desc">基于每日情绪基调与强度自动计算（0~100）</p>
              </div>
              <span v-if="hoveredPoint" class="hover-readout">
                {{ hoveredPoint.label }} · {{ hoveredPoint.moodLabel }}
                <b v-if="hoveredPoint.count">({{ hoveredPoint.energyScore }}分)</b>
              </span>
            </div>

            <div class="trend-canvas">
              <svg viewBox="0 0 640 190" class="mood-svg" preserveAspectRatio="none">
                <defs>
                  <linearGradient id="moodAreaGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stop-color="#3a9486" stop-opacity="0.32" />
                    <stop offset="100%" stop-color="#3a9486" stop-opacity="0.01" />
                  </linearGradient>
                </defs>
                <line v-for="y in [30, 80, 130, 175]" :key="y" x1="16" :y1="y" x2="624" :y2="y" stroke="rgba(58,148,134,0.1)" stroke-dasharray="4 4" />
                <path v-if="svgArea" :d="svgArea" fill="url(#moodAreaGrad)" class="mood-area-fade" />
                <path
                  v-if="svgLine"
                  :key="curveKey"
                  :d="svgLine"
                  fill="none"
                  stroke="#3a9486"
                  stroke-width="3.2"
                  stroke-linecap="round"
                  class="mood-line-draw"
                />
                <g v-for="pt in plotPoints" :key="pt.date">
                  <circle
                    v-if="pt.count > 0"
                    :cx="pt.x"
                    :cy="pt.y"
                    r="6"
                    :fill="findMoodMeta(pt.moodCode).color"
                    stroke="#fff"
                    stroke-width="2.5"
                    class="plot-dot"
                    @mouseenter="hoveredPoint = pt"
                    @mouseleave="hoveredPoint = null"
                  />
                </g>
              </svg>

              <div class="day-cells">
                <div
                  v-for="pt in overview?.dailyTrend || []"
                  :key="pt.date"
                  class="day-cell"
                  @mouseenter="hoveredPoint = pt"
                  @mouseleave="hoveredPoint = null"
                >
                  <span
                    class="cell-orb"
                    :style="pt.count ? { background: findMoodMeta(pt.moodCode).bg, borderColor: findMoodMeta(pt.moodCode).color } : {}"
                  >
                    {{ pt.count ? findMoodMeta(pt.moodCode).emoji : '·' }}
                  </span>
                  <small>{{ pt.label }}</small>
                </div>
              </div>
            </div>
          </div>

          <div class="glass-card dist-card">
            <div class="card-head">
              <h2>近期情绪光谱</h2>
            </div>
            <div v-if="overview?.distribution?.length" class="dist-list">
              <div v-for="item in overview.distribution" :key="item.code" class="dist-row">
                <span class="dist-name">
                  {{ findMoodMeta(item.code).emoji }} {{ item.label }}
                </span>
                <div class="dist-bar-track">
                  <div
                    class="dist-bar-fill"
                    :style="{
                      width: `${item.percentage}%`,
                      background: findMoodMeta(item.code).color,
                    }"
                  />
                </div>
                <small>{{ item.count }} 次 ({{ item.percentage }}%)</small>
              </div>
            </div>
            <p v-else class="empty-soft">记录第一条心情后，这里会慢慢亮起你的专属情绪光谱。</p>
          </div>
        </section>
      </div>

      <!-- 底部：历史心迹卡片流 -->
      <section class="glass-card timeline-card">
        <div class="card-head">
          <h2>最近心迹回放</h2>
          <span class="sub-badge">点击任意心迹可直接带入 AI 深度对话</span>
        </div>

        <div v-if="overview?.records?.length" class="record-grid">
          <article
            v-for="rec in overview.records"
            :key="rec.id"
            v-tilt="{ max: 3, scale: 1.01 }"
            class="record-item"
          >
            <div class="record-top">
              <span
                class="record-mood-pill"
                :style="{ background: findMoodMeta(rec.moodCode).bg, color: '#1f333a' }"
              >
                {{ findMoodMeta(rec.moodCode).emoji }} {{ rec.moodLabel }} · 强度 {{ rec.intensity }}
              </span>
              <div class="record-meta-right">
                <small>{{ formatDateTime(rec.createdAt) }}</small>
                <button class="del-btn" type="button" title="删除记录" @click="removeRecord(rec.id)">
                  ×
                </button>
              </div>
            </div>
            <p v-if="rec.note" class="record-note">{{ rec.note }}</p>
            <p v-else class="record-note muted-note">（安静打卡，没有留下文字）</p>
            <div class="record-foot">
              <div class="record-tags">
                <span v-for="t in splitTags(rec.tags)" :key="t">#{{ t }}</span>
              </div>
              <button class="ask-ai-link" type="button" @click="talkAboutRecord(rec)">
                找心晴聊聊这条心事 →
              </button>
            </div>
          </article>
        </div>
        <el-empty v-else description="还没有情绪记录，快在上方完成今天的第一笔心情晴雨表吧" />
      </section>
    </main>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import CountUpNumber from '../components/CountUpNumber.vue';
import {
  createMoodLog,
  deleteMoodLog,
  fetchMoodOverview,
  logout as logoutRequest,
} from '../utils/api';
import { findMoodMeta, MOOD_OPTIONS, MOOD_TAGS } from '../utils/sanctuaryData';
import { soundscape } from '../utils/soundscape';

const router = useRouter();
const overview = ref(null);
const submitting = ref(false);
const hoveredPoint = ref(null);

const form = reactive({
  moodCode: 'calm',
  moodLabel: '林间平和',
  intensity: 3,
  note: '',
});
const selectedTags = ref(['独处时光']);

const intensityText = computed(() => {
  return ['极轻', '轻微', '明显', '强烈', '满格'][form.intensity - 1] || '明显';
});

function selectMood(item) {
  form.moodCode = item.code;
  form.moodLabel = item.label;
}

function toggleTag(tag) {
  const idx = selectedTags.value.indexOf(tag);
  if (idx >= 0) {
    selectedTags.value.splice(idx, 1);
  } else if (selectedTags.value.length < 4) {
    selectedTags.value.push(tag);
  } else {
    ElMessage.info('最多选择 4 个标签');
  }
}

const plotPoints = computed(() => {
  const trend = overview.value?.dailyTrend || [];
  if (!trend.length) return [];
  const left = 24;
  const right = 616;
  const step = trend.length > 1 ? (right - left) / (trend.length - 1) : 0;
  return trend.map((pt, index) => ({
    ...pt,
    x: Math.round(left + index * step),
    y: pt.count > 0 ? Math.round(172 - (pt.energyScore / 100) * 140) : 172,
  }));
});

const activePlotPoints = computed(() => plotPoints.value.filter((p) => p.count > 0));

const svgLine = computed(() => {
  const pts = activePlotPoints.value;
  if (pts.length < 2) return '';
  let d = `M${pts[0].x},${pts[0].y}`;
  for (let i = 1; i < pts.length; i += 1) {
    const prev = pts[i - 1];
    const curr = pts[i];
    const midX = (prev.x + curr.x) / 2;
    d += ` C${midX},${prev.y} ${midX},${curr.y} ${curr.x},${curr.y}`;
  }
  return d;
});

const svgArea = computed(() => {
  const pts = activePlotPoints.value;
  if (pts.length < 2 || !svgLine.value) return '';
  return `${svgLine.value} L${pts[pts.length - 1].x},176 L${pts[0].x},176 Z`;
});

function splitTags(str) {
  return (str || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

function formatDateTime(value) {
  if (!value) return '';
  return new Date(value).toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

const submitBtnRef = ref(null);
const sparks = ref([]);
const curveKey = ref(0);
let sparkSeq = 1;
let sparkTimer = null;

function burstMoodSparks() {
  const btn = submitBtnRef.value;
  if (!btn) return;
  const rect = btn.getBoundingClientRect();
  const cx = rect.left + rect.width / 2;
  const cy = rect.top + rect.height / 2;
  const palette = [findMoodMeta(form.moodCode).color, '#3a9486', '#e6a637', '#78cfc0', '#fcd34d'];
  const batch = Array.from({ length: 16 }, (_, i) => {
    const angle = (Math.PI * 2 * i) / 16 + (Math.random() - 0.5) * 0.35;
    const dist = 46 + Math.random() * 68;
    return {
      id: sparkSeq++,
      x: cx,
      y: cy,
      tx: Math.round(Math.cos(angle) * dist),
      ty: Math.round(Math.sin(angle) * dist - 14),
      color: palette[i % palette.length],
    };
  });
  sparks.value = batch;
  window.clearTimeout(sparkTimer);
  sparkTimer = window.setTimeout(() => {
    sparks.value = [];
  }, 820);
}

async function loadOverview() {
  try {
    overview.value = await fetchMoodOverview(14);
    curveKey.value += 1;
  } catch (err) {
    ElMessage.error(err.message || '情绪手账加载失败');
  }
}

async function submitMood() {
  submitting.value = true;
  try {
    await createMoodLog({
      moodCode: form.moodCode,
      moodLabel: form.moodLabel,
      intensity: form.intensity,
      tags: selectedTags.value.join(','),
      note: form.note.trim(),
    });
    burstMoodSparks();
    soundscape.playChime(528, 1.4);
    ElMessage.success('今日情绪已温柔收录 ✨');
    form.note = '';
    await loadOverview();
  } catch (err) {
    ElMessage.error(err.message || '保存失败');
  } finally {
    submitting.value = false;
  }
}

onUnmounted(() => {
  window.clearTimeout(sparkTimer);
});

async function removeRecord(id) {
  try {
    await ElMessageBox.confirm('确定删除这条情绪记录吗？', '删除心迹', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
    await deleteMoodLog(id);
    ElMessage.success('已删除');
    await loadOverview();
  } catch {
    // 取消或报错忽略
  }
}

function talkAboutCurrentMood() {
  const meta = findMoodMeta(form.moodCode);
  const tagText = selectedTags.value.length ? `（和${selectedTags.value.join('、')}有关）` : '';
  const text = form.note.trim()
    ? `我现在感觉「${meta.label}」${tagText}：${form.note.trim()}`
    : `${meta.prompt}${tagText}`;
  router.push({ path: '/chat', query: { ask: text, mood: form.moodCode } });
}

function talkAboutRecord(rec) {
  const text = rec.note
    ? `我想聊聊之前记录的一件事，那时候我感觉「${rec.moodLabel}」：${rec.note}`
    : `之前我记录过一次「${rec.moodLabel}」的心情，想和你聊聊这种感受。`;
  router.push({ path: '/chat', query: { ask: text, mood: rec.moodCode } });
}

async function logout() {
  await logoutRequest();
  router.replace('/');
}

onMounted(loadOverview);
</script>

<style scoped>
.mood-page {
  position: relative;
  min-height: 100vh;
  overflow-x: hidden;
  background: linear-gradient(160deg, #f3faf8 0%, #f9fbfa 52%, #fefaf0 100%);
}
.ambient-mesh {
  position: fixed;
  inset: 0;
  pointer-events: none;
  z-index: 0;
}
.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  opacity: 0.45;
  animation: xqAuraDrift 18s ease-in-out infinite;
}
.orb-1 {
  width: 440px;
  height: 440px;
  top: -120px;
  right: -80px;
  background: #b7eae0;
}
.orb-2 {
  width: 380px;
  height: 380px;
  bottom: -100px;
  left: -80px;
  background: #fce4b8;
  animation-delay: -6s;
}

.sanctuary-header {
  position: sticky;
  top: 0;
  z-index: 10;
  height: 76px;
  padding: 0 max(6.5vw, 28px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: rgba(255, 255, 255, 0.78);
  backdrop-filter: blur(18px);
  border-bottom: 1px solid rgba(58, 148, 134, 0.1);
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--xq-ink);
  text-decoration: none;
  font-size: 20px;
  letter-spacing: -0.2px;
}
.brand img {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  object-fit: cover;
  box-shadow: 0 4px 14px rgba(42, 118, 108, 0.16);
}
.brand strong {
  display: block;
  font-size: 20px;
}
.brand small {
  display: none;
}
.sanctuary-header nav {
  display: flex;
  align-items: center;
  gap: 30px;
}
.sanctuary-header nav a {
  color: #3b535b;
  text-decoration: none;
  font-size: 14.5px;
  font-weight: 500;
  transition: color 0.2s;
}
.sanctuary-header nav a:hover,
.sanctuary-header nav a.active {
  color: #2b7f73;
}
.logout-btn {
  padding: 8px 18px;
  border: 1px solid rgba(58, 148, 134, 0.2);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(8px);
  color: #2e665f;
  font-size: 13.5px;
  cursor: pointer;
  transition: background 0.2s;
}
.logout-btn:hover {
  background: rgba(255, 255, 255, 0.95);
}

.mood-main {
  position: relative;
  z-index: 1;
  max-width: 1220px;
  margin: 0 auto;
  padding: 28px 24px 56px;
}

.hero-strip {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 24px;
  flex-wrap: wrap;
}
.eyebrow {
  font-size: 11px;
  letter-spacing: 2.2px;
  color: var(--xq-teal);
  font-weight: 700;
}
.hero-strip h1 {
  margin: 6px 0 8px;
  font-size: 30px;
  color: var(--xq-ink);
}
.hero-strip p {
  margin: 0;
  color: var(--xq-ink-soft);
  font-size: 14px;
}
.kpi-strip {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.kpi-pill {
  min-width: 118px;
  padding: 12px 16px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid var(--xq-border);
  box-shadow: var(--xq-shadow-sm);
}
.kpi-pill span {
  display: block;
  font-size: 11px;
  color: var(--xq-muted);
}
.kpi-pill strong {
  display: block;
  margin-top: 4px;
  font-size: 20px;
  color: var(--xq-teal-deep);
}
.kpi-pill small {
  font-size: 12px;
  font-weight: 400;
}

.mood-grid {
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  gap: 20px;
  margin-bottom: 22px;
}
.right-column {
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.glass-card {
  padding: 24px;
  border-radius: 22px;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(18px);
  border: 1px solid rgba(58, 148, 134, 0.14);
  box-shadow: var(--xq-shadow-sm);
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}
.card-head h2 {
  margin: 0;
  font-size: 17px;
  color: var(--xq-ink);
}
.card-desc {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--xq-muted);
}
.sub-badge {
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--xq-teal-tint);
  color: var(--xq-teal-deep);
  font-size: 11px;
}

.mood-selector {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-bottom: 18px;
}
.mood-tile {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 14px 8px;
  border-radius: 16px;
  border: 1.5px solid rgba(58, 148, 134, 0.12);
  background: #fbfefd;
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
}
.mood-tile:hover {
  transform: translateY(-2px);
}
.mood-tile.selected {
  box-shadow: 0 10px 22px rgba(45, 118, 108, 0.14);
}
.tile-emoji {
  font-size: 26px;
}
.mood-tile strong {
  font-size: 13px;
  color: var(--xq-ink);
}

.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  color: var(--xq-ink-soft);
  margin-bottom: 8px;
}
.field-label b {
  color: var(--xq-teal-deep);
}
.intensity-row {
  margin-bottom: 16px;
}
.intensity-dots {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 8px;
}
.level-dot {
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--xq-border);
  background: #f8fcfa;
  color: var(--xq-muted);
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}
.level-dot.active {
  background: linear-gradient(135deg, #43a192, #2e7f74);
  color: #fff;
  border-color: transparent;
}

.tags-block {
  margin-bottom: 16px;
}
.tag-pool {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}
.tag-chip {
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid var(--xq-border);
  background: #fff;
  color: var(--xq-ink-soft);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.tag-chip.active {
  background: var(--xq-teal-soft);
  border-color: var(--xq-teal);
  color: var(--xq-teal-deep);
  font-weight: 600;
}

.note-block textarea {
  width: 100%;
  padding: 12px 14px;
  border-radius: 14px;
  border: 1px solid var(--xq-border);
  background: #fafdfb;
  resize: none;
  outline: 0;
  color: var(--xq-ink);
  font-size: 13.5px;
  line-height: 1.65;
}
.note-block textarea:focus {
  border-color: var(--xq-teal);
  box-shadow: 0 0 0 3px rgba(58, 148, 134, 0.14);
}

.checkin-actions {
  margin-top: 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.submit-mood-btn {
  padding: 11px 24px;
  border-radius: 999px;
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, #43a192, #2b7b70);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 10px 24px rgba(43, 123, 112, 0.26);
  transition: transform 0.15s;
}
.submit-mood-btn:hover {
  transform: translateY(-1px);
}
.chat-link-btn {
  padding: 9px 16px;
  border-radius: 999px;
  border: 1px solid rgba(58, 148, 134, 0.28);
  background: transparent;
  color: var(--xq-teal-deep);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.hover-readout {
  padding: 4px 12px;
  border-radius: 999px;
  background: var(--xq-amber-soft);
  color: #8c5d12;
  font-size: 12px;
}
.mood-svg {
  width: 100%;
  height: 170px;
  display: block;
}
.plot-dot {
  cursor: pointer;
  transition: r 0.2s;
}
.day-cells {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(14, 1fr);
  gap: 4px;
}
.day-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.cell-orb {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 1px solid rgba(58, 148, 134, 0.15);
  background: #f3f7f6;
  display: grid;
  place-items: center;
  font-size: 13px;
}
.day-cell small {
  font-size: 9.5px;
  color: var(--xq-muted);
}

.dist-list {
  display: flex;
  flex-direction: column;
  gap: 11px;
}
.dist-row {
  display: grid;
  grid-template-columns: 112px 1fr 84px;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}
.dist-bar-track {
  height: 9px;
  border-radius: 999px;
  background: #edf4f2;
  overflow: hidden;
}
.dist-bar-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 0.5s ease;
}
.dist-row small {
  text-align: right;
  color: var(--xq-muted);
  font-size: 11.5px;
}
.empty-soft {
  color: var(--xq-muted);
  font-size: 13px;
  margin: 0;
}

.record-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
.record-item {
  padding: 16px 18px;
  border-radius: 16px;
  background: #fbfefd;
  border: 1px solid rgba(58, 148, 134, 0.12);
  display: flex;
  flex-direction: column;
  gap: 10px;
  transition: transform 0.2s, box-shadow 0.2s;
}
.record-item:hover {
  transform: translateY(-2px);
  box-shadow: var(--xq-shadow-sm);
}
.record-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.record-mood-pill {
  padding: 4px 11px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}
.record-meta-right {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--xq-muted);
  font-size: 11.5px;
}
.del-btn {
  border: 0;
  background: transparent;
  color: #b0bec2;
  font-size: 16px;
  cursor: pointer;
  line-height: 1;
}
.del-btn:hover {
  color: #ef4444;
}
.record-note {
  margin: 0;
  color: var(--xq-ink);
  font-size: 13.5px;
  line-height: 1.7;
}
.muted-note {
  color: var(--xq-muted);
  font-style: italic;
}
.record-foot {
  margin-top: auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.record-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.record-tags span {
  font-size: 11px;
  color: var(--xq-teal-deep);
  background: var(--xq-teal-tint);
  padding: 2px 8px;
  border-radius: 999px;
}
.ask-ai-link {
  border: 0;
  background: transparent;
  color: var(--xq-teal);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}
.mood-line-draw {
  stroke-dasharray: 1600;
  stroke-dashoffset: 1600;
  animation: xqDrawPath 1.15s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
.mood-area-fade {
  animation: xqAreaFadeIn 0.9s ease both;
}
@keyframes xqAreaFadeIn {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}
.spark-layer {
  position: fixed;
  inset: 0;
  pointer-events: none;
  z-index: 9998;
}
.mood-spark {
  position: fixed;
  width: 8px;
  height: 8px;
  margin-left: -4px;
  margin-top: -4px;
  border-radius: 50%;
  box-shadow: 0 0 10px rgba(58, 148, 134, 0.35);
  animation: xqMoodSpark 0.78s cubic-bezier(0.16, 1, 0.3, 1) forwards;
}
@keyframes xqMoodSpark {
  0% {
    transform: translate3d(0, 0, 0) scale(1);
    opacity: 1;
  }
  100% {
    transform: translate3d(var(--tx), var(--ty), 0) scale(0.2);
    opacity: 0;
  }
}
.ask-ai-link:hover {
  color: var(--xq-teal-deep);
}

@media (max-width: 960px) {
  .mood-grid,
  .record-grid {
    grid-template-columns: 1fr;
  }
  .day-cells {
    grid-template-columns: repeat(7, 1fr);
  }
}
</style>
