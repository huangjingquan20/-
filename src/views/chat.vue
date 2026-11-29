<template>
  <main class="chat-app">
    <header class="chat-header">
      <router-link to="/" class="brand">
        <img class="brand-mark" src="/logo.jpg" alt="心晴助手 Logo" />
        <div><strong>心晴助手</strong><small>AI 心理陪伴</small></div>
      </router-link>
      <nav class="public-nav">
        <router-link to="/">首页</router-link>
        <router-link to="/knowledge">知识库</router-link>
        <router-link class="active" to="/chat">AI 咨询</router-link>
        <button class="logout" type="button" @click="logout">退出登录</button>
      </nav>
    </header>

    <div class="chat-layout">
      <aside class="conversation-list">
        <button class="new-chat" @click="startNewChat">＋ 开始新对话</button>
        <p class="list-label">最近对话</p>
        <div
          v-for="item in conversations"
          :key="item.id"
          class="conversation"
          :class="{ active: Number(item.id) === Number(activeId), pinned: item.pinned }"
          @click="openConversation(item)"
        >
          <span class="conversation-icon">{{ item.icon }}</span>
          <span v-if="editingId !== item.id" class="conversation-copy">
            <strong :title="item.title">
              <span v-if="item.pinned" class="pin-mark" title="已置顶">📌</span
              >{{ item.title }}
            </strong>
            <small>{{ item.date }}</small>
          </span>
          <input
            v-else
            v-model="editingName"
            class="conversation-name-input"
            maxlength="100"
            @click.stop
            @keydown.enter.prevent="saveConversationName(item)"
            @keydown.esc="cancelEditing"
            @blur="saveConversationName(item)"
          />
          <el-dropdown
            v-if="editingId !== item.id"
            class="conversation-menu"
            placement="bottom-end"
            trigger="click"
            @command="(command) => handleConversationCommand(command, item)"
          >
            <button class="menu-button" type="button" title="更多操作" @click.stop>⋯</button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="rename">重命名</el-dropdown-item>
                <el-dropdown-item command="pin">
                  {{ item.pinned ? '取消置顶' : '置顶' }}
                </el-dropdown-item>
                <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <div class="privacy-note">🔒 你的对话内容仅用于提供陪伴服务，我们会保护你的隐私。</div>
      </aside>

      <section class="chat-panel">
        <div class="counselor-intro">
          <div class="ai-avatar"><img src="@/assets/ai_head.jpg" alt="心晴"></div>
          <div>
            <strong>你好，我是心晴</strong>
            <p>我会认真倾听你的感受，陪你理清思绪。你现在感觉怎么样？</p>
          </div>
          <span class="online"><i />在线</span>
        </div>

        <div ref="messageList" class="messages">
          <button
            v-if="hasMoreHistory"
            class="load-earlier"
            type="button"
            :disabled="loadingHistory"
            @click="loadEarlierHistory"
          >
            {{ loadingHistory ? '加载中…' : '加载更早的消息' }}
          </button>
          <div v-for="message in messages" :key="message.id" class="message-row" :class="message.role">
            <div v-if="message.role === 'ai'" class="message-avatar"><img src="@/assets/ai_head.jpg" alt="心晴"></div>
            <div class="bubble">
              {{ message.text }}
              <div v-if="message.references && message.references.length" class="article-refs">
                <p class="ref-label">📚 相关文章</p>
                <div
                  v-for="ref in message.references"
                  :key="ref.id"
                  class="ref-card"
                  @click="openArticle(ref.id)"
                >
                  <strong>{{ ref.title }}</strong>
                  <small>{{ ref.category }}</small>
                  <p>{{ ref.summary }}</p>
                </div>
              </div>
              <small v-if="message.time">{{ message.time }}</small>
              <span v-if="message.role === 'ai'" class="bubble-actions">
                <button type="button" @click.stop="copyMessage(message)">复制</button>
                <button
                  v-if="message.id === lastAiId && conversationId && !sending"
                  type="button"
                  @click.stop="regenerate()"
                >
                  重新生成
                </button>
              </span>
            </div>
          </div>
          <div v-if="sending" class="message-row ai sending">
          <div class="bubble typing"><i /><i /><i /></div>
          </div>
        </div>

        <div class="suggestions">
          <button v-for="suggestion in suggestions" :key="suggestion" @click="sendMessage(suggestion)">
            {{ suggestion }}
          </button>
        </div>

        <form class="composer" @submit.prevent="sendMessage(input)">
          <textarea
            v-model="input"
            rows="1"
            placeholder="写下你此刻的感受..."
            @keydown.enter.exact.prevent="sendMessage(input)"
          />
          <button class="send" type="submit" :disabled="!input.trim() || sending">↑</button>
        </form>

        <p class="disclaimer">
          心晴是 AI 陪伴助手，不能替代专业医疗建议。如遇紧急情况，请联系身边的人或拨打当地急救电话。
        </p>
      </section>
    </div>

    <el-dialog v-model="articleDialogVisible" :title="currentArticle?.title" width="680px">
      <div v-if="currentArticle" style="margin-bottom: 12px; display: flex; gap: 8px; align-items: center;">
        <el-tag size="small" type="primary">{{ currentArticle?.category }}</el-tag>
        <span v-if="currentArticle?.tags" style="font-size: 12px; color: #6b7280;">
          标签：{{ currentArticle.tags }}
        </span>
      </div>
      <div class="detail-content" style="max-height: 60vh; overflow-y: auto;">
        {{ currentArticle?.content || currentArticle?.summary || '暂无文章内容' }}
      </div>
    </el-dialog>
  </main>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  ApiError,
  clearAuth,
  getAuth,
  logout as logoutRequest,
  regenerateChat,
  request,
  streamChat,
} from '../utils/api';

