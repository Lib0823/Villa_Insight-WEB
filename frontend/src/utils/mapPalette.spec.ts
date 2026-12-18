import { describe, expect, it } from 'vitest';
import { scoreTint } from './mapPalette';

describe('scoreTint', () => {
  it('goes from light to dark blue and clamps out-of-range ratios', () => {
    expect(scoreTint(0)).toBe('rgb(238, 242, 250)');
    expect(scoreTint(1)).toBe('rgb(30, 64, 175)');
    expect(scoreTint(-0.5)).toBe(scoreTint(0));
    expect(scoreTint(2)).toBe(scoreTint(1));
  });
});
