<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { chatApi } from '@/api';
import type { ChatMessage, ChatStatus } from '@/api/types';
import { useScreenStore } from '@/stores/screen';
import { renderMarkdown } from '@/utils/markdown';
import { readSse } from '@/utils/sse';
import { MOBILE_QUERY } from '@/utils/viewport';

const SESSION_KEY = 'villa.chat.session';
const COLLAPSED_KEY = 'villa.chat.collapsed';
/** 이보다 좁은 PC 화면은 처음에 접어 두고 본문을 넓게 쓴다. */
const WIDE_QUERY = '(min-width: 1100px)';

/** 채팅이 부른 데이터 도구를 사용자 말로 보여 준다. */
const TOOL_LABELS: Record<string, string> = {
  search_regions: '지역 찾기',
  get_region: '동 점수',
  get_region_trend: '가격 추이',
  get_region_zones: '구역·규제',
  get_region_notices: '동 고시',
  get_recent_notices: '최근 고시',
  get_recommendations: '추천 순위',
  get_area_summary: '지역 통계',
  compare_regions: '동 비교',
  list_listings: '매물 목록',
  get_listing_analysis: '매물 분석',
  get_watch_overview: '관심 목록',
  get_profile: '내 조건',
  get_regulation_report: '세금·대출',
  search_rules: '규정 검색',
  get_score_guide: '점수 설명서',
};

const DEFAULT_QUESTIONS = ['이 서비스 점수는 어떻게 읽으면 돼?', '빌라 살 때 꼭 확인할 것 알려줘'];

const screen = useScreenStore();
const mobileMedia = window.matchMedia(MOBILE_QUERY);
const mobile = ref(mobileMedia.matches);
/** 휴대폰: 전체 화면 시트를 열었는가 */
const open = ref(false);
/** PC: 오른쪽 고정 칸을 접었는가 (기억해 둔다) */
const collapsed = ref(
  localStorage.getItem(COLLAPSED_KEY) !== null
    ? localStorage.getItem(COLLAPSED_KEY) === '1'
    : !window.matchMedia(WIDE_QUERY).matches,
);
const visible = computed(() => (mobile.value ? open.value : !collapsed.value));
const status = ref<ChatStatus | null>(null);
const sessionId = ref<string | null>(localStorage.getItem(SESSION_KEY));
const messages = ref<ChatMessage[]>([]);
const input = ref('');
const busy = ref(false);
const listEl = ref<HTMLElement>();
const inputEl = ref<HTMLTextAreaElement>();
let controller: AbortController | null = null;

const contextLabel = computed(() => {
  const c = screen.context;
  const region = (c.selectedRegion as { name?: string } | undefined)?.name;
  const listing = (c.listing as { title?: string } | undefined)?.title;
  return [c.title, region ?? listing].filter(Boolean).join(' · ');
});
const questions = computed(() => (screen.suggestions.length ? screen.suggestions : DEFAULT_QUESTIONS));

function toolLabel(name: string): string {
  return TOOL_LABELS[name] ?? name;
}

async function loadStatus() {
  try {
    status.value = await chatApi.status();
  } catch {
    status.value = { available: false, engine: null, detail: '서버에 연결하지 못했어요.' };
  }
}

async function restore() {
  if (!sessionId.value) return;
  try {
    const s = await chatApi.get(sessionId.value);
    messages.value = s.messages;
  } catch {
    sessionId.value = null;
    localStorage.removeItem(SESSION_KEY);
  }
}

async function activate() {
  await loadStatus();
  if (!messages.value.length) await restore();
  scrollDown();
  if (mobile.value) nextTick(() => inputEl.value?.focus());
}

function show() {
  if (mobile.value) open.value = true;
  else {
    collapsed.value = false;
    localStorage.setItem(COLLAPSED_KEY, '0');
  }
  activate();
  nextTick(() => inputEl.value?.focus());
}

function hide() {
  if (mobile.value) open.value = false;
  else {
    collapsed.value = true;
    localStorage.setItem(COLLAPSED_KEY, '1');
  }
}

function onMediaChange(e: MediaQueryListEvent) {
  mobile.value = e.matches;
  open.value = false;
}

function reset() {
  controller?.abort();
  sessionId.value = null;
  localStorage.removeItem(SESSION_KEY);
  messages.value = [];
  nextTick(() => inputEl.value?.focus());
}

function scrollDown() {
  nextTick(() => {
    if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight;
  });
}

