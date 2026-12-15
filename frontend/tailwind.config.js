/** @type {import('tailwindcss').Config} */

// Theme-aware palette. Every color resolves to an RGB-channel CSS variable
// (defined per theme in src/styles/theme.css) so existing utility classes such as
// `bg-slate-900` or `text-emerald-400` adapt to the active theme, and opacity
// modifiers (`bg-slate-900/60`) keep working.
const SHADES = [50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 950];
const themed = (name, extra = []) =>
  Object.fromEntries(
    [...SHADES, ...extra].map((s) => [s, `rgb(var(--c-${name}-${s}) / <alpha-value>)`])
  );
const token = (name) => `rgb(var(--${name}) / <alpha-value>)`;

export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        // Existing palettes, now theme-aware (dark values are unchanged).
        slate: themed('slate', [850]),
        emerald: themed('emerald'),
        cyan: themed('cyan'),
        amber: themed('amber'),
        rose: themed('rose'),
        red: themed('red'),
        indigo: themed('indigo'),
        brand: themed('emerald'),

        // Semantic design tokens (use these in new code).
        canvas: token('color-canvas'),
        surface: {
          DEFAULT: token('color-surface'),
          muted: token('color-surface-muted'),
        },
        line: token('color-border'),
        heading: token('color-heading'),
        fg: {
          DEFAULT: token('color-text'),
          muted: token('color-text-muted'),
        },
        primary: {
          DEFAULT: token('color-primary'),
          hover: token('color-primary-hover'),
          soft: token('color-primary-soft'),
          fg: token('color-primary-fg'),
        },
        success: token('color-success'),
        warning: token('color-warning'),
        danger: token('color-danger'),
        info: token('color-info'),
      },
      boxShadow: {
        card: 'var(--shadow-card)',
        overlay: 'var(--shadow-overlay)',
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
