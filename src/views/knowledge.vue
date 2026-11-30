<template>
  <div class="knowledge-page">
    <header class="public-header">
      <router-link to="/" class="brand">
        <img src="/logo.jpg" alt="心晴助手 Logo" />
        <strong>心晴助手</strong>
      </router-link>
      <nav>
        <router-link to="/">首页</router-link>
        <router-link class="active" to="/knowledge">知识库</router-link>
        <router-link v-if="auth" to="/chat">AI 咨询</router-link>
        <router-link v-if="auth" to="/mood">情绪手账</router-link>
        <template v-if="auth">
          <button class="logout" type="button" @click="logout">退出登录</button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link class="register" to="/register">注册</router-link>
        </template>
      </nav>
    </header>

    <main class="knowledge-main">
      <!-- 顶部标题与搜索 -->
      <section class="page-head">
        <div class="head-copy">
          <h1>心理健康知识库</h1>
          <p>收录 {{ articles.length }} 篇实用心理科普，涵盖情绪管理、压力缓解、睡眠调适与人际边界。</p>
        </div>
        <div class="search-box">
          <el-input
            v-model="keyword"
            size="large"
            clearable
            :prefix-icon="Search"
            placeholder="搜索标题、标签或关键词…"
          />
        </div>
      </section>

      <!-- 分类过滤条 -->
      <div class="category-bar">
        <button
          v-ripple
          type="button"
          class="cat-tab"
          :class="{ active: !category }"
          @click="category = ''"
        >
          全部 <span>{{ articles.length }}</span>
        </button>
        <button
          v-for="item in categories"
          :key="item"
          v-ripple
          type="button"
          class="cat-tab"
          :class="{ active: category === item }"
          @click="category = item"
        >
          {{ item }} <span>{{ countByCategory(item) }}</span>
        </button>
      </div>

      <!-- 骨架加载态 -->
      <div v-if="loading" class="skeleton-grid">
        <el-skeleton v-for="n in 6" :key="n" animated class="skeleton-card">
          <template #template>
            <el-skeleton-item variant="image" style="width: 100%; height: 170px; border-radius: 12px" />
            <div style="padding: 16px 4px 4px">
              <el-skeleton-item variant="h3" style="width: 75%" />
              <el-skeleton-item variant="text" style="width: 95%; margin-top: 10px" />
              <el-skeleton-item variant="text" style="width: 50%; margin-top: 8px" />
            </div>
          </template>
        </el-skeleton>
      </div>

      <template v-else-if="visibleArticles.length">
        <!-- 精选头条卡片（仅在「全部」且未输入搜索词时展示） -->
        <article
          v-if="featuredArticle"
          v-tilt="{ max: 2.6, scale: 1.008 }"
          v-ripple
          class="featured-card card-reveal"
          @click="openArticle(featuredArticle)"
        >
          <div class="featured-cover">
            <img v-if="featuredArticle.cover" :src="featuredArticle.cover" alt="" />
            <div v-else class="cover-placeholder">{{ featuredArticle.category }}</div>
          </div>
          <div class="featured-body">
            <div class="meta-line">
              <span class="cat-pill">{{ featuredArticle.category }}</span>
              <span class="meta-dot">精选阅读</span>
              <span class="meta-dot">约 {{ estimateReadMins(featuredArticle) }} 分钟</span>
              <span class="meta-dot">{{ featuredArticle.views || 0 }} 次阅读</span>
            </div>
            <h2>{{ featuredArticle.title }}</h2>
            <p class="featured-summary">
              {{ featuredArticle.summary || '探索温柔且科学的心理自我照顾方法。' }}
            </p>
            <div class="featured-foot">
              <div class="tag-list">
                <span v-for="t in featuredArticle.tags.slice(0, 4)" :key="t">{{ t }}</span>
              </div>
              <span class="read-more">阅读全文 →</span>
            </div>
          </div>
        </article>

        <!-- 文章列表网格 -->
        <div class="article-grid">
          <article
            v-for="(item, idx) in gridArticles"
            :key="item.id"
            v-tilt="{ max: 3.8, scale: 1.015 }"
            v-ripple
            class="article-card card-reveal"
            :style="{ '--stagger': `${Math.min(idx, 8) * 55}ms` }"
            @click="openArticle(item)"
          >
            <div class="card-cover">
              <img v-if="item.cover" :src="item.cover" alt="" />
              <div v-else class="cover-placeholder">{{ item.category || '心晴专栏' }}</div>
              <span class="cover-cat">{{ item.category }}</span>
            </div>
            <div class="card-body">
              <h3>{{ item.title }}</h3>
              <p class="card-summary">
                {{ item.summary || '点击查看完整内容，了解实用的心理调节方法。' }}
              </p>
              <div v-if="item.tags.length" class="tag-list compact">
                <span v-for="t in item.tags.slice(0, 3)" :key="t">{{ t }}</span>
              </div>
              <div class="card-foot">
                <small>约 {{ estimateReadMins(item) }} 分钟 · {{ item.views || 0 }} 阅读</small>
                <span class="read-more">阅读 →</span>
              </div>
            </div>
          </article>
        </div>
      </template>

      <div v-else class="empty-state">
        <el-empty description="没有找到匹配的文章，试试换个关键词" />
        <el-button v-if="keyword || category" plain @click="resetFilters">查看全部文章</el-button>
      </div>
    </main>

    <!-- 右侧滑出式杂志阅读抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :size="drawerWidth"
      :with-header="false"
      class="reader-drawer"
      destroy-on-close
    >
      <div v-if="current" class="reader-shell">
        <div class="reader-progress">
          <div class="reader-progress-fill" :style="{ width: `${readProgress}%` }" />
        </div>

        <header class="reader-topbar">
          <span class="cat-pill">{{ current.category }}</span>
          <div class="reader-controls">
            <div class="font-switcher" aria-label="字号调节">
              <button
                v-for="size in FONT_SIZES"
                :key="size.key"
                type="button"
                :class="{ active: fontSize === size.key }"
                @click="fontSize = size.key"
              >
                {{ size.label }}
              </button>
            </div>
            <button class="close-drawer" type="button" aria-label="关闭阅读" @click="drawerVisible = false">
              ✕
            </button>
          </div>
        </header>

        <div ref="readerScrollRef" class="reader-scroll" @scroll="onReaderScroll">
          <article class="reader-article" :class="`font-${fontSize}`">
            <h1>{{ current.title }}</h1>
            <div class="reader-submeta">
              <span>作者：{{ current.author || '心晴专栏' }}</span>
              <span>·</span>
              <span>约 {{ estimateReadMins(current) }} 分钟阅读</span>
              <span>·</span>
              <span>{{ current.views || 0 }} 次阅读</span>
            </div>

            <div v-if="readerTags.length" class="tag-list reader-tags">
              <span v-for="t in readerTags" :key="t"># {{ t }}</span>
            </div>

            <p v-if="current.summary" class="reader-lead">{{ current.summary }}</p>

            <div class="reader-content">
              {{ current.content || current.summary || '暂无文章正文' }}
            </div>
          </article>
        </div>

        <footer class="reader-footer">
          <span class="footer-hint">读完有共鸣或想结合自身情况聊一聊？</span>
          <button v-ripple class="ask-ai-btn" type="button" @click="askAiAboutArticle">
            和心晴聊聊这篇内容 →
          </button>
        </footer>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Search } from '@element-plus/icons-vue';
