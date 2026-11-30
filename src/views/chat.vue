<template>
  <main class="chat-app" :class="[`aura-${activeAura}`, { 'night-mode': nightMode }]">
    <!-- 动态情绪极光背景层 -->
    <div class="ambient-backdrop" aria-hidden="true">
      <span class="aurora a1" />
      <span class="aurora a2" />
      <span class="aurora a3" />
    </div>

    <header class="chat-header">
      <div class="brand-wrap">
        <router-link to="/" class="brand" @click="handleLogoSecretTap">
          <img class="brand-mark" src="/logo.jpg" alt="心晴助手 Logo" />
          <strong>心晴助手</strong>
        </router-link>
        <button
          class="secret-star-btn"
          type="button"
          title="抽取今日心晴签"
          @click="easterEggVisible = true"
        >
          ✦
        </button>
      </div>

      <nav class="public-nav">
        <router-link to="/">首页</router-link>
        <router-link to="/knowledge">知识库</router-link>
        <router-link class="active" to="/chat">AI 咨询</router-link>
        <router-link to="/mood">情绪手账</router-link>
        <button class="logout" type="button" @click="logout">退出登录</button>
      </nav>
    </header>

    <div class="chat-shell">
      <div class="chat-layout">
        <!-- 左侧会话栏 -->
        <aside class="conversation-list">
          <button class="new-chat" type="button" @click="startNewChat">
            <span>＋</span> 开始新的倾诉
          </button>

          <div class="sidebar-search">
            <input
              v-model="conversationSearch"
              type="text"
              placeholder="搜索历史对话…"
              autocomplete="off"
            />
          </div>

          <p class="list-label">最近心事 · {{ filteredConversations.length }}</p>

          <div class="conversation-scroll">
            <div
              v-for="item in filteredConversations"
              :key="item.id"
              class="conversation"
              :class="{ active: Number(item.id) === Number(activeId), pinned: item.pinned }"
              @click="openConversation(item)"
            >
              <span class="conversation-icon">{{ item.pinned ? '📌' : '☁' }}</span>
              <span v-if="editingId !== item.id" class="conversation-copy">
                <strong :title="item.title">{{ item.title }}</strong>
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
                    <el-dropdown-item v-if="item.persisted" command="rename">重命名</el-dropdown-item>
                    <el-dropdown-item v-if="item.persisted" command="pin">
                      {{ item.pinned ? '取消置顶' : '置顶' }}
                    </el-dropdown-item>
                    <el-dropdown-item command="delete" :divided="item.persisted">删除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>

          <router-link to="/mood" class="mood-shortcut-card">
            <span>🌤️</span>
            <div>
              <strong>今日情绪晴雨表</strong>
              <small>记录心情波动，绘出你的星图</small>
            </div>
            <i>→</i>
          </router-link>

          <div class="privacy-note">
            🔒 你的每一次倾诉仅用于心理陪伴，已被温柔加密守护。
          </div>
        </aside>

        <!-- 右侧主对话空间 -->
        <section class="chat-panel">
          <!-- 顶部咨询师状态 + 陪伴模式切换 -->
          <div class="counselor-intro">
            <div class="intro-left">
              <div class="ai-avatar">
                <img src="@/assets/ai_head.jpg" alt="心晴" />
                <span class="avatar-dot" />
              </div>
              <div>
                <div class="intro-title-row">
                  <strong>心晴 · {{ currentModeMeta.name }}</strong>
                  <span v-if="detectedEmotion" class="emotion-badge">
                    感应氛围：{{ detectedEmotion.label }}
                  </span>
                </div>
                <p>{{ currentModeMeta.tagline }}</p>
              </div>
            </div>

            <div class="mode-switcher" role="tablist" aria-label="陪伴模式">
              <button
                v-for="mode in COMPANION_MODES"
                :key="mode.id"
                type="button"
                class="mode-btn"
                :class="{ active: companionMode === mode.id }"
                :title="mode.tagline"
                @click="switchMode(mode.id)"
              >
                <span>{{ mode.emoji }}</span>
                <span>{{ mode.name }}</span>
              </button>
            </div>
          </div>

          <!-- 治愈随身工具条 -->
          <div class="healing-toolbar">
            <button class="tool-pill" type="button" @click="breathingVisible = true">
              <span>🫧</span><span>呼吸仪</span>
            </button>
            <SoundscapeMixer />
            <button class="tool-pill" type="button" @click="dissolverVisible = true">
              <span>✨</span><span>烦恼粉碎</span>
            </button>
            <button
              class="tool-pill insight-pill"
              type="button"
              :disabled="!conversationId"
              title="为当前对话生成心灵复盘明信片"
              @click="openInsightCapsule"
            >
              <span>💌</span><span>洞察胶囊</span>
            </button>
            <button
              class="icon-pill"
              type="button"
              :title="nightMode ? '切回晨光模式' : '切换深夜静谧模式'"
              @click="nightMode = !nightMode"
            >
              {{ nightMode ? '☀️ 晨光' : '🌙 深夜' }}
            </button>
          </div>

          <!-- 危机守护条（仅高风险关键词触发） -->
          <transition name="slide-down">
            <div v-if="crisisAlert" class="crisis-banner">
              <div class="crisis-icon">💛</div>
              <div class="crisis-body">
                <strong>你不是孤单一人，请让专业力量立刻抱住你</strong>
                <p>
                  全国心理援助热线 <b>12356</b> · 希望24小时热线 <b>400-161-9995</b> ·
                  北京心理危机干预中心 <b>010-82951332</b>（24小时免费倾听）。如处于紧急危险中，请立刻拨打
                  <b>110 / 120</b> 或联系身边信任的人。
                </p>
              </div>
              <button class="crisis-close" type="button" @click="crisisAlert = false">×</button>
            </div>
          </transition>

          <!-- 呼吸放松温柔提醒条（检测到失眠/焦虑/高压时轻柔弹出） -->
          <transition name="slide-down">
            <div v-if="breathHint && !crisisAlert" class="breath-nudge">
              <span>🫧 {{ breathHint }}</span>
              <div class="nudge-actions">
                <button type="button" class="nudge-go" @click="openBreathFromHint">
                  开始 1 分钟呼吸
                </button>
                <button type="button" class="nudge-dismiss" @click="breathHint = ''">稍后再说</button>
              </div>
            </div>
          </transition>

          <!-- 消息流 -->
          <div ref="messageList" class="messages">
            <button
              v-if="hasMoreHistory"
              class="load-earlier"
              type="button"
              :disabled="loadingHistory"
              @click="loadEarlierHistory"
            >
              {{ loadingHistory ? '加载中…' : '↑ 查看更早的对话记录' }}
            </button>

            <div
              v-for="message in messages"
              :key="message.id"
              class="message-row"
              :class="message.role"
            >
              <div v-if="message.role === 'ai'" class="message-avatar">
                <img src="@/assets/ai_head.jpg" alt="心晴" />
              </div>

              <div class="bubble" :class="{ streaming: sending && message.id === streamingMessageId }">
                <div
                  v-if="message.role === 'ai'"
                  class="bubble-rich"
                  v-html="formatRichMessage(message.text)"
                />
                <div v-else class="bubble-plain">{{ message.text }}</div>

                <!-- 流式输入柔光光标 -->
                <span
                  v-if="sending && message.id === streamingMessageId"
                  class="stream-cursor"
                  aria-hidden="true"
                />

                <!-- 单篇持久化知识库推荐卡片 -->
                <div v-if="message.references && message.references.length" class="article-refs">
                  <p class="ref-label">📖 为你匹配的心晴延伸阅读</p>
                  <div
                    v-for="refItem in message.references"
                    :key="refItem.id"
                    v-tilt="{ max: 3, scale: 1.01 }"
                    v-ripple
                    class="ref-card"
                    @click="openArticle(refItem.id)"
                  >
                    <div class="ref-card-top">
                      <strong>{{ refItem.title }}</strong>
                      <span class="ref-cat">{{ refItem.category }}</span>
                    </div>
                    <p>{{ refItem.summary }}</p>
                    <span class="ref-cta">点击沉浸阅读 →</span>
                  </div>
                </div>

                <div class="bubble-footer">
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
            </div>

            <div v-if="sending && !hasStreamedFirstToken" class="message-row ai sending">
              <div class="message-avatar">
                <img src="@/assets/ai_head.jpg" alt="心晴" />
              </div>
              <div class="bubble typing">
                <span class="typing-text">心晴正在认真倾听</span>
                <i /><i /><i />
              </div>
            </div>
          </div>

          <!-- 快捷倾诉灵感气泡 -->
          <div class="suggestions">
            <button
              v-for="suggestion in currentSuggestions"
              :key="suggestion"
              v-ripple
              type="button"
              @click="sendMessage(suggestion)"
            >
              {{ suggestion }}
            </button>
          </div>

          <!-- 输入区 -->
          <form class="composer" @submit.prevent="sendMessage(input)">
            <textarea
              ref="composerInput"
              v-model="input"
              rows="1"
              :placeholder="`在「${currentModeMeta.name}」模式下，写下你此刻的感受…（Enter 发送，Shift+Enter 换行）`"
              @input="autoResizeTextarea"
              @keydown.enter.exact.prevent="sendMessage(input)"
            />
            <button v-ripple class="send" type="submit" :disabled="!input.trim() || sending" title="发送">
              <span>↑</span>
            </button>
          </form>

          <p class="disclaimer">
            心晴是 AI 心理陪伴助手，不能替代专业医疗诊断或治疗。如遇紧急情况，请拨打 12356 或联系身边的人。
          </p>
        </section>
      </div>
    </div>

    <!-- 知识库文章沉浸阅读弹窗 -->
    <el-dialog v-model="articleDialogVisible" :title="currentArticle?.title" width="700px">
      <div v-if="currentArticle" class="article-meta-bar">
        <el-tag size="small" type="primary">{{ currentArticle.category }}</el-tag>
        <span v-if="currentArticle.tags" class="article-tags">
          标签：{{ currentArticle.tags }}
        </span>
      </div>
      <div class="detail-content">
        {{ currentArticle?.content || currentArticle?.summary || '暂无文章内容' }}
      </div>
    </el-dialog>

    <!-- 治愈交互组件弹窗 -->
    <BreathingOrbModal v-model="breathingVisible" />
    <WorryDissolverModal v-model="dissolverVisible" />
    <InsightCapsuleModal
      v-model="insightVisible"
      :loading="insightLoading"
      :insight="currentInsight"
    />
    <StarlightEasterEgg :active="easterEggVisible" @close="easterEggVisible = false" />
  </main>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  ApiError,
  clearAuth,
  generateConversationInsight,
  getAuth,
  logout as logoutRequest,
  regenerateChat,
  request,
  streamChat,
} from '../utils/api';
import { COMPANION_MODES, formatRichMessage } from '../utils/sanctuaryData';
import { soundscape } from '../utils/soundscape';
import BreathingOrbModal from '../components/BreathingOrbModal.vue';
import SoundscapeMixer from '../components/SoundscapeMixer.vue';
import WorryDissolverModal from '../components/WorryDissolverModal.vue';
import InsightCapsuleModal from '../components/InsightCapsuleModal.vue';
import StarlightEasterEgg from '../components/StarlightEasterEgg.vue';

