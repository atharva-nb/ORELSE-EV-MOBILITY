import React, { useCallback, useEffect, useState } from 'react';
import { ArrowLeft, Gauge, Plus, RefreshCw, Upload } from 'lucide-react';
import { Card } from '../components/common/Card';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { Modal } from '../components/common/Modal';
import { Pagination } from '../components/common/Pagination';
import { SearchInput } from '../components/common/SearchInput';
import { StatusBadge } from '../components/common/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { sitesApi } from '../api/sitesApi';
import {
  ConfigCode,
  Consumption,
  ConnectionInput,
  ConnectionStatus,
  Discom,
  DiscomRegion,
  ElectricityConnection,
  MeterReading,
  UtilityMeter,
  discomApi,
  electricityApi,
} from '../api/discomApi';
import {
  Alert,
  Field,
  ManualBadge,
  errorMessage,
  fmtDate,
  fmtDateTime,
  fmtNum,
  inputClass,
  primaryButton,
  rowClass,
  secondaryButton,
  tableClass,
  theadClass,
} from '../components/discom/DiscomUi';

const NEXT_STATUS: Record<ConnectionStatus, ConnectionStatus[]> = {
  APPLIED: ['ACTIVE', 'CLOSED'],
  ACTIVE: ['DISCONNECTED', 'CLOSED'],
  DISCONNECTED: ['ACTIVE', 'CLOSED'],
  CLOSED: [],
};

