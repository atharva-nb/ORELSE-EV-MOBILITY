import React, { useState } from 'react';
import {
  Settings,
  Server,
  Shield,
  Bell,
  Cpu,
  Save,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { ThemeSelector } from '../components/common/ThemeSelector';
import { PermissionGuard } from '../components/auth/PermissionGuard';

export const SettingsPage: React.FC = () => {
  const [cmsEndpoint, setCmsEndpoint] = useState('https://cms.orelse-charging.internal/v1');
  const [financeEndpoint, setFinanceEndpoint] = useState('https://finance.orelse.internal/api/v2');
  const [mockMode, setMockMode] = useState(true);
  const [heartbeatInterval, setHeartbeatInterval] = useState(60);
  const [isSaved, setIsSaved] = useState(false);

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    setIsSaved(true);
    setTimeout(() => setIsSaved(false), 2500);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Platform Settings</h1>
          <p className="mt-1 text-xs text-slate-400">
            External CMS adapter parameters, Southbound finance webhook triggers, and system operational thresholds
          </p>
        </div>
      </div>

      <Card title="Appearance" subtitle="Choose the interface theme. Saved on this device.">
        <ThemeSelector variant="full" />
      </Card>

      <form onSubmit={handleSave} className="space-y-6">
        {/* Integrations Card */}
        <Card title="External System Adapters">
          <div className="space-y-4 text-xs">
            <div>
              <label className="block text-xs font-medium text-slate-300">Existing CMS Gateway URL</label>
              <input
                type="url"
                required
                value={cmsEndpoint}
                onChange={(e) => setCmsEndpoint(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 font-mono"
              />
              <p className="mt-1 text-[11px] text-slate-400">
                Northbound dispatches RemoteStart, RemoteStop, and UnlockConnector RPCs to this endpoint.
              </p>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Southbound Finance Platform API</label>
              <input
                type="url"
                required
                value={financeEndpoint}
                onChange={(e) => setFinanceEndpoint(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 font-mono"
              />
              <p className="mt-1 text-[11px] text-slate-400">
                Target endpoint for outbox invoice creation and settlement reconciliation callbacks.
              </p>
            </div>

            <div className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950/60 p-4">
              <div>
                <span className="text-xs font-semibold text-heading">Use Clearly Marked Mock Adapters</span>
                <p className="mt-0.5 text-[11px] text-slate-400">
                  Enable mock simulation mode while external CMS and Finance API documentation is finalized.
                </p>
              </div>

              <label className="relative inline-flex cursor-pointer items-center">
                <input
                  type="checkbox"
                  checked={mockMode}
                  onChange={(e) => setMockMode(e.target.checked)}
                  className="peer sr-only"
                />
                <div className="h-6 w-11 rounded-full bg-slate-800 peer-checked:bg-primary-hover after:absolute after:left-[2px] after:top-[2px] after:h-5 after:w-5 after:rounded-full after:bg-white after:transition-all after:content-[''] peer-checked:after:translate-x-full" />
              </label>
            </div>
          </div>
        </Card>

        {/* Telemetry Polling Parameters */}
        <Card title="Telemetry & Heartbeat Parameters">
          <div className="grid grid-cols-2 gap-4 text-xs">
            <div>
              <label className="block text-xs font-medium text-slate-300">Heartbeat Timeout Window (Seconds)</label>
              <input
                type="number"
                value={heartbeatInterval}
                onChange={(e) => setHeartbeatInterval(Number(e.target.value))}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
              <p className="mt-1 text-[11px] text-slate-400">
                Chargers with no heartbeat beyond this window are flagged as OFFLINE automatically.
              </p>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Idle Grace Period (Minutes)</label>
              <input
                type="number"
                defaultValue={15}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
              <p className="mt-1 text-[11px] text-slate-400">
                Grace period after charge completion before idle fee per minute is billed.
              </p>
            </div>
          </div>
        </Card>

        <div className="flex items-center justify-between">
          {isSaved ? (
            <span className="text-xs font-semibold text-emerald-400">✓ Settings saved successfully</span>
          ) : (
            <div />
          )}

          <PermissionGuard anyRoles={['SUPER_ADMIN', 'ORGANIZATION_ADMIN']}>
            <button
              type="submit"
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-5 py-2.5 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Save className="h-4 w-4" />
              <span>Save Configuration</span>
            </button>
          </PermissionGuard>
        </div>
      </form>
    </div>
  );
};