const input = ref('');
const router = useRouter();
const sending = ref(false);
const activeId = ref(null);
const messageList = ref(null);
const conversationId = ref(null);
const auth = getAuth();
const conversations = ref([]);
const messages = ref([]);
const editingId = ref(null);
const editingName = ref('');
const suggestions = ['我只是想找个人聊聊', '最近压力有点大', '我睡不太好'];

/** 会话历史分页：一次只取最近这么多条，往上翻时再按 beforeId 取上一页。 */
const HISTORY_PAGE_SIZE = 50;
const hasMoreHistory = ref(false);
const loadingHistory = ref(false);
const oldestMessageId = ref(null);

/** 最后一条 AI 消息的 id，决定哪条消息显示「重新生成」。 */
const lastAiId = computed(() => {
  for (let index = messages.value.length - 1; index >= 0; index -= 1) {
    if (messages.value[index].role === 'ai') return messages.value[index].id;
  }
  return null;
});

const articleDialogVisible = ref(false);
const currentArticle = ref(null);

function formatTime(date = new Date()) {
  return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
}

function formatConversationName(date = new Date()) {
  const parts = date
    .toLocaleString('zh-CN', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    })
    .replace(/\//g, '-');
  return parts;
}

function scrollToBottom() {
  nextTick(() => {
    if (messageList.value) {
      messageList.value.scrollTop = messageList.value.scrollHeight;
    }
  });
}

function makeAiMessage(text, id = Date.now()) {
  return {
    id,
    role: 'ai',
    text,
    time: formatTime(),
  };
}

const HISTORY_EMPTY_REPLY = '你好，我是心晴。很高兴见到你。';

async function redirectToLogin(error) {
  if (!(error instanceof ApiError) || error.status !== 401) return false;
  ElMessage.error(error.message);
  clearAuth();
  await router.replace({ path: '/login', query: { redirect: '/chat' } });
  return true;
}

function openConversation(item) {
  if (editingId.value !== null) return;
  activeId.value = item.id;
  conversationId.value = item.persisted ? item.id : null;
  if (item.persisted) {
    loadConversationHistory(item.id);
  } else {
    messages.value = [makeAiMessage('新的对话已经开始了。此刻你最想聊些什么？')];
    scrollToBottom();
  }
}