import { fetchCategories, getAuth, logout as logoutRequest, request } from '../utils/api';

const router = useRouter();
const auth = ref(getAuth());
const articles = ref([]);
const categories = ref([]);
const keyword = ref('');
const category = ref('');
const loading = ref(false);

const drawerVisible = ref(false);
const current = ref(null);
const readerScrollRef = ref(null);
const readProgress = ref(0);
const fontSize = ref('md');

const FONT_SIZES = [
  { key: 'sm', label: '小' },
  { key: 'md', label: '中' },
  { key: 'lg', label: '大' },
];

const drawerWidth = computed(() =>
  typeof window !== 'undefined' && window.innerWidth < 740 ? '100%' : '680px'
);

const visibleArticles = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return articles.value.filter((item) => {
    const catMatch = !category.value || item.category === category.value;
    if (!catMatch) return false;
    if (!kw) return true;
    const text = `${item.title || ''} ${item.category || ''} ${item.summary || ''} ${(item.tags || []).join(' ')}`.toLowerCase();
    return text.includes(kw);
  });
});

// 仅在无筛选条件下将阅读量最高的一篇作为顶部头条展示
const featuredArticle = computed(() => {
  if (category.value || keyword.value.trim() || visibleArticles.value.length < 4) {
    return null;
  }
  return [...visibleArticles.value].sort((a, b) => (b.views || 0) - (a.views || 0))[0];
});

