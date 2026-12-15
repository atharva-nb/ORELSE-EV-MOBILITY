import React from 'react';
import { AlertTriangle, CheckCircle2, Info } from 'lucide-react';

/** Small shared building blocks for the DISCOM pages (theme-aware through the existing slate/primary classes). */

export const inputClass =
  'mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 focus:border-primary-hover focus:outline-none disabled:opacity-60';
export const labelClass = 'block text-xs font-medium text-slate-300';
export const primaryButton =
  'inline-flex items-center justify-center gap-2 rounded-lg bg-primary px-4 py-2 text-xs font-semibold text-white transition hover:bg-primary-hover disabled:cursor-not-allowed disabled:opacity-50';
export const secondaryButton =
  'inline-flex items-center justify-center gap-2 rounded-lg border border-slate-700 bg-slate-800 px-3 py-2 text-xs font-medium text-slate-300 transition hover:bg-slate-700 disabled:cursor-not-allowed disabled:opacity-50';
export const tableClass = 'w-full text-left text-xs';
export const theadClass = 'border-b border-slate-800 text-slate-400';
export const rowClass = 'border-b border-slate-800/60 last:border-0';

export const Field: React.FC<{ label: string; hint?: string; children: React.ReactNode; className?: string }> = ({
  label,
  hint,
  children,
  className = '',
}) => (
  <label className={`block ${className}`}>
    <span className={labelClass}>{label}</span>
    {children}
    {hint && <span className="mt-1 block text-[11px] text-slate-500">{hint}</span>}
  </label>
);

export const Alert: React.FC<{ kind: 'error' | 'success' | 'info'; children: React.ReactNode }> = ({ kind, children }) => {
  const styles = {
    error: 'border-rose-500/30 bg-rose-500/10 text-rose-300',
    success: 'border-emerald-500/30 bg-emerald-500/10 text-emerald-300',
    info: 'border-cyan-500/30 bg-cyan-500/10 text-cyan-300',
  }[kind];
  const Icon = kind === 'error' ? AlertTriangle : kind === 'success' ? CheckCircle2 : Info;
  return (
    <div role={kind === 'error' ? 'alert' : 'status'} className={`flex items-start gap-2 rounded-lg border p-3 text-xs ${styles}`}>
      <Icon className="mt-0.5 h-4 w-4 shrink-0" />
      <div className="min-w-0 break-words">{children}</div>
    </div>
  );
};

/** Honest label for everything that is entered by hand rather than exchanged with a DISCOM system. */
export const ManualBadge: React.FC<{ text?: string }> = ({ text = 'Manual record – not synced with DISCOM' }) => (
  <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/30 bg-amber-500/10 px-2 py-0.5 text-[11px] font-medium text-amber-300">
    <Info className="h-3 w-3" />
    {text}
  </span>
);

export const Tabs: React.FC<{ tabs: { key: string; label: string }[]; active: string; onChange: (key: string) => void }> = ({
  tabs,
  active,
  onChange,
}) => (
  <div role="tablist" className="flex gap-1 overflow-x-auto border-b border-slate-800">
    {tabs.map((t) => (
      <button
        key={t.key}
        role="tab"
        aria-selected={active === t.key}
        onClick={() => onChange(t.key)}
        className={`whitespace-nowrap border-b-2 px-3 py-2 text-xs font-medium transition ${
          active === t.key ? 'border-primary text-heading' : 'border-transparent text-slate-400 hover:text-slate-200'
        }`}
      >
        {t.label}
      </button>
    ))}
  </div>
);

export const errorMessage = (err: unknown, fallback: string): string => {
  if (err instanceof Error && err.message) return err.message;
  return fallback;
};

export const fmtDate = (iso?: string | null): string => (iso ? new Date(iso).toLocaleDateString() : '—');
export const fmtDateTime = (iso?: string | null): string => (iso ? new Date(iso).toLocaleString() : '—');
export const fmtNum = (n?: number | null, digits = 3): string =>
  n === null || n === undefined ? '—' : Number(n).toLocaleString(undefined, { maximumFractionDigits: digits });
