<template>
  <div class="article-page">
    <section class="article-panel">
      <div class="panel-heading">
        <h1>知识文章</h1>
        <el-button type="primary" size="large" @click="createArticle">新增</el-button>
      </div>

      <el-form class="filter-form" inline @submit.prevent="applyFilter">
        <el-form-item label="文章标题">
          <el-input
            v-model="draftKeyword"
            placeholder="请输入文章标题"
            clearable
            @keyup.enter="applyFilter"
          />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="draftCategory" placeholder="选择分类" clearable @change="applyFilter">
            <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="文章状态">
          <el-select v-model="draftStatus" placeholder="选择状态" clearable @change="applyFilter">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <div class="filter-actions">
          <el-button type="primary" @click="applyFilter">查询</el-button>
          <el-button @click="resetFilter">重置</el-button>
        </div>
      </el-form>

      <el-table :data="pagedArticles" class="article-table" stripe empty-text="没有符合条件的文章" v-loading="loading">
        <el-table-column prop="title" label="文章标题" min-width="320">
          <template #default="{ row }"
            ><span class="title-cell"
              >◷ <span>{{ row.title }}</span></span
            ></template
          >
        </el-table-column>
        <el-table-column prop="category" label="分类" min-width="150">
          <template #default="{ row }"
            ><span class="category-cell"
              >◷ <span>{{ row.category }}</span></span
            ></template
          >
        </el-table-column>
        <el-table-column prop="author" label="作者" min-width="130" />
        <el-table-column prop="views" label="阅读量" min-width="110" />
        <el-table-column label="发布时间" min-width="180">
          <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="180">
          <template #default="{ row }">
            <el-button link type="primary" @click="editArticle(row)">编辑</el-button>
            <el-button
              link
              :type="row.status === '已发布' ? 'warning' : 'success'"
              @click="toggleStatus(row)"
              >{{ row.status === '已发布' ? '下线' : '发布' }}</el-button
            >
            <el-button link type="danger" @click="removeArticle(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="currentPage"
        class="pagination"
        background
        layout="prev, pager, next"
        :total="filteredArticles.length"
        :page-size="pageSize"
        @current-change="handlePageChange"
      />
    </section>

    <el-dialog
      v-model="dialogVisible"
      :title="editingArticle ? '编辑文章' : '新增文章'"
      width="760px"
      top="3vh"
      class="article-dialog"
      destroy-on-close
    >
      <el-form
        ref="articleFormRef"
        :model="articleForm"
        :rules="articleRules"
        label-width="92px"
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
        <el-form-item label="所属分类" prop="category">
          <el-select v-model="articleForm.category" placeholder="请选择分类" style="width: 100%">
            <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="文章摘要">
          <el-input
            v-model="articleForm.summary"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请输入文章摘要（可选）"
          />
        </el-form-item>
        <el-form-item label="标签">
          <el-select
            v-model="articleForm.tags"
            multiple
            filterable
            allow-create
            default-first-option
            style="width: 100%"
            placeholder="请输入或选择标签"
          >
            <el-option v-for="tag in tagOptions" :key="tag" :label="tag" :value="tag" />
          </el-select>
        </el-form-item>
        <el-form-item label="封面图片">
          <el-input
            v-model="articleForm.cover"
            placeholder="封面图路径或链接，例如 /article-cover-1.jpg"
          />
        </el-form-item>
        <el-form-item label="文章内容" prop="content">
          <el-input
            v-model="articleForm.content"
            type="textarea"
            :rows="12"
            maxlength="5000"
            show-word-limit
            resize="none"
            placeholder="请输入文章内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveArticle">{{
          editingArticle ? '保存修改' : '新增文章'
        }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { fetchCategories, request } from '../utils/api';

const categories = ref([]);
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
const tagOptions = ['焦虑', '压力', '情绪管理', '睡眠', '人际关系', '心理健康'];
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
    { max: 100, message: '文章标题最多100个字', trigger: 'blur' },
  ],
  category: [{ required: true, message: '请选择所属分类', trigger: 'change' }],
  content: [{ required: true, message: '请输入文章内容', trigger: 'blur' }],
};
const articles = ref([]);