const router = useRouter();
const route = useRoute();
const auth = getAuth();

const input = ref('');
const composerInput = ref(null);
const sending = ref(false);
const streamingMessageId = ref(null);
const hasStreamedFirstToken = ref(false);
const activeId = ref(null);
const messageList = ref(null);
const conversationId = ref(null);
const conversations = ref([]);
const conversationSearch = ref('');
const messages = ref([]);
const editingId = ref(null);
const editingName = ref('');

// 治愈体验状态
const companionMode = ref('gentle');
const nightMode = ref(new Date().getHours() >= 22 || new Date().getHours() < 6);
const activeAura = ref('calm'); // calm | sunny | anxious | stressed | rainy | night | twilight
const detectedEmotion = ref(null);
const breathHint = ref('');
const crisisAlert = ref(false);

// 互动工具与彩蛋
const breathingVisible = ref(false);
const dissolverVisible = ref(false);
const insightVisible = ref(false);
const insightLoading = ref(false);
const currentInsight = ref(null);
const easterEggVisible = ref(false);
let logoTapCount = 0;
let logoTapTimer = null;
let activeStreamAbort = null;
let historyRequestSeq = 0;

function abortActiveStream() {
  if (activeStreamAbort) {
    activeStreamAbort.abort();
    activeStreamAbort = null;
  }
  sending.value = false;
  streamingMessageId.value = null;
}