async function send(text = input.value) {
  const question = text.trim();
  if (!question || busy.value || !status.value?.available) return;
  input.value = '';
  busy.value = true;
  messages.value.push({ role: 'user', content: question, tools: [] });
  messages.value.push({ role: 'assistant', content: '', tools: [], pending: true });
  const answer = messages.value[messages.value.length - 1];
  scrollDown();
  controller = new AbortController();
  try {
    if (!sessionId.value) {
      sessionId.value = (await chatApi.create()).id;
      localStorage.setItem(SESSION_KEY, sessionId.value);
    }
    const res = await chatApi.send(sessionId.value, question, screen.context, controller.signal);
    if (!res.ok) throw new Error(res.status === 403 ? '외부 주소에서는 채팅을 쓸 수 없어요.' : `${res.status} 오류`);
    await readSse(res, (e) => {
      const data = JSON.parse(e.data);
      if (e.event === 'delta') answer.content += data.text;
      else if (e.event === 'tool') answer.tools.push(data.name);
      else if (e.event === 'done') {
        if (data.text) answer.content = data.text;
        if (data.error) answer.error = data.error;
      }
      scrollDown();
    });
  } catch (e) {
    answer.error = controller.signal.aborted ? '멈췄어요.' : e instanceof Error ? e.message : '답을 받지 못했어요.';
  } finally {
    answer.pending = false;
    busy.value = false;
    controller = null;
    scrollDown();
  }
}

function stop() {
  controller?.abort();
}

function onKey(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault();
    send();
  }
}