function applyStreamMeta(payload) {
  const sessionId = payload?.sessionId;
  if (!sessionId) {
    return;
  }
  conversationId.value = sessionId;
  activeId.value = sessionId;

  const index = conversations.value.findIndex((item) => Number(item.id) === Number(sessionId));
  if (index < 0) {
    const placeholder = conversations.value.find((item) => !item.persisted);
    if (placeholder) {
      placeholder.id = sessionId;
      placeholder.title = payload.title || placeholder.title;
      placeholder.persisted = true;
      placeholder.date = '刚刚';
      return;
    }
    conversations.value.unshift({
      id: sessionId,
      icon: '☁',
      title: payload.title || formatConversationName(),
      persisted: true,
      pinned: false,
      date: '刚刚',
    });
    return;
  }

  const current = conversations.value[index];
  if (payload.title) current.title = payload.title;
  current.persisted = true;
  current.date = '刚刚';
  if (index > 0) {
    conversations.value.splice(index, 1);
    conversations.value.unshift(current);
  }
  sortConversations();
}



function startEditing(item) {
  editingId.value = item.id;
  editingName.value = item.title;
}

function cancelEditing() {
  editingId.value = null;
  editingName.value = '';
}

async function saveConversationName(item) {
  if (editingId.value !== item.id) return;
  const name = editingName.value.trim();
  if (!name) {
    cancelEditing();
    return;
  }
  if (name === item.title) {
    cancelEditing();
    return;
  }

  try {
    await request(`/chat/conversations/${item.id}/name`, {
      method: 'PATCH',
      body: JSON.stringify({ name }),
    });
    item.title = name;
  } catch (error) {
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '会话名称保存失败');
    }
  } finally {
    cancelEditing();
  }
}

function sortConversations() {
  const pinnedItems = conversations.value.filter((item) => item.pinned);
  const rest = conversations.value.filter((item) => !item.pinned);
  conversations.value = [...pinnedItems, ...rest];
}

function handleConversationCommand(command, item) {
  if (command === 'rename') {
    startEditing(item);
    return;
  }
  if (command === 'pin') {
    if (item.persisted) {
      togglePin(item);
    }
    return;
  }
  if (command === 'delete') {
    removeConversation(item);
  }
}

async function togglePin(item) {
  const pinned = !item.pinned;
  try {
    await request(`/chat/conversations/${item.id}/pin`, {
      method: 'PATCH',
      body: JSON.stringify({ pinned }),
    });
    item.pinned = pinned;
    sortConversations();
    ElMessage.success(pinned ? '已置顶该会话' : '已取消置顶');
  } catch (error) {
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '置顶操作失败');
    }
  }
}

async function removeConversation(item) {
  if (!item.persisted) {
    const index = conversations.value.findIndex((entry) => Number(entry.id) === Number(item.id));
    if (index >= 0) {
      conversations.value.splice(index, 1);
    }
    if (Number(activeId.value) === Number(item.id)) {
      const next = conversations.value.find((entry) => entry.persisted);
      if (next) {
        openConversation(next);
      } else {
        startNewChat();
      }
    }
    return;
  }

  try {
    await ElMessageBox.confirm(
      `确定删除会话「${item.title}」吗？删除后聊天记录无法恢复。`,
      '删除会话',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    );
  } catch {
    return;
  }

  try {
    await request(`/chat/conversations/${item.id}`, { method: 'DELETE' });
    const index = conversations.value.findIndex((entry) => Number(entry.id) === Number(item.id));
    if (index >= 0) {
      conversations.value.splice(index, 1);
    }
    ElMessage.success('会话已删除');
    if (Number(activeId.value) !== Number(item.id)) {
      return;
    }
    const next = conversations.value.find((entry) => entry.persisted);
    if (next) {
      openConversation(next);
    } else {
      startNewChat();
    }
  } catch (error) {
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '会话删除失败');
    }
  }
}

function mapHistoryEntry(entry) {
  return {
    id: entry.id ?? `${entry.role}-${entry.createdAt}`,
    role: entry.role === 'assistant' ? 'ai' : 'user',
    text: entry.content,
    references: entry.references || [],
    time: new Date(entry.createdAt).toLocaleTimeString('zh-CN', {
      hour: '2-digit',
      minute: '2-digit',
    }),
  };
}

