import React, { useState, useEffect } from 'react';
import {
  Plus,
  Edit2,
  Radio,
  RefreshCw,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { StatusBadge } from '../components/common/StatusBadge';
import { SearchInput } from '../components/common/SearchInput';
import { Pagination } from '../components/common/Pagination';
import { Modal } from '../components/common/Modal';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { isForbiddenError } from '../api/axiosClient';
import { chargersApi, ChargerStatusResponse, CreateChargerRequest } from '../api/chargersApi';
import { sitesApi } from '../api/sitesApi';
import { mockChargers, mockSites } from '../data/sampleData';
import { Charger, Site, PowerType } from '../types';

export const ChargersPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const [chargers, setChargers] = useState<Charger[]>([]);
  const [sites, setSites] = useState<Site[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [siteFilter, setSiteFilter] = useState<string>('ALL');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const pageSize = 5;

  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [inspectedChargerStatus, setInspectedChargerStatus] = useState<ChargerStatusResponse | null>(null);
  const [isAddOpen, setIsAddOpen] = useState(false);
  const [editingCharger, setEditingCharger] = useState<Charger | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const [formData, setFormData] = useState<CreateChargerRequest>({
    siteId: '',
    cmsChargerId: '',
    serialNumber: '',
    vendor: 'ABB',
    model: 'Terra 124',
    firmwareVersion: 'v3.2.1-prod',
    maxPowerOutputKw: 120,
    powerType: 'DC',
  });

  const fetchChargers = async () => {
    setIsLoading(true);
    setError(null);
    try {
      const [chargersRes, sitesRes] = await Promise.all([
        chargersApi.getChargers({
          siteId: siteFilter !== 'ALL' ? siteFilter : undefined,
          status: statusFilter !== 'ALL' ? statusFilter : undefined,
          page: currentPage,
          size: pageSize,
        }),
        hasPermission('SITE_VIEW') ? sitesApi.getSites({ size: 50 }).catch(() => null) : Promise.resolve(null),
      ]);

      const loadedSites = sitesRes?.content && sitesRes.content.length > 0 ? sitesRes.content : [];
      setSites(loadedSites);
      if (loadedSites.length > 0 && !formData.siteId) {
        setFormData((prev) => ({ ...prev, siteId: loadedSites[0].id }));
      }

      if (chargersRes && chargersRes.content) {
        setChargers(chargersRes.content);
        setTotalPages(chargersRes.totalPages);
        setTotalElements(chargersRes.totalElements);
      } else {
        setChargers([]);
      }
    } catch (err: unknown) {
      if (isForbiddenError(err)) {
        setError('Access denied: You do not have permission to view EV chargers.');
        setChargers([]);
        setSites([]);
      } else {
        console.warn('Backend chargers query error, using fallback:', err);
        setChargers(mockChargers);
        setSites(mockSites);
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchChargers();
  }, [siteFilter, statusFilter, currentPage]);

  const handleOpenAdd = () => {
    setError(null);
    setFormData({
      siteId: sites[0]?.id || '',
      cmsChargerId: `CP-BLR-${Math.floor(100 + Math.random() * 900)}`,
      serialNumber: `SN-${Date.now()}`,
      vendor: 'ABB',
      model: 'Terra 184',
      firmwareVersion: 'v3.4.0',
      maxPowerOutputKw: 180,
      powerType: 'DC',
    });
    setIsAddOpen(true);
  };

  const handleInspectStatus = async (charger: Charger) => {
    try {
      const liveStatus = await chargersApi.getChargerStatus(charger.id);
      setInspectedChargerStatus(liveStatus);
    } catch {
      // Fallback object from charger model
      setInspectedChargerStatus({
        chargerId: charger.id,
        cmsChargerId: charger.cmsChargerId,
        serialNumber: charger.serialNumber,
        vendor: charger.vendor,
        model: charger.model,
        connectivityStatus: charger.connectivityStatus,
        lastHeartbeatAt: charger.lastHeartbeatAt,
        maxPowerOutputKw: charger.maxPowerOutputKw,
        powerType: charger.powerType,
        siteName: charger.siteName,
        connectors: (charger.connectors || []).map((c) => ({
          connectorId: c.id,
          connectorIndex: c.connectorIndex,
          type: c.type,
          currentStatus: c.currentStatus,
          maxPowerKw: c.maxPowerKw,
          tariffCode: c.tariffCode,
        })),
      });
    }
  };

  const handleSaveCharger = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    setError(null);
    try {
      if (editingCharger) {
        await chargersApi.updateCharger(editingCharger.id, {
          serialNumber: formData.serialNumber,
          vendor: formData.vendor,
          model: formData.model,
          firmwareVersion: formData.firmwareVersion,
          maxPowerOutputKw: formData.maxPowerOutputKw,
        });
        setSuccessMessage('Charger configuration updated successfully.');
      } else {
        await chargersApi.createCharger(formData);
        setSuccessMessage('EV charger registered successfully.');
      }
      setIsAddOpen(false);
      setEditingCharger(null);
      fetchChargers();
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error saving charger configuration.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Chargers Management (EVSE)</h1>
          <p className="mt-1 text-xs text-slate-400">
            Hardware charging dispensers, CMS connectivity heartbeat, and connector real-time statuses
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={fetchChargers}
            className="flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
            <span>Refresh</span>
          </button>

          <PermissionGuard permission="CHARGER_CREATE">
            <button
              onClick={handleOpenAdd}
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Plus className="h-4 w-4" />
              <span>Register Charger</span>
            </button>
          </PermissionGuard>
        </div>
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

      {/* Filter and Search Bar */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <SearchInput
          value={searchTerm}
          onChange={setSearchTerm}
          placeholder="Filter by CMS ID or vendor..."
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
                {s.name} ({s.siteCode})
              </option>
            ))}
          </select>
        </div>

        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400">Connectivity:</span>
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setCurrentPage(0);
            }}
            className="w-full rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="ONLINE">Online</option>
            <option value="OFFLINE">Offline</option>
            <option value="FAULTED">Faulted</option>
          </select>
        </div>
      </div>

      {/* Chargers Data Table */}
      <Card>
        {isLoading && chargers.length === 0 ? (
          <LoadingSpinner message="Querying chargers from backend..." />
        ) : chargers.length === 0 ? (
          <EmptyState
            title="No chargers found"
            description="No chargers matched your current filter or search criteria."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">CMS Charger ID</th>
                  <th className="pb-3 font-semibold">Location / Hub</th>
                  <th className="pb-3 font-semibold">Hardware Spec</th>
                  <th className="pb-3 font-semibold">Power & Type</th>
                  <th className="pb-3 font-semibold">Connectors</th>
                  <th className="pb-3 font-semibold">Heartbeat & Status</th>
                  <th className="pb-3 text-right font-semibold">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {chargers.map((charger) => (
                  <tr key={charger.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5">
                      <div className="font-mono font-bold text-emerald-400">{charger.cmsChargerId}</div>
                      <div className="text-[11px] text-slate-400">SN: {charger.serialNumber || 'N/A'}</div>
                    </td>
                    <td className="py-3.5 max-w-[160px] truncate">
                      <div className="text-heading">{charger.siteName}</div>
                      <div className="text-[11px] text-slate-400">{charger.stationName}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="text-slate-200">{charger.vendor} • {charger.model}</div>
                      <div className="text-[10px] text-slate-400">FW: {charger.firmwareVersion}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">{charger.maxPowerOutputKw} kW</div>
                      <span className="inline-block rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-bold text-slate-300">
                        {charger.powerType}
                      </span>
                    </td>
                    <td className="py-3.5">
                      <div className="flex flex-wrap gap-1">
                        {charger.connectors?.map((conn) => (
                          <span
                            key={conn.id}
                            className={`rounded px-1.5 py-0.5 text-[10px] font-medium border ${
                              conn.currentStatus === 'CHARGING'
                                ? 'bg-cyan-500/10 text-cyan-400 border-cyan-500/20'
                                : conn.currentStatus === 'AVAILABLE'
                                ? 'bg-emerald-500/10 text-emerald-400 border-emerald-500/20'
                                : 'bg-slate-800 text-slate-400 border-slate-700'
                            }`}
                          >
                            #{conn.connectorIndex} {conn.type}
                          </span>
                        ))}
                      </div>
                    </td>
                    <td className="py-3.5">
                      <div className="flex flex-col gap-1">
                        <StatusBadge status={charger.connectivityStatus} size="sm" />
                        <span className="text-[10px] text-slate-400">
                          {charger.lastHeartbeatAt
                            ? new Date(charger.lastHeartbeatAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
                            : 'No heartbeat'}
                        </span>
                      </div>
                    </td>
                    <td className="py-3.5 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          onClick={() => handleInspectStatus(charger)}
                          className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-emerald-400"
                          title="View Live Charger Status"
                        >
                          <Radio className="h-4 w-4" />
                        </button>
                        <PermissionGuard permission="CHARGER_UPDATE">
                          <button
                            onClick={() => {
                              setEditingCharger(charger);
                              setFormData({
                                siteId: charger.siteId,
                                cmsChargerId: charger.cmsChargerId,
                                serialNumber: charger.serialNumber || '',
                                vendor: charger.vendor || 'ABB',
                                model: charger.model || '',
                                firmwareVersion: charger.firmwareVersion || '',
                                maxPowerOutputKw: charger.maxPowerOutputKw,
                                powerType: charger.powerType,
                              });
                            }}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
                            title="Edit Configuration"
                          >
                            <Edit2 className="h-4 w-4" />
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

      {/* Live Status Inspection Modal */}
      {inspectedChargerStatus && (
        <Modal
          isOpen={!!inspectedChargerStatus}
          onClose={() => setInspectedChargerStatus(null)}
          title={`Charger Telemetry & Status: ${inspectedChargerStatus.cmsChargerId}`}
          description={`Live hardware metrics for ${inspectedChargerStatus.vendor} ${inspectedChargerStatus.model}`}
        >
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-800 bg-slate-950 p-4">
              <div>
                <span className="text-[11px] text-slate-400">Connectivity Status</span>
                <div className="mt-1">
                  <StatusBadge status={inspectedChargerStatus.connectivityStatus} />
                </div>
              </div>

              <div>
                <span className="text-[11px] text-slate-400">Last CMS Heartbeat</span>
                <p className="mt-1 text-xs font-medium text-slate-200">
                  {inspectedChargerStatus.lastHeartbeatAt ? new Date(inspectedChargerStatus.lastHeartbeatAt).toLocaleString() : 'N/A'}
                </p>
              </div>

              <div>
                <span className="text-[11px] text-slate-400">Max Rated Output</span>
                <p className="mt-1 text-xs font-bold text-heading">{inspectedChargerStatus.maxPowerOutputKw} kW ({inspectedChargerStatus.powerType})</p>
              </div>

              <div>
                <span className="text-[11px] text-slate-400">Premises / Hub</span>
                <p className="mt-1 truncate text-xs font-medium text-slate-200">{inspectedChargerStatus.siteName || 'N/A'}</p>
              </div>
            </div>

            <div>
              <h4 className="text-xs font-semibold text-slate-300">Installed Connectors</h4>
              <div className="mt-2 space-y-2">
                {inspectedChargerStatus.connectors?.map((conn) => (
                  <div
                    key={conn.connectorId || conn.connectorIndex}
                    className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950 p-3"
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-bold text-heading">Connector #{conn.connectorIndex}</span>
                        <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-mono text-cyan-400">{conn.type}</span>
                      </div>
                      <p className="mt-0.5 text-[11px] text-slate-400">Max limit: {conn.maxPowerKw} kW</p>
                    </div>

                    <StatusBadge status={conn.currentStatus} size="sm" />
                  </div>
                ))}
              </div>
            </div>

            <div className="flex justify-end pt-2">
              <button
                onClick={() => setInspectedChargerStatus(null)}
                className="rounded-lg bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-700"
              >
                Close
              </button>
            </div>
          </div>
        </Modal>
      )}

      {/* Add / Edit Charger Modal */}
      <Modal
        isOpen={isAddOpen || !!editingCharger}
        onClose={() => {
          setIsAddOpen(false);
          setEditingCharger(null);
          setError(null);
        }}
        title={editingCharger ? 'Edit Charger Configuration' : 'Register New Charger (EVSE)'}
        description="Configure upstream CMS charger identifier and electrical power limits"
      >
        <form onSubmit={handleSaveCharger} className="space-y-4">
          {error && (
            <div className="rounded-lg border border-red-500/30 bg-red-950/40 p-2.5 text-xs text-red-300">
              {error}
            </div>
          )}
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Site Location</label>
              <select
                value={formData.siteId}
                onChange={(e) => setFormData({ ...formData, siteId: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              >
                {sites.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">CMS Charger ID</label>
              <input
                type="text"
                required
                disabled={!!editingCharger}
                value={formData.cmsChargerId}
                onChange={(e) => setFormData({ ...formData, cmsChargerId: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-50"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Vendor</label>
              <input
                type="text"
                required
                value={formData.vendor}
                onChange={(e) => setFormData({ ...formData, vendor: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Model</label>
              <input
                type="text"
                required
                value={formData.model}
                onChange={(e) => setFormData({ ...formData, model: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Max Power (kW)</label>
              <input
                type="number"
                required
                value={formData.maxPowerOutputKw}
                onChange={(e) => setFormData({ ...formData, maxPowerOutputKw: Number(e.target.value) })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Power Type</label>
              <select
                value={formData.powerType}
                onChange={(e) => setFormData({ ...formData, powerType: e.target.value as PowerType })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              >
                <option value="DC">DC Fast</option>
                <option value="AC">AC Standard</option>
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Firmware Version</label>
              <input
                type="text"
                value={formData.firmwareVersion}
                onChange={(e) => setFormData({ ...formData, firmwareVersion: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div className="mt-5 flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              disabled={isSubmitting}
              onClick={() => {
                setIsAddOpen(false);
                setEditingCharger(null);
              }}
              className="rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-700"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="rounded-lg bg-primary px-4 py-2 text-xs font-semibold text-white hover:bg-primary-hover disabled:opacity-50"
            >
              {isSubmitting ? 'Registering...' : editingCharger ? 'Save Changes' : 'Register Charger'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
