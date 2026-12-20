/** 투자 계산기 공용 계산. 금액은 모두 만 원 단위. */

/**
 * 주택 매매 중개보수 상한(서울시 조례, 2021-10 개정 요율).
 * 5천만 미만 0.6%(한도 25만), 2억 미만 0.5%(한도 80만), 9억 미만 0.4%, 12억 미만 0.5%, 15억 미만 0.6%, 그 이상 0.7%.
 */
export function brokerageFee(price: number): number {
  if (price <= 0) return 0;
  if (price < 5000) return Math.min(price * 0.006, 25);
  if (price < 20000) return Math.min(price * 0.005, 80);
  if (price < 90000) return price * 0.004;
  if (price < 120000) return price * 0.005;
  if (price < 150000) return price * 0.006;
  return price * 0.007;
}

export type Repayment = 'INTEREST_ONLY' | 'EQUAL_PAYMENT' | 'EQUAL_PRINCIPAL';

/** 원리금균등 월 상환액. rate 는 연 %, months 는 개월. */
export function monthlyPayment(principal: number, ratePercent: number, months: number): number {
  if (principal <= 0 || months <= 0) return 0;
  const r = ratePercent / 100 / 12;
  if (r === 0) return principal / months;
  return (principal * r) / (1 - Math.pow(1 + r, -months));
}

export interface LoanYear {
  year: number;
  principalPaid: number;
  interestPaid: number;
  balance: number;
}

/** 상환 방식별 연도 요약(최대 years 년). */
export function loanSchedule(
  principal: number,
  ratePercent: number,
  months: number,
  kind: Repayment,
  years = Math.ceil(months / 12),
): {
  firstMonth: number;
  totalInterest: number;
  rows: LoanYear[];
} {
  const r = ratePercent / 100 / 12;
  let balance = principal;
  const rows: LoanYear[] = [];
  let totalInterest = 0;
  let firstMonth = 0;
  const pmt = monthlyPayment(principal, ratePercent, months);
  for (let m = 1; m <= months; m++) {
    const interest = balance * r;
    let principalPart = 0;
    if (kind === 'EQUAL_PAYMENT') principalPart = pmt - interest;
    else if (kind === 'EQUAL_PRINCIPAL') principalPart = principal / months;
    else principalPart = m === months ? balance : 0;
    principalPart = Math.min(principalPart, balance);
    if (m === 1) firstMonth = interest + (kind === 'INTEREST_ONLY' ? 0 : principalPart);
    balance -= principalPart;
    totalInterest += interest;
    const y = Math.ceil(m / 12);
    if (!rows[y - 1]) rows[y - 1] = { year: y, principalPaid: 0, interestPaid: 0, balance: 0 };
    rows[y - 1].principalPaid += principalPart;
    rows[y - 1].interestPaid += interest;
    rows[y - 1].balance = balance;
  }
  return { firstMonth, totalInterest, rows: rows.slice(0, years) };
}

export interface CashflowInput {
  price: number;
  acqTaxRate: number;
  /** 법무·등기 등 기타 부대비용 비율(%) */
  otherCostRate: number;
  loan: number;
  ratePercent: number;
  repayment: Repayment;
  loanMonths: number;
  deposit: number;
  monthlyRent: number;
  vacancyPercent: number;
  /** 연 관리·수선비 */
  annualUpkeep: number;
  /** 연 보유세(재산세 등) */
  annualHoldingTax: number;
  holdYears: number;
  appreciationPercent: number;
}

export interface CashflowYear {
  year: number;
  rentIncome: number;
  loanPayment: number;
  interest: number;
  costs: number;
  cashflow: number;
  cumulativeCashflow: number;
  value: number;
  equityGain: number;
  balance: number;
}

export interface CashflowResult {
  acqTax: number;
  brokerage: number;
  otherCosts: number;
  totalCost: number;
  cashNeeded: number;
  monthlyCashflow: number;
  grossYieldPercent: number;
  cashOnCashPercent: number;
  breakEvenRent: number;
  salePrice: number;
  saleBrokerage: number;
  gainBeforeTax: number;
  totalProfitBeforeTax: number;
  totalReturnPercent: number;
  annualizedPercent: number;
  years: CashflowYear[];
}