/** Grid electricity connections of the user's organization (or region, for DISCOM officers), with meters and readings. */
export const ElectricityConnectionsPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const canManage = hasPermission('ELEC_CONNECTION_MANAGE');
  const [items, setItems] = useState<ElectricityConnection[]>([]);
  const [discoms, setDiscoms] = useState<Discom[]>([]);
  const [discomFilter, setDiscomFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<ElectricityConnection | null>(null);
  const [creating, setCreating] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const size = 15;

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await electricityApi.list({
        discomId: discomFilter || undefined,
        status: statusFilter || undefined,
        query: query.trim() || undefined,
        page,
        size,
      });
      setItems(res.content || []);
      setTotalPages(res.totalPages || 1);
      setTotal(res.totalElements || 0);
    } catch (err) {
      setError(errorMessage(err, 'Failed to load electricity connections.'));
      setItems([]);
    } finally {
      setLoading(false);
    }
  }, [discomFilter, statusFilter, query, page]);

  useEffect(() => {
    load();
  }, [load]);
  useEffect(() => {
    discomApi.list().then(setDiscoms).catch(() => setDiscoms([]));
  }, []);

  if (selected) {
    return (
      <ConnectionDetail
        connection={selected}
        onBack={() => {
          setSelected(null);
          load();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">Electricity Connections</h1>
          <p className="mt-1 text-sm text-slate-400">Grid connections, sanctioned load, utility meters and recorded consumption.</p>
        </div>
        <div className="flex gap-2">
          <button className={secondaryButton} onClick={load} disabled={loading}>
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
          </button>
          {canManage && (
            <button className={primaryButton} onClick={() => setCreating(true)} disabled={discoms.length === 0}>
              <Plus className="h-4 w-4" /> Register connection
            </button>
          )}
        </div>
      </div>
      {toast && <Alert kind="success">{toast}</Alert>}

      <Card>
        <div className="mb-4 grid grid-cols-1 gap-3 sm:grid-cols-3">
          <SearchInput value={query} onChange={(v: string) => { setQuery(v); setPage(0); }} placeholder="Search consumer number…" />
          <select aria-label="DISCOM filter" className={`${inputClass} mt-0`} value={discomFilter} onChange={(e) => { setDiscomFilter(e.target.value); setPage(0); }}>
            <option value="">All DISCOMs</option>
            {discoms.map((d) => (
              <option key={d.id} value={d.id}>
                {d.code} — {d.name}
              </option>
            ))}
          </select>
          <select aria-label="Status filter" className={`${inputClass} mt-0`} value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}>
            <option value="">All statuses</option>
            {(['APPLIED', 'ACTIVE', 'DISCONNECTED', 'CLOSED'] as const).map((s) => (
              <option key={s}>{s}</option>
            ))}
          </select>
        </div>
        {loading ? (
          <div className="flex justify-center py-12">
            <LoadingSpinner />
          </div>
        ) : error ? (
          <div className="space-y-3">
            <Alert kind="error">{error}</Alert>
            <button className={secondaryButton} onClick={load}>
              Try again
            </button>
          </div>
        ) : items.length === 0 ? (
          <EmptyState
            icon={Gauge}
            title="No electricity connections"
            description={canManage ? 'Register a site’s grid connection to track its sanctioned load and meters.' : 'No connection is visible to your account.'}
          />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead className={theadClass}>
                  <tr>
                    <th className="pb-3 font-semibold">Consumer no.</th>
                    <th className="pb-3 font-semibold">DISCOM / region</th>
                    <th className="pb-3 font-semibold">Site</th>
                    <th className="pb-3 font-semibold">Category</th>
                    <th className="pb-3 font-semibold">Load</th>
                    <th className="pb-3 font-semibold">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((c) => (
                    <tr
                      key={c.id}
                      className={`${rowClass} cursor-pointer hover:bg-slate-800/40`}
                      tabIndex={0}
                      onClick={() => setSelected(c)}
                      onKeyDown={(e) => e.key === 'Enter' && setSelected(c)}
                    >
                      <td className="py-3 font-mono text-heading">{c.consumerNumber}</td>
                      <td className="py-3 text-slate-300">
                        {c.discomCode}
                        <div className="text-[11px] text-slate-500">{c.regionName || '—'}</div>
                      </td>
                      <td className="py-3 text-slate-300">{c.siteName || '—'}</td>
                      <td className="py-3 text-slate-300">{c.consumerCategoryCode}</td>
                      <td className="py-3 text-slate-300">
                        {c.sanctionedLoadKw != null ? `${fmtNum(c.sanctionedLoadKw)} kW` : ''}
                        {c.contractDemandKva != null ? ` ${fmtNum(c.contractDemandKva)} kVA` : ''}
                      </td>
                      <td className="py-3">
                        <StatusBadge status={c.status} size="sm" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="mt-4">
              <Pagination currentPage={page} totalPages={totalPages} totalElements={total} pageSize={size} onPageChange={setPage} />
            </div>
          </>
        )}
      </Card>
      {creating && (
        <CreateConnectionModal
          discoms={discoms}
          onClose={() => setCreating(false)}
          onCreated={() => {
            setCreating(false);
            setToast('Electricity connection registered.');
            setTimeout(() => setToast(null), 3500);
            load();
          }}
        />
      )}
    </div>
  );
};

const CreateConnectionModal: React.FC<{ discoms: Discom[]; onClose: () => void; onCreated: () => void }> = ({ discoms, onClose, onCreated }) => {
  const { hasPermission } = useAuth();
  const [form, setForm] = useState<ConnectionInput>({
    discomId: discoms[0]?.id || '',
    consumerNumber: '',
    connectionTypeCode: '',
    consumerCategoryCode: '',
    supplyVoltageKv: 0.415,
    phase: 3,
  });
  const [regions, setRegions] = useState<DiscomRegion[]>([]);
  const [codes, setCodes] = useState<ConfigCode[]>([]);
  const [sites, setSites] = useState<{ id: string; name: string }[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!form.discomId) return;
    Promise.all([discomApi.regions(form.discomId), discomApi.configCodes(form.discomId)])
      .then(([r, c]) => {
        setRegions(r.filter((x) => x.active));
        setCodes(c.filter((x) => x.active));
      })
      .catch((err) => setError(errorMessage(err, 'Could not load the DISCOM’s regions and codes.')));
  }, [form.discomId]);
  useEffect(() => {
    if (!hasPermission('SITE_VIEW')) return;
    sitesApi
      .getSites({ size: 200 } as never)
      .then((r) => setSites((r.content || []).map((s) => ({ id: s.id, name: s.name }))))
      .catch(() => setSites([]));
  }, [hasPermission]);

  const codesOf = (t: string) => codes.filter((c) => c.codeType === t);
  const save = async () => {
    setSaving(true);
    setError(null);
    try {
      await electricityApi.create({
        ...form,
        regionId: form.regionId || undefined,
        siteId: form.siteId || undefined,
        consumerNumber: form.consumerNumber.trim(),
      });
      onCreated();
    } catch (err) {
      setError(errorMessage(err, 'Could not register the connection.'));
    } finally {
      setSaving(false);
    }
  };
  const num = (v: string) => (v === '' ? undefined : Number(v));

  return (
    <Modal isOpen onClose={onClose} title="Register electricity connection" maxWidth="xl">
      <div className="space-y-3">
        {error && <Alert kind="error">{error}</Alert>}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="DISCOM">
            <select className={inputClass} value={form.discomId} onChange={(e) => setForm({ ...form, discomId: e.target.value, regionId: undefined, connectionTypeCode: '', consumerCategoryCode: '' })}>
              {discoms.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.code} — {d.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Region">
            <select className={inputClass} value={form.regionId || ''} onChange={(e) => setForm({ ...form, regionId: e.target.value })}>
              <option value="">— not set —</option>
              {regions.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.level}: {r.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Consumer / service number">
            <input className={inputClass} value={form.consumerNumber} onChange={(e) => setForm({ ...form, consumerNumber: e.target.value })} />
          </Field>
          <Field label="Site">
            <select className={inputClass} value={form.siteId || ''} onChange={(e) => setForm({ ...form, siteId: e.target.value })}>
              <option value="">— not linked —</option>
              {sites.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Connection type">
            <select className={inputClass} value={form.connectionTypeCode} onChange={(e) => setForm({ ...form, connectionTypeCode: e.target.value })}>
              <option value="">Select…</option>
              {codesOf('CONNECTION_TYPE').map((c) => (
                <option key={c.id} value={c.code}>
                  {c.code} — {c.label}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Consumer category">
            <select className={inputClass} value={form.consumerCategoryCode} onChange={(e) => setForm({ ...form, consumerCategoryCode: e.target.value })}>
              <option value="">Select…</option>
              {codesOf('CONSUMER_CATEGORY').map((c) => (
                <option key={c.id} value={c.code}>
                  {c.code} — {c.label}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Supply voltage (kV)">
            <input type="number" step="0.001" min="0" className={inputClass} value={form.supplyVoltageKv} onChange={(e) => setForm({ ...form, supplyVoltageKv: Number(e.target.value) })} />
          </Field>
          <Field label="Phase">
            <select className={inputClass} value={form.phase} onChange={(e) => setForm({ ...form, phase: Number(e.target.value) })}>
              <option value={1}>Single phase</option>
              <option value={3}>Three phase</option>
            </select>
          </Field>
          <Field label="Sanctioned load (kW)">
            <input type="number" step="0.001" min="0" className={inputClass} value={form.sanctionedLoadKw ?? ''} onChange={(e) => setForm({ ...form, sanctionedLoadKw: num(e.target.value) })} />
          </Field>
          <Field label="Contract demand (kVA)">
            <input type="number" step="0.001" min="0" className={inputClass} value={form.contractDemandKva ?? ''} onChange={(e) => setForm({ ...form, contractDemandKva: num(e.target.value) })} />
          </Field>
          <Field label="Applied on">
            <input type="date" className={inputClass} value={form.appliedOn || ''} onChange={(e) => setForm({ ...form, appliedOn: e.target.value || undefined })} />
          </Field>
        </div>
        {codes.length === 0 && form.discomId && (
          <Alert kind="info">This DISCOM has no active connection-type or category codes yet. A DISCOM administrator must add them first.</Alert>
        )}
        <div className="flex justify-end gap-2 pt-2">
          <button className={secondaryButton} onClick={onClose}>
            Cancel
          </button>
          <button
            className={primaryButton}
            onClick={save}
            disabled={saving || !form.consumerNumber || !form.connectionTypeCode || !form.consumerCategoryCode || (form.sanctionedLoadKw == null && form.contractDemandKva == null)}
          >
            {saving ? 'Saving…' : 'Register'}
          </button>
        </div>
      </div>
    </Modal>
  );
};

// ---------------------------------------------------------------- detail

const ConnectionDetail: React.FC<{ connection: ElectricityConnection; onBack: () => void }> = ({ connection, onBack }) => {
  const { hasPermission } = useAuth();
  const canManage = hasPermission('ELEC_CONNECTION_MANAGE');
  const canMeterManage = hasPermission('UTILITY_METER_MANAGE');
  const canMeterView = hasPermission('UTILITY_METER_VIEW');
  const [c, setC] = useState(connection);
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  const [energizedOn, setEnergizedOn] = useState(connection.energizedOn || '');
  const [meters, setMeters] = useState<UtilityMeter[] | null>(null);
  const [metersError, setMetersError] = useState<string | null>(null);
  const [meterForm, setMeterForm] = useState<{ meterNumber: string; meterTypeCode: string; multiplyingFactor: string } | null>(null);
  const [meterCodes, setMeterCodes] = useState<ConfigCode[]>([]);

  const loadMeters = useCallback(async () => {
    if (!canMeterView) return;
    setMetersError(null);
    try {
      setMeters(await electricityApi.meters(c.id));
    } catch (err) {
      setMetersError(errorMessage(err, 'Failed to load meters.'));
      setMeters([]);
    }
  }, [c.id, canMeterView]);
  useEffect(() => {
    loadMeters();
  }, [loadMeters]);
  useEffect(() => {
    if (canMeterManage) discomApi.configCodes(c.discomId, 'METER_TYPE').then((x) => setMeterCodes(x.filter((m) => m.active))).catch(() => setMeterCodes([]));
  }, [c.discomId, canMeterManage]);

  const changeStatus = async (status: ConnectionStatus) => {
    setMsg(null);
    try {
      const updated = await electricityApi.update(c.id, { status, energizedOn: status === 'ACTIVE' && energizedOn ? energizedOn : undefined });
      setC(updated);
      setMsg({ kind: 'success', text: `Connection is now ${status}.` });
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not change the status.') });
    }
  };
  const addMeter = async () => {
    if (!meterForm) return;
    setMsg(null);
    try {
      await electricityApi.addMeter(c.id, {
        meterNumber: meterForm.meterNumber.trim(),
        meterTypeCode: meterForm.meterTypeCode,
        multiplyingFactor: meterForm.multiplyingFactor ? Number(meterForm.multiplyingFactor) : undefined,
      });
      setMeterForm(null);
      setMsg({ kind: 'success', text: 'Meter registered.' });
      loadMeters();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not register the meter.') });
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <button className="mb-2 inline-flex items-center gap-1 text-xs text-slate-400 hover:text-slate-200" onClick={onBack}>
          <ArrowLeft className="h-3.5 w-3.5" /> All connections
        </button>
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="font-mono text-2xl font-bold tracking-tight text-heading">{c.consumerNumber}</h1>
          <StatusBadge status={c.status} />
          <ManualBadge />
        </div>
        <p className="mt-1 text-sm text-slate-400">
          {c.discomName} ({c.discomCode}) · {c.regionName || 'region not set'} · {c.siteName || 'no site linked'}
        </p>
      </div>
      {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Connection" className="lg:col-span-2">
          <dl className="grid grid-cols-2 gap-x-4 gap-y-3 text-xs sm:grid-cols-3">
            {[
              ['Connection type', c.connectionTypeCode],
              ['Consumer category', c.consumerCategoryCode],
              ['Supply voltage', `${fmtNum(c.supplyVoltageKv)} kV`],
              ['Phase', c.phase === 3 ? 'Three phase' : 'Single phase'],
              ['Sanctioned load', c.sanctionedLoadKw != null ? `${fmtNum(c.sanctionedLoadKw)} kW` : '—'],
              ['Contract demand', c.contractDemandKva != null ? `${fmtNum(c.contractDemandKva)} kVA` : '—'],
              ['Applied on', fmtDate(c.appliedOn)],
              ['Energized on', fmtDate(c.energizedOn)],
              ['Last updated', fmtDateTime(c.updatedAt)],
            ].map(([k, v]) => (
              <div key={k}>
                <dt className="text-slate-500">{k}</dt>
                <dd className="mt-0.5 text-heading">{v}</dd>
              </div>
            ))}
          </dl>
        </Card>
        {canManage && NEXT_STATUS[c.status].length > 0 && (
          <Card title="Status" subtitle="Record status changes confirmed by the DISCOM.">
            <div className="space-y-3">
              {NEXT_STATUS[c.status].includes('ACTIVE') && !c.energizedOn && (
                <Field label="Energized on (required to activate)">
                  <input type="date" className={inputClass} value={energizedOn} onChange={(e) => setEnergizedOn(e.target.value)} />
                </Field>
              )}
              <div className="flex flex-wrap gap-2">
                {NEXT_STATUS[c.status].map((s) => (
                  <button key={s} className={s === 'CLOSED' ? secondaryButton : primaryButton} onClick={() => changeStatus(s)} disabled={s === 'ACTIVE' && !c.energizedOn && !energizedOn}>
                    Mark {s}
                  </button>
                ))}
              </div>
            </div>
          </Card>
        )}
      </div>

      {canMeterView && (
        <Card
          title="Utility meters"
          action={
            canMeterManage && c.status !== 'CLOSED' && !meterForm ? (
              <button className={secondaryButton} onClick={() => setMeterForm({ meterNumber: '', meterTypeCode: '', multiplyingFactor: '1' })}>
                <Plus className="h-4 w-4" /> Add meter
              </button>
            ) : undefined
          }
        >
          {meterForm && (
            <div className="mb-4 grid grid-cols-1 gap-3 rounded-lg border border-slate-800 p-3 sm:grid-cols-4">
              <Field label="Meter number">
                <input className={inputClass} value={meterForm.meterNumber} onChange={(e) => setMeterForm({ ...meterForm, meterNumber: e.target.value })} />
              </Field>
              <Field label="Meter type">
                <select className={inputClass} value={meterForm.meterTypeCode} onChange={(e) => setMeterForm({ ...meterForm, meterTypeCode: e.target.value })}>
                  <option value="">Select…</option>
                  {meterCodes.map((m) => (
                    <option key={m.id} value={m.code}>
                      {m.code} — {m.label}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Multiplying factor">
                <input type="number" step="0.0001" min="0" className={inputClass} value={meterForm.multiplyingFactor} onChange={(e) => setMeterForm({ ...meterForm, multiplyingFactor: e.target.value })} />
              </Field>
              <div className="flex items-end gap-2">
                <button className={primaryButton} onClick={addMeter} disabled={!meterForm.meterNumber || !meterForm.meterTypeCode}>
                  Save
                </button>
                <button className={secondaryButton} onClick={() => setMeterForm(null)}>
                  Cancel
                </button>
              </div>
            </div>
          )}
          {meters === null ? (
            <div className="flex justify-center py-8">
              <LoadingSpinner />
            </div>
          ) : metersError ? (
            <Alert kind="error">{metersError}</Alert>
          ) : meters.length === 0 ? (
            <EmptyState icon={Gauge} title="No meters" description="Register the DISCOM meter installed on this connection." />
          ) : (
            <div className="space-y-4">
              {meters.map((m) => (
                <MeterPanel key={m.id} meter={m} canManage={canMeterManage && c.status !== 'CLOSED'} onChanged={loadMeters} />
              ))}
            </div>
          )}
        </Card>
      )}
      {canMeterView && <ConsumptionCard connectionId={c.id} />}
    </div>
  );
};

const MeterPanel: React.FC<{ meter: UtilityMeter; canManage: boolean; onChanged: () => void }> = ({ meter, canManage, onChanged }) => {
  const [readings, setReadings] = useState<MeterReading[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  const [form, setForm] = useState({ readingAt: '', kwh: '', maxDemandKva: '', source: 'MANUAL' as 'MANUAL' | 'BILL' });
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setError(null);
    try {
      setReadings(await electricityApi.readings(meter.id, 10));
    } catch (err) {
      setError(errorMessage(err, 'Failed to load readings.'));
      setReadings([]);
    }
  }, [meter.id]);
  useEffect(() => {
    load();
  }, [load]);

  const add = async () => {
    setBusy(true);
    setMsg(null);
    try {
      await electricityApi.addReading(meter.id, {
        readingAt: new Date(form.readingAt).toISOString(),
        kwh: Number(form.kwh),
        maxDemandKva: form.maxDemandKva ? Number(form.maxDemandKva) : undefined,
        source: form.source,
      });
      setForm({ ...form, kwh: '', maxDemandKva: '' });
      setMsg({ kind: 'success', text: 'Reading recorded.' });
      load();
      onChanged();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not record the reading.') });
    } finally {
      setBusy(false);
    }
  };
  const upload = async (file: File | undefined) => {
    if (!file) return;
    setBusy(true);
    setMsg(null);
    try {
      const res = await electricityApi.importReadings(meter.id, file);
      setMsg({ kind: 'success', text: `${res.imported} readings imported.` });
      load();
      onChanged();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'The file was rejected; no readings were imported.') });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="rounded-lg border border-slate-800 p-3">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div className="text-xs">
          <span className="font-mono font-semibold text-heading">{meter.meterNumber}</span>
          <span className="ml-2 text-slate-400">
            {meter.meterTypeCode} · MF {fmtNum(meter.multiplyingFactor, 4)}
          </span>
        </div>
        {canManage && (
          <label className={`${secondaryButton} cursor-pointer`}>
            <Upload className="h-4 w-4" /> Import CSV
            <input
              type="file"
              accept=".csv,text/csv"
              className="sr-only"
              disabled={busy}
              onChange={(e) => {
                upload(e.target.files?.[0]);
                e.target.value = '';
              }}
            />
          </label>
        )}
      </div>
      {msg && (
        <div className="mb-2">
          <Alert kind={msg.kind}>{msg.text}</Alert>
        </div>
      )}
      {canManage && (
        <div className="mb-3 grid grid-cols-2 gap-2 sm:grid-cols-5">
          <Field label="Reading time">
            <input type="datetime-local" className={inputClass} value={form.readingAt} onChange={(e) => setForm({ ...form, readingAt: e.target.value })} />
          </Field>
          <Field label="kWh register">
            <input type="number" step="0.001" min="0" className={inputClass} value={form.kwh} onChange={(e) => setForm({ ...form, kwh: e.target.value })} />
          </Field>
          <Field label="Max demand kVA">
            <input type="number" step="0.001" min="0" className={inputClass} value={form.maxDemandKva} onChange={(e) => setForm({ ...form, maxDemandKva: e.target.value })} />
          </Field>
          <Field label="Source">
            <select className={inputClass} value={form.source} onChange={(e) => setForm({ ...form, source: e.target.value as 'MANUAL' | 'BILL' })}>
              <option value="MANUAL">Manual reading</option>
              <option value="BILL">From DISCOM bill</option>
            </select>
          </Field>
          <div className="flex items-end">
            <button className={primaryButton} onClick={add} disabled={busy || !form.readingAt || form.kwh === ''}>
              Record
            </button>
          </div>
        </div>
      )}
      {canManage && <p className="mb-2 text-[11px] text-slate-500">CSV header: reading_at,kwh,kvah,kvarh,max_demand_kva (ISO-8601 times). A file is imported in full or not at all.</p>}
      {readings === null ? (
        <LoadingSpinner />
      ) : error ? (
        <Alert kind="error">{error}</Alert>
      ) : readings.length === 0 ? (
        <p className="text-xs text-slate-500">No readings recorded.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className={tableClass}>
            <thead className={theadClass}>
              <tr>
                <th className="pb-2 font-semibold">Time</th>
                <th className="pb-2 font-semibold">kWh</th>
                <th className="pb-2 font-semibold">Max demand</th>
                <th className="pb-2 font-semibold">Source</th>
              </tr>
            </thead>
            <tbody>
              {readings.map((r) => (
                <tr key={r.id} className={rowClass}>
                  <td className="py-2 text-slate-300">{fmtDateTime(r.readingAt)}</td>
                  <td className="py-2 font-mono text-heading">{fmtNum(r.kwh)}</td>
                  <td className="py-2 text-slate-300">{r.maxDemandKva != null ? `${fmtNum(r.maxDemandKva)} kVA` : '—'}</td>
                  <td className="py-2 text-slate-400">{r.source}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};

const ConsumptionCard: React.FC<{ connectionId: string }> = ({ connectionId }) => {
  const today = new Date();
  const monthAgo = new Date(today.getTime() - 30 * 86400000);
  const [from, setFrom] = useState(monthAgo.toISOString().slice(0, 10));
  const [to, setTo] = useState(today.toISOString().slice(0, 10));
  const [data, setData] = useState<Consumption | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const run = async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await electricityApi.consumption(connectionId, new Date(from + 'T00:00:00').toISOString(), new Date(to + 'T23:59:59').toISOString()));
    } catch (err) {
      setError(errorMessage(err, 'Could not calculate consumption.'));
      setData(null);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Card title="Recorded consumption" subtitle="Calculated from the register readings recorded in ORELSE.">
      <div className="flex flex-wrap items-end gap-3">
        <Field label="From">
          <input type="date" className={inputClass} value={from} onChange={(e) => setFrom(e.target.value)} />
        </Field>
        <Field label="To">
          <input type="date" className={inputClass} value={to} onChange={(e) => setTo(e.target.value)} />
        </Field>
        <button className={primaryButton} onClick={run} disabled={loading}>
          {loading ? 'Calculating…' : 'Calculate'}
        </button>
      </div>
      {error && (
        <div className="mt-3">
          <Alert kind="error">{error}</Alert>
        </div>
      )}
      {data && (
        <div className="mt-4 space-y-2 text-xs">
          <div className="text-2xl font-bold text-heading">{fmtNum(data.totalKwh)} kWh</div>
          <ul className="space-y-1 text-slate-400">
            {data.meters.map((m) => (
              <li key={m.meterId}>
                <span className="font-mono text-slate-300">{m.meterNumber}</span>:{' '}
                {m.consumptionKwh != null
                  ? `${fmtNum(m.consumptionKwh)} kWh (${m.readings} readings, Δ ${fmtNum(m.registerDeltaKwh)} × MF ${fmtNum(m.multiplyingFactor, 4)})`
                  : `not enough readings in this range (${m.readings})`}
              </li>
            ))}
          </ul>
          <p className="text-[11px] text-slate-500">{data.note}</p>
        </div>
      )}
    </Card>
  );
};
