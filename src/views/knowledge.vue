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
        <template v-if="auth">
          <button class="logout" type="button" @click="logout">退出登录</button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link class="register" to="/register">注册</router-link>
        </template>
      </nav>
    </header>
    <main>
      <div class="heading">
        <h1>心理健康知识库</h1>
        <el-input v-model="keyword" clearable placeholder="搜索文章标题或分类" />
      </div>
      <div class="categories">
        <button :class="{ selected: !category }" @click="category = ''">全部</button>
        <button
          v-for="item in categories"
          :key="item"
          :class="{ selected: category === item }"
          @click="category = item"
        >
          {{ item }}
        </button>
      </div>
      <div v-if="loading" class="loading-tip">加载中...</div>
      <div class="article-grid">
        <article
          v-for="item in visibleArticles"
          :key="item.id"
          class="article-card"
          @click="openArticle(item)"
        >
          <div class="cover">
            <img v-if="item.cover" :src="item.cover" alt="" />
            <span v-else>心晴知识</span>
          </div>
          <div class="article-body">
            <h2>{{ item.title }}</h2>
            <a>阅读全文 →</a>
          </div>
        </article>
      </div>
      <el-empty v-if="!loading && !visibleArticles.length" description="暂时没有找到相关文章" />
    </main>
    <el-dialog v-model="dialogVisible" :title="current?.title" width="680px">
      <p class="detail-content">
        {{ current?.content || current?.summary || '暂无文章内容' }}
      </p>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { fetchCategories, getAuth, logout as logoutRequest, request } from '../utils/api';
import { useRouter } from 'vue-router';

const router = useRouter();
const auth = ref(getAuth());
const articles = ref([]);
const keyword = ref('');
const category = ref('');
const loading = ref(false);
const categories = ref([]);
const visibleArticles = computed(() =>
  articles.value.filter(
    (item) =>
      (!category.value || item.category === category.value) &&
      (!keyword.value ||
        `${item.title}${item.category}`.includes(keyword.value))
  )
);
const dialogVisible = ref(false);
const current = ref(null);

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
      tags: item.tags ? item.tags.split(',').filter(Boolean) : [],
    }));
  } catch (error) {
    ElMessage.error(error.message || '文章加载失败');
  } finally {
    loading.value = false;
  }
}

async function openArticle(article) {
  current.value = article;
  dialogVisible.value = true;
  try {
    const detail = await request(`/knowledge/article/${article.id}`, { auth: false });
    if (detail) {
      current.value = detail;
      article.views = (detail.views || 0) + 1;
    }
  } catch {
    // 详情读取失败时继续展示列表里的内容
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
  background: #f6faf9;
  color: #263a43;
}

.public-header {
  height: 76px;
  padding: 0 max(7vw, 28px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #edf2f1;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #243746;
  text-decoration: none;
  font-size: 22px;
}

.brand img {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  object-fit: cover;
}

.public-header nav {
  display: flex;
  align-items: center;
  gap: 34px;
}

.public-header nav a {
  color: #52636b;
  text-decoration: none;
}

.logout {
  padding: 10px 18px;
  border: 0;
  border-radius: 6px;
  color: #40565c;
  background: rgba(255, 255, 255, 0.65);
  cursor: pointer;
  font: inherit;
}

.public-header nav a.active {
  color: #2e8277;
}

.register {
  padding: 10px 22px;
  border-radius: 6px;
  color: #fff !important;
  background: #4b9f91;
}

.knowledge-page main {
  max-width: 1120px;
  margin: auto;
  padding: 16px 25px 28px;
}

.heading {
  text-align: center;
}

.heading h1 {
  margin: 10px 0 25px;
  font-size: 36px;
}

.heading :deep(.el-input) {
  max-width: 460px;
}

.categories {
  display: flex;
  justify-content: center;
  gap: 12px;
  margin: 34px 0;
}

.categories button {
  padding: 9px 20px;
  border: 1px solid #d6e4e0;
  border-radius: 20px;
  color: #668078;
  background: #fff;
  cursor: pointer;
}

.categories button.selected {
  color: #fff;
  background: #4b9f91;
  border-color: #4b9f91;
}

.loading-tip {
  text-align: center;
  padding: 40px 0;
  color: #94a3b8;
}

.article-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 22px;
}

.article-card {
  overflow: hidden;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 5px 20px #315d5512;
  cursor: pointer;
  transition: 0.2s;
}

.article-card:hover {
  transform: translateY(-3px);
}

.cover {
  position: relative;
  aspect-ratio: 16 / 9;
  display: grid;
  place-items: center;
  overflow: hidden;
  color: #86a59e;
  background: linear-gradient(135deg, #dcefe9, #f1f7f5);
}

.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.article-body {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  min-height: 64px;
  padding: 18px;
  background: #fff;
}

.article-body h2 {
  flex: 1;
  min-width: 0;
  margin: 0;
  overflow: hidden;
  font-size: 19px;
  line-height: 1.35;
}

.article-body a {
  flex-shrink: 0;
  color: #4b9f91;
  text-decoration: none;
  white-space: nowrap;
}

.detail-content {
  white-space: pre-wrap;
  color: #53646a;
  line-height: 1.9;
}

@media (max-width: 800px) {
  .article-grid {
    grid-template-columns: 1fr 1fr;
  }

  .public-header nav {
    gap: 12px;
    font-size: 13px;
  }
}

@media (max-width: 520px) {
  .article-grid {
    grid-template-columns: 1fr;
  }
}
</style>