async function loadConversationHistory(sessionId) {
  if (!sessionId || !auth?.token) return;
  try {
    const history = await request(`/chat/history/${sessionId}?size=${HISTORY_PAGE_SIZE}`);
    const items = (history || []).map(mapHistoryEntry);

    hasMoreHistory.value = items.length === HISTORY_PAGE_SIZE;
    oldestMessageId.value = items.length ? items[0].id : null;
    messages.value = items.length ? items : [makeAiMessage(HISTORY_EMPTY_REPLY)];
    scrollToBottom();
  } catch (error) {
    hasMoreHistory.value = false;
    oldestMessageId.value = null;
    messages.value = [makeAiMessage(HISTORY_EMPTY_REPLY)];
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '对话记录加载失败');
    }
  }
}

/** 往上翻页：取当前最早一条消息之前的一页，拼到列表前面。 */
async function loadEarlierHistory() {
  if (!conversationId.value || !oldestMessageId.value || loadingHistory.value) return;
  loadingHistory.value = true;
  try {
    const history = await request(
      `/chat/history/${conversationId.value}?size=${HISTORY_PAGE_SIZE}&beforeId=${oldestMessageId.value}`,
    );
    const items = (history || []).map(mapHistoryEntry);
    hasMoreHistory.value = items.length === HISTORY_PAGE_SIZE;
    if (items.length) {
      oldestMessageId.value = items[0].id;
      messages.value = [...items, ...messages.value];
    }
  } catch (error) {
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '更早的消息加载失败');
    }
  } finally {
    loadingHistory.value = false;
  }
}

async function copyMessage(message) {
  try {
    await navigator.clipboard.writeText(message.text || '');
    ElMessage.success('已复制到剪贴板');
  } catch {
    ElMessage.error('复制失败，请手动选择文本');
  }
}

async function openArticle(articleId) {
  articleDialogVisible.value = true;
  currentArticle.value = null;
  try {
    const article = await request(`/knowledge/article/${articleId}`, { auth: true });
    currentArticle.value = article;
  } catch (error) {
    ElMessage.error('文章加载失败');
    articleDialogVisible.value = false;
  }
}

/** 重新生成最后一条回复：先清空气泡，再让后端删掉这条并重新流式生成。 */
async function regenerate() {
  if (sending.value || !conversationId.value) return;
  const index = messages.value.findIndex((item) => item.id === lastAiId.value);
  if (index < 0) return;

  sending.value = true;
  const messageId = Date.now() + Math.random();
  messages.value.splice(index, 1, {
    id: messageId,
    role: 'ai',
    text: '',
    time: formatTime(),
  });
  scrollToBottom();

  let streamedText = '';
  const target = () => messages.value.find((item) => item.id === messageId);
  try {
    await regenerateChat(
      { sessionId: conversationId.value },
      {
        start: applyStreamMeta,
        done: applyStreamMeta,
        delta(payload) {
          streamedText += payload.content || '';
          const message = target();
          if (message) message.text = streamedText;
          scrollToBottom();
        },
        reference(payload) {
          const message = target();
          if (message) message.references = payload.articles || [];
        },
      },
    );
    if (!streamedText) {
      const message = target();
      if (message) message.text = '我这边没有收到回复，请稍后再试一次。';
    }
  } catch (error) {
    const message = target();
    if (message && !streamedText) {
      message.text = `暂时无法连接咨询服务：${error.message}`;
    }
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '重新生成失败');
    }
  } finally {
    sending.value = false;
    scrollToBottom();
  }
}

async function loadRecentConversations() {
  if (!auth?.token) {
    conversations.value = [];
    return;
  }

  try {
    const list = await request('/chat/conversations');
    conversations.value = list.map((item) => ({
      id: item.id,
      icon: '☁',
      title: item.title || formatConversationName(new Date(item.createdAt)),
      persisted: true,
      pinned: Boolean(item.pinned),
      date: new Date(item.updatedAt || item.createdAt).toLocaleDateString('zh-CN', {
        month: 'numeric',
        day: 'numeric',
      }),
    }));
    if (conversations.value.length) {
      openConversation(conversations.value[0]);
    } else {
      startNewChat();
    }
  } catch (error) {
    conversations.value = [];
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '对话列表加载失败');
      startNewChat();
    }
  }
}

