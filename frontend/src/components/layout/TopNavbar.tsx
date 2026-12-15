import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { ThemeSelector } from '../common/ThemeSelector';
import {
  Bell,
  Search,
  Activity,
  LogOut,
  User as UserIcon,
  Building2,
  Menu,
} from 'lucide-react';

interface TopNavbarProps {
  onSearchClick?: () => void;
  /** Opens the navigation drawer on screens narrower than lg. */
  onMenuClick?: () => void;
}

export const TopNavbar: React.FC<TopNavbarProps> = ({ onMenuClick }) => {
  const { user, logout } = useAuth();
  const [profileOpen, setProfileOpen] = useState(false);

  const primaryRole =
    user?.roles && user.roles.length > 0
      ? user.roles.join(' • ')
      : user?.role?.replace('ROLE_', '') || 'USER';

  return (
    <header className="sticky top-0 z-30 flex h-16 w-full items-center justify-between border-b border-slate-800/80 bg-slate-950/80 [[data-theme=light]_&]:bg-surface/90 px-4 sm:px-6 backdrop-blur">
      {/* Search / Organization Pill */}
      <div className="flex min-w-0 items-center gap-3 sm:gap-4">
        {onMenuClick && (
          <button
            type="button"
            onClick={onMenuClick}
            aria-label="Open navigation"
            className="rounded-xl border border-slate-800 bg-slate-900/80 p-2 text-slate-400 transition hover:bg-slate-800 hover:text-slate-100 lg:hidden"
          >
            <Menu className="h-4 w-4" />
          </button>
        )}
        <div className="relative hidden w-80 sm:block">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="text"
            placeholder="Search chargers, sessions, VIN, plates..."
            className="w-full rounded-xl border border-slate-800 bg-slate-900/80 py-1.5 pl-9 pr-4 text-xs text-slate-100 placeholder-slate-400 focus:border-primary-hover focus:outline-none focus:ring-1 focus:ring-primary-hover"
          />
        </div>

        {user?.organizationName ? (
          <div className="hidden items-center gap-2 rounded-full border border-cyan-500/20 bg-cyan-500/10 px-3 py-1 text-xs font-medium text-cyan-300 md:flex">
            <Building2 className="h-3.5 w-3.5" />
            <span>{user.organizationName}</span>
          </div>
        ) : (
          <div className="hidden items-center gap-2 rounded-full border border-emerald-500/20 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-400 md:flex">
            <Activity className="h-3.5 w-3.5 animate-pulse" />
            <span>Enterprise RBAC Active</span>
          </div>
        )}
      </div>

      {/* Right Controls */}
      <div className="flex items-center gap-2 sm:gap-4">
        <div className="hidden md:block">
          <ThemeSelector />
        </div>
        <button
          className="relative rounded-xl border border-slate-800 bg-slate-900/80 p-2 text-slate-400 transition hover:bg-slate-800 hover:text-slate-100"
          title="Alerts and Telemetry Events"
        >
          <Bell className="h-4 w-4" />
          <span className="absolute right-1.5 top-1.5 h-2 w-2 rounded-full bg-emerald-400 ring-2 ring-slate-950" />
        </button>

        {/* User Profile Dropdown */}
        <div className="relative">
          <button
            onClick={() => setProfileOpen(!profileOpen)}
            className="flex items-center gap-3 rounded-xl border border-slate-800 bg-slate-900/80 p-1.5 pr-3 text-left transition hover:bg-slate-800"
          >
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary-soft/20 text-primary-fg">
              <UserIcon className="h-4 w-4" />
            </div>
            <div className="hidden flex-col sm:flex">
              <span className="text-xs font-semibold text-slate-200">{user?.fullName || 'User'}</span>
              <span className="text-[10px] font-mono text-primary-fg">{primaryRole}</span>
            </div>
          </button>

          {profileOpen && (
            <div className="absolute right-0 mt-2 w-64 rounded-xl border border-slate-800 bg-slate-900 p-2 shadow-xl">
              <div className="border-b border-slate-800 px-3 py-2">
                <p className="text-xs font-medium text-slate-200">{user?.fullName}</p>
                <p className="truncate text-[11px] text-slate-400">{user?.email}</p>
                <div className="mt-1.5 flex flex-wrap gap-1">
                  <span className="rounded bg-primary-soft/15 px-1.5 py-0.5 text-[10px] font-mono text-primary-fg">
                    {primaryRole}
                  </span>
                  {user?.organizationCode && (
                    <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-mono text-slate-300">
                      {user.organizationCode}
                    </span>
                  )}
                </div>
              </div>

              <div className="py-1">
                <button
                  onClick={async () => {
                    setProfileOpen(false);
                    await logout();
                  }}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-rose-400 transition hover:bg-rose-500/10"
                >
                  <LogOut className="h-4 w-4" />
                  <span>Sign out</span>
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </header>
  );
};
