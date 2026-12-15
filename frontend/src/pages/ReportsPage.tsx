import React, { useState, useEffect, useCallback } from 'react';
import {
  FileBarChart2,
  Download,
  Calendar,
  Filter,
  TrendingUp,
  BatteryCharging,
  DollarSign,
  RefreshCw,
  AlertTriangle,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { isForbiddenError } from '../api/axiosClient';
import { reportsApi, ReportDataResponse } from '../api/reportsApi';
import { mockChargingSessions } from '../data/sampleData';

export const ReportsPage: React.FC = () => {
  const [reportType, setReportType] = useState<'ENERGY' | 'FLEET' | 'FINANCIAL'>('ENERGY');
  const [reportData, setReportData] = useState<ReportDataResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchReport = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      let data: ReportDataResponse;
      if (reportType === 'ENERGY') {
        data = await reportsApi.generateEnergyReport();
      } else if (reportType === 'FLEET') {
        data = await reportsApi.generateFleetReport();
      } else {
        data = await reportsApi.generateFinancialReport();
      }
      setReportData(data);
    } catch (err: any) {
      if (isForbiddenError(err)) {
        setReportData(null);
        setError('Access denied: You do not have permission to generate this report.');
        setIsLoading(false);
        return;
      }
      console.warn('Reports API failed, using calculated report:', err);
      // fallback calculated from sessions
      const totalEnergy = mockChargingSessions.reduce((acc, s) => acc + s.totalEnergyKwh, 0);
      const totalBilled = mockChargingSessions.reduce((acc, s) => acc + (s.costEstimate || 0), 0);
      setReportData({
        reportType: reportType,
        generatedAt: new Date().toISOString(),
        totalSessionsAnalyzed: mockChargingSessions.length,
        totalEnergyDispensedKwh: totalEnergy,
        totalRevenueGenerated: totalBilled,
        averageEnergyPerSessionKwh: mockChargingSessions.length > 0 ? totalEnergy / mockChargingSessions.length : 0,
        records: mockChargingSessions.map((s) => ({
          sessionCode: s.sessionCode,
          siteName: s.siteName,
          vehiclePlate: s.vehiclePlate || 'N/A',
          fleetName: s.fleetName || 'Private User',
          energyKwh: s.totalEnergyKwh,
          peakPowerKw: s.peakPowerKw,
          amount: s.costEstimate || 0,
          date: s.createdAt,
        })),
      });
      setError('Live backend report generator temporarily offline. Displaying local aggregated records.');
    } finally {
      setIsLoading(false);
    }
  }, [reportType]);

  useEffect(() => {
    fetchReport();
  }, [fetchReport]);

  const handleExportCSV = () => {
    if (!reportData || !reportData.records || reportData.records.length === 0) {
      alert('No audit records to export.');
      return;
    }
    const headers = Object.keys(reportData.records[0]).join(',');
    const rows = reportData.records.map((r) => Object.values(r).join(',')).join('\n');
    const csvContent = `data:text/csv;charset=utf-8,${headers}\n${rows}`;
    const encodedUri = encodeURI(csvContent);
    const link = document.createElement('a');
    link.setAttribute('href', encodedUri);
    link.setAttribute('download', `orelse_${reportType.toLowerCase()}_report_${Date.now()}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  const totalSessions = reportData?.totalSessionsAnalyzed ?? mockChargingSessions.length;
  const netEnergy = reportData?.totalEnergyDispensedKwh ?? mockChargingSessions.reduce((acc, s) => acc + s.totalEnergyKwh, 0);
  const netRevenue = reportData?.totalRevenueGenerated ?? mockChargingSessions.reduce((acc, s) => acc + (s.costEstimate || 0), 0);

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Reports & Audits</h1>
          <p className="mt-1 text-xs text-slate-400">
            Exportable operational energy audits, fleet utilization metrics, and financial summaries
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => fetchReport()}
            className="inline-flex items-center gap-2 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            title="Refresh Report"
          >
            <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
          <PermissionGuard permission="REPORT_EXPORT">
            <button
              onClick={handleExportCSV}
              className="inline-flex items-center gap-2 rounded-xl bg-slate-800 px-4 py-2.5 text-xs font-semibold text-slate-100 border border-slate-700 transition hover:bg-slate-700"
            >
              <Download className="h-4 w-4" />
              <span>Export CSV Report</span>
            </button>
          </PermissionGuard>
        </div>
      </div>

      {error && (
        <div className="flex items-center justify-between rounded-xl border border-amber-500/30 bg-amber-950/40 p-3 text-xs text-amber-300">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400" />
            <span>{error}</span>
          </div>
          <button
            onClick={() => fetchReport()}
            className="rounded bg-amber-900/60 px-2 py-1 text-[11px] font-medium text-amber-200 hover:bg-amber-800/80"
          >
            Retry
          </button>
        </div>
      )}

      {/* Report Selector Tabs */}
      <div className="flex border-b border-slate-800 gap-6 text-sm font-medium">
        <button
          onClick={() => setReportType('ENERGY')}
          className={`pb-3 transition ${
            reportType === 'ENERGY'
              ? 'border-b-2 border-emerald-400 text-emerald-400'
              : 'text-slate-400 hover:text-slate-200'
          }`}
        >
          Energy Consumption Audit
        </button>
        <button
          onClick={() => setReportType('FLEET')}
          className={`pb-3 transition ${
            reportType === 'FLEET'
              ? 'border-b-2 border-emerald-400 text-emerald-400'
              : 'text-slate-400 hover:text-slate-200'
          }`}
        >
          Fleet Vehicle Utilization
        </button>
        <button
          onClick={() => setReportType('FINANCIAL')}
          className={`pb-3 transition ${
            reportType === 'FINANCIAL'
              ? 'border-b-2 border-emerald-400 text-emerald-400'
              : 'text-slate-400 hover:text-slate-200'
          }`}
        >
          Financial Reconciliation Audit
        </button>
      </div>

      {/* Summary KPI Strip */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-4">
          <span className="text-[11px] text-slate-400 font-semibold uppercase">Total Sessions Analyzed</span>
          <p className="mt-1 text-2xl font-bold text-heading">{totalSessions}</p>
        </div>

        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-4">
          <span className="text-[11px] text-slate-400 font-semibold uppercase">Net Energy Delivered</span>
          <p className="mt-1 text-2xl font-bold text-emerald-400">{netEnergy.toFixed(1)} kWh</p>
        </div>

        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-4">
          <span className="text-[11px] text-slate-400 font-semibold uppercase">Estimated Revenue</span>
          <p className="mt-1 text-2xl font-bold text-cyan-400">₹{netRevenue.toFixed(2)}</p>
        </div>
      </div>

      {/* Audit Log Table */}
      <Card title={`Generated ${reportType} Audit Records`} subtitle={reportData?.generatedAt ? `Generated at ${new Date(reportData.generatedAt).toLocaleString()}` : undefined}>
        {isLoading ? (
          <div className="flex flex-col items-center justify-center py-12 text-center">
            <RefreshCw className="h-8 w-8 animate-spin text-emerald-500" />
            <p className="mt-3 text-xs font-medium text-slate-400">Generating report analytics...</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-800 text-slate-400">
                <tr>
                  <th className="pb-3 font-semibold">Session Reference</th>
                  <th className="pb-3 font-semibold">Hub Location</th>
                  <th className="pb-3 font-semibold">Vehicle / Fleet</th>
                  <th className="pb-3 font-semibold">Energy (kWh)</th>
                  <th className="pb-3 font-semibold">Peak Power</th>
                  <th className="pb-3 font-semibold">Estimated Amount</th>
                  <th className="pb-3 font-semibold">Recorded Date</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {(reportData?.records && reportData.records.length > 0 ? reportData.records : mockChargingSessions).map((s: any, idx: number) => (
                  <tr key={s.id || s.sessionCode || idx} className="transition hover:bg-slate-800/30">
                    <td className="py-3.5 font-semibold text-heading">{s.sessionCode}</td>
                    <td className="py-3.5 text-slate-300">{s.siteName || 'Downtown Hub'}</td>
                    <td className="py-3.5">
                      <div className="text-heading font-medium">{s.vehiclePlate || 'N/A'}</div>
                      <div className="text-[10px] text-slate-400">{s.fleetName || 'Private User'}</div>
                    </td>
                    <td className="py-3.5 font-semibold text-emerald-400">
                      {s.totalEnergyKwh ?? s.energyKwh ?? 0} kWh
                    </td>
                    <td className="py-3.5 text-heading">{s.peakPowerKw || 50} kW</td>
                    <td className="py-3.5 font-bold text-cyan-400">
                      ₹{s.costEstimate ?? s.amount ?? 0}
                    </td>
                    <td className="py-3.5 text-[11px] text-slate-400">
                      {s.createdAt || s.date ? new Date(s.createdAt || s.date).toLocaleDateString() : 'N/A'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
};