function startNewChat() {
  conversations.value = conversations.value.filter((item) => item.persisted);
  activeId.value = Date.now();
  conversationId.value = null;
  hasMoreHistory.value = false;
  oldestMessageId.value = null;
  messages.value = [makeAiMessage('新的对话已经开始了。此刻你最想聊些什么？')];
  conversations.value.unshift({
    id: activeId.value,
    icon: '☁',
    title: formatConversationName(),
    persisted: false,
    pinned: false,
    date: '刚刚',
  });
  scrollToBottom();
}

function appendUserMessage(value) {
  messages.value.push({
    id: Date.now() + Math.random(),
    role: 'user',
    text: value,
    time: formatTime(),
  });
  scrollToBottom();
}

async function sendMessage(text) {
  const value = (typeof text === 'string' ? text : input.value).trim();
  if (!value || sending.value) return;

  appendUserMessage(value);
  input.value = '';
  sending.value = true;

  const streamSessionId = conversationId.value ?? null;
  const assistantMessageId = Date.now() + Math.random();
  messages.value.push({
    id: assistantMessageId,
    role: 'ai',
    text: '',
    time: formatTime(),
  });
  scrollToBottom();

  let streamedText = '';
  const assistantMessage = () => messages.value.find((item) => item.id === assistantMessageId);

  try {
    await streamChat(
      { sessionId: streamSessionId, userMessage: value },
      {
        start: applyStreamMeta,
        done: applyStreamMeta,
        delta(payload) {
          streamedText += payload.content || '';
          const target = assistantMessage();
          if (target) target.text = streamedText;
          scrollToBottom();
        },
        reference(payload) {
          const target = assistantMessage();
          if (target) target.references = payload.articles || [];
        },
      },
    );
    if (!streamedText) {
      const target = assistantMessage();
      if (target) target.text = '我这边没有收到回复，请稍后再试一次。';
    }
  } catch (error) {
    const target = assistantMessage();
    if (target && !streamedText) {
      target.text = `暂时无法连接咨询服务：${error.message}`;
    }
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '咨询服务连接失败');
    }
  } finally {
    sending.value = false;
    scrollToBottom();
  }
}

async function logout() {
  await logoutRequest();
  router.replace('/');
}

onMounted(() => {
  if (!auth?.token) {
    router.replace('/login');
    return;
  }
  loadRecentConversations();
});
</script>

