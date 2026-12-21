/** 백엔드 DTO 와 1:1 대응하는 타입. 금액은 만 원, 면적은 ㎡. */

export interface RegionSummary {
  admCd: string;
  admNm: string;
  fullNm: string;
  sggCd: string;
  sggNm: string;
  centerLat: number | null;
  centerLng: number | null;
}

export interface MapLayer {
  code: string;
  label: string;
  description: string;
}

/** 구역 레이어 목록(/api/zones/catalog). 색과 투자 의미는 백엔드 ZoneLayer 가 정한다. */
export type ZoneStyle = 'FILL' | 'OUTLINE' | 'POINT';

export interface ZoneLayerView {
  code: string;
  label: string;
  color: string;
  style: ZoneStyle;
  meaning: string;
  count: number;
}

export interface ZoneGroupView {
  code: string;
  label: string;
  meaning: string;
  defaultVisible: boolean;
  layers: ZoneLayerView[];
}

export interface ZoneCatalog {
  sample: boolean;
  source: string;
  groups: ZoneGroupView[];
}

/** 구역 GeoJSON feature 의 속성. */
export interface ZoneFeatureProps {
  layer: string;
  name: string;
  stage?: string;
  rightsBaseDate?: string | null;
  landPermit?: boolean;
  landPermitUntil?: string | null;
  approx?: boolean;
  location?: string | null;
  households?: number;
  moveInYm?: string;
}

/** 한 행정동과 겹치는 구역. */
export interface ZoneHit {
  layer: string;
  label: string;
  group: string;
  color: string;
  name: string;
  meaning: string;
  stage: string | null;
  rightsBaseDate: string | null;
  sharePercent: number;
  /** 경계가 없어 대표 지번 좌표에 면적만큼 원으로 그린 구역 */
  approx: boolean;
}

export interface MapValues {
  layer: string;
  label: string;
  unit: string;
  min: number;
  max: number;
  values: Record<string, { score: number; raw: number | null }>;
}

export interface AreaSummary {
  scope: string;
  name: string;
  regionCount: number;
  population: number | null;
  singleRatio: number | null;
  medianPrice: number | null;
  medianPriceRatio: number | null;
  listingCount: number;
  zoneCount: number;
}

export type ItemStatus = 'OK' | 'SAMPLE_SHORTAGE' | 'NO_DATA';

export interface ItemScore {
  metric: string;
  label: string;
  group: string;
  formula: string;
  raw: number | null;
  unit: string;
  score: number | null;
  sampleSize: number | null;
  status: ItemStatus;
  higherIsBetter: boolean;
}

export interface GroupScore {
  group: string;
  label: string;
  score: number;
  max: number;
}

export interface Penalty {
  code: string;
  label: string;
  points: number;
}

export interface RegionScore {
  total: number;
  max: number;
  rankInSido: number;
  regionCountInSido: number;
  groups: GroupScore[];
  items: ItemScore[];
  penalties: Penalty[];
  strengths: string[];
}

export interface RegionStat {
  medianPrice: number | null;
  medianPriceRatio: number | null;
  listingCount: number | null;
  zoneCount: number | null;
  /** 최근 12개월 ㎡당 중위가가 그 전 12개월보다 몇 % 변했는지(이미 백분율, 예: -6.9) */
  priceChange12m: number | null;
  population: number | null;
  households: number | null;
  singleRatio: number | null;
}

export interface RegionDetail {
  region: RegionSummary;
  stat: RegionStat | null;
  score: RegionScore | null;
  adjustedArea: boolean;
}

export interface Recommendation {
  admCd: string;
  fullNm: string;
  admNm: string;
  sggNm: string;
  total: number;
  rank: number;
  priceGroup: number;
  rentalGroup: number;
  locationGroup: number;
  supplyGroup: number;
  strengths: string[];
  medianPrice: number | null;
  medianPriceRatio: number | null;
}

export interface TrendPoint {
  ym: string;
  medianPpm2: number;
  count: number;
}

export interface RegionTrend {
  admCd: string;
  name: string;
  points: TrendPoint[];
}

export type ListingSource = 'ONBID' | 'TRADE' | 'LH' | 'MANUAL' | 'CLIP' | 'AUCTION' | 'BUILDING';

export interface ListingItem {
  id: number;
  source: ListingSource;
  sourceLabel: string;
  title: string;
  admCd: string | null;
  address: string | null;
  buildingName: string | null;
  exclusiveArea: number | null;
  floor: number | null;
  buildYear: number | null;
  askingPrice: number | null;
  url: string | null;
  lat: number | null;
  lng: number | null;
  closesAt: string | null;
  createdAt: string;
  status: string;
  watched: boolean;
}