// 会话历史分页
const HISTORY_PAGE_SIZE = 50;
const hasMoreHistory = ref(false);
const loadingHistory = ref(false);
const oldestMessageId = ref(null);

const articleDialogVisible = ref(false);
const currentArticle = ref(null);

const MODE_SUGGESTIONS = {
  gentle: ['我只是想找个人安静聊聊', '最近压力有点大，感觉很累', '心里有点委屈但不知道怎么说'],
  cbt: ['我总是忍不住把事情往最坏处想', '害怕让别人失望，一直在内耗', '帮我梳理一下让我焦虑的想法'],
  night: ['夜深了还是失眠睡不着', '脑子里反复回放白天的事', '陪我安安静静待一会儿吧'],
  action: ['任务堆成山了，一直拖延不想动', '帮我把眼前的压力拆成一个5分钟小步骤', '最近工作倦怠感很重'],
};

const currentModeMeta = computed(
  () => COMPANION_MODES.find((m) => m.id === companionMode.value) || COMPANION_MODES[0]
);
const currentSuggestions = computed(
  () => MODE_SUGGESTIONS[companionMode.value] || MODE_SUGGESTIONS.gentle
);

const filteredConversations = computed(() => {
  const kw = conversationSearch.value.trim().toLowerCase();
  if (!kw) return conversations.value;
  return conversations.value.filter((c) => (c.title || '').toLowerCase().includes(kw));
});

const lastAiId = computed(() => {
  for (let index = messages.value.length - 1; index >= 0; index -= 1) {
    if (messages.value[index].role === 'ai') return messages.value[index].id;
  }
  return null;
});

function handleLogoSecretTap(event) {
  logoTapCount += 1;
  window.clearTimeout(logoTapTimer);
  if (logoTapCount >= 5) {
    event.preventDefault();
    logoTapCount = 0;
    easterEggVisible.value = true;
    return;
  }
  logoTapTimer = window.setTimeout(() => {
    logoTapCount = 0;
  }, 1500);
}

function switchMode(modeId) {
  companionMode.value = modeId;
  if (modeId === 'night') {
    nightMode.value = true;
    activeAura.value = 'night';
  } else {
    nightMode.value = false;
    if (activeAura.value === 'night') {
      activeAura.value = 'calm';
    }
  }
  const meta = COMPANION_MODES.find((m) => m.id === modeId);
  if (meta) {
    ElMessage.success({ message: `已切换至「${meta.emoji} ${meta.name}」模式`, duration: 1800 });
  }
}

function openBreathFromHint() {
  breathHint.value = '';
  breathingVisible.value = true;
}

async function openInsightCapsule() {
  if (!conversationId.value) return;
  insightVisible.value = true;
  insightLoading.value = true;
  currentInsight.value = null;
  try {
    currentInsight.value = await generateConversationInsight(conversationId.value);
    soundscape.playChime(528, 1.3);
  } catch (error) {
    insightVisible.value = false;
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '心灵洞察胶囊生成失败');
    }
  } finally {
    insightLoading.value = false;
  }
}

function autoResizeTextarea() {
  const el = composerInput.value;
  if (!el) return;
  el.style.height = 'auto';
  el.style.height = `${Math.min(el.scrollHeight, 132)}px`;
}

function formatTime(date = new Date()) {
  return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
}

function formatConversationName(date = new Date()) {
  return date
    .toLocaleString('zh-CN', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    })
    .replace(/\//g, '-');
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
    references: [],
    time: formatTime(),
  };
}

const HISTORY_EMPTY_REPLY = '你好，我是心晴。这里是只属于你的安静角落，随时可以告诉我此刻的感受。';

async function redirectToLogin(error) {
  if (!(error instanceof ApiError) || error.status !== 401) return false;
  ElMessage.error(error.message);
  clearAuth();
  await router.replace({ path: '/login', query: { redirect: '/chat' } });
  return true;
}

function applyEmotionSignal(payload) {
  if (!payload) return;
  detectedEmotion.value = payload;
  if (payload.aura) {
    activeAura.value = payload.aura;
  }
  if (payload.crisis) {
    crisisAlert.value = true;
  }
  if (payload.breathSuggested && payload.tip) {
    breathHint.value = payload.tip;
  }
}

function openConversation(item) {
  if (editingId.value !== null) return;
  abortActiveStream();
  activeId.value = item.id;
  conversationId.value = item.persisted ? item.id : null;
  breathHint.value = '';
  if (item.persisted) {
    loadConversationHistory(item.id);
  } else {
    messages.value = [makeAiMessage('新的对话已经开始了。此刻你最想聊些什么？')];
    scrollToBottom();
  }
}

