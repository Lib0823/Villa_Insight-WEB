import type {
  AnalysisResult,
  AreaSummary,
  ListingItem,
  Profile,
  RegionDetail,
  RegulationReport,
  WatchOverview,
  ZoneHit,
  ZoneNotice,
} from '@/api/types';

/**
 * 화면 상태 → 채팅에 보낼 요약. 숫자는 화면에 보이는 것만 간추려 넣고, 자세한 값은 채팅이 도구로 다시 찾는다.
 * (id·코드를 꼭 넣어 채팅이 같은 대상을 조회할 수 있게 한다.)
 */
type Ctx = Record<string, unknown>;

function compact<T extends Ctx>(o: T): T {
  return Object.fromEntries(
    Object.entries(o).filter(([, v]) => v !== undefined && v !== null && !(Array.isArray(v) && v.length === 0)),
  ) as T;
}

export function regionSnapshot(detail: RegionDetail, zones: ZoneHit[] = [], notices: ZoneNotice[] = []): Ctx {
  const s = detail.score;
  return compact({
    admCd: detail.region.admCd,
    name: detail.region.fullNm,
    score: s
      ? compact({
          total: s.total,
          max: s.max,
          rank: `${s.rankInSido}/${s.regionCountInSido}`,
          groups: Object.fromEntries(s.groups.map((g) => [g.label, `${g.score}/${g.max}`])),
          penalties: s.penalties.map((p) => `${p.label} -${p.points}`),
          strengths: s.strengths,
          items: s.items.map((it) =>
            compact({
              label: it.label,
              raw: it.raw,
              unit: it.unit || undefined,
              score: it.score,
              status: it.status === 'OK' ? undefined : it.status,
            }),
          ),
        })
      : undefined,
    stat: detail.stat ?? undefined,
    zones: zones.map((z) =>
      compact({ layer: z.label, name: z.name, stage: z.stage, share: `${z.sharePercent}%`, approx: z.approx || undefined }),
    ),
    notices: notices.slice(0, 5).map((n) => compact({ category: n.categoryLabel, title: n.title, on: n.publishedOn })),
  });
}

export function mapContext(opts: {
  tab: string;
  layerLabel: string;
  visibleZoneLayers: string[];
  summary: AreaSummary | null;
  region: Ctx | null;
  sggFilter?: string;
  listings?: ListingItem[];
}): Ctx {
  return compact({
    tab: { region: '선택한 동', rank: '추천 순위', listings: '매물' }[opts.tab] ?? opts.tab,
    mapColoring: opts.layerLabel,
    visibleZoneLayers: opts.visibleZoneLayers,
    area: opts.summary ?? undefined,
    sggFilter: opts.sggFilter,
    selectedRegion: opts.region ?? undefined,
    listingsOnScreen: opts.listings?.slice(0, 10).map((l) =>
      compact({ id: l.id, title: l.title, price: l.askingPrice, area: l.exclusiveArea, source: l.sourceLabel }),
    ),
  });
}

export function listingContext(a: AnalysisResult, simulation: Ctx): Ctx {
  return compact({
    listing: compact({
      id: a.listing.id,
      title: a.listing.title,
      address: a.listing.address,
      admCd: a.listing.admCd,
      price: a.listing.askingPrice,
      area: a.listing.exclusiveArea,
      buildYear: a.listing.buildYear,
      source: a.listing.sourceLabel,
    }),
    verdict: { label: a.verdictLabel, headline: a.verdict.headline, reasons: a.verdict.reasons },
    priceGauge: a.priceGauge,
    villaScore: a.villaScore.total,
    risks: a.riskChecks.map((r) => `${r.label}: ${r.status}`),
    simulationInputs: compact(simulation),
  });
}

export function regulationContext(profile: Profile | null, report: RegulationReport | null): Ctx {
  return compact({
    profile: profile
      ? {
          houseHolding: label(profile.houseHoldingOptions, profile.houseHolding),
          officetelDisposal: label(profile.officetelDisposalOptions, profile.officetelDisposal),
          priceBand: label(profile.priceBandOptions, profile.priceBand),
          holdPlan: label(profile.holdPlanOptions, profile.holdPlan),
          firstTimeBuyer: label(profile.firstTimeBuyerOptions, profile.firstTimeBuyer),
          annualIncome: profile.annualIncome,
        }
      : undefined,
    summary: report?.summary,
    conflicts: report?.conflicts.map((c) => c.title),
    applicableRules: report?.rules.filter((r) => r.applicable).map((r) => r.title),
  });
}

export function watchContext(w: WatchOverview): Ctx {
  return compact({
    regions: w.regions.map((r) => compact({ admCd: r.admCd, name: r.name, total: r.total, rank: r.rank, inCompare: r.inCompare })),
    listings: w.listings.map((l) =>
      compact({ id: l.listingId, title: l.title, price: l.askingPrice, verdict: l.summary?.verdict, inCompare: l.inCompare }),
    ),
    savedSearches: w.savedSearches.map((s) => s.name),
    unreadAlerts: w.unreadAlerts,
  });
}

function label(options: { value: string; label: string }[], value: string): string {
  return options.find((o) => o.value === value)?.label ?? value;
}
