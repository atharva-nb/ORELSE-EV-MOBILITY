import React from 'react';
import { Link } from 'react-router-dom';
import { ShieldAlert, ArrowLeft, Lock } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export const AccessDeniedPage: React.FC = () => {
  const { user } = useAuth();
  const displayRole =
    user?.roles && user.roles.length > 0
      ? user.roles.join(', ')
      : user?.role?.replace('ROLE_', '') || 'UNASSIGNED';

  return (
    <div className="flex min-h-[75vh] items-center justify-center p-6">
      <div className="w-full max-w-md rounded-2xl border border-rose-500/20 bg-slate-900/90 p-8 text-center shadow-2xl">
        <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl bg-rose-500/15 text-rose-400 border border-rose-500/30">
          <ShieldAlert className="h-8 w-8" />
        </div>

        <div className="mt-4 inline-flex items-center gap-1.5 rounded-full border border-rose-500/30 bg-rose-500/10 px-3 py-1 text-[11px] font-semibold text-rose-300">
          <Lock className="h-3 w-3" />
          <span>HTTP 403 — Access Denied</span>
        </div>

        <h1 className="mt-4 text-xl font-bold text-heading">Insufficient Permissions</h1>
        <p className="mt-2 text-xs leading-relaxed text-slate-400">
          Your account (<span className="font-semibold text-slate-200">{user?.email}</span>) with role{' '}
          <span className="font-mono text-emerald-400">{displayRole}</span> does not have authorization to view this section.
        </p>

        <div className="mt-6 flex justify-center">
          <Link
            to="/"
            className="inline-flex items-center gap-2 rounded-xl bg-primary px-5 py-2.5 text-xs font-semibold text-white transition hover:bg-primary-hover"
          >
            <ArrowLeft className="h-4 w-4" />
            <span>Return to Dashboard</span>
          </Link>
        </div>
      </div>
    </div>
  );
};