function applyStreamMeta(payload) {
  const sessionId = payload?.sessionId;
  if (!sessionId) return;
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
  if (!name || name === item.title) {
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
  if (command === 'rename') startEditing(item);
  else if (command === 'pin' && item.persisted) togglePin(item);
  else if (command === 'delete') removeConversation(item);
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
    if (index >= 0) conversations.value.splice(index, 1);
    if (Number(activeId.value) === Number(item.id)) {
      const next = conversations.value.find((entry) => entry.persisted);
      if (next) openConversation(next);
      else startNewChat();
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
    if (index >= 0) conversations.value.splice(index, 1);
    ElMessage.success('会话已删除');
    if (Number(activeId.value) !== Number(item.id)) return;
    const next = conversations.value.find((entry) => entry.persisted);
    if (next) openConversation(next);
    else startNewChat();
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
  const reqSeq = ++historyRequestSeq;
  try {
    const history = await request(`/chat/history/${sessionId}?size=${HISTORY_PAGE_SIZE}`);
    if (reqSeq !== historyRequestSeq) return;
    const items = (history || []).map(mapHistoryEntry);

    hasMoreHistory.value = items.length === HISTORY_PAGE_SIZE;
    oldestMessageId.value = items.length ? items[0].id : null;
    messages.value = items.length ? items : [makeAiMessage(HISTORY_EMPTY_REPLY)];
    scrollToBottom();
  } catch (error) {
    if (reqSeq !== historyRequestSeq) return;
    hasMoreHistory.value = false;
    oldestMessageId.value = null;
    messages.value = [makeAiMessage(HISTORY_EMPTY_REPLY)];
    if (!(await redirectToLogin(error))) {
      ElMessage.error(error.message || '对话记录加载失败');
    }
  }
}

async function loadEarlierHistory() {
  if (!conversationId.value || !oldestMessageId.value || loadingHistory.value) return;
  loadingHistory.value = true;
  try {
    const history = await request(
      `/chat/history/${conversationId.value}?size=${HISTORY_PAGE_SIZE}&beforeId=${oldestMessageId.value}`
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
    currentArticle.value = await request(`/knowledge/article/${articleId}`, { auth: true });
  } catch {
    ElMessage.error('文章加载失败');
    articleDialogVisible.value = false;
  }
}

async function regenerate() {
  if (sending.value || !conversationId.value) return;
  const index = messages.value.findIndex((item) => item.id === lastAiId.value);
  if (index < 0) return;

  abortActiveStream();
  const controller = new AbortController();
  activeStreamAbort = controller;
  sending.value = true;
  hasStreamedFirstToken.value = false;
  const messageId = Date.now() + Math.random();
  streamingMessageId.value = messageId;
  messages.value.splice(index, 1, {
    id: messageId,
    role: 'ai',
    text: '',
    references: [],
    time: formatTime(),
  });
  scrollToBottom();

  let streamedText = '';
  const target = () => messages.value.find((item) => item.id === messageId);
  try {
    await regenerateChat(
      { sessionId: conversationId.value, mode: companionMode.value, signal: controller.signal },
      {
        start: applyStreamMeta,
        emotion: applyEmotionSignal,
        done: applyStreamMeta,
        delta(payload) {
          if (controller.signal.aborted) return;
          hasStreamedFirstToken.value = true;
          streamedText += payload.content || '';
          const message = target();
          if (message) message.text = streamedText;
          scrollToBottom();
        },
        reference(payload) {
          if (controller.signal.aborted) return;
          const message = target();
          if (message) message.references = payload.articles || [];
        },
      }
    );
    if (!controller.signal.aborted && !streamedText) {
      const message = target();
      if (message) message.text = '我这边没有收到回复，请稍后再试一次。';
    }
  } catch (error) {
    if (controller.signal.aborted || error?.name === 'AbortError') return;
    const isRateLimited = error instanceof ApiError && error.status === 429;
    const message = target();
    if (message && !streamedText) {
      message.text = isRateLimited
        ? error.message
        : `暂时无法连接咨询服务：${error.message}`;
    }
    if (!(await redirectToLogin(error))) {
      if (isRateLimited) {
        ElMessage.warning(error.message);
      } else {
        ElMessage.error(error.message || '重新生成失败');
      }
    }
  } finally {
    if (activeStreamAbort === controller) {
      activeStreamAbort = null;
      sending.value = false;
      streamingMessageId.value = null;
      scrollToBottom();
    }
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
      title: item.title || formatConversationName(new Date(item.createdAt)),
      persisted: true,
      pinned: Boolean(item.pinned),
      date: new Date(item.updatedAt || item.createdAt).toLocaleDateString('zh-CN', {
        month: 'numeric',
        day: 'numeric',
      }),
    }));

    const askPrompt = typeof route.query.ask === 'string' ? route.query.ask.trim() : '';
    const presetMood = typeof route.query.mood === 'string' ? route.query.mood.trim() : '';
    if (presetMood) {
      activeAura.value = presetMood;
    }

    if (askPrompt) {
      startNewChat();
      input.value = askPrompt;
      nextTick(autoResizeTextarea);
      return;
    }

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
  abortActiveStream();
  conversations.value = conversations.value.filter((item) => item.persisted);
  activeId.value = Date.now();
  conversationId.value = null;
  hasMoreHistory.value = false;
  oldestMessageId.value = null;
  breathHint.value = '';
  messages.value = [makeAiMessage('新的对话已经开始了。此刻你最想聊些什么？')];
  conversations.value.unshift({
    id: activeId.value,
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
  if (composerInput.value) composerInput.value.style.height = 'auto';
  abortActiveStream();
  const controller = new AbortController();
  activeStreamAbort = controller;
  sending.value = true;
  hasStreamedFirstToken.value = false;

  const streamSessionId = conversationId.value ?? null;
  const assistantMessageId = Date.now() + Math.random();
  streamingMessageId.value = assistantMessageId;
  messages.value.push({
    id: assistantMessageId,
    role: 'ai',
    text: '',
    references: [],
    time: formatTime(),
  });
  scrollToBottom();

  let streamedText = '';
  const assistantMessage = () => messages.value.find((item) => item.id === assistantMessageId);

  try {
    await streamChat(
      { sessionId: streamSessionId, userMessage: value, mode: companionMode.value, signal: controller.signal },
      {
        start: applyStreamMeta,
        emotion: applyEmotionSignal,
        done: applyStreamMeta,
        delta(payload) {
          if (controller.signal.aborted) return;
          hasStreamedFirstToken.value = true;
          streamedText += payload.content || '';
          const target = assistantMessage();
          if (target) target.text = streamedText;
          scrollToBottom();
        },
        reference(payload) {
          if (controller.signal.aborted) return;
          const target = assistantMessage();
          if (target) target.references = payload.articles || [];
        },
      }
    );
    if (!controller.signal.aborted && !streamedText) {
      const target = assistantMessage();
      if (target) target.text = '我这边没有收到回复，请稍后再试一次。';
    }
  } catch (error) {
    if (controller.signal.aborted || error?.name === 'AbortError') return;
    const isRateLimited = error instanceof ApiError && error.status === 429;
    const target = assistantMessage();
    if (target && !streamedText) {
      target.text = isRateLimited
        ? error.message
        : `暂时无法连接咨询服务：${error.message}`;
    }
    if (!(await redirectToLogin(error))) {
      if (isRateLimited) {
        ElMessage.warning(error.message);
      } else {
        ElMessage.error(error.message || '咨询服务连接失败');
      }
    }
  } finally {
    if (activeStreamAbort === controller) {
      activeStreamAbort = null;
      sending.value = false;
      streamingMessageId.value = null;
      scrollToBottom();
    }
  }
}

async function logout() {
  abortActiveStream();
  soundscape.stopAll();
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

onUnmounted(() => {
  abortActiveStream();
  window.clearTimeout(logoTapTimer);
});
</script>

<style scoped>
.chat-app {
  --aura-1: #bfece3;
  --aura-2: #fde9c4;
  --aura-3: #d9f1ec;
  --panel-bg: rgba(255, 255, 255, 0.82);
  --sidebar-bg: rgba(248, 252, 251, 0.88);
  --text-main: #1f333a;
  --text-sub: #5d747b;
  --bubble-ai-bg: rgba(242, 248, 246, 0.94);
  --bubble-user-bg: linear-gradient(135deg, #3e9b8d 0%, #2b7b70 100%);
  --border-soft: rgba(58, 148, 134, 0.13);

  position: relative;
  display: flex;
  height: 100vh;
  height: 100dvh;
  flex-direction: column;
  overflow: hidden;
  color: var(--text-main);
  background: #f2f8f6;
  transition: background 0.8s ease, color 0.5s ease;
}

/* 情绪共鸣氛围主题 */
.chat-app.aura-sunny {
  --aura-1: #ffe3a6;
  --aura-2: #c9f0e4;
  --aura-3: #fff2d4;
}
.chat-app.aura-anxious {
  --aura-1: #c3e2fb;
  --aura-2: #c9f1e8;
  --aura-3: #e3f0fd;
}
.chat-app.aura-stressed {
  --aura-1: #fadbc0;
  --aura-2: #cdebe4;
  --aura-3: #f5e6d8;
}
.chat-app.aura-rainy {
  --aura-1: #d9d4f7;
  --aura-2: #c8e7ea;
  --aura-3: #ebe8fa;
}
.chat-app.aura-night,
.chat-app.aura-twilight {
  --aura-1: #9bc4df;
  --aura-2: #b9b5e6;
  --aura-3: #b8ded9;
}

/* 深夜静谧模式 */
.chat-app.night-mode {
  --aura-1: #1d575b;
  --aura-2: #2d3561;
  --aura-3: #183d4a;
  --panel-bg: rgba(17, 29, 38, 0.84);
  --sidebar-bg: rgba(13, 24, 32, 0.88);
  --text-main: #e6f1f0;
  --text-sub: #95adb3;
  --bubble-ai-bg: rgba(31, 49, 60, 0.92);
  --bubble-user-bg: linear-gradient(135deg, #3c9587 0%, #2a6c64 100%);
  --border-soft: rgba(120, 200, 188, 0.16);
  background: #0d1821;
}

.ambient-backdrop {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  z-index: 0;
}
.aurora {
  position: absolute;
  border-radius: 50%;
  filter: blur(85px);
  opacity: 0.65;
  transition: background 1.2s ease;
  animation: xqAuraDrift 18s ease-in-out infinite;
}
.a1 {
  width: 520px;
  height: 520px;
  top: -160px;
  left: -100px;
  background: var(--aura-1);
}
.a2 {
  width: 480px;
  height: 480px;
  right: -110px;
  top: 12%;
  background: var(--aura-2);
  animation-delay: -5s;
}
.a3 {
  width: 420px;
  height: 420px;
  bottom: -150px;
  left: 36%;
  background: var(--aura-3);
  animation-delay: -11s;
}

/* 顶栏（与首页完全对齐） */
.chat-header {
  position: relative;
  z-index: 5;
  display: flex;
  height: 76px;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 max(6.5vw, 28px);
  background: var(--panel-bg);
  backdrop-filter: blur(20px);
  border-bottom: 1px solid var(--border-soft);
}
.brand-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: inherit;
  text-decoration: none;
  font-size: 20px;
  letter-spacing: -0.2px;
}
.brand-mark {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  object-fit: cover;
  box-shadow: 0 4px 14px rgba(42, 118, 108, 0.16);
}
.brand strong {
  display: block;
  font-size: 20px;
  color: var(--text-main);
}
.secret-star-btn {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 1px solid var(--border-soft);
  background: transparent;
  color: var(--xq-amber);
  font-size: 13px;
  cursor: pointer;
  transition: transform 0.3s, background 0.2s;
}
.secret-star-btn:hover {
  transform: rotate(75deg) scale(1.1);
  background: rgba(230, 166, 55, 0.14);
}

.healing-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 9px 28px;
  border-bottom: 1px solid var(--border-soft);
  background: rgba(248, 252, 251, 0.55);
}
.night-mode .healing-toolbar {
  background: rgba(13, 24, 32, 0.45);
}
.tool-pill,
.icon-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 11px;
  border-radius: 999px;
  border: 1px solid var(--border-soft);
  background: rgba(255, 255, 255, 0.72);
  color: var(--text-main);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.night-mode .tool-pill,
.night-mode .icon-pill {
  background: rgba(255, 255, 255, 0.08);
}
.tool-pill:hover:not(:disabled),
.icon-pill:hover {
  border-color: var(--xq-teal);
  transform: translateY(-1px);
}
.tool-pill:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.insight-pill {
  background: linear-gradient(135deg, rgba(254, 246, 228, 0.9), rgba(230, 244, 241, 0.9));
  color: #256e64;
  font-weight: 600;
}
.night-mode .insight-pill {
  background: rgba(58, 148, 134, 0.25);
  color: #9be4d6;
}

.public-nav {
  display: flex;
  align-items: center;
  gap: 30px;
}
.public-nav a {
  color: #3b535b;
  text-decoration: none;
  font-size: 14.5px;
  font-weight: 500;
  transition: color 0.2s;
}
.night-mode .public-nav a {
  color: var(--text-sub);
}
.public-nav a:hover,
.public-nav a.active {
  color: #2b7f73;
}
.night-mode .public-nav a:hover,
.night-mode .public-nav a.active {
  color: #7ee2d1;
}
.public-nav .logout {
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
.public-nav .logout:hover {
  background: rgba(255, 255, 255, 0.95);
}
.night-mode .public-nav .logout {
  color: #cbece6;
  background: rgba(255, 255, 255, 0.08);
  border-color: rgba(126, 226, 209, 0.25);
}

/* 主体玻璃容器 */
.chat-shell {
  position: relative;
  z-index: 2;
  flex: 1;
  min-height: 0;
  padding: 16px max(2.5vw, 18px) 18px;
  display: flex;
  justify-content: center;
}
.chat-layout {
  display: grid;
  width: 100%;
  max-width: 1320px;
  min-height: 0;
  grid-template-columns: 286px 1fr;
  border-radius: 24px;
  overflow: hidden;
  border: 1px solid var(--border-soft);
  background: var(--panel-bg);
  backdrop-filter: blur(22px);
  box-shadow: var(--xq-shadow-lg);
}

/* 左侧栏 */
.conversation-list {
  display: flex;
  min-height: 0;
  flex-direction: column;
  padding: 18px 14px 14px;
  border-right: 1px solid var(--border-soft);
  background: var(--sidebar-bg);
}
.new-chat {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 11px 14px;
  border: 0;
  border-radius: 14px;
  color: #fff;
  background: linear-gradient(135deg, #43a192, #2c7e72);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 8px 20px rgba(44, 126, 114, 0.25);
  transition: transform 0.15s, box-shadow 0.2s;
}
.new-chat:hover {
  transform: translateY(-1px);
  box-shadow: 0 12px 24px rgba(44, 126, 114, 0.32);
}

.sidebar-search {
  margin-top: 12px;
}
.sidebar-search input {
  width: 100%;
  padding: 8px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-soft);
  background: rgba(255, 255, 255, 0.65);
  color: var(--text-main);
  font-size: 12.5px;
  outline: 0;
}
.night-mode .sidebar-search input {
  background: rgba(255, 255, 255, 0.06);
}
.sidebar-search input:focus {
  border-color: var(--xq-teal);
}

.list-label {
  margin: 16px 8px 8px;
  color: var(--text-sub);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.5px;
}
.conversation-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.conversation {
  display: flex;
  align-items: center;
  width: 100%;
  gap: 9px;
  padding: 10px 10px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.18s;
}
.conversation:hover {
  background: rgba(58, 148, 134, 0.08);
}
.conversation.active {
  background: rgba(58, 148, 134, 0.15);
}
.conversation-icon {
  font-size: 14px;
  opacity: 0.85;
}
.conversation-copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}
.conversation-copy strong {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-main);
  font-size: 13px;
  font-weight: 500;
}
.conversation.pinned .conversation-copy strong {
  color: var(--xq-teal);
  font-weight: 600;
}
.conversation-copy small {
  color: var(--text-sub);
  font-size: 10.5px;
}
.conversation-name-input {
  min-width: 0;
  flex: 1;
  padding: 4px 6px;
  border: 1px solid var(--xq-teal);
  border-radius: 6px;
  outline: 0;
  color: var(--text-main);
  background: var(--panel-bg);
  font-size: 13px;
}
.menu-button {
  padding: 3px 5px;
  border: 0;
  color: var(--text-sub);
  background: transparent;
  cursor: pointer;
  font-size: 15px;
}

.mood-shortcut-card {
  margin-top: 12px;
  padding: 11px 12px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  gap: 10px;
  text-decoration: none;
  background: linear-gradient(135deg, rgba(254, 246, 228, 0.85), rgba(230, 244, 241, 0.85));
  border: 1px solid rgba(58, 148, 134, 0.16);
  color: #1f333a;
  transition: transform 0.2s;
}
.night-mode .mood-shortcut-card {
  background: rgba(58, 148, 134, 0.16);
  color: #dff4f0;
}
.mood-shortcut-card:hover {
  transform: translateY(-2px);
}
.mood-shortcut-card strong {
  display: block;
  font-size: 12.5px;
}
.mood-shortcut-card small {
  font-size: 10.5px;
  opacity: 0.72;
}
.mood-shortcut-card i {
  margin-left: auto;
  font-style: normal;
  font-weight: 700;
}

.privacy-note {
  margin-top: 10px;
  padding: 8px 6px 2px;
  color: var(--text-sub);
  font-size: 10.5px;
  line-height: 1.6;
}

/* 右侧主区域 */
.chat-panel {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex-direction: column;
}
.counselor-intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding: 16px 28px;
  border-bottom: 1px solid var(--border-soft);
}
.intro-left {
  display: flex;
  align-items: center;
  gap: 12px;
}
.ai-avatar {
  position: relative;
  width: 44px;
  height: 44px;
  border-radius: 14px;
  overflow: visible;
}
.ai-avatar img {
  width: 100%;
  height: 100%;
  border-radius: 14px;
  object-fit: cover;
  box-shadow: 0 6px 16px rgba(36, 98, 90, 0.22);
}
.avatar-dot {
  position: absolute;
  right: -2px;
  bottom: -2px;
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: #10b981;
  border: 2px solid #fff;
}
.intro-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.counselor-intro strong {
  font-size: 15px;
  color: var(--text-main);
}
.emotion-badge {
  padding: 2px 9px;
  border-radius: 999px;
  background: rgba(58, 148, 134, 0.14);
  color: var(--xq-teal);
  font-size: 11px;
  font-weight: 600;
}
.counselor-intro p {
  margin: 3px 0 0;
  color: var(--text-sub);
  font-size: 12px;
}

.mode-switcher {
  display: flex;
  gap: 6px;
  padding: 4px;
  border-radius: 999px;
  background: rgba(58, 148, 134, 0.08);
}
.mode-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 11px;
  border-radius: 999px;
  border: 0;
  background: transparent;
  color: var(--text-sub);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.mode-btn.active {
  background: #fff;
  color: #226b61;
  font-weight: 600;
  box-shadow: 0 4px 12px rgba(36, 98, 90, 0.14);
}
.night-mode .mode-btn.active {
  background: rgba(58, 148, 134, 0.35);
  color: #e6f7f4;
}

/* 危机守护 & 呼吸轻提示 */
.crisis-banner {
  margin: 12px 28px 0;
  padding: 13px 16px;
  border-radius: 16px;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: linear-gradient(135deg, #fff6e5, #ffedd5);
  border: 1px solid #f5b963;
  color: #6b3f0c;
}
.crisis-icon {
  font-size: 20px;
}
.crisis-body strong {
  display: block;
  font-size: 13.5px;
  margin-bottom: 4px;
}
.crisis-body p {
  margin: 0;
  font-size: 12px;
  line-height: 1.65;
}
.crisis-close {
  margin-left: auto;
  border: 0;
  background: transparent;
  color: #9a6423;
  font-size: 18px;
  cursor: pointer;
}

.breath-nudge {
  margin: 10px 28px 0;
  padding: 10px 16px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: linear-gradient(135deg, rgba(230, 245, 242, 0.92), rgba(242, 249, 247, 0.92));
  border: 1px solid rgba(58, 148, 134, 0.25);
  color: #205c53;
  font-size: 12.5px;
}
.night-mode .breath-nudge {
  background: rgba(58, 148, 134, 0.22);
  color: #c8f0e8;
}
.nudge-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}
.nudge-go {
  padding: 5px 12px;
  border-radius: 999px;
  border: 0;
  background: var(--xq-teal);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}
.nudge-dismiss {
  padding: 5px 8px;
  border: 0;
  background: transparent;
  color: inherit;
  opacity: 0.7;
  font-size: 12px;
  cursor: pointer;
}

/* 消息流 */
.messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 24px 7%;
}
.message-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 20px;
  animation: xqRiseIn 0.35s ease;
}
.message-row.user {
  justify-content: flex-end;
}
.message-avatar {
  width: 32px;
  height: 32px;
  flex: 0 0 auto;
  border-radius: 11px;
  overflow: hidden;
  box-shadow: 0 4px 12px rgba(36, 98, 90, 0.16);
}
.message-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.bubble {
  max-width: min(620px, 78%);
  padding: 14px 18px;
  border-radius: 6px 18px 18px 18px;
  color: var(--text-main);
  background: var(--bubble-ai-bg);
  border: 1px solid var(--border-soft);
  font-size: 14px;
  line-height: 1.8;
  overflow-wrap: anywhere;
  box-shadow: 0 4px 16px rgba(28, 66, 61, 0.04);
}
.user .bubble {
  border-radius: 18px 18px 6px 18px;
  border-color: transparent;
  color: #fff;
  background: var(--bubble-user-bg);
  box-shadow: 0 8px 22px rgba(43, 123, 112, 0.24);
}
.bubble-plain {
  white-space: pre-wrap;
}
.bubble-rich :deep(p) {
  margin: 0 0 8px;
}
.bubble-rich :deep(p:last-child) {
  margin-bottom: 0;
}
.bubble-rich :deep(.xq-md-gap) {
  height: 6px;
}
.bubble-rich :deep(.xq-md-list) {
  margin: 6px 0 8px;
  padding-left: 18px;
}
.bubble-rich :deep(.xq-md-list li) {
  margin-bottom: 4px;
}