const gridArticles = computed(() => {
  if (!featuredArticle.value) return visibleArticles.value;
  return visibleArticles.value.filter((item) => item.id !== featuredArticle.value.id);
});

const readerTags = computed(() => {
  if (!current.value?.tags) return [];
  if (Array.isArray(current.value.tags)) return current.value.tags;
  return String(current.value.tags)
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
});

function countByCategory(cat) {
  return articles.value.filter((a) => a.category === cat).length;
}

function estimateReadMins(article) {
  const len = (article?.content || article?.summary || '').length;
  return Math.max(1, Math.round(len / 320));
}

function resetFilters() {
  keyword.value = '';
  category.value = '';
}

function onReaderScroll() {
  const el = readerScrollRef.value;
  if (!el) return;
  const max = el.scrollHeight - el.clientHeight;
  readProgress.value = max <= 0 ? 100 : Math.min(100, Math.round((el.scrollTop / max) * 100));
}

async function openArticle(article) {
  current.value = article;
  readProgress.value = 0;
  drawerVisible.value = true;
  try {
    const detail = await request(`/knowledge/article/${article.id}`, { auth: false });
    if (detail) {
      current.value = detail;
      article.views = (detail.views || 0) + 1;
    }
  } catch {
    // 使用列表数据兜底展示
  }
}

function askAiAboutArticle() {
  if (!current.value) return;
  const prompt = `我刚阅读了知识库里的《${current.value.title}》，想结合自己最近的感受和你聊一聊。`;
  drawerVisible.value = false;
  if (!auth.value?.token) {
    router.push({
      path: '/login',
      query: { redirect: `/chat?ask=${encodeURIComponent(prompt)}` },
    });
    return;
  }
  router.push({ path: '/chat', query: { ask: prompt } });
}

async function logout() {
  await logoutRequest();
  auth.value = null;
  router.replace('/');
}

async function loadArticles() {
  loading.value = true;
  try {
    const list = await request('/knowledge/article/published', { auth: false });
    articles.value = (list || []).map((item) => ({
      ...item,
      tags: item.tags
        ? String(item.tags)
            .split(',')
            .map((s) => s.trim())
            .filter(Boolean)
        : [],
    }));
  } catch (error) {
    ElMessage.error(error.message || '文章加载失败');
  } finally {
    loading.value = false;
  }
}

async function loadCategories() {
  try {
    categories.value = await fetchCategories();
  } catch {
    categories.value = [];
  }
}

onMounted(() => {
  loadArticles();
  loadCategories();
});
</script>

<style scoped>
.knowledge-page {
  min-height: 100vh;
  background: #f7faf9;
  color: #1f333a;
}

