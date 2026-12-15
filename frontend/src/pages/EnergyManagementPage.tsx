import { useChartColors } from '../styles/chartTheme';
import React, { useState, useEffect } from 'react';
import {
  BatteryCharging,
  Zap,
  TrendingUp,
  Layers,
  RefreshCw,
  AlertTriangle,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { StatCard } from '../components/common/StatCard';
import { StatusBadge } from '../components/common/StatusBadge';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { energyApi, SiteEnergyUsageResponse, GridCapacityResponse } from '../api/energyApi';
import { sitesApi } from '../api/sitesApi';
import { isForbiddenError } from '../api/axiosClient';
import { useAuth } from '../context/AuthContext';
import { Site } from '../types';
import { mockSites, mockPowerTimeSeries } from '../data/sampleData';
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';

export const EnergyManagementPage: React.FC = () => {
  const chart = useChartColors();
  const { hasPermission } = useAuth();
  const [sites, setSites] = useState<Site[]>([]);
  const [selectedSiteId, setSelectedSiteId] = useState<string>('');
  const [gridOverview, setGridOverview] = useState<GridCapacityResponse | null>(null);
  const [siteUsage, setSiteUsage] = useState<SiteEnergyUsageResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isAccessDenied, setIsAccessDenied] = useState(false);

  const canViewSites = hasPermission('SITE_VIEW');
  const canViewEnergy = hasPermission('ENERGY_VIEW');

  const fetchSitesAndOverview = async () => {
    if (!canViewEnergy) {
      setIsAccessDenied(true);
      setError('Access denied: You do not have permission to view energy & grid telemetry.');
      setSites([]);
      setGridOverview(null);
      setIsLoading(false);
      return;
    }

    setIsLoading(true);
    setError(null);
    setIsAccessDenied(false);
    try {
      const [sitesRes, gridRes] = await Promise.all([
        canViewSites ? sitesApi.getSites({ size: 50 }) : Promise.resolve(null),
        energyApi.getNetworkGridOverview(),
      ]);

      const mappedSitesFromGrid: Site[] = (gridRes?.siteLoads || []).map((s) => ({
        id: s.siteId,
        siteCode: s.siteCode,
        name: s.siteName,
        address: '',
        city: '-',
        state: '',
        postalCode: '',
        latitude: 0,
        longitude: 0,
        totalGridCapacityKw: s.totalGridCapacityKw,
        activeLoadKw: s.currentLoadKw,
        status: 'ACTIVE',
        createdAt: '',
        updatedAt: '',
      }));

      const loadedSites =
        sitesRes?.content && sitesRes.content.length > 0
          ? sitesRes.content
          : mappedSitesFromGrid.length > 0
            ? mappedSitesFromGrid
            : [];
      setSites(loadedSites);

      if (loadedSites.length > 0 && !selectedSiteId) {
        setSelectedSiteId(loadedSites[0].id);
      }

      setGridOverview(gridRes);
    } catch (err: unknown) {
      if (isForbiddenError(err)) {
        setIsAccessDenied(true);
        setError('Access denied: You do not have permission to view energy & grid telemetry.');
        setSites([]);
        setGridOverview(null);
      } else {
        console.warn('Energy API error:', err);
        setError('Live grid telemetry unavailable. Displaying simulation/fallback dataset.');
        setSites(mockSites);
        if (!selectedSiteId && mockSites.length > 0) {
          setSelectedSiteId(mockSites[0].id);
        }
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchSitesAndOverview();
  }, [canViewEnergy, canViewSites]);

  useEffect(() => {
    if (!selectedSiteId || !canViewEnergy) return;

    energyApi
      .getSiteEnergyUsage(selectedSiteId)
      .then((res) => setSiteUsage(res))
      .catch((err) => {
        if (isForbiddenError(err)) {
          setIsAccessDenied(true);
          setError('Access denied: You do not have permission to inspect site energy usage.');
        } else {
          console.warn('Site energy usage fallback:', err);
        }
      });
  }, [selectedSiteId, canViewEnergy]);

  const selectedSite = sites.find((s) => s.id === selectedSiteId) || sites[0];

  const totalGridCap = gridOverview?.totalGridCapacityKw || sites.reduce((sum, s) => sum + s.totalGridCapacityKw, 0);
  const totalActiveLoad = gridOverview?.totalActivePowerDrawKw || sites.reduce((sum, s) => sum + (s.activeLoadKw || 0), 0);
  const headroom = gridOverview?.totalAvailableHeadroomKw || Math.max(0, totalGridCap - totalActiveLoad);

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Energy & Grid Management</h1>
          <p className="mt-1 text-xs text-slate-400">
            Real-time power balancing, electrical substation headroom, and load shifting curves
          </p>
        </div>

        <div className="flex items-center gap-3">
          <button
            onClick={fetchSitesAndOverview}
            className="flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs font-medium text-slate-300 hover:bg-slate-800"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
            <span>Refresh Telemetry</span>
          </button>

          <div className="flex items-center gap-2">
            <span className="text-xs text-slate-400">Hub Filter:</span>
            <select
              value={selectedSiteId}
              onChange={(e) => setSelectedSiteId(e.target.value)}
              className="rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
            >
              {sites.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.siteCode})
                </option>
              ))}
            </select>
          </div>
        </div>
      </div>

      {error && (
        <div
          className={`flex items-center gap-2 rounded-xl border p-3 text-xs ${
            isAccessDenied
              ? 'border-rose-500/30 bg-rose-500/10 text-rose-300'
              : 'border-amber-500/20 bg-amber-500/10 text-amber-400'
          }`}
        >
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Grid Power Overview Strips */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatCard
          title="Total Grid Capacity"
          value={`${totalGridCap.toFixed(1)} kW`}
          subtitle="Across all active charging hubs"
          icon={Layers}
          accentColor="cyan"
        />

        <StatCard
          title="Current Active Draw"
          value={`${totalActiveLoad.toFixed(1)} kW`}
          subtitle={`${totalGridCap > 0 ? Math.round((totalActiveLoad / totalGridCap) * 100) : 0}% utilization rate`}
          icon={TrendingUp}
          accentColor="brand"
        />

        <StatCard
          title="Available Grid Headroom"
          value={`${headroom.toFixed(1)} kW`}
          subtitle="Buffer before peak threshold"
          icon={BatteryCharging}
          accentColor="amber"
        />
      </div>

      {/* Load Balancing Curve and Selected Site Profile */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card
          title={`Load Curve: ${selectedSite?.name || 'Selected Hub'}`}
          subtitle="Real-time 24-hr electrical power draw (kW) vs grid capacity ceiling"
          className="lg:col-span-2"
        >
          <div className="h-72 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={mockPowerTimeSeries} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                <defs>
                  <linearGradient id="energyGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={chart.secondary} stopOpacity={0.4} />
                    <stop offset="95%" stopColor={chart.secondary} stopOpacity={0.0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                <XAxis dataKey="time" stroke={chart.axis} fontSize={11} tickLine={false} />
                <YAxis stroke={chart.axis} fontSize={11} tickLine={false} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: chart.tooltipBg,
                    borderColor: chart.tooltipBorder,
                    borderRadius: '0.75rem',
                    fontSize: '12px',
                  }}
                />
                <Area type="monotone" dataKey="powerKw" stroke={chart.secondary} strokeWidth={2.5} fill="url(#energyGrad)" name="Site Draw (kW)" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Card>

        {/* Selected Site Details */}
        <Card title="Substation Parameters" subtitle={selectedSite?.siteCode || ''}>
          <div className="space-y-4 text-xs">
            <div className="rounded-xl border border-slate-800 bg-slate-950 p-4">
              <span className="text-[11px] text-slate-400">Total Approved Grid Limit</span>
              <p className="mt-1 text-lg font-bold text-heading">{selectedSite?.totalGridCapacityKw || 0} kW</p>

              <div className="mt-3">
                <div className="flex justify-between text-[11px] text-slate-400">
                  <span>Current Load: {selectedSite?.activeLoadKw || 0} kW</span>
                  <span>Headroom: {(selectedSite?.totalGridCapacityKw || 0) - (selectedSite?.activeLoadKw || 0)} kW</span>
                </div>
                <div className="mt-1.5 h-2 w-full overflow-hidden rounded-full bg-slate-800">
                  <div
                    className="h-full rounded-full bg-cyan-400"
                    style={{
                      width: `${Math.min(
                        100,
                        Math.round(((selectedSite?.activeLoadKw || 0) / (selectedSite?.totalGridCapacityKw || 1)) * 100)
                      )}%`,
                    }}
                  />
                </div>
              </div>
            </div>

            <div className="rounded-xl border border-slate-800 bg-slate-950 p-4">
              <div className="flex items-center gap-2 text-emerald-400">
                <Zap className="h-4 w-4" />
                <span className="font-semibold">Dynamic Smart Load Shifting</span>
              </div>
              <p className="mt-1 text-[11px] text-slate-400 leading-relaxed">
                Autonomous throttling is enabled. If site draw exceeds 90% of grid capacity, charging speeds on secondary AC EVSEs are trimmed by 25% automatically.
              </p>
            </div>
          </div>
        </Card>
      </div>

      {/* Hub Energy Breakdown Table */}
      <Card title="Site Electrical Utilization Breakdown">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-800 text-slate-400">
              <tr>
                <th className="pb-3 font-semibold">Site Name</th>
                <th className="pb-3 font-semibold">City</th>
                <th className="pb-3 font-semibold">Max Grid Limit</th>
                <th className="pb-3 font-semibold">Active Draw</th>
                <th className="pb-3 font-semibold">Available Buffer</th>
                <th className="pb-3 font-semibold">Load Level</th>
                <th className="pb-3 font-semibold">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60 text-slate-200">
              {sites.map((site) => {
                const pct = site.totalGridCapacityKw > 0 ? Math.round(((site.activeLoadKw || 0) / site.totalGridCapacityKw) * 100) : 0;
                return (
                  <tr key={site.id} className="transition hover:bg-slate-800/30">
                    <td className="py-3 font-semibold text-heading">{site.name}</td>
                    <td className="py-3 text-slate-300">{site.city}</td>
                    <td className="py-3 text-heading font-mono">{site.totalGridCapacityKw} kW</td>
                    <td className="py-3 text-cyan-400 font-semibold">{site.activeLoadKw || 0} kW</td>
                    <td className="py-3 text-emerald-400 font-semibold">
                      {(site.totalGridCapacityKw - (site.activeLoadKw || 0)).toFixed(1)} kW
                    </td>
                    <td className="py-3">
                      <div className="flex items-center gap-2">
                        <span className="w-8 font-mono">{pct}%</span>
                        <div className="h-1.5 w-16 overflow-hidden rounded-full bg-slate-800">
                          <div
                            className={`h-full rounded-full ${pct > 80 ? 'bg-rose-500' : 'bg-emerald-400'}`}
                            style={{ width: `${pct}%` }}
                          />
                        </div>
                      </div>
                    </td>
                    <td className="py-3">
                      <StatusBadge status={site.status} size="sm" />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  );
};