.stream-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 3px;
  border-radius: 2px;
  vertical-align: middle;
  background: var(--xq-teal);
  animation: blinkCursor 0.8s ease-in-out infinite;
}
@keyframes blinkCursor {
  0%,
  100% {
    opacity: 0.25;
  }
  50% {
    opacity: 1;
  }
}

.bubble-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
}
.bubble-footer small {
  color: var(--text-sub);
  opacity: 0.75;
  font-size: 10.5px;
}
.user .bubble-footer small {
  color: rgba(255, 255, 255, 0.78);
}
.bubble-actions {
  display: flex;
  gap: 10px;
}
.bubble-actions button {
  padding: 0;
  border: 0;
  color: var(--text-sub);
  background: none;
  font-size: 11.5px;
  cursor: pointer;
}
.bubble-actions button:hover {
  color: var(--xq-teal);
}

/* 推荐知识库玻璃卡片 */
.article-refs {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--border-soft);
}
.ref-label {
  margin: 0 0 8px;
  color: var(--xq-teal);
  font-size: 12px;
  font-weight: 600;
}
.ref-card {
  padding: 12px 14px;
  border-radius: 13px;
  border: 1px solid rgba(58, 148, 134, 0.2);
  background: rgba(255, 255, 255, 0.78);
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s, border-color 0.2s;
}
.night-mode .ref-card {
  background: rgba(15, 29, 38, 0.72);
}
.ref-card:hover {
  transform: translateY(-2px);
  border-color: var(--xq-teal);
  box-shadow: 0 8px 20px rgba(58, 148, 134, 0.14);
}
.ref-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.ref-card strong {
  color: var(--text-main);
  font-size: 13.5px;
}
.ref-cat {
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--xq-teal-soft);
  color: var(--xq-teal-deep);
  font-size: 10.5px;
}
.ref-card p {
  margin: 6px 0;
  color: var(--text-sub);
  font-size: 12px;
  line-height: 1.55;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.ref-cta {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--xq-teal);
}

