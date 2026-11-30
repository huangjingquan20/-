/**
 * 心晴助手治愈内容与情绪视觉词典
 */

export const COMPANION_MODES = [
  {
    id: 'gentle',
    name: '温柔倾听',
    emoji: '🌿',
    tagline: '温暖共情 · 轻柔接住情绪',
    accent: '#3a9486',
  },
  {
    id: 'cbt',
    name: 'CBT 梳理',
    emoji: '💡',
    tagline: '苏格拉底提问 · 看见新视角',
    accent: '#4a7ec7',
  },
  {
    id: 'night',
    name: '深夜树洞',
    emoji: '🌙',
    tagline: '安静低刺激 · 陪伴失眠夜晚',
    accent: '#6f6bb8',
  },
  {
    id: 'action',
    name: '微行动拆解',
    emoji: '⚡',
    tagline: '对抗拖延内耗 · 5分钟起步',
    accent: '#d98a2b',
  },
];

export const MOOD_OPTIONS = [
  {
    code: 'sunny',
    label: '心晴朗朗',
    emoji: '☀️',
    color: '#e6a637',
    bg: 'linear-gradient(135deg, #fff5dc 0%, #fde6b3 100%)',
    prompt: '今天感觉心情很晴朗，想和你分享一件让我开心的小事。',
  },
  {
    code: 'calm',
    label: '林间平和',
    emoji: '🍃',
    color: '#3a9486',
    bg: 'linear-gradient(135deg, #e5f6f2 0%, #c8ece4 100%)',
    prompt: '此刻心里比较平静，只是想找你慢悠悠聊会儿天。',
  },
  {
    code: 'cloudy',
    label: '多云思绪',
    emoji: '⛅',
    color: '#6b8ba4',
    bg: 'linear-gradient(135deg, #ebf2f7 0%, #d5e3ee 100%)',
    prompt: '脑海里有些理不清的思绪，像多云的天，想和你一起理一理。',
  },
  {
    code: 'anxious',
    label: '微风紧绷',
    emoji: '🌬️',
    color: '#5b82c4',
    bg: 'linear-gradient(135deg, #e9f0fb 0%, #d3e1f9 100%)',
    prompt: '最近感觉心里有点焦虑紧绷，脑子停不下来。',
  },
  {
    code: 'tired',
    label: '疲惫电量低',
    emoji: '🔋',
    color: '#c98551',
    bg: 'linear-gradient(135deg, #fdf0e6 0%, #f6dbc5 100%)',
    prompt: '最近压力好大，感觉电量快耗尽了，好想歇一歇。',
  },
  {
    code: 'rainy',
    label: '阵雨低落',
    emoji: '🌧️',
    color: '#7c75b5',
    bg: 'linear-gradient(135deg, #efedf9 0%, #dcd7f4 100%)',
    prompt: '今天心里有点难过低落，想被温柔地听一听。',
  },
];

export const MOOD_TAGS = [
  '工作学习',
  '睡眠质量',
  '人际关系',
  '亲密情感',
  '自我期待',
  '身体健康',
  '独处时光',
  '运动散步',
  '完成小目标',
  '深夜思绪',
];

export const HEALING_QUOTES = [
  {
    title: '上上签 · 慢晴',
    text: '允许自己今天只做到 60 分，树梢也是在起风和停风之间慢慢长高的。',
    author: '心晴 · 今日风铃',
  },
  {
    title: '温柔签 · 停泊',
    text: '情绪不是需要被立刻修好的故障，它只是来敲门提醒你：该抱抱自己了。',
    author: '心晴 · 林间手记',
  },
  {
    title: '星光签 · 呼吸',
    text: '当你觉得整个世界太吵时，把注意力收回到这一口气里，你依然是安全的。',
    author: '心晴 · 深夜守望',
  },
  {
    title: '晨露签 · 微光',
    text: '不必急着看清整段楼梯，今天只要温柔地踏上眼前的第一级台阶就够了。',
    author: '心晴 · 晨光录',
  },
  {
    title: '云端签 · 留白',
    text: '云层再厚也只是路过天空，你本就拥有让生活重新晴朗的复原力。',
    author: '心晴 · 晴雨信箱',
  },
  {
    title: '月色签 · 关机',
    text: '夜里想不明白的事，就放心交给明天的太阳吧，此刻你的任务只有好好休息。',
    author: '心晴 · 晚安胶囊',
  },
];

export function getDailyQuote(seedOffset = 0) {
  const daySeed = Math.floor(Date.now() / 86400000) + seedOffset;
  return HEALING_QUOTES[Math.abs(daySeed) % HEALING_QUOTES.length];
}

export function findMoodMeta(code) {
  return MOOD_OPTIONS.find((item) => item.code === code) || MOOD_OPTIONS[1];
}

/**
 * 安全的轻量 Markdown 渲染：先做完整 HTML 转义防 XSS，再美化加粗与分点列表，
 * 让 AI 心理陪伴回复在气泡里更具阅读呼吸感。
 */
export function formatRichMessage(text = '') {
  if (!text) return '';
  const escaped = String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

  const withBold = escaped.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>');

  const lines = withBold.split('\n');
  const htmlParts = [];
  let inList = false;

  for (const rawLine of lines) {
    const line = rawLine.trim();
    const listMatch = line.match(/^([-•*]|\d+\.)\s+(.+)$/);
    if (listMatch) {
      if (!inList) {
        htmlParts.push('<ul class="xq-md-list">');
        inList = true;
      }
      htmlParts.push(`<li>${listMatch[2]}</li>`);
    } else {
      if (inList) {
        htmlParts.push('</ul>');
        inList = false;
      }
      if (!line) {
        htmlParts.push('<div class="xq-md-gap"></div>');
      } else {
        htmlParts.push(`<p>${line}</p>`);
      }
    }
  }
  if (inList) htmlParts.push('</ul>');
  return htmlParts.join('');
}