.public-header {
  position: sticky;
  top: 0;
  z-index: 20;
  height: 76px;
  padding: 0 max(6.5vw, 28px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(16px);
  border-bottom: 1px solid #e8f0ee;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #1f333a;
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
.public-header nav {
  display: flex;
  align-items: center;
  gap: 30px;
}
.public-header nav a {
  color: #3b535b;
  text-decoration: none;
  font-size: 14.5px;
  font-weight: 500;
  transition: color 0.2s;
}
.public-header nav a:hover,
.public-header nav a.active {
  color: #2b7f73;
}
.logout {
  padding: 8px 18px;
  border: 1px solid rgba(58, 148, 134, 0.2);
  border-radius: 999px;
  color: #2e665f;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(8px);
  font-size: 13.5px;
  cursor: pointer;
  transition: background 0.2s;
}
.logout:hover {
  background: rgba(255, 255, 255, 0.95);
}
.register {
  padding: 9px 22px;
  border-radius: 999px;
  color: #fff !important;
  background: #3a9486;
  box-shadow: 0 6px 18px rgba(58, 148, 134, 0.24);
}

.knowledge-main {
  max-width: 1160px;
  margin: 0 auto;
  padding: 40px 24px 72px;
}

/* 顶部标题区 */
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 28px;
  flex-wrap: wrap;
}
.head-copy h1 {
  margin: 0 0 8px;
  font-size: 32px;
  font-weight: 700;
  letter-spacing: -0.6px;
  color: #1a2e35;
}
.head-copy p {
  margin: 0;
  font-size: 14.5px;
  color: #6b8289;
}
.search-box {
  width: min(100%, 340px);
}
.search-box :deep(.el-input__wrapper) {
  border-radius: 999px;
  padding: 2px 16px;
  box-shadow: 0 0 0 1px #dce8e5 inset;
  background: #fff;
}

/* 分类标签栏 */
.category-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 24px;
  margin-bottom: 28px;
  border-bottom: 1px solid #e6efed;
}
.cat-tab {
  padding: 7px 16px;
  border-radius: 999px;
  border: 1px solid transparent;
  background: transparent;
  color: #5b7279;
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.18s;
}
.cat-tab span {
  margin-left: 4px;
  font-size: 12px;
  opacity: 0.6;
}
.cat-tab:hover {
  background: #eef6f4;
  color: #246f65;
}
.cat-tab.active {
  background: #3a9486;
  color: #fff;
}
.cat-tab.active span {
  opacity: 0.85;
}

/* 骨架屏 */
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}
.skeleton-card {
  padding: 12px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #ebf1ef;
}