/** 매수부터 매도까지 세전 현금흐름. 양도세는 사람마다 달라 빼고, 화면에서 따로 안내한다. */
export function cashflow(i: CashflowInput): CashflowResult {
  const acqTax = (i.price * i.acqTaxRate) / 100;
  const brokerage = brokerageFee(i.price);
  const otherCosts = (i.price * i.otherCostRate) / 100;
  const totalCost = acqTax + brokerage + otherCosts;
  const cashNeeded = Math.max(0, i.price + totalCost - i.loan - i.deposit);
  const sched = loanSchedule(
    i.loan,
    i.ratePercent,
    Math.max(i.loanMonths, i.holdYears * 12),
    i.repayment,
    i.holdYears,
  );
  const rentYear = i.monthlyRent * 12 * (1 - i.vacancyPercent / 100);
  const fixedYear = i.annualUpkeep + i.annualHoldingTax;

  const years: CashflowYear[] = [];
  let cum = 0;
  for (let y = 1; y <= i.holdYears; y++) {
    const row = sched.rows[y - 1] ?? { principalPaid: 0, interestPaid: 0, balance: 0 };
    const loanPayment = row.interestPaid + row.principalPaid;
    // 원금 상환은 비용이 아니라 내 지분으로 쌓이므로 현금흐름에서는 빠지지만 순자산에는 더한다.
    const cf = rentYear - loanPayment - fixedYear;
    cum += cf;
    const value = i.price * Math.pow(1 + i.appreciationPercent / 100, y);
    const balance = i.loan ? row.balance : 0;
    years.push({
      year: y,
      rentIncome: rentYear,
      loanPayment,
      interest: row.interestPaid,
      costs: fixedYear,
      cashflow: cf,
      cumulativeCashflow: cum,
      value,
      equityGain: value - i.price + (i.loan - balance),
      balance,
    });
  }
  const salePrice = i.price * Math.pow(1 + i.appreciationPercent / 100, i.holdYears);
  const saleBrokerage = brokerageFee(salePrice);
  const gainBeforeTax = salePrice - i.price - totalCost - saleBrokerage;
  const paidPrincipal = i.loan - (years[years.length - 1]?.balance ?? i.loan);
  // 갚은 원금은 매도 때 돌려받는 돈이라 이익에서 빼지 않는다(현금흐름에서 이미 나갔으므로 되돌려 더함).
  const totalProfitBeforeTax = gainBeforeTax + cum + paidPrincipal;
  const totalReturnPercent = cashNeeded > 0 ? (totalProfitBeforeTax / cashNeeded) * 100 : 0;
  const annualizedPercent =
    cashNeeded > 0 && i.holdYears > 0 && 1 + totalProfitBeforeTax / cashNeeded > 0
      ? (Math.pow(1 + totalProfitBeforeTax / cashNeeded, 1 / i.holdYears) - 1) * 100
      : 0;
  const firstYearLoan = years[0] ? years[0].loanPayment : 0;
  const monthlyCashflow = (years[0]?.cashflow ?? rentYear - fixedYear) / 12;
  const breakEvenRent = (firstYearLoan + fixedYear) / 12 / (1 - i.vacancyPercent / 100 || 1);
  const invested = i.price - i.deposit;
  return {
    acqTax,
    brokerage,
    otherCosts,
    totalCost,
    cashNeeded,
    monthlyCashflow,
    grossYieldPercent: invested > 0 ? ((i.monthlyRent * 12) / invested) * 100 : 0,
    // 1년 차 현금흐름 + 그해 갚은 원금(내 지분으로 남음) ÷ 필요 현금
    cashOnCashPercent:
      cashNeeded > 0
        ? (((years[0]?.cashflow ?? 0) + (sched.rows[0]?.principalPaid ?? 0)) / cashNeeded) * 100
        : 0,
    breakEvenRent,
    salePrice,
    saleBrokerage,
    gainBeforeTax,
    totalProfitBeforeTax,
    totalReturnPercent,
    annualizedPercent,
    years,
  };
}

export type JeonseLevel = 'SAFE' | 'CAUTION' | 'DANGER';

/**
 * 전세 안전 진단. HUG 전세보증은 (보증금 + 선순위 채권) ≤ 공시가 × 140% × 90% = 126% 일 때 가입 가능(2023-05 이후 기준).
 * 부채비율(보증금+선순위)/시세 70% 미만 안전, 80% 이하 주의, 넘으면 위험으로 본다.
 */
export function jeonseCheck(price: number, deposit: number, senior: number, officialPrice: number | null) {
  const debt = deposit + senior;
  const jeonseRatio = price > 0 ? deposit / price : 0;
  const debtRatio = price > 0 ? debt / price : 0;
  const hugLimit = officialPrice ? officialPrice * 1.26 : null;
  const hugOk = hugLimit === null ? null : debt <= hugLimit;
  const level: JeonseLevel = debtRatio < 0.7 ? 'SAFE' : debtRatio <= 0.8 ? 'CAUTION' : 'DANGER';
  return {
    jeonseRatio,
    debtRatio,
    hugLimit,
    hugOk,
    level,
    gap: price - deposit,
    /** 전세가가 10%·20% 내리면 집주인이 더 마련해야 할 돈(역전세) */
    reverse10: deposit * 0.1,
    reverse20: deposit * 0.2,
    /** 경매로 시세의 80%에 팔릴 때 보증금 중 못 돌려받을 수 있는 돈 */
    auctionShortfall: Math.max(0, debt - price * 0.8),
  };
}