export interface ListingCreate {
  address: string;
  buildingName?: string;
  exclusiveArea: number;
  floor?: number;
  buildYear?: number;
  askingPrice: number;
  url?: string;
  memo?: string;
  clip: boolean;
  auctionCaseNo?: string;
}

/** 붙여넣은 매물 글에서 읽은 값. 금액은 만원. */
export interface ListingDraft {
  address: string | null;
  buildingName: string | null;
  exclusiveArea: number | null;
  floor: number | null;
  buildYear: number | null;
  askingPrice: number | null;
  url: string | null;
  site: string | null;
  auctionCaseNo: string | null;
  appraisalPrice: number | null;
  minimumBidPrice: number | null;
  memo: string | null;
}

export type RiskStatus = 'PASS' | 'CHECK' | 'CAUTION' | 'BLOCK';

export interface RiskCheck {
  code: string;
  label: string;
  status: RiskStatus;
  detail: string;
  blocks: string;
  howToCheck: string;
  mode: 'AUTO' | 'SEMI' | 'MANUAL';
}

export interface ScoreComponent {
  code: string;
  label: string;
  points: number;
  max: number;
  detail: string;
}

export interface LiquidityPart {
  label: string;
  points: number;
  max: number;
  detail: string;
}

export interface Simulation {
  price: number;
  acqTaxRate: number;
  acqTax: number;
  acqTaxReason: string;
  brokerage: number;
  ltvPercent: number;
  loan: number;
  loanNote: string;
  interestRate: number;
  cashNeeded: number;
  dsrPercent: number | null;
  rentDeposit: number;
  monthlyRent: number;
  rentalYieldPercent: number;
  annualAppreciation: number;
  salePrice: number;
  saleCosts: number;
  capitalGain: number;
  exemptionEligible: boolean;
  capitalGainsTax: number;
  netProfit: number;
  totalReturnPercent: number;
  schedule: { month: number; label: string; detail: string }[];
  years: {
    year: number;
    phase: string;
    interest: number;
    rentIncome: number;
    holdingTax: number;
    net: number;
    warning: boolean;
  }[];
  warnings: string[];
  gapMode: boolean;
  annualPropertyTax: number;
  totalHoldingTax: number;
  capitalGainsBasis: string;
  annualizedReturnPercent: number;
}

export interface AnalysisResult {
  listing: ListingItem;
  verdict: { decision: 'BUY_REVIEW' | 'CONDITIONAL' | 'HOLD'; headline: string; reasons: string[] };
  verdictLabel: string;
  priceGauge: {
    officialPrice: number | null;
    estimated: boolean;
    ratio: number | null;
    fairPriceLow: number | null;
    fairPriceHigh: number | null;
    nearbyMedianPpm2: number | null;
    askingPpm2: number;
    comment: string;
  };
  villaScore: { total: number; components: ScoreComponent[] };
  riskChecks: RiskCheck[];
  manualChecks: Record<string, string>;
  liquidity: { points: number; parts: LiquidityPart[] };
  building: {
    name: string | null;
    mainUse: string | null;
    approvalDate: string | null;
    groundFloors: number | null;
    undergroundFloors: number | null;
    households: number | null;
    parkingSpaces: number | null;
    elevators: number | null;
    siteArea: number | null;
    estimatedLandShare: number | null;
  } | null;
  buildingMarket: {
    salePpm2: number | null;
    saleCount: number;
    jeonsePpm2: number | null;
    jeonseCount: number;
    jeonseRatio: number | null;
    dongJeonseRatio: number | null;
    estimatedPrice: number | null;
    expectedJeonse: number | null;
    askingVsEstimate: number | null;
    lastSaleDate: string | null;
    comment: string;
  } | null;
  tradeHistory: { dealDate: string; area: number; floor: number | null; price: number; cancelled: boolean }[];
  rentHistory: {
    dealDate: string;
    area: number;
    floor: number | null;
    deposit: number;
    monthlyRent: number;
    cancelled: boolean;
  }[];
  comparisons: { label: string; ppm2: number; ratioToThis: number }[];
  simulation: Simulation;
  fieldChecklist: string[];
  externalLinks: { name: string; url: string }[];
  memo: string | null;
}

export interface SimulationParams {
  price?: number;
  ltv?: number;
  rate?: number;
  rentDeposit?: number;
  monthlyRent?: number;
  appreciation?: number;
  gap?: boolean;
}

export interface Option {
  value: string;
  label: string;
}

export interface Profile {
  houseHolding: string;
  officetelDisposal: string;
  priceBand: string;
  holdPlan: string;
  firstTimeBuyer: string;
  annualIncome: number | null;
  houseHoldingOptions: Option[];
  officetelDisposalOptions: Option[];
  priceBandOptions: Option[];
  holdPlanOptions: Option[];
  firstTimeBuyerOptions: Option[];
}