/* 精选头条卡片 */
.featured-card {
  display: grid;
  grid-template-columns: 1.08fr 1fr;
  gap: 0;
  margin-bottom: 32px;
  border-radius: 20px;
  overflow: hidden;
  background: #fff;
  border: 1px solid #e6efed;
  box-shadow: 0 8px 28px rgba(26, 62, 57, 0.05);
  cursor: pointer;
  transition: transform 0.22s, box-shadow 0.22s;
}
.featured-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 16px 40px rgba(26, 62, 57, 0.09);
}
.featured-cover {
  position: relative;
  min-height: 290px;
  overflow: hidden;
  background: linear-gradient(135deg, #d7ede7, #f1f8f6);
}
.featured-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.55s ease;
}
.featured-card:hover .featured-cover img {
  transform: scale(1.04);
}
.featured-body {
  display: flex;
  flex-direction: column;
  padding: 32px 34px;
}
.meta-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}
.cat-pill {
  padding: 4px 11px;
  border-radius: 999px;
  background: #eaf5f3;
  color: #277368;
  font-size: 12px;
  font-weight: 600;
}
.meta-dot {
  font-size: 12px;
  color: #8aa0a6;
}
.featured-body h2 {
  margin: 0 0 14px;
  font-size: 24px;
  line-height: 1.4;
  color: #192d34;
}
.featured-summary {
  margin: 0 0 22px;
  color: #587077;
  font-size: 14.5px;
  line-height: 1.8;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.featured-foot {
  margin-top: auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

/* 三列网格卡片 */
.article-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}
.article-card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #e8f0ee;
  box-shadow: 0 4px 16px rgba(26, 62, 57, 0.04);
  cursor: pointer;
  transition: transform 0.22s, box-shadow 0.22s, border-color 0.22s;
}
.article-card:hover {
  transform: translateY(-4px);
  border-color: #c5e0da;
  box-shadow: 0 14px 32px rgba(26, 62, 57, 0.08);
}
.card-cover {
  position: relative;
  aspect-ratio: 16 / 10;
  overflow: hidden;
  background: linear-gradient(135deg, #dff0eb, #f3f9f7);
}
.card-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.5s ease;
}
.article-card:hover .card-cover img {
  transform: scale(1.04);
}
.cover-placeholder {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  color: #548c82;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 1px;
}
.cover-cat {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.92);
  color: #246f65;
  font-size: 11px;
  font-weight: 600;
}
.card-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 18px 20px 18px;
}
.card-body h3 {
  margin: 0 0 8px;
  font-size: 17px;
  line-height: 1.45;
  color: #1c3138;
}
.card-summary {
  margin: 0 0 14px;
  color: #637b82;
  font-size: 13px;
  line-height: 1.7;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.tag-list.compact {
  margin-bottom: 14px;
}
.tag-list span {
  padding: 3px 9px;
  border-radius: 6px;
  background: #f2f7f6;
  color: #517177;
  font-size: 11.5px;
}
.card-foot {
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px solid #f0f5f4;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.card-foot small {
  font-size: 12px;
  color: #8ca0a6;
}
.read-more {
  color: #3a9486;
  font-size: 13px;
  font-weight: 600;
}

.empty-state {
  text-align: center;
  padding: 48px 0;
}

/* 右侧杂志阅读抽屉 */
.reader-drawer :deep(.el-drawer__body) {
  padding: 0;
}
.reader-shell {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #fff;
}
.reader-progress {
  height: 3px;
  background: #edf4f2;
  flex-shrink: 0;
}
.reader-progress-fill {
  height: 100%;
  background: #3a9486;
  transition: width 0.15s ease;
}
.reader-topbar {
  flex-shrink: 0;
  height: 60px;
  padding: 0 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #eef3f2;
}
.reader-controls {
  display: flex;
  align-items: center;
  gap: 14px;
}
.font-switcher {
  display: inline-flex;
  padding: 3px;
  border-radius: 8px;
  background: #f2f6f5;
  gap: 2px;
}
.font-switcher button {
  padding: 4px 10px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #6b8289;
  font-size: 12px;
  cursor: pointer;
}
.font-switcher button.active {
  background: #fff;
  color: #1f333a;
  font-weight: 600;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}
.close-drawer {
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #6b8289;
  font-size: 15px;
  cursor: pointer;
}
.close-drawer:hover {
  background: #f2f6f5;
  color: #1f333a;
}

.reader-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 34px 36px 48px;
}
.reader-article h1 {
  margin: 0 0 14px;
  font-size: 26px;
  line-height: 1.4;
  color: #182b32;
}
.reader-submeta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #889ea4;
  margin-bottom: 16px;
}
.reader-tags {
  margin-bottom: 22px;
}
.reader-lead {
  margin: 0 0 24px;
  padding: 16px 18px;
  border-radius: 12px;
  background: #f4faf8;
  border-left: 3px solid #3a9486;
  color: #39575f;
  font-size: 14.5px;
  line-height: 1.8;
}
.reader-content {
  white-space: pre-wrap;
  color: #2f454c;
  line-height: 2;
}
.reader-article.font-sm .reader-content {
  font-size: 14px;
}
.reader-article.font-md .reader-content {
  font-size: 15.5px;
}
.reader-article.font-lg .reader-content {
  font-size: 17.5px;
}

.reader-footer {
  flex-shrink: 0;
  padding: 16px 28px;
  border-top: 1px solid #eef3f2;
  background: #fafcfb;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.footer-hint {
  font-size: 13px;
  color: #778e94;
}
.ask-ai-btn {
  padding: 10px 20px;
  border: 0;
  border-radius: 10px;
  color: #fff;
  background: #3a9486;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s;
}
.ask-ai-btn:hover {
  background: #2d7d71;
}
.card-reveal {
  animation: xqRiseIn 0.52s cubic-bezier(0.22, 1, 0.36, 1) var(--stagger, 0ms) both;
}

@media (max-width: 920px) {
  .featured-card {
    grid-template-columns: 1fr;
  }
  .featured-cover {
    min-height: 220px;
  }
  .article-grid,
  .skeleton-grid {
    grid-template-columns: 1fr 1fr;
  }
}
@media (max-width: 600px) {
  .article-grid,
  .skeleton-grid {
    grid-template-columns: 1fr;
  }
  .reader-scroll {
    padding: 24px 20px 36px;
  }
  .public-header nav {
    gap: 12px;
    font-size: 13px;
  }
}
</style>
