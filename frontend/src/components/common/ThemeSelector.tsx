import React from 'react';
import { Monitor, Moon, Sun } from 'lucide-react';
import { ThemePreference, useTheme } from '../../context/ThemeContext';

const OPTIONS: { value: ThemePreference; label: string; icon: typeof Sun }[] = [
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
  { value: 'system', label: 'System', icon: Monitor },
];

interface ThemeSelectorProps {
  /** `compact` shows icons only (navbar); `full` shows icon + label (settings). */
  variant?: 'compact' | 'full';
}

export const ThemeSelector: React.FC<ThemeSelectorProps> = ({ variant = 'compact' }) => {
  const { preference, setPreference } = useTheme();

  return (
    <div
      role="radiogroup"
      aria-label="Color theme"
      className="inline-flex items-center gap-1 rounded-xl border border-slate-800 bg-slate-900/80 p-1"
    >
      {OPTIONS.map(({ value, label, icon: Icon }) => {
        const active = preference === value;
        return (
          <button
            key={value}
            type="button"
            role="radio"
            aria-checked={active}
            title={`${label} theme`}
            onClick={() => setPreference(value)}
            className={`inline-flex items-center gap-1.5 rounded-lg px-2 py-1.5 text-xs font-medium transition focus:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
              active
                ? 'bg-primary text-white shadow-sm'
                : 'text-slate-400 hover:bg-slate-800 hover:text-slate-100'
            }`}
          >
            <Icon className="h-3.5 w-3.5" />
            {variant === 'full' && <span>{label}</span>}
            {variant === 'compact' && <span className="sr-only">{label}</span>}
          </button>
        );
      })}
    </div>
  );
};