.load-earlier {
  display: block;
  margin: 0 auto 18px;
  padding: 6px 16px;
  border: 1px solid var(--border-soft);
  border-radius: 999px;
  color: var(--text-sub);
  background: rgba(255, 255, 255, 0.7);
  font-size: 12px;
  cursor: pointer;
}

.typing {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 10px 16px;
}
.typing-text {
  font-size: 12.5px;
  color: var(--text-sub);
  margin-right: 4px;
}
.typing i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--xq-teal);
  animation: pulseDot 1s infinite alternate;
}
.typing i:nth-child(3) {
  animation-delay: 0.2s;
}
.typing i:nth-child(4) {
  animation-delay: 0.4s;
}
@keyframes pulseDot {
  from {
    opacity: 0.25;
    transform: translateY(0);
  }
  to {
    opacity: 1;
    transform: translateY(-3px);
  }
}

/* 快捷灵感与输入区 */
.suggestions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 0 7% 10px;
}
.suggestions button {
  padding: 7px 14px;
  border: 1px solid var(--border-soft);
  border-radius: 999px;
  color: var(--text-sub);
  background: rgba(255, 255, 255, 0.65);
  cursor: pointer;
  font-size: 12px;
  transition: all 0.2s;
}
.night-mode .suggestions button {
  background: rgba(255, 255, 255, 0.06);
}
.suggestions button:hover {
  border-color: var(--xq-teal);
  color: var(--xq-teal);
  transform: translateY(-1px);
}

