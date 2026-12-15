import React, { useState, useEffect, useCallback } from 'react';
import {
  Car,
  Plus,
  Edit2,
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
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { isForbiddenError } from '../api/axiosClient';
import { vehiclesApi } from '../api/vehiclesApi';
import { fleetsApi } from '../api/fleetsApi';
import { mockVehicles, mockFleets } from '../data/sampleData';
import { Vehicle, Fleet } from '../types';

export const VehiclesPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [fleets, setFleets] = useState<Fleet[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [fleetFilter, setFleetFilter] = useState<string>('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const [isAddOpen, setIsAddOpen] = useState(false);
  const [editingVehicle, setEditingVehicle] = useState<Vehicle | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  const pageSize = 5;

  const [formData, setFormData] = useState({
    licensePlate: '',
    vin: '',
    make: 'Tata Motors',
    model: 'Ace EV Cargo',
    batteryCapacityKwh: 21.3,
    supportedConnectors: 'CCS2,TYPE_2',
    rfidTag: '',
    fleetId: '',
  });

  const fetchFleets = useCallback(async () => {
    if (!hasPermission('FLEET_VIEW')) {
      setFleets([]);
      return;
    }
    try {
      const data = await fleetsApi.getFleets({ page: 0, size: 50 });
      if (data && data.content && data.content.length > 0) {
        setFleets(data.content);
      } else {
        setFleets([]);
      }
    } catch {
      setFleets([]);
    }
  }, [hasPermission]);

  const fetchVehicles = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      const data = await vehiclesApi.getVehicles({
        page: currentPage,
        size: pageSize,
        query: searchTerm.trim() || undefined,
        fleetId: fleetFilter !== 'ALL' ? fleetFilter : undefined,
      });

      if (data && data.content) {
        setVehicles(data.content);
        setTotalPages(data.totalPages || 1);
        setTotalElements(data.totalElements || data.content.length);
      } else {
        setVehicles([]);
        setTotalPages(1);
        setTotalElements(0);
      }
    } catch (err: any) {
      if (isForbiddenError(err)) {
        setVehicles([]);
        setTotalPages(1);
        setTotalElements(0);
        setError('Access denied: You do not have permission to view these fleet vehicles.');
      } else {
        console.warn('Vehicles API unreachable, displaying fallback:', err.message);
        fallbackMock();
        setError('Unable to load real-time vehicles from backend API. Displaying cached records.');
      }
    } finally {
      setIsLoading(false);
    }
  }, [currentPage, pageSize, searchTerm, fleetFilter]);

  const fallbackMock = () => {
    const filtered = mockVehicles.filter((v) => {
      const matchesSearch =
        v.licensePlate.toLowerCase().includes(searchTerm.toLowerCase()) ||
        v.vin.toLowerCase().includes(searchTerm.toLowerCase()) ||
        v.make.toLowerCase().includes(searchTerm.toLowerCase()) ||
        v.model.toLowerCase().includes(searchTerm.toLowerCase());
      const matchesFleet = fleetFilter === 'ALL' || v.fleetId === fleetFilter;
      return matchesSearch && matchesFleet;
    });
    setTotalPages(Math.ceil(filtered.length / pageSize) || 1);
    setTotalElements(filtered.length);
    setVehicles(filtered.slice(currentPage * pageSize, (currentPage + 1) * pageSize));
  };

  useEffect(() => {
    fetchFleets();
  }, [fetchFleets]);

  useEffect(() => {
    fetchVehicles();
  }, [fetchVehicles]);

  const handleOpenAdd = () => {
    setFormError(null);
    setFormData({
      licensePlate: `KA01EV${Math.floor(1000 + Math.random() * 9000)}`,
      vin: `MAT${Date.now()}`,
      make: 'Tata Motors',
      model: 'Ace EV Cargo',
      batteryCapacityKwh: 21.3,
      supportedConnectors: 'CCS2,TYPE_2',
      rfidTag: `RFID-TAG-${Math.floor(100 + Math.random() * 900)}`,
      fleetId: fleets[0]?.id || '',
    });
    setIsAddOpen(true);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    setFormError(null);

    try {
      if (editingVehicle) {
        await vehiclesApi.updateVehicle(editingVehicle.id, {
          licensePlate: formData.licensePlate,
          make: formData.make,
          model: formData.model,
          batteryCapacityKwh: formData.batteryCapacityKwh,
          supportedConnectors: formData.supportedConnectors,
          rfidTag: formData.rfidTag || undefined,
        });
        setActionSuccess(`Vehicle ${formData.licensePlate} updated successfully.`);
      } else {
        await vehiclesApi.createVehicle({
          licensePlate: formData.licensePlate,
          vin: formData.vin,
          make: formData.make,
          model: formData.model,
          batteryCapacityKwh: formData.batteryCapacityKwh,
          supportedConnectors: formData.supportedConnectors,
          rfidTag: formData.rfidTag || undefined,
          fleetId: formData.fleetId ? formData.fleetId : undefined,
        });
        setActionSuccess(`Vehicle ${formData.licensePlate} registered successfully.`);
      }

      setIsAddOpen(false);
      setEditingVehicle(null);
      fetchVehicles();
      setTimeout(() => setActionSuccess(null), 3500);
    } catch (err: any) {
      console.error('Error saving vehicle:', err);
      setFormError(err.response?.data?.message || err.message || 'Failed to save vehicle details');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Vehicles Directory</h1>
          <p className="mt-1 text-xs text-slate-400">
            Registered EV fleet vehicles, battery capacities, and RFID tag pairing
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => fetchVehicles()}
            className="inline-flex items-center gap-2 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            title="Refresh"
          >
            <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
          <PermissionGuard permission="VEHICLE_CREATE">
            <button
              onClick={handleOpenAdd}
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2.5 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Plus className="h-4 w-4" />
              <span>Register Vehicle</span>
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
            onClick={() => fetchVehicles()}
            className="rounded bg-amber-900/60 px-2 py-1 text-[11px] font-medium text-amber-200 hover:bg-amber-800/80"
          >
            Retry
          </button>
        </div>
      )}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <SearchInput
          value={searchTerm}
          onChange={(val) => {
            setSearchTerm(val);
            setCurrentPage(0);
          }}
          placeholder="Search by license plate, VIN, make, model..."
          className="sm:w-80"
        />

        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400">Fleet:</span>
          <select
            value={fleetFilter}
            onChange={(e) => {
              setFleetFilter(e.target.value);
              setCurrentPage(0);
            }}
            className="rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
          >
            <option value="ALL">All Fleets</option>
            {fleets.map((f) => (
              <option key={f.id} value={f.id}>
                {f.companyName}
              </option>
            ))}
          </select>
        </div>
      </div>

      <Card>
        {isLoading ? (
          <div className="flex flex-col items-center justify-center py-12 text-center">
            <RefreshCw className="h-8 w-8 animate-spin text-emerald-500" />
            <p className="mt-3 text-xs font-medium text-slate-400">Loading registered vehicles...</p>
          </div>
        ) : vehicles.length === 0 ? (
          <EmptyState
            title="No vehicles found"
            description="Adjust your search criteria or register a new fleet EV."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">License Plate / VIN</th>
                  <th className="pb-3 font-semibold">Make & Model</th>
                  <th className="pb-3 font-semibold">Battery Capacity</th>
                  <th className="pb-3 font-semibold">Connectors</th>
                  <th className="pb-3 font-semibold">Assigned Fleet</th>
                  <th className="pb-3 font-semibold">RFID Tag</th>
                  <th className="pb-3 font-semibold">Status</th>
                  <th className="pb-3 text-right font-semibold">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {vehicles.map((v) => (
                  <tr key={v.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5">
                      <div className="font-mono font-bold text-emerald-400">{v.licensePlate}</div>
                      <div className="text-[10px] text-slate-400 font-mono">VIN: {v.vin}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="font-medium text-heading">{v.make}</div>
                      <div className="text-[11px] text-slate-400">{v.model}</div>
                    </td>
                    <td className="py-3.5 font-semibold text-heading">
                      {v.batteryCapacityKwh} kWh
                    </td>
                    <td className="py-3.5">
                      <div className="flex flex-wrap gap-1">
                        {v.supportedConnectors?.split(',').map((c) => (
                          <span key={c} className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-mono text-cyan-400">
                            {c}
                          </span>
                        ))}
                      </div>
                    </td>
                    <td className="py-3.5 max-w-[140px] truncate text-slate-300">
                      {v.fleetName || 'Unassigned'}
                    </td>
                    <td className="py-3.5 font-mono text-[11px] text-slate-400">
                      {v.rfidTag || 'None'}
                    </td>
                    <td className="py-3.5">
                      <StatusBadge status={v.status} size="sm" />
                    </td>
                    <td className="py-3.5 text-right">
                      <PermissionGuard permission="VEHICLE_UPDATE">
                        <button
                          onClick={() => {
                            setEditingVehicle(v);
                            setFormData({
                              licensePlate: v.licensePlate,
                              vin: v.vin,
                              make: v.make,
                              model: v.model,
                              batteryCapacityKwh: v.batteryCapacityKwh,
                              supportedConnectors: v.supportedConnectors,
                              rfidTag: v.rfidTag || '',
                              fleetId: v.fleetId || (fleets[0]?.id || ''),
                            });
                          }}
                          className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
                          title="Edit Vehicle"
                        >
                          <Edit2 className="h-4 w-4" />
                        </button>
                      </PermissionGuard>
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

      {/* Add / Edit Vehicle Modal */}
      <Modal
        isOpen={isAddOpen || !!editingVehicle}
        onClose={() => {
          setIsAddOpen(false);
          setEditingVehicle(null);
          setFormError(null);
        }}
        title={editingVehicle ? 'Edit Vehicle Details' : 'Register New Vehicle'}
        description="VIN validation and charging connector compatibility profile"
      >
        <form onSubmit={handleSave} className="space-y-4">
          {formError && (
            <div className="rounded-lg border border-red-500/30 bg-red-950/40 p-2.5 text-xs text-red-300">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">License Plate</label>
              <input
                type="text"
                required
                value={formData.licensePlate}
                onChange={(e) => setFormData({ ...formData, licensePlate: e.target.value.toUpperCase() })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
                placeholder="KA01EV1234"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">VIN (17 chars)</label>
              <input
                type="text"
                required
                disabled={!!editingVehicle}
                value={formData.vin}
                onChange={(e) => setFormData({ ...formData, vin: e.target.value.toUpperCase() })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-50"
                placeholder="MAT..."
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Make</label>
              <input
                type="text"
                required
                value={formData.make}
                onChange={(e) => setFormData({ ...formData, make: e.target.value })}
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

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Battery Capacity (kWh)</label>
              <input
                type="number"
                step="0.1"
                required
                value={formData.batteryCapacityKwh}
                onChange={(e) => setFormData({ ...formData, batteryCapacityKwh: Number(e.target.value) })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Supported Connectors</label>
              <input
                type="text"
                required
                value={formData.supportedConnectors}
                onChange={(e) => setFormData({ ...formData, supportedConnectors: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
                placeholder="CCS2,TYPE_2"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Assigned Fleet</label>
              <select
                value={formData.fleetId}
                onChange={(e) => setFormData({ ...formData, fleetId: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              >
                <option value="">No Fleet Assigned</option>
                {fleets.map((f) => (
                  <option key={f.id} value={f.id}>
                    {f.companyName}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">RFID Card Tag</label>
              <input
                type="text"
                value={formData.rfidTag}
                onChange={(e) => setFormData({ ...formData, rfidTag: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
                placeholder="RFID-TAG-..."
              />
            </div>
          </div>

          <div className="mt-5 flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              onClick={() => {
                setIsAddOpen(false);
                setEditingVehicle(null);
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
              {isSubmitting ? 'Saving...' : editingVehicle ? 'Save Changes' : 'Register Vehicle'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
