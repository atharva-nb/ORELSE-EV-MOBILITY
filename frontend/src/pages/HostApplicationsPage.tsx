import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ClipboardList, Loader2, RefreshCw } from 'lucide-react';
import { ApplicationSummary, hostApi, label } from '../api/hostApi';
import { StatusBadge } from '../components/common/StatusBadge';
import { Alert, errorMessage, fmtDate, inputClass, rowClass, secondaryButton, tableClass, theadClass } from '../components/discom/DiscomUi';

const STATUSES = ['SUBMITTED', 'UNDER_REVIEW', 'INFO_REQUESTED', 'APPROVED_FOR_INSTALLATION', 'INSTALLATION_IN_PROGRESS', 'READY_FOR_ACTIVATION',
  'ACTIVE', 'REJECTED', 'WITHDRAWN', 'CANCELLED', 'DRAFT'];

/** Staff / DISCOM / auditor list of host applications. The backend only returns applications the caller may see. */
export const HostApplicationsPage: React.FC = () => {
  const [rows, setRows] = useState<ApplicationSummary[]>([]);
  const [status, setStatus] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setRows(await hostApi.applications(status ? { status } : undefined));
    } catch (err) {
      setError(errorMessage(err, 'Could not load host applications.'));
    } finally {
      setLoading(false);
    }
  }, [status]);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <div className="space-y-4">
      <header className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 text-xl font-bold text-heading"><ClipboardList className="h-5 w-5 text-primary" /> Host applications</h1>
          <p className="mt-1 text-xs text-slate-400">Property owners applying to host ORELSE charging. ORELSE and DISCOM approvals are tracked separately.</p>
        </div>
        <div className="flex items-end gap-2">
          <label className="block">
            <span className="block text-xs font-medium text-slate-300">Status</span>
            <select className={inputClass} value={status} onChange={(e) => setStatus(e.target.value)}>
              <option value="">All</option>
              {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
            </select>
          </label>
          <button className={secondaryButton} onClick={load} aria-label="Refresh"><RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} /></button>
        </div>
      </header>

      {error && <Alert kind="error">{error}</Alert>}

      <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
        {loading ? (
          <div className="flex items-center gap-2 py-8 text-xs text-slate-400"><Loader2 className="h-4 w-4 animate-spin" /> Loading…</div>
        ) : rows.length === 0 ? (
          <p className="py-8 text-center text-xs text-slate-500">{status ? `No applications with status ${label(status)}.` : 'No host applications yet.'}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead className={theadClass}>
                <tr>
                  <th className="py-2 pr-3">Application</th>
                  <th className="py-2 pr-3">Property</th>
                  <th className="py-2 pr-3">Host</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 pr-3">ORELSE</th>
                  <th className="py-2 pr-3">DISCOM</th>
                  <th className="py-2">Submitted</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.id} className={rowClass}>
                    <td className="py-2 pr-3"><Link className="font-mono text-primary hover:underline" to={`/host-applications/${r.id}`}>{r.applicationNumber}</Link></td>
                    <td className="py-2 pr-3 text-slate-200">{r.propertyName}<span className="block text-[11px] text-slate-500">{label(r.propertyType)} · {r.city}</span></td>
                    <td className="py-2 pr-3 text-slate-300">{r.hostName ?? '—'}</td>
                    <td className="py-2 pr-3"><StatusBadge status={r.status} size="sm" /></td>
                    <td className="py-2 pr-3">{r.orelseStatus ? <StatusBadge status={r.orelseStatus} size="sm" /> : '—'}</td>
                    <td className="py-2 pr-3">{r.discomStatus ? <StatusBadge status={r.discomStatus} size="sm" /> : '—'}</td>
                    <td className="py-2 text-slate-400">{fmtDate(r.submittedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
