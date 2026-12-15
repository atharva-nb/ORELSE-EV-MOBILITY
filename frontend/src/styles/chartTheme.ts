import { useTheme } from '../context/ThemeContext';

/**
 * Concrete chart colors per theme. Recharts writes SVG presentation attributes,
 * which cannot reliably resolve CSS variables, so colors are resolved here.
 */
export interface ChartColors {
  grid: string;
  axis: string;
  axisLine: string;
  tooltipBg: string;
  tooltipBorder: string;
  tooltipText: string;
  primary: string;
  secondary: string;
  muted: string;
}

const CHART_COLORS: Record<'light' | 'dark', ChartColors> = {
  dark: {
    grid: '#1e293b',
    axis: '#64748b',
    axisLine: '#334155',
    tooltipBg: '#0f172a',
    tooltipBorder: '#334155',
    tooltipText: '#f1f5f9',
    primary: '#10b981',
    secondary: '#06b6d4',
    muted: '#475569',
  },
  light: {
    grid: '#e2e8f0',
    axis: '#64748b',
    axisLine: '#cbd5e1',
    tooltipBg: '#ffffff',
    tooltipBorder: '#e2e8f0',
    tooltipText: '#172033',
    primary: '#2563eb',
    secondary: '#0891b2',
    muted: '#94a3b8',
  },
};

export const useChartColors = (): ChartColors => CHART_COLORS[useTheme().resolvedTheme];
