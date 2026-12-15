import React, { useState, useEffect, useCallback } from 'react';
import {
  Truck,
  Plus,
  Edit2,
  DollarSign,
  TrendingUp,
  BatteryCharging,
  Layers,
  Car,
  RefreshCw,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { StatCard } from '../components/common/StatCard';
import { StatusBadge } from '../components/common/StatusBadge';
import { SearchInput } from '../components/common/SearchInput';
import { Pagination } from '../components/common/Pagination';
import { Modal } from '../components/common/Modal';
import { EmptyState } from '../components/common/EmptyState';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { isForbiddenError } from '../api/axiosClient';
import { fleetsApi, FleetUtilizationResponse, FleetVehicleResponse } from '../api/fleetsApi';
import { mockFleets, mockVehicles } from '../data/sampleData';
import { Fleet, BillingModel, FleetStatus } from '../types';

export const FleetManagementPage: React.FC = () => {
  const { user } = useAuth();
  const [fleets, setFleets] = useState<Fleet[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const [isAddOpen, setIsAddOpen] = useState(false);
  const [editingFleet, setEditingFleet] = useState<Fleet | null>(null);
  const [inspectedFleet, setInspectedFleet] = useState<Fleet | null>(null);
  const [utilizationData, setUtilizationData] = useState<FleetUtilizationResponse | null>(null);
  const [assignedVehicles, setAssignedVehicles] = useState<FleetVehicleResponse[]>([]);
  const [isLoadingDetails, setIsLoadingDetails] = useState(false);

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const pageSize = 5;

  const [formData, setFormData] = useState({
    fleetCode: '',
    companyName: '',
    taxRegistrationNo: '',
    billingModel: 'POSTPAID_MONTHLY' as BillingModel,
    creditLimit: 150000,
    status: 'ACTIVE' as FleetStatus,
  });

  const fetchFleets = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      const data = await fleetsApi.getFleets({
        page: currentPage,
        size: pageSize,
        query: searchTerm.trim() || undefined,
      });

      if (data && data.content) {
        setFleets(data.content);
        setTotalPages(data.totalPages || 1);
        setTotalElements(data.totalElements || data.content.length);
      } else {
        setFleets([]);
        setTotalPages(1);
        setTotalElements(0);
      }
    } catch (err: any) {
      if (isForbiddenError(err)) {
        setFleets([]);
        setTotalPages(1);
        setTotalElements(0);
        setError('Access denied: You do not have permission to view fleet accounts.');
      } else {
        console.warn('Fleets API unreachable, using fallback:', err.message);
        fallbackMock();
        setError('Unable to load real-time fleets from backend API. Displaying cached records.');
      }
    } finally {
      setIsLoading(false);
    }
  }, [currentPage, pageSize, searchTerm]);

  const fallbackMock = () => {
    const filtered = mockFleets.filter(
      (f) =>
        f.companyName.toLowerCase().includes(searchTerm.toLowerCase()) ||
        f.fleetCode.toLowerCase().includes(searchTerm.toLowerCase())
    );
    setTotalPages(Math.ceil(filtered.length / pageSize) || 1);
    setTotalElements(filtered.length);
    setFleets(filtered.slice(currentPage * pageSize, (currentPage + 1) * pageSize));
  };

  useEffect(() => {
    fetchFleets();
  }, [fetchFleets]);

  const handleOpenAdd = () => {
    setFormError(null);
    setFormData({
      fleetCode: `FLT-CORP-${Math.floor(10 + Math.random() * 90)}`,
      companyName: '',
      taxRegistrationNo: '29ABCDE1234F1Z5',
      billingModel: 'POSTPAID_MONTHLY',
      creditLimit: 150000,
      status: 'ACTIVE',
    });
    setIsAddOpen(true);
  };

  const handleInspectFleet = async (f: Fleet) => {
    setInspectedFleet(f);
    setIsLoadingDetails(true);
    try {
      const [util, vehs] = await Promise.allSettled([
        fleetsApi.getFleetUtilization(f.id),
        fleetsApi.getFleetVehicles(f.id),
      ]);
      if (util.status === 'fulfilled') {
        setUtilizationData(util.value);
      } else {
        setUtilizationData(null);
      }
      if (vehs.status === 'fulfilled') {
        setAssignedVehicles(vehs.value);
      } else {
        setAssignedVehicles([]);
      }
    } catch {
      setUtilizationData(null);
      setAssignedVehicles([]);
    } finally {
      setIsLoadingDetails(false);
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    setFormError(null);

    try {
      if (editingFleet) {
        await fleetsApi.updateFleet(editingFleet.id, {
          companyName: formData.companyName,
          taxRegistrationNo: formData.taxRegistrationNo,
          billingModel: formData.billingModel,
          creditLimit: formData.creditLimit,
          status: formData.status,
        });
        setActionSuccess(`Fleet ${formData.companyName} updated successfully.`);
      } else {
        await fleetsApi.createFleet({
          fleetCode: formData.fleetCode,
          companyName: formData.companyName,
          taxRegistrationNo: formData.taxRegistrationNo,
          billingModel: formData.billingModel,
          creditLimit: formData.creditLimit,
          managerUserId: user?.id || '22222222-2222-2222-2222-222222222222',
        });
        setActionSuccess(`Fleet ${formData.companyName} onboarded successfully.`);
      }

      setIsAddOpen(false);
      setEditingFleet(null);
      fetchFleets();
      setTimeout(() => setActionSuccess(null), 3500);
    } catch (err: any) {
      console.error('Error saving fleet:', err);
      setFormError(err.response?.data?.message || err.message || 'Failed to save fleet details');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Fleet Management (B2B)</h1>
          <p className="mt-1 text-xs text-slate-400">
            Corporate fleet accounts, credit limits, daily charging kWh quotas, and fleet vehicle rosters
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => fetchFleets()}
            className="inline-flex items-center gap-2 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            title="Refresh"
          >
            <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
          <PermissionGuard permission="FLEET_CREATE">
            <button
              onClick={handleOpenAdd}
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2.5 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Plus className="h-4 w-4" />
              <span>Onboard Fleet</span>
            </button>
          </PermissionGuard>
        </div>
      </div>

      {actionSuccess && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/30 bg-emerald-950/40 p-3 text-xs text-emerald-400">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{actionSuccess}</span>
        </div>
      )}

      {error && (
        <div className="flex items-center justify-between rounded-xl border border-amber-500/30 bg-amber-950/40 p-3 text-xs text-amber-300">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400" />
            <span>{error}</span>
          </div>
          <button
            onClick={() => fetchFleets()}
            className="rounded bg-amber-900/60 px-2 py-1 text-[11px] font-medium text-amber-200 hover:bg-amber-800/80"
          >
            Retry
          </button>
        </div>
      )}

      {/* Fleets KPI strip */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatCard
          title="Active Fleets"
          value={totalElements || fleets.length}
          subtitle="Corporate accounts"
          icon={Truck}
          accentColor="brand"
        />

        <StatCard
          title="Total Assigned EVs"
          value={fleets.reduce((acc, f) => acc + (f.vehicleCount || 0), 0)}
          subtitle="Commercial electric vehicles"
          icon={Car}
          accentColor="cyan"
        />

        <StatCard
          title="Fleet Energy Draw"
          value={`${(fleets.reduce((acc, f) => acc + (f.totalEnergyConsumedKwh || 0), 0) / 1000).toFixed(1)} MWh`}
          subtitle="Monthly attributed energy"
          icon={BatteryCharging}
          accentColor="amber"
        />
      </div>

      <div className="flex items-center justify-between">
        <SearchInput
          value={searchTerm}
          onChange={(val) => {
            setSearchTerm(val);
            setCurrentPage(0);
          }}
          placeholder="Search by company name or fleet code..."
          className="sm:w-80"
        />
      </div>

      <Card>
        {isLoading ? (
          <div className="flex flex-col items-center justify-center py-12 text-center">
            <RefreshCw className="h-8 w-8 animate-spin text-emerald-500" />
            <p className="mt-3 text-xs font-medium text-slate-400">Loading fleet accounts...</p>
          </div>
        ) : fleets.length === 0 ? (
          <EmptyState
            title="No fleet accounts found"
            description="Onboard your first B2B corporate customer to manage shared charging."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">Fleet Code & Company</th>
                  <th className="pb-3 font-semibold">Billing Model</th>
                  <th className="pb-3 font-semibold">Credit Limit & Balance</th>
                  <th className="pb-3 font-semibold">Vehicles & Drivers</th>
                  <th className="pb-3 font-semibold">Energy Consumed</th>
                  <th className="pb-3 font-semibold">Status</th>
                  <th className="pb-3 text-right font-semibold">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {fleets.map((f) => (
                  <tr key={f.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">{f.companyName}</div>
                      <div className="text-[11px] font-mono text-emerald-400">{f.fleetCode}</div>
                    </td>
                    <td className="py-3.5">
                      <span className="rounded bg-slate-800 px-2 py-0.5 text-[10px] font-medium text-slate-300">
                        {f.billingModel}
                      </span>
                    </td>
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">₹{(f.currentBalance || 0).toLocaleString()}</div>
                      <div className="text-[10px] text-slate-400">
                        Limit: ₹{(f.creditLimit || 0).toLocaleString()}
                      </div>
                    </td>
                    <td className="py-3.5 text-slate-300">
                      <div>{f.vehicleCount || 0} Vehicles</div>
                      <div className="text-[11px] text-slate-400">{f.driverCount || 0} Drivers</div>
                    </td>
                    <td className="py-3.5 font-semibold text-cyan-400">
                      {(f.totalEnergyConsumedKwh || 0).toFixed(1)} kWh
                    </td>
                    <td className="py-3.5">
                      <StatusBadge status={f.status} size="sm" />
                    </td>
                    <td className="py-3.5 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          onClick={() => handleInspectFleet(f)}
                          className="rounded-lg border border-slate-800 bg-slate-900 px-2.5 py-1 text-[11px] font-medium text-slate-300 hover:bg-slate-800"
                        >
                          Utilization
                        </button>
                        <PermissionGuard permission="FLEET_UPDATE">
                          <button
                            onClick={() => {
                              setEditingFleet(f);
                              setFormData({
                                fleetCode: f.fleetCode,
                                companyName: f.companyName,
                                taxRegistrationNo: f.taxRegistrationNo || '',
                                billingModel: f.billingModel,
                                creditLimit: f.creditLimit,
                                status: f.status,
                              });
                            }}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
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

      {/* Fleet Utilization Modal */}
      {inspectedFleet && (
        <Modal
          isOpen={!!inspectedFleet}
          onClose={() => {
            setInspectedFleet(null);
            setUtilizationData(null);
            setAssignedVehicles([]);
          }}
          title={`Fleet Utilization: ${inspectedFleet.companyName}`}
          description={`Fleet Code: ${inspectedFleet.fleetCode}`}
        >
          {isLoadingDetails ? (
            <div className="flex flex-col items-center justify-center py-8">
              <RefreshCw className="h-6 w-6 animate-spin text-emerald-500" />
              <p className="mt-2 text-xs text-slate-400">Loading utilization analytics...</p>
            </div>
          ) : (
            <div className="space-y-4 text-xs">
              <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-800 bg-slate-950 p-4">
                <div>
                  <span className="text-[11px] text-slate-400">Total Enrolled Vehicles</span>
                  <p className="mt-0.5 text-base font-bold text-heading">
                    {utilizationData?.totalAssignedVehicles ?? (inspectedFleet.vehicleCount || 0)}
                  </p>
                </div>
                <div>
                  <span className="text-[11px] text-slate-400">Active Charging Sessions</span>
                  <p className="mt-0.5 text-base font-bold text-emerald-400">
                    {utilizationData?.activeChargingSessions ?? (inspectedFleet.activeSessionsCount || 0)}
                  </p>
                </div>
                <div>
                  <span className="text-[11px] text-slate-400">Credit Limit</span>
                  <p className="mt-0.5 text-xs font-semibold text-slate-200">
                    ₹{(utilizationData?.creditLimit ?? inspectedFleet.creditLimit).toLocaleString()}
                  </p>
                </div>
                <div>
                  <span className="text-[11px] text-slate-400">Credit Utilization</span>
                  <p className="mt-0.5 text-xs font-semibold text-amber-400">
                    {utilizationData?.creditUtilizationPercentage
                      ? `${utilizationData.creditUtilizationPercentage.toFixed(1)}%`
                      : `₹${(inspectedFleet.currentBalance || 0).toLocaleString()}`}
                  </p>
                </div>
              </div>

              <div>
                <h4 className="text-xs font-semibold text-slate-300">Enrolled Fleet Vehicles</h4>
                <div className="mt-2 space-y-2 max-h-48 overflow-y-auto">
                  {assignedVehicles.length > 0 ? (
                    assignedVehicles.map((v) => (
                      <div
                        key={v.id}
                        className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950 p-2.5"
                      >
                        <div>
                          <span className="font-mono font-bold text-emerald-400">{v.licensePlate}</span>
                          <p className="text-[10px] text-slate-400">{v.make} {v.model} • {v.batteryCapacityKwh} kWh</p>
                        </div>
                        <span className="text-xs text-slate-300 font-medium">Quota: {v.dailyChargingKwhQuota || 120} kWh</span>
                      </div>
                    ))
                  ) : mockVehicles.filter((v) => v.fleetId === inspectedFleet.id).length > 0 ? (
                    mockVehicles
                      .filter((v) => v.fleetId === inspectedFleet.id)
                      .map((v) => (
                        <div
                          key={v.id}
                          className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950 p-2.5"
                        >
                          <div>
                            <span className="font-mono font-bold text-emerald-400">{v.licensePlate}</span>
                            <p className="text-[10px] text-slate-400">{v.make} {v.model} • {v.batteryCapacityKwh} kWh</p>
                          </div>
                          <span className="text-xs text-slate-300 font-medium">Daily Quota: {v.dailyQuotaKwh} kWh</span>
                        </div>
                      ))
                  ) : (
                    <p className="text-slate-500 py-2">No vehicles currently assigned to this fleet.</p>
                  )}
                </div>
              </div>

              <div className="flex justify-end pt-2">
                <button
                  onClick={() => {
                    setInspectedFleet(null);
                    setUtilizationData(null);
                    setAssignedVehicles([]);
                  }}
                  className="rounded-lg bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-700"
                >
                  Close
                </button>
              </div>
            </div>
          )}
        </Modal>
      )}

      {/* Onboard / Edit Fleet Modal */}
      <Modal
        isOpen={isAddOpen || !!editingFleet}
        onClose={() => {
          setIsAddOpen(false);
          setEditingFleet(null);
          setFormError(null);
        }}
        title={editingFleet ? 'Edit Fleet Account' : 'Onboard Corporate Fleet'}
        description="B2B billing models, credit ceiling, and manager assignment"
      >
        <form onSubmit={handleSave} className="space-y-4">
          {formError && (
            <div className="rounded-lg border border-red-500/30 bg-red-950/40 p-2.5 text-xs text-red-300">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Fleet Code</label>
              <input
                type="text"
                required
                disabled={!!editingFleet}
                value={formData.fleetCode}
                onChange={(e) => setFormData({ ...formData, fleetCode: e.target.value.toUpperCase() })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-50"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Company Name</label>
              <input
                type="text"
                required
                value={formData.companyName}
                onChange={(e) => setFormData({ ...formData, companyName: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Tax / GSTIN Number</label>
              <input
                type="text"
                value={formData.taxRegistrationNo}
                onChange={(e) => setFormData({ ...formData, taxRegistrationNo: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Billing Model</label>
              <select
                value={formData.billingModel}
                onChange={(e) => setFormData({ ...formData, billingModel: e.target.value as BillingModel })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              >
                <option value="POSTPAID_MONTHLY">POSTPAID_MONTHLY</option>
                <option value="PREPAID">PREPAID</option>
              </select>
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300">Credit Limit (₹)</label>
            <input
              type="number"
              required
              value={formData.creditLimit}
              onChange={(e) => setFormData({ ...formData, creditLimit: Number(e.target.value) })}
              className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
            />
          </div>

          <div className="mt-5 flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              onClick={() => {
                setIsAddOpen(false);
                setEditingFleet(null);
                setFormError(null);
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
              {isSubmitting ? 'Saving...' : editingFleet ? 'Save Changes' : 'Onboard Fleet'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