<style scoped>
.chat-app {
  display: flex;
  height: 100vh;
  height: 100dvh;
  flex-direction: column;
  overflow: hidden;
  color: #334155;
  background: #f8fafc;
}
.chat-header {
  display: flex;
  height: 76px;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  padding: 0 max(7vw, 28px);
  background: rgba(255, 255, 255, 0.92);
}
.brand,
.brand > div,
.header-actions,
.counselor-intro,
.message-row {
  display: flex;
  align-items: center;
}
.brand {
  gap: 10px;
  color: inherit;
  text-decoration: none;
}
.brand-mark,
.ai-avatar,
.message-avatar {
  display: grid;
  place-items: center;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  font-weight: 700;
}
.brand-mark {
  width: 36px;
  height: 36px;
  font-size: 17px;
  object-fit: cover;
}
.brand div {
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
}
.brand strong {
  color: #1e293b;
  font-size: 17px;
}
.brand small {
  color: #94a3b8;
  font-size: 10px;
}
.public-nav {
  display: flex;
  align-items: center;
  gap: 30px;
}
.public-nav a {
  color: #52636b;
  text-decoration: none;
}
.public-nav a.active {
  color: #2e8277;
}
.public-nav .logout {
  padding: 10px 18px;
  border: 0;
  border-radius: 6px;
  color: #fff;
  background: #4b9f91;
  cursor: pointer;
  font: inherit;
}
.chat-layout {
  display: grid;
  width: 100%;
  max-width: 1180px;
  min-height: 0;
  flex: 1;
  margin: 0 auto;
  grid-template-columns: 280px 1fr;
  grid-template-rows: minmax(0, 1fr);
  background: #fff;
  box-shadow: 0 8px 30px #1e293b08;
}
.conversation-list {
  display: flex;
  min-height: 0;
  flex-direction: column;
  overflow-y: auto;
  padding: 26px 16px;
  border-right: 1px solid #edf1f6;
  background: #fbfcff;
}
.new-chat {
  padding: 12px;
  border: 1px solid #c7d2fe;
  border-radius: 10px;
  color: #4f46e5;
  background: #eef2ff;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
}
.list-label {
  margin: 28px 10px 10px;
  color: #94a3b8;
  font-size: 11px;
}
.conversation {
  display: flex;
  align-items: center;
  width: 100%;
  gap: 10px;
  padding: 12px 10px;
  border: 0;
  border-radius: 10px;
  text-align: left;
  background: transparent;
  cursor: pointer;
}
.conversation.active {
  background: #eef2ff;
}
.conversation-icon {
  color: #818cf8;
  font-size: 18px;
}
.conversation-copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 3px;
}
.conversation-copy strong,
.conversation-copy small {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.conversation-name-input {
  min-width: 0;
  flex: 1;
  padding: 4px 6px;
  border: 1px solid #a5b4fc;
  border-radius: 5px;
  outline: 0;
  color: #475569;
  background: #fff;
  font: inherit;
  font-size: 13px;
}
.conversation-menu {
  flex: 0 0 auto;
  line-height: 1;
}
.menu-button {
  padding: 3px 5px;
  border: 0;
  color: #94a3b8;
  background: transparent;
  cursor: pointer;
  font-size: 15px;
  line-height: 1;
}
.menu-button:hover {
  color: #6366f1;
}
.pin-mark {
  margin-right: 3px;
  font-size: 10px;
}
.conversation.pinned .conversation-copy strong {
  color: #4f46e5;
}
.conversation span:last-child {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.conversation strong {
  color: #475569;
  font-size: 13px;
  font-weight: 500;
}
.conversation small {
  color: #a1aab8;
  font-size: 10px;
}
.privacy-note {
  margin-top: auto;
  padding: 14px 10px;
  color: #94a3b8;
  font-size: 10px;
  line-height: 1.7;
}
.chat-panel {
  display: flex;
  height: 100%;
  min-width: 0;
  min-height: 0;
  flex-direction: column;
  background: radial-gradient(circle at 50% 0, #f5f3ff 0, #fff 260px);
}
.counselor-intro {
  flex: 0 0 auto;
  gap: 12px;
  padding: 28px 8%;
  border-bottom: 1px solid #f0f2f7;
}
.ai-avatar {
  width: 43px;
  height: 43px;
  flex: 0 0 auto;
  border-radius: 14px;
  overflow: hidden;
}
.ai-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.counselor-intro strong {
  color: #1e293b;
  font-size: 15px;
}
.counselor-intro p {
  margin: 4px 0 0;
  color: #94a3b8;
  font-size: 12px;
}
.online {
  margin-left: auto;
  color: #10b981;
  font-size: 11px;
}
.online i {
  display: inline-block;
  width: 6px;
  height: 6px;
  margin-right: 5px;
  border-radius: 50%;
  background: #10b981;
}
.messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 28px 10%;
}
.message-row {
  align-items: flex-start;
  gap: 9px;
  margin-bottom: 20px;
}
.message-row.user {
  justify-content: flex-end;
}
.message-avatar {
  width: 27px;
  height: 27px;
  flex: 0 0 auto;
  border-radius: 9px;
  font-size: 12px;
  overflow: hidden;
}
.message-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.bubble {
  max-width: min(560px, 75%);
  padding: 12px 15px;
  border-radius: 5px 14px 14px;
  color: #475569;
  background: #f1f5f9;
  font-size: 13px;
  line-height: 1.7;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
.user .bubble {
  border-radius: 14px 14px 5px;
  color: #fff;
  background: #6366f1;
}
.bubble small {
  display: block;
  margin-top: 4px;
  color: #a1aab8;
  font-size: 9px;
}
.user .bubble small {
  color: #c7d2fe;
}
.bubble-actions {
  display: flex;
  gap: 12px;
  margin-top: 6px;
}
.bubble-actions button {
  padding: 0;
  border: 0;
  color: #94a3b8;
  background: none;
  font-size: 11px;
  cursor: pointer;
}
.bubble-actions button:hover {
  color: #6366f1;
}
.load-earlier {
  display: block;
  margin: 0 auto 18px;
  padding: 6px 16px;
  border: 1px solid #e2e8f0;
  border-radius: 999px;
  color: #64748b;
  background: #fff;
  font-size: 12px;
  cursor: pointer;
}
.load-earlier:hover:enabled {
  border-color: #c7d2fe;
  color: #6366f1;
}
.load-earlier:disabled {
  cursor: default;
  opacity: 0.7;
}
.typing {
  display: flex;
  gap: 4px;
  margin-left: calc(27px + 9px);
}
.message-row.ai.sending {
  margin-top: -11px;
}
.typing i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #94a3b8;
  animation: pulse 1s infinite alternate;
}
.typing i:nth-child(2) {
  animation-delay: 0.2s;
}
.typing i:nth-child(3) {
  animation-delay: 0.4s;
}
@keyframes pulse {
  from {
    opacity: 0.3;
  }
  to {
    opacity: 1;
  }
}
.suggestions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 8px;
  padding: 0 10% 12px;
}
.suggestions button {
  padding: 8px 13px;
  border: 1px solid #e0e7ff;
  border-radius: 20px;
  color: #6366f1;
  background: #fafaff;
  cursor: pointer;
  font-size: 11px;
}
.composer {
  display: flex;
  flex: 0 0 auto;
  align-items: flex-end;
  gap: 10px;
  margin: 0 10%;
  padding: 10px 10px 10px 15px;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  background: #fff;
}
.composer textarea {
  flex: 1;
  resize: none;
  border: 0;
  outline: 0;
  color: #475569;
  font-size: 13px;
  line-height: 24px;
}
.composer textarea::placeholder {
  color: #b0bac8;
}
.send {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 0;
  border-radius: 10px;
  color: #fff;
  background: #6366f1;
  cursor: pointer;
  font-size: 20px;
}
.send:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.disclaimer {
  flex: 0 0 auto;
  margin: 10px 10% 16px;
  color: #b0bac8;
  text-align: center;
  font-size: 9px;
}
@media (max-width: 700px) {
  .chat-header {
    padding: 0 18px;
  }
  .brand small {
    display: none;
  }
  .public-nav {
    gap: 10px;
    font-size: 12px;
  }
  .public-nav .logout {
    padding: 8px 10px;
  }
  .chat-layout {
    display: flex;
    flex-direction: column;
  }
  .conversation-list {
    display: none;
  }
  .chat-panel {
    flex: 1;
    min-height: 0;
  }
  .counselor-intro {
    padding: 20px;
  }
  .counselor-intro p {
    max-width: 220px;
  }
  .messages,
  .suggestions,
  .composer,
  .disclaimer {
    margin-left: 0;
    margin-right: 0;
    padding-left: 16px;
    padding-right: 16px;
  }
}

.article-refs {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid #e5e7eb;
}
.ref-label {
  margin: 0 0 8px;
  color: #6b7280;
  font-size: 12px;
  font-weight: 600;
}
.ref-card {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  margin-bottom: 8px;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
  background: #f9fafb;
}
.ref-card:hover {
  border-color: #818cf8;
  box-shadow: 0 2px 8px rgba(99, 102, 241, 0.12);
}
.ref-card strong {
  color: #1f2937;
  font-size: 13px;
}
.ref-card small {
  color: #9ca3af;
  font-size: 11px;
}
.ref-card p {
  margin: 4px 0 0;
  color: #6b7280;
  font-size: 12px;
  line-height: 1.5;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-content {
  white-space: pre-wrap;
  color: #53646a;
  line-height: 1.9;
}
</style>