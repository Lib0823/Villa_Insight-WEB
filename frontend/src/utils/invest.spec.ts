import { describe, expect, it } from 'vitest';
import { brokerageFee, cashflow, jeonseCheck, loanSchedule, monthlyPayment } from './invest';

describe('brokerageFee', () => {
  it('applies caps and bands', () => {
    expect(brokerageFee(4000)).toBe(24);
    expect(brokerageFee(4900)).toBe(25);
    expect(brokerageFee(19000)).toBe(80);
    expect(brokerageFee(30000)).toBe(120);
    expect(brokerageFee(100000)).toBe(500);
  });
});

describe('loan', () => {
  it('computes equal payment', () => {
    // 1억, 연 4%, 30년 → 약 47.74만
    expect(monthlyPayment(10000, 4, 360)).toBeCloseTo(47.74, 1);
  });

  it('interest only keeps the balance until the end', () => {
    const s = loanSchedule(10000, 6, 120, 'INTEREST_ONLY', 2);
    expect(s.firstMonth).toBeCloseTo(50, 5);
    expect(s.rows[1].balance).toBeCloseTo(10000, 5);
  });

  it('equal principal pays it down', () => {
    const s = loanSchedule(12000, 0, 12, 'EQUAL_PRINCIPAL');
    expect(s.rows[0].balance).toBeCloseTo(0, 5);
    expect(s.firstMonth).toBeCloseTo(1000, 5);
  });
});

describe('cashflow', () => {
  it('counts costs, cash and profit', () => {
    const r = cashflow({
      price: 30000,
      acqTaxRate: 1,
      otherCostRate: 0,
      loan: 0,
      ratePercent: 4,
      repayment: 'INTEREST_ONLY',
      loanMonths: 360,
      deposit: 2000,
      monthlyRent: 100,
      vacancyPercent: 0,
      annualUpkeep: 0,
      annualHoldingTax: 0,
      holdYears: 1,
      appreciationPercent: 0,
    });
    expect(r.acqTax).toBe(300);
    expect(r.brokerage).toBe(120);
    expect(r.cashNeeded).toBe(28420);
    expect(r.monthlyCashflow).toBe(100);
    expect(r.grossYieldPercent).toBeCloseTo((1200 / 28000) * 100, 5);
    // 가격이 그대로면 매도 손실(비용) + 월세 1년
    expect(r.totalProfitBeforeTax).toBeCloseTo(1200 - 420 - 120, 5);
  });
});

describe('jeonseCheck', () => {
  it('flags risky deposits', () => {
    const r = jeonseCheck(30000, 27000, 0, 20000);
    expect(r.level).toBe('DANGER');
    expect(r.hugOk).toBe(false);
    expect(r.auctionShortfall).toBe(3000);
    expect(jeonseCheck(30000, 18000, 0, null).level).toBe('SAFE');
  });
});
