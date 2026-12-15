import React, { useState, useEffect } from 'react';
import {
  Plus,
  Edit2,
  Trash2,
  Navigation,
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
import { isForbiddenError } from '../api/axiosClient';
import { sitesApi, CreateSiteRequest } from '../api/sitesApi';
import { mockSites } from '../data/sampleData';
import { Site, SiteStatus } from '../types';

export const SitesPage: React.FC = () => {
  const [sites, setSites] = useState<Site[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const pageSize = 5;

  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  // Modals state
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [editingSite, setEditingSite] = useState<Site | null>(null);
  const [deletingSite, setDeletingSite] = useState<Site | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Form State
  const [formData, setFormData] = useState<CreateSiteRequest>({
    siteCode: '',
    name: '',
    address: '',
    city: '',
    state: '',
    postalCode: '',
    latitude: 12.9716,
    longitude: 77.5946,
    totalGridCapacityKw: 500,
    status: 'ACTIVE',
  });

  const fetchSites = async () => {
    setIsLoading(true);
    setError(null);
    try {
      const response = await sitesApi.getSites({
        query: searchTerm || undefined,
        status: statusFilter !== 'ALL' ? statusFilter : undefined,
        page: currentPage,
        size: pageSize,
      });

      if (response && response.content) {
        setSites(response.content);
        setTotalPages(response.totalPages);
        setTotalElements(response.totalElements);
      } else {
        setSites(mockSites);
        setTotalPages(1);
        setTotalElements(mockSites.length);
      }
    } catch (err: unknown) {
      if (isForbiddenError(err)) {
        setError('Access denied: You do not have permission to view charging sites.');
        setSites([]);
        setTotalPages(1);
        setTotalElements(0);
      } else {
        console.warn('Backend sites query error, falling back to mock dataset:', err);
        const filtered = mockSites.filter((s) => {
          const matchesSearch =
            s.name.toLowerCase().includes(searchTerm.toLowerCase()) ||
            s.siteCode.toLowerCase().includes(searchTerm.toLowerCase());
          const matchesStatus = statusFilter === 'ALL' || s.status === statusFilter;
          return matchesSearch && matchesStatus;
        });
        setSites(filtered);
        setTotalPages(Math.ceil(filtered.length / pageSize) || 1);
        setTotalElements(filtered.length);
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchSites();
  }, [searchTerm, statusFilter, currentPage]);

  const handleOpenCreate = () => {
    setError(null);
    setFormData({
      siteCode: `SITE-IN-${Math.floor(100 + Math.random() * 900)}`,
      name: '',
      address: '',
      city: '',
      state: '',
      postalCode: '',
      latitude: 12.9716,
      longitude: 77.5946,
      totalGridCapacityKw: 500,
      status: 'ACTIVE',
    });
    setIsCreateOpen(true);
  };

  const handleOpenEdit = (site: Site) => {
    setError(null);
    setEditingSite(site);
    setFormData({
      siteCode: site.siteCode,
      name: site.name,
      address: site.address,
      city: site.city,
      state: site.state,
      postalCode: site.postalCode,
      latitude: site.latitude,
      longitude: site.longitude,
      totalGridCapacityKw: site.totalGridCapacityKw,
      status: site.status,
    });
  };

  const handleSaveSite = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    setError(null);
    try {
      if (editingSite) {
        await sitesApi.updateSite(editingSite.id, formData);
        setSuccessMessage('Charging site updated successfully.');
      } else {
        await sitesApi.createSite(formData);
        setSuccessMessage('Charging site registered successfully.');
      }
      setIsCreateOpen(false);
      setEditingSite(null);
      fetchSites();
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error saving site.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleDecommission = async () => {
    if (!deletingSite) return;
    setIsSubmitting(true);
    try {
      await sitesApi.deleteSite(deletingSite.id);
      setSuccessMessage('Charging site decommissioned successfully.');
      setDeletingSite(null);
      fetchSites();
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error decommissioning site.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Sites Management</h1>
          <p className="mt-1 text-xs text-slate-400">
            Geographical premises, electrical grid headroom, and charging station hubs
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={fetchSites}
            className="flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
            <span>Refresh</span>
          </button>

          <PermissionGuard permission="SITE_CREATE">
            <button
              onClick={handleOpenCreate}
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Plus className="h-4 w-4" />
              <span>Add New Site</span>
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

      {/* Filters & Search Row */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <SearchInput
          value={searchTerm}
          onChange={(val) => {
            setSearchTerm(val);
            setCurrentPage(0);
          }}
          placeholder="Search by site name or code..."
          className="sm:w-80"
        />

        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400">Status:</span>
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setCurrentPage(0);
            }}
            className="rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="MAINTENANCE">Maintenance</option>
            <option value="INACTIVE">Inactive</option>
            <option value="DECOMMISSIONED">Decommissioned</option>
          </select>
        </div>
      </div>

      {/* Data Table */}
      <Card>
        {isLoading && sites.length === 0 ? (
          <LoadingSpinner message="Querying sites from backend..." />
        ) : sites.length === 0 ? (
          <EmptyState
            title="No charging sites found"
            description="Adjust your search criteria or register a new premises."
            action={
              <PermissionGuard permission="SITE_CREATE">
                <button
                  onClick={handleOpenCreate}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-primary px-3 py-1.5 text-xs font-semibold text-white hover:bg-primary-hover"
                >
                  <Plus className="h-4 w-4" /> Add Site
                </button>
              </PermissionGuard>
            }
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">Site Info</th>
                  <th className="pb-3 font-semibold">City & State</th>
                  <th className="pb-3 font-semibold">Grid Capacity</th>
                  <th className="pb-3 font-semibold">Coordinates</th>
                  <th className="pb-3 font-semibold">Status</th>
                  <th className="pb-3 text-right font-semibold">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {sites.map((site) => (
                  <tr key={site.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">{site.name}</div>
                      <div className="flex items-center gap-2 text-[11px] text-slate-400">
                        <span className="font-mono text-emerald-400">{site.siteCode}</span>
                        <span>•</span>
                        <span className="truncate max-w-[200px]">{site.address}</span>
                      </div>
                    </td>
                    <td className="py-3.5">
                      <div className="text-slate-200">{site.city}</div>
                      <div className="text-[11px] text-slate-400">{site.state} - {site.postalCode}</div>
                    </td>
                    <td className="py-3.5">
                      <div className="font-semibold text-heading">{site.totalGridCapacityKw} kW</div>
                      <div className="text-[11px] text-slate-400">
                        Active load: <span className="text-cyan-400">{site.activeLoadKw || 0} kW</span>
                      </div>
                    </td>
                    <td className="py-3.5">
                      <div className="flex items-center gap-1 text-[11px] text-slate-400">
                        <Navigation className="h-3 w-3" />
                        <span>{site.latitude.toFixed(4)}, {site.longitude.toFixed(4)}</span>
                      </div>
                    </td>
                    <td className="py-3.5">
                      <StatusBadge status={site.status} />
                    </td>
                    <td className="py-3.5 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <PermissionGuard permission="SITE_UPDATE">
                          <button
                            onClick={() => handleOpenEdit(site)}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
                            title="Edit Site Details"
                          >
                            <Edit2 className="h-4 w-4" />
                          </button>
                        </PermissionGuard>
                        <PermissionGuard permission="SITE_DELETE">
                          <button
                            onClick={() => setDeletingSite(site)}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/10 hover:text-rose-400"
                            title="Decommission Site"
                          >
                            <Trash2 className="h-4 w-4" />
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

      {/* Create / Edit Modal Form */}
      <Modal
        isOpen={isCreateOpen || !!editingSite}
        onClose={() => {
          setIsCreateOpen(false);
          setEditingSite(null);
          setError(null);
        }}
        title={editingSite ? 'Edit Charging Site' : 'Register New Charging Site'}
        description="Physical location configuration and maximum grid capacity assignment"
      >
        <form onSubmit={handleSaveSite} className="space-y-4">
          {error && (
            <div className="rounded-lg border border-red-500/30 bg-red-950/40 p-2.5 text-xs text-red-300">
              {error}
            </div>
          )}
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Site Code</label>
              <input
                type="text"
                required
                disabled={!!editingSite}
                value={formData.siteCode}
                onChange={(e) => setFormData({ ...formData, siteCode: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-50"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Site Name</label>
              <input
                type="text"
                required
                value={formData.name}
                onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 focus:border-primary-hover focus:outline-none"
                placeholder="e.g. Electronic City Campus"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300">Street Address</label>
            <input
              type="text"
              required
              value={formData.address}
              onChange={(e) => setFormData({ ...formData, address: e.target.value })}
              className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 focus:border-primary-hover focus:outline-none"
              placeholder="Plot No., Phase, Area"
            />
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">City</label>
              <input
                type="text"
                required
                value={formData.city}
                onChange={(e) => setFormData({ ...formData, city: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">State</label>
              <input
                type="text"
                required
                value={formData.state}
                onChange={(e) => setFormData({ ...formData, state: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Postal Code</label>
              <input
                type="text"
                required
                value={formData.postalCode}
                onChange={(e) => setFormData({ ...formData, postalCode: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Grid Capacity (kW)</label>
              <input
                type="number"
                required
                value={formData.totalGridCapacityKw}
                onChange={(e) => setFormData({ ...formData, totalGridCapacityKw: Number(e.target.value) })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Latitude</label>
              <input
                type="number"
                step="any"
                required
                value={formData.latitude}
                onChange={(e) => setFormData({ ...formData, latitude: Number(e.target.value) })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-300">Longitude</label>
              <input
                type="number"
                step="any"
                required
                value={formData.longitude}
                onChange={(e) => setFormData({ ...formData, longitude: Number(e.target.value) })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300">Operational Status</label>
            <select
              value={formData.status}
              onChange={(e) => setFormData({ ...formData, status: e.target.value as SiteStatus })}
              className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
            >
              <option value="ACTIVE">ACTIVE</option>
              <option value="MAINTENANCE">MAINTENANCE</option>
              <option value="INACTIVE">INACTIVE</option>
            </select>
          </div>

          <div className="mt-5 flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              disabled={isSubmitting}
              onClick={() => {
                setIsCreateOpen(false);
                setEditingSite(null);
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
              {isSubmitting ? 'Saving...' : editingSite ? 'Save Changes' : 'Create Site'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Decommission Confirm Dialog */}
      <ConfirmDialog
        isOpen={!!deletingSite}
        onClose={() => setDeletingSite(null)}
        onConfirm={handleDecommission}
        title="Decommission Charging Site"
        message={`Are you sure you want to decommission site "${deletingSite?.name}" (${deletingSite?.siteCode})? Active charging sessions must be stopped first.`}
        confirmText="Decommission"
        isDestructive={true}
        isLoading={isSubmitting}
      />
    </div>
  );
};
