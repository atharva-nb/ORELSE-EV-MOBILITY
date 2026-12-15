import React, { useState, useEffect, useCallback } from 'react';
import {
  ScrollText,
  RefreshCw,
  AlertTriangle,
  ShieldCheck,
  ShieldAlert,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { SearchInput } from '../components/common/SearchInput';
import { Pagination } from '../components/common/Pagination';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { iamApi } from '../api/iamApi';
import { AuditLogEntry } from '../types';

export const AuditLogsPage: React.FC = () => {
  const [logs, setLogs] = useState<AuditLogEntry[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [resourceFilter, setResourceFilter] = useState('ALL');
  const [outcomeFilter, setOutcomeFilter] = useState('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const pageSize = 15;

  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchLogs = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      const res = await iamApi.getAuditLogs({
        query: searchTerm.trim() || undefined,
        resourceType: resourceFilter !== 'ALL' ? resourceFilter : undefined,
        outcome: outcomeFilter !== 'ALL' ? outcomeFilter : undefined,
        page: currentPage,
        size: pageSize,
      });
      setLogs(res.content || []);
      setTotalPages(res.totalPages || 1);
      setTotalElements(res.totalElements || 0);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to load audit logs.');
      setLogs([]);
    } finally {
      setIsLoading(false);
    }
  }, [searchTerm, resourceFilter, outcomeFilter, currentPage]);

  useEffect(() => {
    fetchLogs();
  }, [fetchLogs]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Security & Operational Audit Logs</h1>
          <p className="mt-1 text-xs text-slate-400">
            Immutable trail of logins, RBAC updates, infrastructure mutations, CMS/Finance integrations, and denied requests
          </p>
        </div>

        <button
          onClick={fetchLogs}
          className="inline-flex items-center gap-2 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
          <span>Refresh Trail</span>
        </button>
      </div>

      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-500/20 bg-rose-500/10 p-3 text-xs text-rose-400">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
        <SearchInput
          value={searchTerm}
          onChange={(val) => {
            setSearchTerm(val);
            setCurrentPage(0);
          }}
          placeholder="Search actor email, action, resource ID..."
        />

        <select
          value={resourceFilter}
          onChange={(e) => {
            setResourceFilter(e.target.value);
            setCurrentPage(0);
          }}
          className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
        >
          <option value="ALL">All Resource Types</option>
          {[
            'AUTH',
            'USER',
            'ROLE',
            'ORGANIZATION',
            'SITE',
            'CHARGER',
            'CONNECTOR',
            'CHARGING_SESSION',
            'VEHICLE',
            'FLEET',
            'FINANCE_SYNC',
            'INTEGRATION_OUTBOX',
            'REPORT',
            'API_RESOURCE',
            'HTTP_ENDPOINT',
          ].map((rt) => (
            <option key={rt} value={rt}>
              {rt}
            </option>
          ))}
        </select>

        <select
          value={outcomeFilter}
          onChange={(e) => {
            setOutcomeFilter(e.target.value);
            setCurrentPage(0);
          }}
          className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
        >
          <option value="ALL">All Outcomes</option>
          <option value="SUCCESS">SUCCESS</option>
          <option value="DENIED">DENIED (403)</option>
          <option value="FAILURE">FAILURE</option>
        </select>
      </div>

      <Card>
        {isLoading ? (
          <LoadingSpinner message="Loading immutable audit logs..." />
        ) : logs.length === 0 ? (
          <EmptyState title="No audit logs found" description="No audit events match your current filters." />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">Timestamp</th>
                  <th className="pb-3 font-semibold">Actor</th>
                  <th className="pb-3 font-semibold">Action & Outcome</th>
                  <th className="pb-3 font-semibold">Resource</th>
                  <th className="pb-3 font-semibold">Details</th>
                  <th className="pb-3 font-semibold">Endpoint</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {logs.map((entry) => (
                  <tr key={entry.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3 text-[11px] text-slate-400 whitespace-nowrap">
                      {new Date(entry.createdAt).toLocaleString()}
                    </td>
                    <td className="py-3">
                      <div className="font-medium text-heading">{entry.actorEmail || 'SYSTEM'}</div>
                      <div className="font-mono text-[10px] text-emerald-400">{entry.actorRoles}</div>
                    </td>
                    <td className="py-3">
                      <div className="font-mono font-semibold text-slate-100">{entry.action}</div>
                      <span
                        className={`mt-1 inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                          entry.outcome === 'SUCCESS'
                            ? 'bg-emerald-500/15 text-emerald-400'
                            : entry.outcome === 'DENIED'
                            ? 'bg-rose-500/15 text-rose-400'
                            : 'bg-amber-500/15 text-amber-400'
                        }`}
                      >
                        {entry.outcome === 'SUCCESS' ? (
                          <ShieldCheck className="h-3 w-3" />
                        ) : (
                          <ShieldAlert className="h-3 w-3" />
                        )}
                        {entry.outcome}
                      </span>
                    </td>
                    <td className="py-3">
                      <div className="text-slate-200">{entry.resourceType}</div>
                      <div className="max-w-[140px] truncate font-mono text-[10px] text-slate-400">
                        {entry.resourceId || '-'}
                      </div>
                    </td>
                    <td className="py-3 max-w-xs text-[11px] text-slate-300">{entry.details}</td>
                    <td className="py-3 font-mono text-[10px] text-slate-400">
                      {entry.httpMethod && entry.requestPath ? `${entry.httpMethod} ${entry.requestPath}` : entry.ipAddress || '-'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <Pagination
          currentPage={currentPage}
          totalPages={totalPages}
          totalElements={totalElements}
          pageSize={pageSize}
          onPageChange={setCurrentPage}
        />
      </Card>
    </div>
  );
};