export interface RuleCard {
  id: number;
  code: string;
  kind: 'RULE' | 'CONFLICT';
  stage: string;
  stageLabel: string;
  title: string;
  description: string;
  myCase: string | null;
  severity: 'INFO' | 'WARN' | 'DANGER';
  applicable: boolean;
  legalBasis: string | null;
  sourceUrl: string | null;
  tags: string[];
  effectiveFrom: string | null;
  lastVerified: string;
  needsRecheck: boolean;
}

export interface RegulationReport {
  summary: {
    regionLabel: string;
    sggName: string | null;
    acqTaxRate: number;
    acqTaxAmount: number;
    acqTaxReason: string;
    ltvPercent: number;
    maxLoan: number;
    loanNote: string;
    exemptionCondition: string;
    assumedPrice: number;
  };
  conflicts: RuleCard[];
  rules: RuleCard[];
  recentlyChanged: RuleCard[];
}

export interface AnalysisSummary {
  listingId: number;
  title: string;
  askingPrice: number | null;
  area: number;
  officialRatio: number | null;
  villaScore: number;
  verdict: string;
  liquidity: number;
  openRisks: number;
  cashNeeded: number;
  rentalYield: number;
  totalReturn: number;
}

export interface SearchCriteria {
  sggCd?: string | null;
  admCd?: string | null;
  maxPrice?: number | null;
  minArea?: number | null;
  maxArea?: number | null;
  sources?: string[] | null;
}

export interface AlertView {
  id: number;
  type: string;
  title: string;
  body: string | null;
  link: string | null;
  read: boolean;
  createdAt: string;
}

export interface WatchOverview {
  unreadAlerts: number;
  alerts: AlertView[];
  listings: {
    watchId: number;
    listingId: number;
    title: string;
    askingPrice: number | null;
    note: string | null;
    inCompare: boolean;
    createdAt: string;
    summary: AnalysisSummary | null;
  }[];
  regions: {
    watchId: number;
    admCd: string;
    name: string;
    note: string | null;
    inCompare: boolean;
    total: number | null;
    rank: number | null;
    itemScores: Record<string, number | null>;
    trend: RegionTrend;
  }[];
  savedSearches: { id: number; name: string; criteria: SearchCriteria; createdAt: string }[];
  alertRules: { type: string; label: string; description: string; count: number }[];
}

export interface SystemStatus {
  phase: 'STARTING' | 'PREPARING' | 'READY' | 'FAILED';
  message: string;
}

export type NoticeCategory =
  | 'LAND_PERMIT'
  | 'RIGHTS_BASE_DATE'
  | 'FAST_TRACK'
  | 'MOA_TOWN'
  | 'ZONE_DESIGNATION'
  | 'ZONE_RELEASE';

export interface ZoneNotice {
  id: number;
  category: NoticeCategory;
  categoryLabel: string;
  title: string;
  summary: string | null;
  organ: string | null;
  publishedOn: string;
  effectiveFrom: string | null;
  effectiveUntil: string | null;
  baseDate: string | null;
  url: string | null;
  source: string;
  zoneNames: string[];
}

export interface ChatStatus {
  available: boolean;
  engine: string | null;
  detail: string;
}

export interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
  tools: string[];
  createdAt?: string;
  /** 답을 만드는 중 */
  pending?: boolean;
  error?: string;
}

export interface ChatSessionSummary {
  id: string;
  title: string | null;
  preview: string | null;
  messageCount: number;
  updatedAt: string;
}

export interface ChatSession {
  id: string;
  title: string | null;
  messages: ChatMessage[];
}

/** 채팅에 함께 보내는 "지금 보고 있는 화면" 요약 */
export interface ScreenContext {
  page: string;
  title: string;
  path: string;
  [key: string]: unknown;
}

/** 동별 재개발 추진 소식(뉴스 검색). stage 는 기사에서 보이는 단계. */
export interface RegionNews {
  title: string;
  link: string;
  description: string | null;
  stage: string | null;
  pubDate: string;
  source: 'NEWS' | 'BLOG' | 'CAFE' | 'RSS';
}

/** 동 빌라 목록: 최근 3년 매매 실거래가 있는 건물 (호가 아님). 금액은 만원. */
export interface DongVilla {
  sggCd: string;
  umdNm: string;
  jibun: string;
  buildingName: string | null;
  buildYear: number | null;
  saleCount: number;
  salePpm2: number;
  lastPrice: number | null;
  lastArea: number | null;
  lastFloor: number | null;
  lastDealDate: string | null;
  jeonseCount: number | null;
  jeonseRatio: number | null;
  inRedevelopmentZone: boolean;
  zoneName: string | null;
  lat: number | null;
  lng: number | null;
  listingId: number | null;
}
