<template>
  <div class="knowledge-admin-page">
    <div class="page-head">
      <div>
        <h1>知识管理</h1>
        <p>统一维护心理科普文章与知识分类，修改实时同步至前台知识库与 AI 推荐引擎</p>
      </div>
      <div class="head-actions">
        <div class="tab-switcher" role="tablist">
          <button
            type="button"
            :class="{ active: activeTab === 'articles' }"
            @click="switchTab('articles')"
          >
            文章列表 <span>{{ articles.length }}</span>
          </button>
          <button
            type="button"
            :class="{ active: activeTab === 'categories' }"
            @click="switchTab('categories')"
          >
            分类管理 <span>{{ adminCategories.length }}</span>
          </button>
        </div>
        <el-button v-if="activeTab === 'articles'" type="primary" :icon="Plus" @click="createArticle">
          新增文章
        </el-button>
        <el-button v-else type="primary" :icon="Plus" @click="openCreateCategory">
          新增分类
        </el-button>
      </div>
    </div>

    <!-- Tab 1: 文章列表 -->
    <section v-if="activeTab === 'articles'" class="table-card">
      <div class="toolbar">
        <el-input
          v-model="draftKeyword"
          clearable
          :prefix-icon="Search"
          placeholder="搜索文章标题…"
          style="width: 240px"
          @input="applyFilterDebounced"
          @clear="applyFilter"
          @keyup.enter="applyFilter"
        />
        <el-select
          v-model="draftCategory"
          placeholder="全部分类"
          clearable
          style="width: 150px"
          @change="applyFilter"
        >
          <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select
          v-model="draftStatus"
          placeholder="全部状态"
          clearable
          style="width: 130px"
          @change="applyFilter"
        >
          <el-option
            v-for="item in statusOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button v-if="hasActiveFilter" text @click="resetFilter">重置筛选</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="pagedArticles"
        class="clean-table"
        empty-text="没有符合条件的文章"
      >
        <el-table-column prop="title" label="文章标题" min-width="290">
          <template #default="{ row }">
            <div class="title-block">
              <strong>{{ row.title }}</strong>
              <small v-if="row.summary">{{ row.summary }}</small>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="category" label="分类" width="130">
          <template #default="{ row }">
            <span class="cat-badge">{{ row.category }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="104">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === '已发布' ? 'online' : 'offline'">
              <i />{{ row.status }}
            </span>
          </template>
        </el-table-column>

        <el-table-column prop="author" label="作者" width="110" />

        <el-table-column prop="views" label="阅读量" width="90" align="right">
          <template #default="{ row }">
            <span class="num-cell">{{ row.views ?? 0 }}</span>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">
            <span class="date-cell">{{ formatDate(row.createdAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="editArticle(row)">编辑</el-button>
              <el-button
                link
                :type="row.status === '已发布' ? 'warning' : 'success'"
                @click="toggleStatus(row)"
              >
                {{ row.status === '已发布' ? '下线' : '发布' }}
              </el-button>
              <el-button link type="danger" @click="removeArticle(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-foot">
        <span class="foot-total">共 {{ filteredArticles.length }} 篇文章</span>
        <el-pagination
          v-model:current-page="currentPage"
          background
          layout="prev, pager, next"
          :total="filteredArticles.length"
          :page-size="pageSize"
          @current-change="handlePageChange"
        />
      </div>
    </section>

    <!-- Tab 2: 分类管理 -->
    <section v-else class="table-card">
      <div class="cat-summary-grid">
        <div v-for="cat in adminCategories" :key="cat.id" class="cat-overview-pill">
          <div>
            <strong>{{ cat.name }}</strong>
            <small>排序权重 {{ cat.sort }}</small>
          </div>
          <span class="cat-count">{{ cat.articleCount }} 篇</span>
        </div>
      </div>

      <el-table
        v-loading="catLoading"
        :data="adminCategories"
        class="clean-table"
        empty-text="暂无分类，点击右上角新增"
      >
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="name" label="分类名称" min-width="200">
          <template #default="{ row }">
            <span class="cat-badge">{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="展示排序（越小越靠前）" width="190">
          <template #default="{ row }">
            <span class="num-cell">{{ row.sort }}</span>
          </template>
        </el-table-column>
        <el-table-column label="关联文章数" width="140">
          <template #default="{ row }">
            <button
              class="link-count"
              type="button"
              @click="filterByCategory(row.name)"
            >
              {{ row.articleCount }} 篇文章 →
            </button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="openEditCategory(row)">编辑</el-button>
              <el-button link type="danger" @click="removeCategory(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <!-- 文章编辑弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingArticle ? '编辑文章' : '新增文章'"
      width="740px"
      top="4vh"
      destroy-on-close
    >
      <el-form
        ref="articleFormRef"
        :model="articleForm"
        :rules="articleRules"
        label-position="top"
        class="article-form"
      >
        <el-form-item label="文章标题" prop="title">
          <el-input
            v-model="articleForm.title"
            maxlength="100"
            show-word-limit
            placeholder="请输入文章标题"
          />
        </el-form-item>

        <div class="form-row-2">
          <el-form-item label="所属分类" prop="category">
            <el-select v-model="articleForm.category" placeholder="请选择分类" style="width: 100%">
              <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
          <el-form-item label="封面图片">
            <el-input v-model="articleForm.cover" placeholder="例如 /article-cover-1.jpg" />
          </el-form-item>
        </div>

        <el-form-item label="标签">
          <el-select
            v-model="articleForm.tags"
            multiple
            filterable
            allow-create
            default-first-option
            style="width: 100%"
            placeholder="请输入或选择标签（用于对话知识库精准匹配）"
          >
            <el-option v-for="tag in tagOptions" :key="tag" :label="tag" :value="tag" />
          </el-select>
        </el-form-item>

        <el-form-item label="文章摘要">
          <el-input
            v-model="articleForm.summary"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="简明概括文章核心内容（可选）"
          />
        </el-form-item>

        <el-form-item label="文章正文" prop="content">
          <el-input
            v-model="articleForm.content"
            type="textarea"
            :rows="10"
            maxlength="5000"
            show-word-limit
            resize="none"
            placeholder="请输入文章正文内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveArticle">
          {{ editingArticle ? '保存修改' : '发布文章' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 分类新增/编辑弹窗 -->
    <el-dialog
      v-model="catDialogVisible"
      :title="editingCategory ? '编辑分类' : '新增分类'"
      width="440px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="分类名称" required>
          <el-input
            v-model="catForm.name"
            maxlength="40"
            show-word-limit
            placeholder="例如：睡眠与正念"
          />
        </el-form-item>
        <el-form-item label="排序权重（数值越小越靠前）">
          <el-input-number v-model="catForm.sort" :min="0" :max="999" :step="10" style="width: 100%" />
        </el-form-item>
        <p v-if="editingCategory" class="cat-tip">
          修改分类名称后，该分类下已有的 {{ editingCategory.articleCount }} 篇文章将自动同步新名称。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="catDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="catSaving" @click="saveCategory">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Plus, Search } from '@element-plus/icons-vue';
import { request } from '../utils/api';

const route = useRoute();
const router = useRouter();
const activeTab = ref(route.query.tab === 'categories' ? 'categories' : 'articles');

watch(
  () => route.query.tab,
  (val) => {
    activeTab.value = val === 'categories' ? 'categories' : 'articles';
  }
);

function switchTab(tab) {
  activeTab.value = tab;
  router.replace({ path: '/back/articles', query: tab === 'categories' ? { tab: 'categories' } : {} });
}

// 分类数据
const adminCategories = ref([]);
const catLoading = ref(false);
const catDialogVisible = ref(false);
const catSaving = ref(false);
const editingCategory = ref(null);
const catForm = reactive({ name: '', sort: 50 });

const categories = computed(() => adminCategories.value.map((c) => c.name));

// 文章数据
const statusOptions = [
  { label: '已发布', value: '已发布' },
  { label: '已下线', value: '已下线' },
];
const keyword = ref('');
const category = ref('');
const status = ref('');
const draftKeyword = ref('');
const draftCategory = ref('');
const draftStatus = ref('');
const currentPage = ref(1);
const pageSize = 10;
const dialogVisible = ref(false);
const editingArticle = ref(null);
const saving = ref(false);
const loading = ref(false);
const articleFormRef = ref();
const tagOptions = ['焦虑', '压力', '情绪管理', '睡眠', '人际关系', '心理健康', '拖延', '正念'];
let filterTimer = null;

const emptyArticle = () => ({
  id: null,
  title: '',
  category: '',
  summary: '',
  tags: [],
  cover: '',
  content: '',
  author: '系统管理员',
  status: '已发布',
});

const articleForm = ref(emptyArticle());
const articleRules = {
  title: [
    { required: true, message: '请输入文章标题', trigger: 'blur' },
    { max: 100, message: '文章标题最多 100 个字', trigger: 'blur' },
  ],
  category: [{ required: true, message: '请选择所属分类', trigger: 'change' }],
  content: [{ required: true, message: '请输入文章内容', trigger: 'blur' }],
};
const articles = ref([]);

const hasActiveFilter = computed(
  () => Boolean(draftKeyword.value.trim() || draftCategory.value || draftStatus.value)
);

// 筛选条件由后端统一执行，避免前后端二次过滤导致分页与徽章计数偏差
const filteredArticles = computed(() => articles.value);

const pagedArticles = computed(() => {
  const start = (currentPage.value - 1) * pageSize;
  return filteredArticles.value.slice(start, start + pageSize);
});

function formatDate(dateStr) {
  if (!dateStr) return '—';
  return new Date(dateStr)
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

async function loadArticles() {
  loading.value = true;
  try {
    const params = new URLSearchParams();
    if (keyword.value) params.append('keyword', keyword.value);
    if (category.value) params.append('category', category.value);
    if (status.value) params.append('status', status.value);
    const query = params.toString();
    const list = await request(`/admin/articles${query ? '?' + query : ''}`);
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

async function loadAdminCategories() {
  catLoading.value = true;
  try {
    adminCategories.value = (await request('/admin/categories')) || [];
  } catch (error) {
    ElMessage.error(error.message || '分类加载失败');
  } finally {
    catLoading.value = false;
  }
}

function applyFilterDebounced() {
  window.clearTimeout(filterTimer);
  filterTimer = window.setTimeout(applyFilter, 260);
}

function applyFilter() {
  keyword.value = draftKeyword.value.trim();
  category.value = draftCategory.value;
  status.value = draftStatus.value;
  currentPage.value = 1;
  loadArticles();
}

function resetFilter() {
  draftKeyword.value = '';
  draftCategory.value = '';
  draftStatus.value = '';
  applyFilter();
}

function filterByCategory(catName) {
  draftCategory.value = catName;
  switchTab('articles');
  applyFilter();
}

function handlePageChange(page) {
  currentPage.value = page;
}

function createArticle() {
  editingArticle.value = null;
  articleForm.value = emptyArticle();
  dialogVisible.value = true;
  nextTick(() => articleFormRef.value?.clearValidate());
}

function editArticle(row) {
  editingArticle.value = row;
  articleForm.value = { ...emptyArticle(), ...row, tags: [...(row.tags || [])] };
  dialogVisible.value = true;
  nextTick(() => articleFormRef.value?.clearValidate());
}

async function saveArticle() {
  if (!articleFormRef.value) return;
  try {
    await articleFormRef.value.validate();
    saving.value = true;
    const data = { ...articleForm.value, tags: articleForm.value.tags.join(',') };
    if (editingArticle.value) {
      await request(`/admin/articles/${editingArticle.value.id}`, {
        method: 'PUT',
        body: JSON.stringify(data),
      });
      ElMessage.success('文章修改成功');
    } else {
      await request('/admin/articles', {
        method: 'POST',
        body: JSON.stringify(data),
      });
      ElMessage.success('文章新增成功');
    }
    dialogVisible.value = false;
    await Promise.all([loadArticles(), loadAdminCategories()]);
  } catch (error) {
    if (error?.message) ElMessage.error(error.message);
  } finally {
    saving.value = false;
  }
}

async function toggleStatus(row) {
  const newStatus = row.status === '已发布' ? '已下线' : '已发布';
  try {
    await request(`/admin/articles/${row.id}`, {
      method: 'PUT',
      body: JSON.stringify({ status: newStatus }),
    });
    row.status = newStatus;
    ElMessage.success(`文章已${newStatus === '已发布' ? '发布' : '下线'}`);
  } catch (error) {
    ElMessage.error(error.message || '操作失败');
  }
}

async function removeArticle(row) {
  try {
    await ElMessageBox.confirm(`确定删除《${row.title}》吗？删除后无法恢复。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    await request(`/admin/articles/${row.id}`, { method: 'DELETE' });
    ElMessage.success('删除成功');
    await Promise.all([loadArticles(), loadAdminCategories()]);
    const maxPage = Math.max(1, Math.ceil(filteredArticles.value.length / pageSize));
    if (currentPage.value > maxPage) {
      currentPage.value = maxPage;
    }
  } catch (error) {
    ElMessage.error(error?.message || '删除文章失败');
  }
}

// 分类 CRUD
function openCreateCategory() {
  editingCategory.value = null;
  catForm.name = '';
  catForm.sort = (adminCategories.value.length + 1) * 10;
  catDialogVisible.value = true;
}

function openEditCategory(row) {
  editingCategory.value = row;
  catForm.name = row.name;
  catForm.sort = row.sort ?? 0;
  catDialogVisible.value = true;
}

async function saveCategory() {
  if (!catForm.name.trim()) {
    ElMessage.warning('请输入分类名称');
    return;
  }
  catSaving.value = true;
  try {
    if (editingCategory.value) {
      await request(`/admin/categories/${editingCategory.value.id}`, {
        method: 'PUT',
        body: JSON.stringify({ name: catForm.name.trim(), sort: catForm.sort }),
      });
      ElMessage.success('分类已更新');
    } else {
      await request('/admin/categories', {
        method: 'POST',
        body: JSON.stringify({ name: catForm.name.trim(), sort: catForm.sort }),
      });
      ElMessage.success('分类已新增');
    }
    catDialogVisible.value = false;
    await Promise.all([loadAdminCategories(), loadArticles()]);
  } catch (err) {
    ElMessage.error(err.message || '保存失败');
  } finally {
    catSaving.value = false;
  }
}

async function removeCategory(row) {
  try {
    await ElMessageBox.confirm(`确定删除分类「${row.name}」吗？`, '删除分类', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
    await request(`/admin/categories/${row.id}`, { method: 'DELETE' });
    ElMessage.success('分类已删除');
    await loadAdminCategories();
  } catch (err) {
    if (err?.message) ElMessage.error(err.message);
  }
}

onMounted(() => {
  loadArticles();
  loadAdminCategories();
});

onUnmounted(() => {
  window.clearTimeout(filterTimer);
});
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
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
  align-items: center;
  gap: 12px;
}

.tab-switcher {
  display: inline-flex;
  padding: 4px;
  border-radius: 12px;
  background: #eaf1ef;
  gap: 4px;
}
.tab-switcher button {
  padding: 6px 14px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #5b7279;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s;
}
.tab-switcher button span {
  margin-left: 4px;
  font-size: 11.5px;
  opacity: 0.7;
}
.tab-switcher button.active {
  background: #fff;
  color: #1f6d62;
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(24, 58, 53, 0.08);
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
  gap: 10px;
  margin-bottom: 18px;
}

.clean-table {
  width: 100%;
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

.title-block {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.title-block strong {
  color: #1c3138;
  font-size: 14px;
}
.title-block small {
  color: #8ca0a6;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 380px;
}

.cat-badge {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  background: #eef6f4;
  color: #277368;
  font-size: 12px;
  font-weight: 500;
}
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
}
.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.status-pill.online {
  color: #0f8a5f;
}
.status-pill.online i {
  background: #10b981;
}
.status-pill.offline {
  color: #8a9ea4;
}
.status-pill.offline i {
  background: #cbd5e1;
}
.num-cell,
.date-cell {
  font-variant-numeric: tabular-nums;
  color: #637980;
  font-size: 13px;
}
.row-actions {
  display: flex;
  gap: 10px;
}
.row-actions :deep(.el-button) {
  margin: 0;
  padding: 0;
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

/* 分类管理概览胶囊 */
.cat-summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 12px;
  margin-bottom: 20px;
}
.cat-overview-pill {
  padding: 14px 16px;
  border-radius: 13px;
  background: linear-gradient(135deg, #f5faf8, #ffffff);
  border: 1px solid #e6eeec;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.cat-overview-pill strong {
  display: block;
  font-size: 14px;
  color: #1c3138;
}
.cat-overview-pill small {
  font-size: 11px;
  color: #8ca0a6;
}
.cat-count {
  padding: 3px 9px;
  border-radius: 999px;
  background: #e6f5f2;
  color: #216f64;
  font-size: 12px;
  font-weight: 600;
}
.link-count {
  border: 0;
  background: transparent;
  color: #3a9486;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  padding: 0;
}
.cat-tip {
  margin: 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: #f4faf8;
  color: #4c6c70;
  font-size: 12px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
</style>
