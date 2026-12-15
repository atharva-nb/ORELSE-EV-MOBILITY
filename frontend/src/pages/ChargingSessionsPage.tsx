import React, { useState, useEffect } from 'react';
import {
  Activity,
  Zap,
  Unlock,
  Square,
  RefreshCw,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { StatusBadge } from '../components/common/StatusBadge';
import { SearchInput } from '../components/common/SearchInput';
import { Pagination } from '../components/common/Pagination';
import { Modal } from '../components/common/Modal';
import { ConfirmDialog } from '../components/common/ConfirmDialog';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { isForbiddenError } from '../api/axiosClient';
import { sessionsApi, SessionEnergyResponse } from '../api/sessionsApi';
import { sitesApi } from '../api/sitesApi';
import { mockChargingSessions, mockSites } from '../data/sampleData';
import { ChargingSession, Site } from '../types';

export const ChargingSessionsPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const [sessions, setSessions] = useState<ChargingSession[]>([]);
  const [sites, setSites] = useState<Site[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [siteFilter, setSiteFilter] = useState<string>('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const pageSize = 5;

  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [stoppingSession, setStoppingSession] = useState<ChargingSession | null>(null);
  const [unlockingSession, setUnlockingSession] = useState<ChargingSession | null>(null);
  const [inspectingSession, setInspectingSession] = useState<ChargingSession | null>(null);
  const [inspectingEnergy, setInspectingEnergy] = useState<SessionEnergyResponse | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const fetchSessions = async () => {
    setIsLoading(true);
    setError(null);
    try {
      const [sessionsRes, sitesRes] = await Promise.all([
        sessionsApi.getSessions({
          siteId: siteFilter !== 'ALL' ? siteFilter : undefined,
          status: statusFilter !== 'ALL' ? statusFilter : undefined,
          page: currentPage,
          size: pageSize,
        }),
        hasPermission('SITE_VIEW') ? sitesApi.getSites({ size: 50 }).catch(() => null) : Promise.resolve(null),
      ]);

      const loadedSites = sitesRes?.content && sitesRes.content.length > 0 ? sitesRes.content : [];
      setSites(loadedSites);

      if (sessionsRes && sessionsRes.content) {
        setSessions(sessionsRes.content);
        setTotalPages(sessionsRes.totalPages);
        setTotalElements(sessionsRes.totalElements);
      } else {
        setSessions([]);
      }
    } catch (err: unknown) {
      if (isForbiddenError(err)) {
        setError('Access denied: You do not have permission to view charging sessions.');
        setSessions([]);
      } else {
        console.warn('Backend sessions query error, using fallback:', err);
        setSessions(mockChargingSessions);
        setSites(mockSites);
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchSessions();
  }, [siteFilter, statusFilter, currentPage]);

  const handleStopSession = async () => {
    if (!stoppingSession) return;
    setIsSubmitting(true);
    try {
      await sessionsApi.stopSession(stoppingSession.id, { stopReason: 'REMOTE' });
      setSuccessMessage(`Session ${stoppingSession.sessionCode} stopped. Southbound invoice enqueued.`);
      setStoppingSession(null);
      fetchSessions();
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error stopping session.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleUnlockConnector = async () => {
    if (!unlockingSession) return;
    setIsSubmitting(true);
    try {
      await sessionsApi.unlockConnector(unlockingSession.id);
      setSuccessMessage('Emergency connector unlock signal dispatched to CMS gateway.');
      setUnlockingSession(null);
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error unlocking connector.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleInspectDetails = async (session: ChargingSession) => {
    setInspectingSession(session);
    try {
      const energyData = await sessionsApi.getSessionEnergy(session.id);
      setInspectingEnergy(energyData);
    } catch {
      setInspectingEnergy(null);
    }
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Charging Sessions</h1>
          <p className="mt-1 text-xs text-slate-400">
            Real-time and historic session records, CMS transaction references, and energy auditing
          </p>
        </div>

        <button
          onClick={fetchSessions}
          className="flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
          <span>Refresh</span>
        </button>
      </div>

      {successMessage && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/10 p-3 text-xs text-emerald-400">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{successMessage}</span>
        </div>
      )}

      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-500/20 bg-rose-500/10 p-3 text-xs text-rose-400">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Filters Bar */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <SearchInput
          value={searchTerm}
          onChange={setSearchTerm}
          placeholder="Filter by session code, plate, or driver..."
        />

        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400">Site:</span>
          <select
            value={siteFilter}
            onChange={(e) => {
              setSiteFilter(e.target.value);
              setCurrentPage(0);
            }}
            className="w-full rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
          >
            <option value="ALL">All Sites</option>
            {sites.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </select>
        </div>

        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400">Status:</span>
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setCurrentPage(0);
            }}
            className="w-full rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="IN_PROGRESS">In Progress</option>
            <option value="STARTING">Starting</option>
            <option value="COMPLETED">Completed</option>
            <option value="FAILED">Failed</option>
          </select>
        </div>
      </div>

      {/* Sessions Data Table */}
      <Card>
        {isLoading && sessions.length === 0 ? (
          <LoadingSpinner message="Querying sessions from backend..." />
        ) : sessions.length === 0 ? (
          <EmptyState
            title="No charging sessions found"
            description="No sessions match the current query or date range filters."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">Session Code / CMS Ref</th>
                  <th className="pb-3 font-semibold">Charger & Connector</th>
                  <th className="pb-3 font-semibold">Vehicle & Fleet</th>
                  <th className="pb-3 font-semibold">Driver</th>
                  <th className="pb-3 font-semibold">Energy & Peak Draw</th>
                  <th className="pb-3 font-semibold">Status</th>
                  <th className="pb-3 text-right font-semibold">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {sessions.map((s) => (
                  <tr key={s.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">{s.sessionCode}</div>
                      <div className="text-[10px] font-mono text-emerald-400">
                        {s.cmsSessionReference || 'No CMS Ref'}
                      </div>
                    </td>
                    <td className="py-3.5">
                      <div className="text-slate-200">{s.chargerCmsId}</div>
                      <div className="text-[11px] text-slate-400">
                        Conn #{s.connectorIndex} ({s.connectorType})
                      </div>
                    </td>
                    <td className="py-3.5">
                      <div className="font-semibold text-slate-200">{s.vehiclePlate || 'N/A'}</div>
                      <div className="text-[11px] text-slate-400 truncate max-w-[120px]">{s.fleetName || 'Private User'}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="text-slate-200">{s.userName}</div>
                      <div className="text-[10px] text-slate-400">{s.authMethod}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="font-semibold text-emerald-400">
                        {typeof s.totalEnergyKwh === 'number' ? s.totalEnergyKwh.toFixed(1) : s.totalEnergyKwh} kWh
                      </div>
                      <div className="text-[10px] text-slate-400">Peak: {s.peakPowerKw} kW</div>
                    </td>
                    <td className="py-3.5">
                      <StatusBadge status={s.status} />
                    </td>
                    <td className="py-3.5 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          onClick={() => handleInspectDetails(s)}
                          className="rounded-lg border border-slate-800 bg-slate-900 px-2.5 py-1 text-[11px] font-medium text-slate-300 hover:bg-slate-800"
                        >
                          Energy & Details
                        </button>

                        <PermissionGuard permission="SESSION_STOP">
                          {s.status === 'IN_PROGRESS' && (
                            <button
                              onClick={() => setStoppingSession(s)}
                              className="rounded-lg bg-rose-500/10 p-1.5 text-rose-400 hover:bg-rose-500/20"
                              title="Remote Stop Session"
                            >
                              <Square className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </PermissionGuard>

                        <PermissionGuard permission="SESSION_UNLOCK">
                          <button
                            onClick={() => setUnlockingSession(s)}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-amber-400"
                            title="Emergency Unlock Connector"
                          >
                            <Unlock className="h-3.5 w-3.5" />
                          </button>
                        </PermissionGuard>
                      </div>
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

      {/* Session Details Modal */}
      {inspectingSession && (
        <Modal
          isOpen={!!inspectingSession}
          onClose={() => {
            setInspectingSession(null);
            setInspectingEnergy(null);
          }}
          title={`Session Details: ${inspectingSession.sessionCode}`}
          description={`Location: ${inspectingSession.siteName}`}
        >
          <div className="space-y-4 text-xs">
            <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-800 bg-slate-950 p-4">
              <div>
                <span className="text-[11px] text-slate-400">CMS Session Reference</span>
                <p className="mt-0.5 font-mono font-medium text-emerald-400">{inspectingSession.cmsSessionReference || 'N/A'}</p>
              </div>
              <div>
                <span className="text-[11px] text-slate-400">Session Status</span>
                <div className="mt-0.5">
                  <StatusBadge status={inspectingSession.status} size="sm" />
                </div>
              </div>
              <div>
                <span className="text-[11px] text-slate-400">Charger & Connector</span>
                <p className="mt-0.5 font-medium text-slate-200">
                  {inspectingSession.chargerCmsId} • #{inspectingSession.connectorIndex} ({inspectingSession.connectorType})
                </p>
              </div>
              <div>
                <span className="text-[11px] text-slate-400">Auth Method</span>
                <p className="mt-0.5 font-medium text-slate-200">{inspectingSession.authMethod}</p>
              </div>
            </div>

            <div className="grid grid-cols-3 gap-3 rounded-xl border border-slate-800 bg-slate-950 p-4">
              <div>
                <span className="text-[11px] text-slate-400">Energy Dispensed</span>
                <p className="mt-0.5 text-base font-bold text-emerald-400">
                  {inspectingEnergy ? inspectingEnergy.totalEnergyKwh : inspectingSession.totalEnergyKwh} kWh
                </p>
              </div>
              <div>
                <span className="text-[11px] text-slate-400">Peak Power Recorded</span>
                <p className="mt-0.5 text-base font-bold text-heading">
                  {inspectingEnergy ? inspectingEnergy.peakPowerKw : inspectingSession.peakPowerKw} kW
                </p>
              </div>
              <div>
                <span className="text-[11px] text-slate-400">Meter Delta</span>
                <p className="mt-0.5 text-xs font-mono text-cyan-400">
                  {inspectingEnergy?.startMeterKwh ?? '0'} → {inspectingEnergy?.stopMeterKwh ?? '0'} kWh
                </p>
              </div>
            </div>

            <div className="flex justify-end pt-2">
              <button
                onClick={() => {
                  setInspectingSession(null);
                  setInspectingEnergy(null);
                }}
                className="rounded-lg bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-700"
              >
                Close
              </button>
            </div>
          </div>
        </Modal>
      )}

      {/* Stop Session Confirm Dialog */}
      <ConfirmDialog
        isOpen={!!stoppingSession}
        onClose={() => setStoppingSession(null)}
        onConfirm={handleStopSession}
        title="Stop Active Charging Session"
        message={`Are you sure you want to send a remote stop command for session ${stoppingSession?.sessionCode}? This will terminate the charge cycle and trigger Southbound invoice generation.`}
        confirmText="Stop Session"
        isDestructive={true}
        isLoading={isSubmitting}
      />

      {/* Emergency Unlock Confirm Dialog */}
      <ConfirmDialog
        isOpen={!!unlockingSession}
        onClose={() => setUnlockingSession(null)}
        onConfirm={handleUnlockConnector}
        title="Emergency Unlock Connector"
        message={`Dispatch emergency unlock signal to charger ${unlockingSession?.chargerCmsId} on connector #${unlockingSession?.connectorIndex}?`}
        confirmText="Unlock Connector"
        isDestructive={false}
        isLoading={isSubmitting}
      />
    </div>
  );
};