.composer {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  margin: 0 7%;
  padding: 10px 10px 10px 16px;
  border: 1.5px solid var(--border-soft);
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.88);
  transition: border-color 0.2s, box-shadow 0.2s;
}
.night-mode .composer {
  background: rgba(255, 255, 255, 0.06);
}
.composer:focus-within {
  border-color: var(--xq-teal);
  box-shadow: 0 0 0 4px rgba(58, 148, 134, 0.12);
}
.composer textarea {
  flex: 1;
  resize: none;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--text-main);
  font-size: 14px;
  line-height: 24px;
  max-height: 132px;
}
.composer textarea::placeholder {
  color: var(--text-sub);
  opacity: 0.7;
}
.send {
  display: grid;
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  place-items: center;
  border: 0;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(135deg, #43a192, #2b7b70);
  cursor: pointer;
  font-size: 18px;
  font-weight: 700;
  transition: transform 0.15s;
}
.send:not(:disabled):hover {
  transform: translateY(-1px);
}
.send:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}

.disclaimer {
  margin: 9px 7% 12px;
  color: var(--text-sub);
  opacity: 0.72;
  text-align: center;
  font-size: 10.5px;
}

.article-meta-bar {
  margin-bottom: 14px;
  display: flex;
  gap: 10px;
  align-items: center;
}
.article-tags {
  font-size: 12px;
  color: var(--xq-muted);
}
.detail-content {
  max-height: 60vh;
  overflow-y: auto;
  white-space: pre-wrap;
  color: var(--xq-ink-soft);
  font-size: 14.5px;
  line-height: 1.95;
}

@media (max-width: 1024px) {
  .header-tools .tool-pill span:last-child {
    display: none;
  }
}
@media (max-width: 780px) {
  .public-nav {
    gap: 10px;
    font-size: 12px;
  }
  .chat-shell {
    padding: 0;
  }
  .chat-layout {
    border-radius: 0;
    grid-template-columns: 1fr;
  }
  .conversation-list {
    display: none;
  }
  .counselor-intro {
    padding: 14px 16px;
  }
  .messages,
  .suggestions {
    padding-left: 16px;
    padding-right: 16px;
  }
  .composer,
  .disclaimer {
    margin-left: 16px;
    margin-right: 16px;
  }
}

.message-row {
  animation: xqMsgPop 0.34s cubic-bezier(0.22, 1, 0.36, 1) both;
}

@keyframes xqMsgPop {
  from {
    opacity: 0;
    transform: translateY(10px) scale(0.985);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}
</style>
