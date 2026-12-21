<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { chatApi } from '@/api';
import type { ChatMessage, ChatSessionSummary, ChatStatus } from '@/api/types';
import { useScreenStore } from '@/stores/screen';
import { timeAgo } from '@/utils/format';
import { renderMarkdown } from '@/utils/markdown';
import { readSse } from '@/utils/sse';
import { MOBILE_QUERY } from '@/utils/viewport';

const SESSION_KEY = 'villa.chat.session';
const COLLAPSED_KEY = 'villa.chat.collapsed';
/** 이보다 좁은 PC 화면은 처음에 접어 두고 본문을 넓게 쓴다. */
const WIDE_QUERY = '(min-width: 1100px)';

/** 채팅이 부른 데이터 도구를 사용자 말로 보여 준다. */
const TOOL_LABELS: Record<string, string> = {
  get_data_overview: '데이터 현황',
  query_regions: '서울 전체 동 검색',
  district_stats: '구별 집계',
  search_all: '전체 검색',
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

const GLOBAL_QUESTIONS = ['서울에서 월세수익률 높고 감점 없는 동 5곳은?', '구별로 보면 어디 점수가 높아?'];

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

const view = ref<'chat' | 'history'>('chat');
const status = ref<ChatStatus | null>(null);
const sessionId = ref<string | null>(localStorage.getItem(SESSION_KEY));
const sessionTitle = ref<string | null>(null);
const messages = ref<ChatMessage[]>([]);
const sessions = ref<ChatSessionSummary[]>([]);
const historyQuery = ref('');
const historyLoading = ref(false);
const input = ref('');
const busy = ref(false);
const expandedTools = ref<Set<number>>(new Set());
const listEl = ref<HTMLElement>();
const inputEl = ref<HTMLTextAreaElement>();
let controller: AbortController | null = null;

const contextTitle = computed(() => screen.context.title || '화면');
const contextDetail = computed(() => {
  const c = screen.context;
  return (
    (c.selectedRegion as { name?: string } | undefined)?.name ?? (c.listing as { title?: string } | undefined)?.title ?? ''
  );
});
const pageQuestions = computed(() => screen.suggestions);
const filteredSessions = computed(() => {
  const q = historyQuery.value.trim();
  return q
    ? sessions.value.filter((s) => `${s.title ?? ''} ${s.preview ?? ''}`.includes(q))
    : sessions.value;
});
const ready = computed(() => !!status.value?.available);

function toolLabel(name: string): string {
  return TOOL_LABELS[name] ?? name;
}

/** 목록 미리보기용: 마크다운 기호를 걷어 낸다. */
function plain(text: string | null): string {
  return (text ?? '')
    .replace(/[#*`>|]/g, '')
    .replace(/-{3,}/g, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function uniqueTools(tools: string[]): string[] {
  return [...new Set(tools)];
}

async function loadStatus() {
  try {
    status.value = await chatApi.status();
  } catch {
    status.value = { available: false, engine: null, detail: '서버에 연결하지 못했어요.' };
  }
}

async function loadSession(id: string) {
  try {
    const s = await chatApi.get(id);
    sessionId.value = id;
    sessionTitle.value = s.title;
    messages.value = s.messages;
    expandedTools.value = new Set();
    localStorage.setItem(SESSION_KEY, id);
  } catch {
    if (sessionId.value === id) startNew();
  }
}

async function activate() {
  await loadStatus();
  if (!messages.value.length && sessionId.value) await loadSession(sessionId.value);
  scrollDown();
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

function startNew() {
  controller?.abort();
  sessionId.value = null;
  sessionTitle.value = null;
  localStorage.removeItem(SESSION_KEY);
  messages.value = [];
  view.value = 'chat';
  nextTick(() => inputEl.value?.focus());
}

async function openHistory() {
  view.value = 'history';
  historyLoading.value = true;
  try {
    sessions.value = await chatApi.sessions();
  } finally {
    historyLoading.value = false;
  }
}

async function pick(s: ChatSessionSummary) {
  if (busy.value) return;
  await loadSession(s.id);
  view.value = 'chat';
  scrollDown();
}

async function removeSession(s: ChatSessionSummary) {
  if (!window.confirm(`"${s.title ?? '제목 없는 대화'}" 대화를 지울까요? 되돌릴 수 없어요.`)) return;
  await chatApi.remove(s.id);
  sessions.value = sessions.value.filter((x) => x.id !== s.id);
  if (sessionId.value === s.id) startNew();
}

function scrollDown() {
  nextTick(() => {
    if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight;
  });
}

function toggleTools(i: number) {
  const next = new Set(expandedTools.value);
  if (next.has(i)) next.delete(i);
  else next.add(i);
  expandedTools.value = next;
}

async function send(text = input.value) {
  const question = text.trim();
  if (!question || busy.value || !ready.value) return;
  view.value = 'chat';
  input.value = '';
  busy.value = true;
  messages.value.push({ role: 'user', content: question, tools: [] });
  messages.value.push({ role: 'assistant', content: '', tools: [], pending: true });
  const answer = messages.value[messages.value.length - 1];
  if (!sessionTitle.value) sessionTitle.value = question.length > 40 ? `${question.slice(0, 40)}…` : question;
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
    answer.error = controller.signal.aborted ? '답을 멈췄어요.' : e instanceof Error ? e.message : '답을 받지 못했어요.';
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

function onMediaChange(e: MediaQueryListEvent) {
  mobile.value = e.matches;
  open.value = false;
}

watch(input, () =>
  nextTick(() => {
    const el = inputEl.value;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 160)}px`;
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
  <button v-if="mobile && !open" class="fab" type="button" @click="show" aria-label="도우미에게 물어보기">
    <span class="fab-mark">
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" /></svg>
    </span>
    물어보기
  </button>

  <aside v-if="!mobile && collapsed" class="rail" aria-label="채팅 도우미">
    <button type="button" class="rail-btn" @click="show" title="도우미 열기">
      <span class="mark small-mark">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" /></svg>
      </span>
      <span class="rail-text">도우미</span>
    </button>
  </aside>

  <aside
    v-if="visible"
    class="chat"
    :class="{ sheet: mobile }"
    :role="mobile ? 'dialog' : 'complementary'"
    aria-label="채팅 도우미"
  >
    <!-- 머리 -->
    <header class="head">
      <span class="mark">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" /></svg>
      </span>
      <div class="head-text">
        <div class="head-title">{{ view === 'history' ? '대화 목록' : (sessionTitle ?? '빌라 도우미') }}</div>
        <div class="head-sub">
          <span class="live" :class="{ off: !ready }" />
          {{ ready ? `${status?.engine} · 서비스 데이터 연결됨` : '연결 안 됨' }}
        </div>
      </div>
      <div class="head-actions">
        <button
          class="ibtn"
          type="button"
          :class="{ on: view === 'history' }"
          :title="view === 'history' ? '대화로 돌아가기' : '대화 목록'"
          @click="view === 'history' ? (view = 'chat') : openHistory()"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h10" /></svg>
        </button>
        <button class="ibtn" type="button" title="새 대화" :disabled="busy" @click="startNew">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
        </button>
        <button class="ibtn" type="button" :title="mobile ? '닫기' : '접기'" @click="hide">
          <svg v-if="mobile" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
          <svg v-else viewBox="0 0 24 24" aria-hidden="true"><path d="M9 6l6 6-6 6" /></svg>
        </button>
      </div>
    </header>

    <!-- 대화 목록 -->
    <section v-if="view === 'history'" class="history">
      <div class="history-tools">
        <input v-model="historyQuery" class="search" type="search" placeholder="대화 검색" />
        <button class="primary-sm" type="button" @click="startNew">새 대화</button>
      </div>
      <p v-if="historyLoading" class="hint">불러오는 중…</p>
      <p v-else-if="!filteredSessions.length" class="hint">
        {{ historyQuery ? '맞는 대화가 없어요.' : '아직 나눈 대화가 없어요.' }}
      </p>
      <ul v-else class="sessions">
        <li v-for="s in filteredSessions" :key="s.id" :class="{ current: s.id === sessionId }" @click="pick(s)">
          <div class="s-main">
            <div class="s-title">{{ s.title ?? '제목 없는 대화' }}</div>
            <div class="s-preview">{{ plain(s.preview) }}</div>
          </div>
          <div class="s-meta">
            <span>{{ timeAgo(s.updatedAt) }}</span>
            <span class="s-count">{{ s.messageCount }}</span>
          </div>
          <button class="s-del" type="button" title="대화 지우기" @click.stop="removeSession(s)">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 7h14M10 7V5h4v2M7 7l1 12h8l1-12" /></svg>
          </button>
        </li>
      </ul>
    </section>

    <!-- 대화 -->
    <template v-else>
      <div class="scroll" ref="listEl">
        <div v-if="status && !ready" class="alert warn">{{ status.detail }}</div>

        <div v-if="!messages.length" class="welcome">
          <span class="mark big">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" /></svg>
          </span>
          <h3>무엇이든 물어보세요</h3>
          <p>보고 있는 화면과 서울 전체 데이터를 직접 찾아보고, 숫자와 용어를 쉬운 말로 풀어 드려요.</p>

          <div v-if="pageQuestions.length" class="q-group">
            <div class="q-label">이 화면에 대해</div>
            <button v-for="q in pageQuestions" :key="q" type="button" class="q" :disabled="!ready" @click="send(q)">
              <span>{{ q }}</span>
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg>
            </button>
          </div>
          <div class="q-group">
            <div class="q-label">서울 전체에서</div>
            <button v-for="q in GLOBAL_QUESTIONS" :key="q" type="button" class="q" :disabled="!ready" @click="send(q)">
              <span>{{ q }}</span>
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg>
            </button>
          </div>
        </div>

        <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
          <div v-if="m.role === 'user'" class="bubble">{{ m.content }}</div>
          <template v-else>
            <span class="mark avatar">
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" /></svg>
            </span>
            <div class="answer">
              <button v-if="m.tools.length" type="button" class="tools" @click="toggleTools(i)">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7c0-1.7 3.6-3 8-3s8 1.3 8 3-3.6 3-8 3-8-1.3-8-3zm0 0v10c0 1.7 3.6 3 8 3s8-1.3 8-3V7M4 12c0 1.7 3.6 3 8 3s8-1.3 8-3" /></svg>
                데이터 {{ uniqueTools(m.tools).length }}가지 확인
                <span class="chev" :class="{ up: expandedTools.has(i) || m.pending }">›</span>
              </button>
              <div v-if="m.tools.length && (expandedTools.has(i) || m.pending)" class="tool-list">
                <span v-for="t in uniqueTools(m.tools)" :key="t" class="tool">{{ toolLabel(t) }}</span>
              </div>
              <div v-if="m.content" class="md" v-html="renderMarkdown(m.content)" />
              <div v-if="m.pending" class="typing">
                <span class="dots"><i /><i /><i /></span>
                {{ m.tools.length ? '데이터를 보고 정리하는 중' : '생각하는 중' }}
              </div>
              <div v-if="m.error" class="alert danger">{{ m.error }}</div>
            </div>
          </template>
        </div>
      </div>

      <div class="bottom">
        <div class="ctx" :title="`${contextTitle} ${contextDetail}`">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" /><circle cx="12" cy="12" r="3" /></svg>
          <span class="ctx-label">보는 중</span>
          <span class="ctx-value">{{ contextTitle }}<template v-if="contextDetail"> · {{ contextDetail }}</template></span>
        </div>
        <form class="composer" :class="{ disabled: !ready }" @submit.prevent="send()">
          <textarea
            ref="inputEl"
            v-model="input"
            rows="1"
            :placeholder="ready ? '궁금한 점을 물어보세요' : '지금은 채팅을 쓸 수 없어요'"
            :disabled="!ready"
            maxlength="4000"
            @keydown="onKey"
          />
          <button v-if="busy" type="button" class="send stop" title="멈춤" @click="stop">
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="7" y="7" width="10" height="10" rx="2" /></svg>
          </button>
          <button v-else type="submit" class="send" title="보내기" :disabled="!input.trim() || !ready">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 19V5M6 11l6-6 6 6" /></svg>
          </button>
        </form>
        <p class="foot">참고용 답변이에요. 세금·대출·계약은 전문가와 꼭 확인하세요.</p>
      </div>
    </template>
  </aside>
</template>

<style scoped>
/* ---------- 공통 ---------- */
svg {
  width: 16px;
  height: 16px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
  flex: none;
}

.mark {
  display: inline-grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border-radius: 10px;
  background: linear-gradient(135deg, #3b6cf6, #7c5cf0);
  color: #fff;
  flex: none;
}

.mark svg {
  fill: currentColor;
  stroke: none;
  width: 15px;
  height: 15px;
}

/* ---------- 칸 ---------- */
.chat,
.rail {
  position: sticky;
  top: 52px;
  flex: none;
  height: calc(100vh - 52px);
  background: var(--chat-bg);
  border-left: 1px solid var(--border);
}

.chat {
  width: 384px;
  display: flex;
  flex-direction: column;
}

.rail {
  width: 52px;
}

.rail-btn {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 16px 0;
  border: none;
  background: transparent;
  color: var(--text);
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  font-weight: 600;
}

.rail-btn:hover {
  background: var(--accent-soft);
}

.small-mark {
  width: 32px;
  height: 32px;
}

.rail-text {
  writing-mode: vertical-rl;
  letter-spacing: 3px;
  color: var(--muted);
}

/* ---------- 머리 ---------- */
.head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 12px 12px 16px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
}

.head-text {
  flex: 1;
  min-width: 0;
}

.head-title {
  font-weight: 700;
  font-size: 14px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.head-sub {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--muted);
}

.live {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #22c55e;
  box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.15);
}

.live.off {
  background: var(--border-strong);
  box-shadow: none;
}

.head-actions {
  display: flex;
  gap: 2px;
}

.ibtn {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}

.ibtn:hover:not(:disabled),
.ibtn.on {
  background: var(--track);
  color: var(--text);
}

.ibtn:disabled {
  opacity: 0.4;
}

/* ---------- 대화 ---------- */
.scroll {
  flex: 1;
  overflow-y: auto;
  padding: 20px 16px 8px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.welcome {
  text-align: center;
  padding: 18px 4px 0;
}

.mark.big {
  width: 44px;
  height: 44px;
  border-radius: 14px;
  box-shadow: 0 8px 20px rgba(80, 90, 240, 0.25);
}

.mark.big svg {
  width: 22px;
  height: 22px;
}

.welcome h3 {
  margin: 14px 0 4px;
  font-size: 17px;
}

.welcome p {
  margin: 0 auto 20px;
  max-width: 290px;
  color: var(--muted);
  font-size: 13px;
}

.q-group {
  text-align: left;
  margin-bottom: 14px;
}

.q-label {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--muted);
  margin: 0 2px 6px;
}

.q {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 12px;
  background: var(--surface);
  color: var(--text);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.q svg {
  color: var(--muted);
  width: 14px;
  height: 14px;
}

.q:hover:not(:disabled) {
  border-color: var(--accent-line);
  box-shadow: 0 2px 10px rgba(47, 91, 234, 0.08);
}

.q:hover:not(:disabled) svg {
  color: var(--accent);
}

.q:disabled {
  opacity: 0.5;
  cursor: default;
}

.msg.user {
  align-self: flex-end;
  max-width: 86%;
}

.bubble {
  padding: 9px 13px;
  border-radius: 16px 16px 4px 16px;
  background: var(--accent);
  color: #fff;
  font-size: 13.5px;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg.assistant {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.avatar {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  margin-top: 1px;
}

.avatar svg {
  width: 13px;
  height: 13px;
}

.answer {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  line-height: 1.65;
}

.tools {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px 3px 8px;
  border: 1px solid color-mix(in srgb, var(--good) 22%, transparent);
  border-radius: 999px;
  background: var(--good-soft);
  color: var(--good);
  font: inherit;
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
}

.tools svg {
  width: 13px;
  height: 13px;
}

.chev {
  display: inline-block;
  transform: rotate(90deg);
  transition: transform 0.15s;
}

.chev.up {
  transform: rotate(-90deg);
}

.tool-list {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin: 6px 0 2px;
}

.tool {
  padding: 1px 8px;
  border-radius: 6px;
  background: var(--track);
  color: var(--muted);
  font-size: 11.5px;
}

.typing {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 12px;
  color: var(--muted);
}

.dots {
  display: inline-flex;
  gap: 3px;
}

.dots i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #8a94a8;
  animation: blink 1.2s infinite ease-in-out;
}

.dots i:nth-child(2) {
  animation-delay: 0.15s;
}

.dots i:nth-child(3) {
  animation-delay: 0.3s;
}

@keyframes blink {
  0%,
  80%,
  100% {
    opacity: 0.25;
    transform: translateY(0);
  }
  40% {
    opacity: 1;
    transform: translateY(-2px);
  }
}

.alert {
  padding: 9px 12px;
  border-radius: 10px;
  font-size: 12.5px;
  margin-top: 6px;
}

.alert.warn {
  background: var(--warn-soft);
  color: var(--amber);
}

.alert.danger {
  background: var(--danger-soft);
  color: var(--danger);
}

/* ---------- 입력 ---------- */
.bottom {
  padding: 8px 12px 10px;
  background: linear-gradient(to bottom, transparent, var(--chat-bg) 18px);
}

.ctx {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 4px 6px;
  font-size: 11.5px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
}

.ctx svg {
  width: 13px;
  height: 13px;
}

.ctx-label {
  flex: none;
}

.ctx-value {
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--text);
  font-weight: 600;
}

.composer {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 6px 6px 6px 14px;
  border: 1px solid var(--border);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: 0 2px 12px rgba(20, 30, 60, 0.06);
  transition: border-color 0.15s, box-shadow 0.15s;
}

.composer:focus-within {
  border-color: var(--accent-line);
  box-shadow: 0 0 0 4px rgba(47, 91, 234, 0.08);
}

.composer.disabled {
  background: var(--surface-2);
}

.composer textarea {
  flex: 1;
  resize: none;
  border: none;
  outline: none;
  background: transparent;
  padding: 7px 0;
  font: inherit;
  font-size: 14px;
  line-height: 1.5;
  max-height: 160px;
  box-shadow: none;
  border-radius: 0;
}

.send {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: none;
  border-radius: 11px;
  background: var(--accent);
  color: #fff;
  cursor: pointer;
  flex: none;
}

.send svg {
  stroke-width: 2.2;
}

.send:disabled {
  background: var(--border-strong);
  cursor: default;
}

.send.stop {
  background: var(--text);
}

.send.stop svg {
  fill: currentColor;
  stroke: none;
}

.foot {
  margin: 6px 4px 0;
  font-size: 11px;
  color: var(--faint);
  text-align: center;
}

/* ---------- 대화 목록 ---------- */
.history {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.history-tools {
  display: flex;
  gap: 8px;
  padding: 12px;
}

.search {
  flex: 1;
  padding: 8px 12px;
  border: 1px solid var(--border);
  border-radius: 10px;
  font: inherit;
  font-size: 13px;
  background: var(--surface);
}

.primary-sm {
  border: none;
  border-radius: 10px;
  padding: 0 14px;
  background: var(--accent);
  color: #fff;
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.hint {
  padding: 24px;
  text-align: center;
  color: var(--muted);
  font-size: 13px;
}

.sessions {
  list-style: none;
  margin: 0;
  padding: 0 8px 12px;
  overflow-y: auto;
}

.sessions li {
  position: relative;
  display: flex;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 12px;
  cursor: pointer;
}

.sessions li:hover {
  background: var(--track);
}

.sessions li.current {
  background: var(--accent-soft);
}

.s-main {
  flex: 1;
  min-width: 0;
}

.s-title {
  font-weight: 600;
  font-size: 13.5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.s-preview {
  font-size: 12px;
  color: var(--muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.s-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
}

.s-count {
  min-width: 20px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--track-strong);
  text-align: center;
  line-height: 18px;
}

.s-del {
  position: absolute;
  right: 8px;
  bottom: 8px;
  display: none;
  place-items: center;
  width: 26px;
  height: 26px;
  border: none;
  border-radius: 7px;
  background: var(--surface);
  color: var(--danger);
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}

.sessions li:hover .s-del {
  display: grid;
}

.sessions li:hover .s-count {
  visibility: hidden;
}

/* ---------- 답 본문(마크다운) ---------- */
.md :deep(h3),
.md :deep(h4),
.md :deep(h5) {
  margin: 14px 0 6px;
  font-size: 14px;
  font-weight: 700;
}

.md :deep(h3) {
  font-size: 15px;
}

.md :deep(> :first-child) {
  margin-top: 4px;
}

.md :deep(p) {
  margin: 6px 0;
}

.md :deep(strong) {
  font-weight: 700;
}

.md :deep(ul),
.md :deep(ol) {
  margin: 6px 0;
  padding-left: 18px;
}

.md :deep(li) {
  margin: 2px 0;
}

.md :deep(li.nested) {
  margin-left: 16px;
  list-style: circle;
}

.md :deep(code) {
  background: var(--track);
  padding: 1px 5px;
  border-radius: 5px;
  font-size: 12px;
}

.md :deep(pre) {
  background: var(--track);
  padding: 10px;
  border-radius: 10px;
  overflow-x: auto;
}

.md :deep(.md-table) {
  overflow-x: auto;
  margin: 8px 0;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface);
}

.md :deep(table) {
  border-collapse: collapse;
  font-size: 12.5px;
  width: 100%;
}

.md :deep(th),
.md :deep(td) {
  padding: 6px 8px;
  text-align: left;
  border-bottom: 1px solid var(--track);
  white-space: nowrap;
}

.md :deep(tr:last-child td) {
  border-bottom: none;
}

.md :deep(th) {
  background: var(--surface-2);
  font-weight: 600;
  color: var(--muted);
}

.md :deep(blockquote) {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid var(--accent-line);
  background: var(--accent-soft);
  border-radius: 0 8px 8px 0;
  color: var(--text);
}

.md :deep(hr) {
  border: none;
  border-top: 1px solid var(--border);
  margin: 12px 0;
}

.md :deep(a) {
  color: var(--accent);
}

/* ---------- 휴대폰 ---------- */
.fab {
  position: fixed;
  right: 14px;
  bottom: 14px;
  z-index: 1200;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px 8px 8px;
  border: none;
  border-radius: 999px;
  background: var(--text);
  color: #fff;
  font: inherit;
  font-weight: 600;
  box-shadow: 0 8px 24px rgba(20, 30, 50, 0.3);
  cursor: pointer;
}

.fab-mark {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: linear-gradient(135deg, #3b6cf6, #7c5cf0);
}

.fab-mark svg {
  fill: #fff;
  stroke: none;
  width: 14px;
  height: 14px;
}

@media (max-width: 640px) {
  .chat.sheet {
    position: fixed;
    inset: 0;
    width: 100%;
    height: 100dvh;
    border-left: none;
    z-index: 2000;
  }

  .head {
    padding-top: max(12px, env(safe-area-inset-top));
  }

  .composer textarea {
    /* iOS 는 16px 미만 입력창에서 화면을 확대한다 */
    font-size: 16px;
  }

  .bottom {
    padding-bottom: max(10px, env(safe-area-inset-bottom));
  }

  .s-del {
    display: grid;
  }
}
</style>
