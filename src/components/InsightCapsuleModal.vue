<template>
  <el-dialog v-model="visible" width="540px" align-center class="insight-dialog">
    <template #header>
      <div class="insight-head">
        <h3>💌 心灵洞察胶囊</h3>
        <p>把这一次坦诚的对话，封存成一张温暖的纪念卡片</p>
      </div>
    </template>

    <div v-if="loading" class="insight-loading">
      <div class="orb-spinner" />
      <p>心晴正在为你梳理这段对话里的光亮…</p>
    </div>

    <div v-else-if="insight" class="postcard">
      <div class="postcard-top">
        <span class="mood-chip">{{ moodMeta.emoji }} {{ insight.moodLabel || moodMeta.label }}</span>
        <span class="date-chip">{{ formattedDate }}</span>
      </div>

      <div class="keyword-row">
        <span v-for="word in insight.keywords" :key="word" class="kw-pill"># {{ word }}</span>
      </div>

      <div class="section-block">
        <h4>🌱 今日值得肯定的你</h4>
        <p>{{ insight.highlight }}</p>
      </div>

      <div class="section-block">
        <h4>🫧 一个温柔的小建议</h4>
        <p>{{ insight.gentleAction }}</p>
      </div>

      <blockquote class="quote-box">
        “{{ insight.quote }}”
      </blockquote>

      <div class="postcard-actions">
        <button type="button" class="ghost-btn" @click="copyInsight">📋 复制文案</button>
        <button type="button" class="save-btn" @click="downloadPostcard">🖼️ 保存精美卡片</button>
      </div>
    </div>
  </el-dialog>
</template>

<script setup>
import { computed } from 'vue';
import { ElMessage } from 'element-plus';
import { findMoodMeta } from '../utils/sanctuaryData';

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  loading: { type: Boolean, default: false },
  insight: { type: Object, default: null },
});
const emit = defineEmits(['update:modelValue']);

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
});

const moodMeta = computed(() => findMoodMeta(props.insight?.moodCode));

const formattedDate = computed(() => {
  const date = props.insight?.generatedAt ? new Date(props.insight.generatedAt) : new Date();
  return date.toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric' });
});

async function copyInsight() {
  if (!props.insight) return;
  const text = [
    `【心晴 · 心灵洞察胶囊】${formattedDate.value}`,
    `情绪基调：${props.insight.moodLabel}`,
    `关键词：${(props.insight.keywords || []).map((k) => `#${k}`).join(' ')}`,
    `值得肯定的你：${props.insight.highlight}`,
    `温柔小建议：${props.insight.gentleAction}`,
    `送给你的一句话：“${props.insight.quote}”`,
  ].join('\n');
  try {
    await navigator.clipboard.writeText(text);
    ElMessage.success('洞察胶囊文案已复制');
  } catch {
    ElMessage.error('复制失败，请手动选中复制');
  }
}

function wrapText(ctx, text, x, y, maxWidth, lineHeight) {
  let line = '';
  let currentY = y;
  for (const ch of String(text || '')) {
    const testLine = line + ch;
    if (ctx.measureText(testLine).width > maxWidth && line) {
      ctx.fillText(line, x, currentY);
      line = ch;
      currentY += lineHeight;
    } else {
      line = testLine;
    }
  }
  if (line) {
    ctx.fillText(line, x, currentY);
    currentY += lineHeight;
  }
  return currentY;
}

