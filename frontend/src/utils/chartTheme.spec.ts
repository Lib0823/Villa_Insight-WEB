import { Chart } from 'chart.js';
import { describe, expect, it } from 'vitest';
import { applyChartTheme, CHART_INK } from './chartTheme';

describe('applyChartTheme', () => {
  it('switches axis/grid ink and works before ArcElement is registered', () => {
    expect(() => applyChartTheme(true)).not.toThrow();
    expect(Chart.defaults.color).toBe(CHART_INK.dark.text);
    expect(Chart.defaults.borderColor).toBe(CHART_INK.dark.grid);
    applyChartTheme(false);
    expect(Chart.defaults.color).toBe(CHART_INK.light.text);
  });
});
