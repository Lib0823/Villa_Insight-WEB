import { api } from './client';
import type {
  AnalysisResult,
  AreaSummary,
  ChatSession,
  ChatSessionSummary,
  ChatStatus,
  ListingCreate,
  ListingItem,
  DongVilla,
  ListingDraft,
  MapLayer,
  MapValues,
  Profile,
  Recommendation,
  RegionDetail,
  RegionSummary,
  RegionNews,
  RegionTrend,
  RegulationReport,
  RuleCard,
  ScreenContext,
  SearchCriteria,
  SimulationParams,
  SystemStatus,
  WatchOverview,
  ZoneCatalog,
  ZoneHit,
  ZoneNotice,
} from './types';

export const mapApi = {
  boundaries: (sido = '11') => api.get<GeoJSON.FeatureCollection>('/map/boundaries', { sido }),
  layers: () => api.get<MapLayer[]>('/map/layers'),
  values: (sido: string, layer: string) => api.get<MapValues>('/map/values', { sido, layer }),
};

export const zoneApi = {
  catalog: (sido = '11') => api.get<ZoneCatalog>('/zones/catalog', { sido }),
  features: (layers: string[], sido = '11') =>
    api.get<GeoJSON.FeatureCollection>('/zones/features', { sido, layers: layers.join(',') }),
  inRegion: (admCd: string) => api.get<ZoneHit[]>(`/zones/regions/${admCd}`),
  regionNotices: (admCd: string) => api.get<ZoneNotice[]>(`/zones/regions/${admCd}/notices`, { limit: 10 }),
  recentNotices: (limit = 8) => api.get<ZoneNotice[]>('/zones/notices', { limit }),
};

export const mapExtraApi = {
  /** [위도, 경도, 매매 건수, 전월세 건수] */
  tradeDensity: (months = 6) => api.get<[number, number, number, number][]>('/map/trade-density', { months }),
};

export const regionApi = {
  search: (q: string) => api.get<RegionSummary[]>('/regions/search', { q, limit: 15 }),
  detail: (admCd: string) => api.get<RegionDetail>(`/regions/${admCd}`),
  trend: (admCd: string, months = 24) => api.get<RegionTrend>(`/regions/${admCd}/trend`, { months }),
  news: (admCd: string) => api.get<RegionNews[]>(`/regions/${admCd}/news`),
  recommendations: (sido: string, sgg?: string, limit = 20) =>
    api.get<Recommendation[]>('/regions/recommendations', { sido, sgg, limit }),
  summary: (scope: 'sido' | 'sgg' | 'dong', code: string) => api.get<AreaSummary>('/regions/summary', { scope, code }),
};

export const listingApi = {
  list: (q: { admCd?: string; sggCd?: string; sources?: string[]; maxPrice?: number; limit?: number }) =>
    api.get<ListingItem[]>('/listings', q),
  create: (body: ListingCreate) => api.post<ListingItem>('/listings', body),
  analysis: (id: number, params: SimulationParams = {}) =>
    api.get<AnalysisResult>(`/listings/${id}/analysis`, { ...params }),
  updateChecks: (id: number, checks: Record<string, string>) => api.put<void>(`/listings/${id}/checks`, { checks }),
  updateMemo: (id: number, memo: string) => api.put<void>(`/listings/${id}/memo`, { memo }),
  hide: (id: number) => api.del<void>(`/listings/${id}`),
  parse: (text: string, url?: string) => api.post<ListingDraft>('/listings/parse', { text, url }),
  dongVillas: (admCd: string) => api.get<DongVilla[]>('/listings/dong-villas', { admCd, limit: 500 }),
  fromBuilding: (b: { sggCd: string; umdNm: string; jibun: string }) =>
    api.post<ListingItem>('/listings/from-building', b),
};

export const regulationApi = {
  profile: () => api.get<Profile>('/profile'),
  saveProfile: (p: Omit<Profile, `${string}Options`>) => api.put<Profile>('/profile', p),
  report: (sgg?: string, price?: number) => api.get<RegulationReport>('/regulations', { sgg, price }),
  search: (q: string) => api.get<RuleCard[]>('/regulations/search', { q }),
  verify: (id: number) => api.post<RuleCard>(`/regulations/${id}/verify`),
};

export const watchApi = {
  overview: () => api.get<WatchOverview>('/watch'),
  add: (targetType: 'LISTING' | 'REGION', targetId: string) => api.post<{ id: number }>('/watch', { targetType, targetId }),
  remove: (targetType: 'LISTING' | 'REGION', targetId: string) => api.del<void>(`/watch/${targetType}/${targetId}`),
  setCompare: (watchId: number, value: boolean) => api.put<void>(`/watch/${watchId}/compare`, undefined, { value }),
  saveSearch: (name: string, criteria: SearchCriteria) => api.post('/watch/searches', { name, criteria }),
  deleteSearch: (id: number) => api.del<void>(`/watch/searches/${id}`),
  unreadCount: () => api.get<{ count: number }>('/watch/alerts/unread-count'),
  read: (id: number) => api.post<void>(`/watch/alerts/${id}/read`),
  readAll: () => api.post<void>('/watch/alerts/read-all'),
};

export const adminApi = {
  status: () => api.get<SystemStatus>('/admin/status'),
};

export const chatApi = {
  status: () => api.get<ChatStatus>('/chat/status'),
  sessions: () => api.get<ChatSessionSummary[]>('/chat/sessions'),
  create: () => api.post<ChatSession>('/chat/sessions'),
  get: (id: string) => api.get<ChatSession>(`/chat/sessions/${id}`),
  remove: (id: string) => api.del<void>(`/chat/sessions/${id}`),
  /** SSE 응답을 그대로 돌려준다(utils/sse.ts 의 readSse 로 읽는다). */
  send: (id: string, text: string, context: ScreenContext, signal?: AbortSignal) =>
    fetch(`/api/chat/sessions/${id}/messages`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
      body: JSON.stringify({ text, context }),
      signal,
    }),
};
