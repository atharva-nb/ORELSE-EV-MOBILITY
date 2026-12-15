import React, { useState, useEffect } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { Zap, Lock, Mail, ArrowRight, ShieldCheck, AlertCircle } from 'lucide-react';

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  // Seed credentials are prefilled only in the Vite dev server; production builds ship empty fields
  // (import.meta.env.DEV is replaced by `false` at build time, so the literals are removed from the bundle).
  const [email, setEmail] = useState(import.meta.env.DEV ? 'admin@orelse.com' : '');
  const [password, setPassword] = useState(import.meta.env.DEV ? 'password123' : '');
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sessionExpiredNotice, setSessionExpiredNotice] = useState(false);

  useEffect(() => {
    const params = new URLSearchParams(location.search);
    if (params.get('expired') === 'true') {
      setSessionExpiredNotice(true);
    }
  }, [location.search]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsLoading(true);
    setError(null);

    try {
      await login(email, password);
      navigate('/');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Invalid login credentials');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-950 px-4 py-12">
      <div className="absolute -top-40 -left-40 h-96 w-96 rounded-full bg-emerald-500/10 blur-3xl pointer-events-none" />
      <div className="absolute -bottom-40 -right-40 h-96 w-96 rounded-full bg-cyan-500/10 blur-3xl pointer-events-none" />

      <div className="relative w-full max-w-md overflow-hidden rounded-2xl border border-slate-800 bg-slate-900/80 p-8 shadow-2xl backdrop-blur">
        <div className="text-center">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-tr from-primary to-cyan-500 shadow-xl shadow-primary-hover/25">
            <Zap className="h-7 w-7 text-white" />
          </div>
          <h1 className="mt-5 text-2xl font-bold tracking-tight text-heading">
            ORELSE <span className="text-emerald-400">EV Mobility</span>
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Sign in to access the Northbound EV Management Platform
          </p>
        </div>

        {sessionExpiredNotice && (
          <div className="mt-4 flex items-center gap-2 rounded-lg border border-amber-500/20 bg-amber-500/10 p-3 text-xs text-amber-400">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>Your session has expired. Please sign in again.</span>
          </div>
        )}

        {error && (
          <div className="mt-4 rounded-lg border border-rose-500/20 bg-rose-500/10 p-3 text-xs text-rose-400">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-300">Email Address</label>
            <div className="relative mt-1">
              <Mail className="absolute left-3.5 top-3 h-4 w-4 text-slate-400" />
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="w-full rounded-xl border border-slate-800 bg-slate-950/80 py-2.5 pl-10 pr-4 text-sm text-slate-100 placeholder-slate-500 focus:border-primary-hover focus:outline-none focus:ring-1 focus:ring-primary-hover"
                placeholder="admin@orelse.com"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300">Password</label>
            <div className="relative mt-1">
              <Lock className="absolute left-3.5 top-3 h-4 w-4 text-slate-400" />
              <input
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full rounded-xl border border-slate-800 bg-slate-950/80 py-2.5 pl-10 pr-4 text-sm text-slate-100 placeholder-slate-500 focus:border-primary-hover focus:outline-none focus:ring-1 focus:ring-primary-hover"
                placeholder="••••••••"
              />
            </div>
          </div>

          <div className="flex items-center justify-between text-xs">
            <label className="flex items-center gap-2 text-slate-400">
              <input
                type="checkbox"
                defaultChecked
                className="rounded border-slate-800 bg-slate-950 text-emerald-500 focus:ring-primary-hover"
              />
              <span>Remember this session</span>
            </label>
            <a href="#forgot" className="text-emerald-400 hover:underline">
              Forgot password?
            </a>
          </div>

          <button
            type="submit"
            disabled={isLoading}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-primary to-primary-hover py-3 text-sm font-semibold text-white shadow-lg shadow-primary/25 transition hover:from-primary-hover hover:to-primary-fg disabled:opacity-50"
          >
            <span>{isLoading ? 'Authenticating with Backend...' : 'Sign In to Console'}</span>
            <ArrowRight className="h-4 w-4" />
          </button>
        </form>

        <div className="mt-8 border-t border-slate-800/80 pt-6">
          <div className="flex items-center gap-2 text-xs font-medium text-slate-400">
            <ShieldCheck className="h-4 w-4 text-emerald-400" />
            <span>Pre-configured Enterprise Role Accounts (password: password123):</span>
          </div>

          <div className="mt-3 grid grid-cols-2 gap-2 text-[11px]">
            {[
              { label: 'Super Admin', email: 'admin@orelse.com' },
              { label: 'Org Admin', email: 'orgadmin@orelse.com' },
              { label: 'Site Manager', email: 'sitemgr@orelse.com' },
              { label: 'EV Operator', email: 'operator@orelse.com' },
              { label: 'Fleet Manager', email: 'fleetmgr@logix.com' },
              { label: 'Finance Viewer', email: 'finance@orelse.com' },
              { label: 'Auditor', email: 'auditor@orelse.com' },
              { label: 'Metro Org Admin', email: 'metroadmin@metrocorp.com' },
            ].map((acct) => (
              <button
                key={acct.email}
                type="button"
                onClick={() => {
                  setEmail(acct.email);
                  setPassword('password123');
                }}
                className="rounded-lg border border-slate-800 bg-slate-950 p-2 text-left transition hover:border-emerald-500/50"
              >
                <div className="font-semibold text-slate-200">{acct.label}</div>
                <div className="truncate text-slate-400">{acct.email}</div>
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