function downloadPostcard() {
  if (!props.insight) return;
  const canvas = document.createElement('canvas');
  canvas.width = 960;
  canvas.height = 1140;
  const ctx = canvas.getContext('2d');

  // 柔和晨光渐变背景
  const grad = ctx.createLinearGradient(0, 0, 960, 1140);
  grad.addColorStop(0, '#eef8f5');
  grad.addColorStop(0.55, '#f9fcfa');
  grad.addColorStop(1, '#fdf5e6');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 960, 1140);

  // 柔光装饰圆
  const orb = ctx.createRadialGradient(820, 140, 20, 820, 140, 260);
  orb.addColorStop(0, 'rgba(58, 148, 134, 0.22)');
  orb.addColorStop(1, 'rgba(58, 148, 134, 0)');
  ctx.fillStyle = orb;
  ctx.fillRect(0, 0, 960, 1140);

  // 白色主体卡片
  ctx.fillStyle = 'rgba(255,255,255,0.92)';
  ctx.beginPath();
  ctx.roundRect(64, 72, 832, 996, 36);
  ctx.fill();
  ctx.strokeStyle = 'rgba(58,148,134,0.16)';
  ctx.lineWidth = 2;
  ctx.stroke();

  // 顶部标题
  ctx.fillStyle = '#3a9486';
  ctx.font = '600 26px "PingFang SC", "Microsoft YaHei", sans-serif';
  ctx.fillText('心晴助手 · 心灵洞察胶囊', 120, 152);

  ctx.fillStyle = '#8aa0a6';
  ctx.font = '22px "PingFang SC", "Microsoft YaHei", sans-serif';
  ctx.fillText(formattedDate.value, 120, 192);

  // 关键词
  ctx.fillStyle = '#256e64';
  ctx.font = '600 24px "PingFang SC", "Microsoft YaHei", sans-serif';
  const kwText = (props.insight.keywords || []).map((k) => `# ${k}`).join('    ');
  ctx.fillText(kwText, 120, 264);

  // 分区 1
  ctx.fillStyle = '#1f333a';
  ctx.font = '700 28px "PingFang SC", "Microsoft YaHei", sans-serif';
  ctx.fillText('今日值得肯定的你', 120, 350);
  ctx.fillStyle = '#475f66';
  ctx.font = '26px "PingFang SC", "Microsoft YaHei", sans-serif';
  let nextY = wrapText(ctx, props.insight.highlight, 120, 404, 720, 44);

  // 分区 2
  nextY += 36;
  ctx.fillStyle = '#1f333a';
  ctx.font = '700 28px "PingFang SC", "Microsoft YaHei", sans-serif';
  ctx.fillText('一个温柔的小建议', 120, nextY);
  ctx.fillStyle = '#475f66';
  ctx.font = '26px "PingFang SC", "Microsoft YaHei", sans-serif';
  nextY = wrapText(ctx, props.insight.gentleAction, 120, nextY + 54, 720, 44);

  // 底部金句卡片
  const quoteTop = Math.max(nextY + 46, 740);
  ctx.fillStyle = '#f1f9f7';
  ctx.beginPath();
  ctx.roundRect(112, quoteTop, 736, 175, 24);
  ctx.fill();

  ctx.fillStyle = '#245e56';
  ctx.font = '600 28px "PingFang SC", "Microsoft YaHei", sans-serif';
  wrapText(ctx, `“${props.insight.quote}”`, 148, quoteTop + 68, 664, 46);

  ctx.fillStyle = '#8aa0a6';
  ctx.font = '20px "PingFang SC", "Microsoft YaHei", sans-serif';
  ctx.fillText('愿每一次对话，都带来一点晴朗 · XinQing AI', 120, 1020);

  const link = document.createElement('a');
  link.download = `心晴洞察胶囊-${Date.now()}.png`;
  link.href = canvas.toDataURL('image/png');
  link.click();
  ElMessage.success('心灵洞察卡片已保存');
}
</script>

<style scoped>
.insight-head h3 {
  margin: 0;
  font-size: 18px;
  color: var(--xq-ink);
}
.insight-head p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--xq-muted);
}

.insight-loading {
  padding: 56px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  color: var(--xq-ink-soft);
}
.orb-spinner {
  width: 54px;
  height: 54px;
  border-radius: 50%;
  background: conic-gradient(from 0deg, #3a9486, #e6a637, #a2dfd4, #3a9486);
  animation: spinOrb 1.2s linear infinite;
  -webkit-mask: radial-gradient(circle, transparent 58%, #000 60%);
  mask: radial-gradient(circle, transparent 58%, #000 60%);
}
@keyframes spinOrb {
  to {
    transform: rotate(360deg);
  }
}

.postcard {
  padding: 22px;
  border-radius: 20px;
  background: linear-gradient(155deg, #f1faf7 0%, #ffffff 55%, #fef8ec 100%);
  border: 1px solid rgba(58, 148, 134, 0.16);
  animation: xqRiseIn 0.45s ease;
}
.postcard-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.mood-chip {
  padding: 5px 12px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid rgba(58, 148, 134, 0.18);
  font-size: 12.5px;
  font-weight: 600;
  color: var(--xq-teal-deep);
}
.date-chip {
  font-size: 12px;
  color: var(--xq-muted);
}
.keyword-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 18px;
}
.kw-pill {
  padding: 4px 11px;
  border-radius: 999px;
  background: var(--xq-teal-soft);
  color: var(--xq-teal-deep);
  font-size: 12px;
  font-weight: 500;
}
.section-block {
  margin-bottom: 14px;
}
.section-block h4 {
  margin: 0 0 6px;
  font-size: 13.5px;
  color: var(--xq-ink);
}
.section-block p {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.75;
  color: var(--xq-ink-soft);
}
.quote-box {
  margin: 18px 0 0;
  padding: 14px 18px;
  border-radius: 14px;
  background: rgba(58, 148, 134, 0.08);
  border-left: 3px solid var(--xq-teal);
  color: var(--xq-teal-deep);
  font-size: 14px;
  line-height: 1.7;
  font-weight: 500;
}
.postcard-actions {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
.ghost-btn,
.save-btn {
  padding: 9px 16px;
  border-radius: 999px;
  border: 0;
  font-size: 13px;
  cursor: pointer;
}
.ghost-btn {
  background: #edf5f3;
  color: var(--xq-ink-soft);
}
.save-btn {
  background: linear-gradient(135deg, #43a192, #2b7b70);
  color: #fff;
  font-weight: 600;
  box-shadow: 0 8px 18px rgba(43, 123, 112, 0.25);
}
</style>