watch(input, () =>
  nextTick(() => {
    const el = inputEl.value;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 140)}px`;
  }),
);

onMounted(async () => {
  mobileMedia.addEventListener('change', onMediaChange);
  if (visible.value) await activate();
  else await loadStatus();
});
onUnmounted(() => mobileMedia.removeEventListener('change', onMediaChange));
</script>

<template>
  <button v-if="mobile && !open" class="chat-fab" type="button" @click="show" aria-label="도우미에게 물어보기">
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
      <path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z" stroke-linejoin="round" />
    </svg>
    <span>물어보기</span>
  </button>

  <aside v-if="!mobile && collapsed" class="rail" aria-label="채팅 도우미">
    <button type="button" class="rail-btn" @click="show" title="도우미 열기">
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
        <path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z" stroke-linejoin="round" />
      </svg>
      <span class="rail-text">도우미에게 물어보기</span>
    </button>
  </aside>

  <aside v-if="visible" class="chat" :class="{ sheet: mobile }" :role="mobile ? 'dialog' : 'complementary'" aria-label="채팅 도우미">
    <header class="chat-head">
      <div class="head-main">
        <strong>도우미</strong>
        <span class="muted small" v-if="status?.engine">{{ status.engine }}</span>
      </div>
      <button class="icon" type="button" title="새 대화" @click="reset" :disabled="busy">새 대화</button>
      <button v-if="mobile" class="icon close" type="button" title="닫기" aria-label="닫기" @click="hide">✕</button>
      <button v-else class="icon" type="button" title="접기" aria-label="도우미 접기" @click="hide">접기 ›</button>
    </header>

    <div class="context small" v-if="contextLabel">
      <span class="dot" />보고 있는 화면: <b>{{ contextLabel }}</b>
    </div>

    <div class="list" ref="listEl">
      <div v-if="status && !status.available" class="notice warn small">{{ status.detail }}</div>

      <div v-if="!messages.length" class="empty">
        <p>숫자나 용어가 어렵다면 편하게 물어보세요. 지금 보고 있는 화면과 서비스 데이터를 직접 찾아보고 답해요.</p>
        <div class="chips">
          <button v-for="q in questions" :key="q" type="button" class="chip" :disabled="!status?.available" @click="send(q)">
            {{ q }}
          </button>
        </div>
      </div>

      <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
        <div v-if="m.role === 'user'" class="bubble">{{ m.content }}</div>
        <template v-else>
          <div v-if="m.tools.length" class="tools small">
            <span v-for="(t, j) in m.tools" :key="j" class="tool">{{ toolLabel(t) }}</span>
          </div>
          <div v-if="m.content" class="md" v-html="renderMarkdown(m.content)" />
          <div v-if="m.pending" class="typing small muted">
            <span class="spinner" />{{ m.tools.length ? '데이터를 보고 정리하는 중' : '생각하는 중' }}
          </div>
          <div v-if="m.error" class="notice danger small">{{ m.error }}</div>
        </template>
      </div>
    </div>

    <form class="composer" @submit.prevent="send()">
      <textarea
        ref="inputEl"
        v-model="input"
        rows="1"
        :placeholder="status?.available ? '예: 이 동은 왜 감점됐어?' : '지금은 채팅을 쓸 수 없어요'"
        :disabled="!status?.available"
        maxlength="4000"
        @keydown="onKey"
      />
      <button v-if="busy" type="button" class="send stop" @click="stop">멈춤</button>
      <button v-else type="submit" class="send" :disabled="!input.trim() || !status?.available">보내기</button>
    </form>
    <p class="foot small muted">답은 서비스 데이터 기준 참고용이에요. 세금·대출·계약은 전문가와 꼭 확인하세요.</p>
  </aside>
</template>

<style scoped>
.chat-fab {
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 1200;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 11px 16px;
  border: none;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font-weight: 600;
  box-shadow: 0 6px 20px rgba(47, 91, 234, 0.35);
  cursor: pointer;
}

/* PC: 본문 옆 고정 칸. 창을 스크롤해도 화면 높이에 붙어 있다. */
.chat,
.rail {
  position: sticky;
  top: 52px;
  flex: none;
  height: calc(100vh - 52px);
  background: var(--surface);
  border-left: 1px solid var(--border);
}

.chat {
  width: 380px;
  display: flex;
  flex-direction: column;
}

.rail {
  width: 44px;
}

.rail-btn {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 14px 0;
  border: none;
  background: var(--accent-soft);
  color: var(--accent);
  cursor: pointer;
  font: inherit;
  font-weight: 600;
}

.rail-text {
  writing-mode: vertical-rl;
  letter-spacing: 2px;
}

.chat-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--border);
}

.head-main {
  flex: 1;
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.icon {
  border: 1px solid var(--border);
  background: var(--surface);
  border-radius: 8px;
  padding: 4px 10px;
  font-size: 12px;
  cursor: pointer;
  color: var(--text);
}

.icon.close {
  border: none;
  font-size: 15px;
  padding: 4px 6px;
}

.context {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  background: var(--accent-soft);
  color: var(--accent);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.context b {
  overflow: hidden;
  text-overflow: ellipsis;
}

.dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
}

.list {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.empty p {
  margin: 4px 0 12px;
  color: var(--muted);
}

.chips {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.chip {
  text-align: left;
  border: 1px solid var(--border);
  background: var(--bg);
  border-radius: 10px;
  padding: 8px 10px;
  cursor: pointer;
  color: var(--text);
  font: inherit;
}

.chip:hover:not(:disabled) {
  border-color: var(--accent);
  color: var(--accent);
}

.msg.user {
  align-self: flex-end;
  max-width: 85%;
}

.bubble {
  background: var(--accent);
  color: #fff;
  padding: 8px 12px;
  border-radius: 14px 14px 4px 14px;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg.assistant {
  max-width: 100%;
}

.tools {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 6px;
}

.tool {
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--good-soft);
  color: var(--good);
}

.tool::before {
  content: '✓ ';
}

.typing {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
}

.spinner {
  width: 12px;
  height: 12px;
  border: 2px solid var(--border);
  border-top-color: var(--accent);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.notice {
  padding: 8px 10px;
  border-radius: 8px;
  margin-top: 6px;
}

.notice.warn {
  background: var(--warn-soft);
  color: #8a5a00;
}

.notice.danger {
  background: var(--danger-soft);
  color: var(--danger);
}

.composer {
  display: flex;
  gap: 6px;
  align-items: flex-end;
  padding: 10px 12px 4px;
  border-top: 1px solid var(--border);
}

.composer textarea {
  flex: 1;
  resize: none;
  font: inherit;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  max-height: 140px;
  /* iOS 는 16px 미만 입력창에서 화면을 확대한다 */
  font-size: 16px;
}

.send {
  border: none;
  background: var(--accent);
  color: #fff;
  border-radius: 10px;
  padding: 9px 14px;
  font-weight: 600;
  cursor: pointer;
}

.send:disabled {
  opacity: 0.45;
  cursor: default;
}

.send.stop {
  background: var(--muted);
}

.foot {
  margin: 0;
  padding: 2px 12px 10px;
}

.md :deep(h3),
.md :deep(h4),
.md :deep(h5) {
  margin: 12px 0 6px;
  font-size: 14px;
}

.md :deep(h3) {
  font-size: 15px;
}

.md :deep(p) {
  margin: 6px 0;
}

.md :deep(ul),
.md :deep(ol) {
  margin: 6px 0;
  padding-left: 20px;
}

.md :deep(li.nested) {
  margin-left: 16px;
  list-style: circle;
}

.md :deep(code) {
  background: var(--bg);
  padding: 1px 4px;
  border-radius: 4px;
  font-size: 12px;
}

.md :deep(pre) {
  background: var(--bg);
  padding: 8px;
  border-radius: 8px;
  overflow-x: auto;
}

.md :deep(.md-table) {
  overflow-x: auto;
  margin: 6px 0;
}

.md :deep(table) {
  border-collapse: collapse;
  font-size: 13px;
  width: 100%;
}

.md :deep(th),
.md :deep(td) {
  border: 1px solid var(--border);
  padding: 4px 6px;
  text-align: left;
}

.md :deep(th) {
  background: var(--bg);
}

.md :deep(blockquote) {
  margin: 6px 0;
  padding: 4px 10px;
  border-left: 3px solid var(--border);
  color: var(--muted);
}

@media (max-width: 640px) {
  .chat-fab {
    right: 14px;
    bottom: 14px;
    padding: 10px 14px;
  }

  /* 휴대폰: 본문 옆에 둘 자리가 없어 전체 화면 시트로 연다 */
  .chat.sheet {
    position: fixed;
    inset: 0;
    width: 100%;
    height: 100dvh;
    border-left: none;
    z-index: 2000;
  }

  .chat-head {
    padding-top: max(10px, env(safe-area-inset-top));
  }

  .foot {
    padding-bottom: max(10px, env(safe-area-inset-bottom));
  }
}
</style>