const filteredArticles = computed(() => {
  const normalizedKeyword = keyword.value.trim().toLowerCase();
  return articles.value.filter((item) => {
    const title = String(item.title || '').toLowerCase();
    return (
      (!normalizedKeyword || title.includes(normalizedKeyword)) &&
      (!category.value || item.category === category.value) &&
      (!status.value || item.status === status.value)
    );
  });
});

const pagedArticles = computed(() => {
  const start = (currentPage.value - 1) * pageSize;
  return filteredArticles.value.slice(start, start + pageSize);
});

function formatDate(dateStr) {
  if (!dateStr) return '';
  const d = new Date(dateStr);
  return d.toLocaleString('zh-CN', { hour12: false }).replaceAll('/', '-');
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
    const data = {
      ...articleForm.value,
      tags: articleForm.value.tags.join(','),
    };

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
    loadArticles();
  } catch (error) {
    if (error.message) ElMessage.error(error.message);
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
    await ElMessageBox.confirm(`确定删除"${row.title}"吗？`, '删除确认', { type: 'warning' });
    await request(`/admin/articles/${row.id}`, { method: 'DELETE' });
    ElMessage.success('删除成功');
    loadArticles();
  } catch {}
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
.article-page {
  min-height: calc(100vh - 48px);
}
.article-panel {
  display: flex;
  min-height: calc(100vh - 48px);
  box-sizing: border-box;
  flex-direction: column;
  padding: 28px 24px 18px;
  background: #fff;
}
.panel-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 25px;
}
.panel-heading h1 {
  margin: 0;
  color: #1c2730;
  font-size: 28px;
  font-weight: 500;
}
.panel-heading :deep(.el-button) {
  padding: 10px 21px;
}
.filter-form {
  display: flex;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 0 18px;
  margin-bottom: 28px;
}
.filter-form :deep(.el-form-item) {
  margin-right: 0;
  margin-bottom: 15px;
}
.filter-form :deep(.el-form-item__label) {
  color: #606b74;
  font-size: 15px;
}
.filter-form :deep(.el-input),
.filter-form :deep(.el-select) {
  width: 300px;
}
.filter-form :deep(.el-input__wrapper),
.filter-form :deep(.el-select__wrapper) {
  min-height: 38px;
  border-radius: 4px;
  box-shadow: 0 0 0 1px #d9dfe4 inset;
}
.filter-actions {
  display: flex;
  gap: 12px;
  width: 100%;
}
.filter-actions :deep(.el-button) {
  min-width: 70px;
}
.article-table {
  width: 100%;
}
.article-table :deep(th.el-table__cell) {
  color: #47515a;
  font-weight: 600;
  background: #fff;
}
.article-table :deep(td.el-table__cell),
.article-table :deep(th.el-table__cell) {
  height: 54px;
  padding: 0 14px;
  border-bottom: 1px solid #edf0f2;
}
.article-table :deep(.el-table__row--striped td.el-table__cell) {
  background: #f4f8f9;
}
.title-cell,
.category-cell {
  display: flex;
  align-items: center;
  gap: 12px;
  color: #65717a;
  font-size: 15px;
}
.title-cell > span,
.category-cell > span {
  color: #5d6871;
}
.article-table :deep(.el-button) {
  margin-left: 0;
  margin-right: 12px;
  padding: 0;
  font-size: 14px;
}
.pagination {
  justify-content: flex-start;
  margin-top: auto;
  padding-top: 25px;
}
.article-form {
  padding: 4px 10px 0;
}
.article-form :deep(.el-form-item) {
  margin-bottom: 20px;
}
.article-dialog :deep(.el-dialog) {
  max-height: 94vh;
  margin-bottom: 0;
}
.article-dialog :deep(.el-dialog__body) {
  max-height: calc(94vh - 150px);
  overflow-y: auto;
}
.article-form :deep(.el-input__wrapper),
.article-form :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px #d9dfe4 inset;
}
.article-form :deep(.el-textarea__inner) {
  box-shadow: 0 0 0 1px #d9dfe4 inset;
}
@media (max-width: 800px) {
  .article-panel {
    padding: 20px 14px;
  }
  .panel-heading h1 {
    font-size: 23px;
  }
  .filter-form :deep(.el-input),
  .filter-form :deep(.el-select) {
    width: min(300px, 70vw);
  }
  .article-table {
    min-width: 920px;
  }
  .article-panel {
    overflow-x: auto;
  }
}
</style>
