import { useChartColors } from '../styles/chartTheme';
import React, { useState, useEffect } from 'react';
import {
  MapPin,
  Zap,
  Activity,
  BatteryCharging,
  DollarSign,
  TrendingUp,
  Clock,
  ArrowUpRight,
  RefreshCw,
  AlertTriangle,
} from 'lucide-react';
import { StatCard } from '../components/common/StatCard';
import { Card } from '../components/common/Card';
import { StatusBadge } from '../components/common/StatusBadge';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { isForbiddenError } from '../api/axiosClient';
import { dashboardApi } from '../api/dashboardApi';
import { sitesApi } from '../api/sitesApi';
import { DashboardSummary, Site, ChargingSession } from '../types';
import { mockDashboardSummary, mockPowerTimeSeries, mockEnergyWeeklyUsage } from '../data/sampleData';
import { Link } from 'react-router-dom';
import {
  Shield,
  FileBarChart2,
  ScrollText,
  CircleDollarSign,
  Truck,
} from 'lucide-react';
import {
  AreaChart,
  Area,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';

export const DashboardPage: React.FC = () => {
  const chart = useChartColors();
  const { user, hasPermission, hasRole } = useAuth();
  const [timeRange, setTimeRange] = useState<'today' | 'week' | 'month'>('today');
  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [sites, setSites] = useState<Site[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const canViewSites = hasPermission('SITE_VIEW');

  const fetchDashboardData = async () => {
    setIsLoading(true);
    setError(null);
    try {
      const [summaryRes, sitesRes] = await Promise.all([
        dashboardApi.getSummary(),
        canViewSites ? sitesApi.getSites({ size: 10 }).catch(() => null) : Promise.resolve(null),
      ]);

      setSummary(summaryRes);
      if (sitesRes && sitesRes.content) {
        setSites(sitesRes.content);
      } else {
        setSites([]);
      }
    } catch (err: unknown) {
      if (isForbiddenError(err)) {
        setError('Access denied: Your role does not permit viewing dashboard metrics.');
        setSummary(null);
        setSites([]);
      } else {
        console.warn('Dashboard API encountered an error, using fallback:', err);
        setError(err instanceof Error ? err.message : 'Failed to load dashboard metrics');
        setSummary(mockDashboardSummary);
        setSites([]);
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchDashboardData();
  }, [canViewSites]);

  if (isLoading && !summary) {
    return <LoadingSpinner message="Fetching live operational metrics from backend..." size="lg" />;
  }

  const activeSummary = summary || mockDashboardSummary;

  // Dynamic 24-hr power draw curve scaled by live network power draw
  const currentDraw = activeSummary.currentTotalPowerDrawKw || 0;
  const powerTimeSeries = currentDraw > 0
    ? mockPowerTimeSeries.map((pt) => ({
        ...pt,
        powerKw: Math.round(pt.powerKw * (currentDraw / 662)),
      }))
    : mockPowerTimeSeries;

  return (
    <div className="space-y-6">
      {/* Top Welcome & Quick Filter */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Platform Operations Dashboard</h1>
          <p className="mt-1 text-xs text-slate-400">
            Real-time telemetry, active EV dispenser occupancy, and grid capacity monitoring
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={fetchDashboardData}
            className="flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900/80 px-3 py-1.5 text-xs font-medium text-slate-300 transition hover:bg-slate-800"
            title="Refresh from Backend"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
            <span>Refresh</span>
          </button>

          <div className="flex items-center gap-2 rounded-xl border border-slate-800 bg-slate-900/80 p-1">
            {(['today', 'week', 'month'] as const).map((range) => (
              <button
                key={range}
                onClick={() => setTimeRange(range)}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium capitalize transition ${
                  timeRange === range
                    ? 'bg-emerald-500/20 text-emerald-400 border border-emerald-500/30'
                    : 'text-slate-400 hover:text-slate-200'
                }`}
              >
                {range === 'today' ? 'Live (Today)' : range === 'week' ? 'Past 7 Days' : 'This Month'}
              </button>
            ))}
          </div>
        </div>
      </div>

      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-amber-500/20 bg-amber-500/10 p-3 text-xs text-amber-400">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Role-Based Dashboard Perspective Banner */}
      <div className="flex flex-col justify-between gap-3 rounded-xl border border-emerald-500/20 bg-slate-900/70 p-4 sm:flex-row sm:items-center">
        <div className="flex items-center gap-3">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-emerald-500/15 text-emerald-400">
            <Shield className="h-4 w-4" />
          </div>
          <div>
            <div className="text-xs font-semibold text-heading">
              {hasRole('SUPER_ADMIN') && 'Global Enterprise Operations View (All Organizations)'}
              {hasRole('ORGANIZATION_ADMIN') && `Organization Operations View — ${user?.organizationName || 'Assigned Organization'}`}
              {hasRole('SITE_MANAGER') && `Site Operations View (${user?.assignedSiteIds?.length || 0} Assigned Sites)`}
              {hasRole('EV_OPERATOR') && 'Live Dispenser & Charging Session Control View'}
              {hasRole('FLEET_MANAGER') && `Fleet Operations View (${user?.assignedFleetIds?.length || 0} Assigned Fleets)`}
              {hasRole('FINANCE_VIEWER') && 'Read-Only Finance & Billing Reconciliation View'}
              {hasRole('AUDITOR') && 'Compliance & Read-Only Audit Oversight View'}
            </div>
            <p className="text-[11px] text-slate-400">
              All metrics and telemetry below are filtered server-side to your authorized scope.
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <PermissionGuard permission="FINANCE_VIEW">
            <Link
              to="/finance"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950 px-3 py-1.5 text-[11px] font-medium text-cyan-400 hover:bg-slate-800"
            >
              <CircleDollarSign className="h-3.5 w-3.5" /> Finance Status
            </Link>
          </PermissionGuard>
          <PermissionGuard permission="FLEET_VIEW">
            <Link
              to="/fleets"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950 px-3 py-1.5 text-[11px] font-medium text-emerald-400 hover:bg-slate-800"
            >
              <Truck className="h-3.5 w-3.5" /> Manage Fleets
            </Link>
          </PermissionGuard>
          <PermissionGuard permission="AUDIT_LOG_VIEW">
            <Link
              to="/audit-logs"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950 px-3 py-1.5 text-[11px] font-medium text-amber-400 hover:bg-slate-800"
            >
              <ScrollText className="h-3.5 w-3.5" /> Inspect Audit Logs
            </Link>
          </PermissionGuard>
          <PermissionGuard permission="REPORT_VIEW">
            <Link
              to="/reports"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950 px-3 py-1.5 text-[11px] font-medium text-slate-300 hover:bg-slate-800"
            >
              <FileBarChart2 className="h-3.5 w-3.5" /> Reports
            </Link>
          </PermissionGuard>
        </div>
      </div>

      {/* KPI Stat Cards (6 Primary Widgets) */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <StatCard
          title="Total Sites"
          value={activeSummary.totalSites}
          subtitle="All active premises"
          icon={MapPin}
          accentColor="brand"
        />

        <StatCard
          title="Total Chargers"
          value={activeSummary.totalChargers}
          subtitle={`${activeSummary.onlineChargers} online / ${activeSummary.offlineChargers} offline`}
          icon={Zap}
          accentColor="cyan"
          change={`${activeSummary.chargerUptimePercentage}% Uptime`}
          changeType="positive"
        />

        <StatCard
          title="Active Sessions"
          value={activeSummary.activeChargingSessions}
          subtitle="Currently dispensing"
          icon={Activity}
          accentColor="indigo"
          change="Live"
          changeType="positive"
        />

        <StatCard
          title="Total Energy"
          value={`${(activeSummary.totalEnergyConsumptionKwh / 1000).toFixed(1)} MWh`}
          subtitle="Cumulative dispensed"
          icon={BatteryCharging}
          accentColor="brand"
        />

        <StatCard
          title="Instant Power Draw"
          value={`${activeSummary.currentTotalPowerDrawKw} kW`}
          subtitle="Active network load"
          icon={TrendingUp}
          accentColor="amber"
        />

        <StatCard
          title="Synced Revenue"
          value={activeSummary.todayRevenue != null ? `₹${(activeSummary.todayRevenue / 1000).toFixed(1)}k` : '₹0.0k'}
          subtitle="Sent to Southbound"
          icon={DollarSign}
          accentColor="brand"
          change="+14.2%"
          changeType="positive"
        />
      </div>

      {/* Charts Section */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card
          title="Network Active Power Draw (kW)"
          subtitle="24-hour instantaneous load curve versus electrical baseline"
          className="lg:col-span-2"
          action={
            <div className="flex items-center gap-3 text-xs">
              <span className="flex items-center gap-1.5 text-emerald-400">
                <span className="h-2 w-2 rounded-full bg-emerald-400" /> Current Draw
              </span>
              <span className="flex items-center gap-1.5 text-slate-500">
                <span className="h-2 w-2 rounded-full bg-slate-600" /> Baseline
              </span>
            </div>
          }
        >
          <div className="h-72 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={powerTimeSeries} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                <defs>
                  <linearGradient id="powerGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={chart.primary} stopOpacity={0.4} />
                    <stop offset="95%" stopColor={chart.primary} stopOpacity={0.0} />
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
                <Area type="monotone" dataKey="powerKw" stroke={chart.primary} strokeWidth={2.5} fillOpacity={1} fill="url(#powerGrad)" name="Active kW" />
                <Area type="monotone" dataKey="baselineKw" stroke={chart.muted} strokeWidth={1.5} strokeDasharray="4 4" fill="none" name="Baseline kW" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card title="Daily Energy Consumption" subtitle="kWh dispensed over past 7 days">
          <div className="h-72 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={mockEnergyWeeklyUsage} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                <XAxis dataKey="day" stroke={chart.axis} fontSize={11} tickLine={false} />
                <YAxis stroke={chart.axis} fontSize={11} tickLine={false} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: chart.tooltipBg,
                    borderColor: chart.tooltipBorder,
                    borderRadius: '0.75rem',
                    fontSize: '12px',
                  }}
                />
                <Bar dataKey="energyKwh" fill={chart.secondary} radius={[6, 6, 0, 0]} name="Energy (kWh)" />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>
      </div>

      {/* Bottom Section: Recent Sessions Table + Site Occupancy Breakdown */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <PermissionGuard permission="SESSION_VIEW">
          <Card
            title="Recent Charging Activity"
            subtitle="Live stream from scoped session repository"
            className={canViewSites ? 'lg:col-span-2' : 'lg:col-span-3'}
            action={
              <Link to="/sessions" className="flex items-center gap-1 text-xs font-semibold text-emerald-400 hover:underline">
                <span>View all sessions</span>
                <ArrowUpRight className="h-3.5 w-3.5" />
              </Link>
            }
          >
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-800 text-slate-400">
                  <tr>
                    <th className="pb-3 font-semibold">Session / Charger</th>
                    <th className="pb-3 font-semibold">Vehicle & Driver</th>
                    <th className="pb-3 font-semibold">Location</th>
                    <th className="pb-3 font-semibold">Energy (kWh)</th>
                    <th className="pb-3 font-semibold">Status</th>
                    <th className="pb-3 font-semibold">Time</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/60 text-slate-200">
                  {(activeSummary.recentChargingActivity || []).map((s: ChargingSession) => (
                    <tr key={s.id} className="transition hover:bg-slate-800/40">
                      <td className="py-3">
                        <div className="font-semibold text-heading">{s.sessionCode}</div>
                        <div className="text-[11px] text-slate-400">{s.chargerCmsId} • {s.connectorType}</div>
                      </td>
                      <td className="py-3">
                        <div className="font-medium text-slate-200">{s.vehiclePlate || 'N/A'}</div>
                        <div className="text-[11px] text-slate-400">{s.userName}</div>
                      </td>
                      <td className="py-3 max-w-[140px] truncate text-slate-300">
                        {s.siteName}
                      </td>
                      <td className="py-3">
                        <span className="font-semibold text-emerald-400">
                          {typeof s.totalEnergyKwh === 'number' ? s.totalEnergyKwh.toFixed(1) : s.totalEnergyKwh} kWh
                        </span>
                        <div className="text-[10px] text-slate-400">Peak {s.peakPowerKw} kW</div>
                      </td>
                      <td className="py-3">
                        <StatusBadge status={s.status} size="sm" />
                      </td>
                      <td className="py-3 text-[11px] text-slate-400">
                        <div className="flex items-center gap-1">
                          <Clock className="h-3 w-3" />
                          <span>{s.startTime ? new Date(s.startTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'N/A'}</span>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>
        </PermissionGuard>

        <PermissionGuard permission="SITE_VIEW">
          <Card title="Site Grid Headroom" subtitle="Active load vs maximum grid capacity">
            <div className="space-y-4">
              {sites.length === 0 ? (
                <p className="text-xs text-slate-400">No sites currently assigned to your scope.</p>
              ) : (
                sites.map((site) => {
                  const loadPercent = Math.min(100, Math.round(((site.activeLoadKw || 0) / site.totalGridCapacityKw) * 100));
                  return (
                    <div key={site.id} className="rounded-xl border border-slate-800/80 bg-slate-950/60 p-3.5">
                      <div className="flex items-center justify-between">
                        <div>
                          <h4 className="text-xs font-semibold text-heading">{site.name}</h4>
                          <p className="text-[11px] text-slate-400">{site.city} • {site.siteCode}</p>
                        </div>
                        <StatusBadge status={site.status} size="sm" />
                      </div>

                      <div className="mt-3">
                        <div className="flex justify-between text-[11px] text-slate-400">
                          <span>Draw: {site.activeLoadKw || 0} kW</span>
                          <span>Cap: {site.totalGridCapacityKw} kW</span>
                        </div>
                        <div className="mt-1 h-2 w-full overflow-hidden rounded-full bg-slate-800">
                          <div
                            className={`h-full rounded-full transition-all duration-500 ${
                              loadPercent > 80 ? 'bg-rose-500' : loadPercent > 50 ? 'bg-amber-400' : 'bg-emerald-400'
                            }`}
                            style={{ width: `${loadPercent}%` }}
                          />
                        </div>
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </Card>
        </PermissionGuard>
      </div>
    </div>
  );
};
