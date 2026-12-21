import { describe, expect, it } from 'vitest';
import { scoreGradient, scoreTint } from './mapPalette';

describe('scoreTint', () => {
  it('goes from light to dark blue and clamps out-of-range ratios', () => {
    expect(scoreTint(0)).toBe('rgb(238, 242, 250)');
    expect(scoreTint(1)).toBe('rgb(30, 64, 175)');
    expect(scoreTint(-0.5)).toBe(scoreTint(0));
    expect(scoreTint(2)).toBe(scoreTint(1));
  });

  it('uses a dark-to-bright ramp in dark mode', () => {
    expect(scoreTint(0, true)).toBe('rgb(38, 46, 64)');
    expect(scoreTint(1, true)).toBe('rgb(108, 148, 255)');
    expect(scoreGradient(true)).toContain('rgb(38, 46, 64)');
  });
});
