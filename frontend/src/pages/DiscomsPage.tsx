import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Building2, Plus, RefreshCw, ArrowLeft, PlugZap } from 'lucide-react';
import { Card } from '../components/common/Card';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { Modal } from '../components/common/Modal';
import { StatusBadge } from '../components/common/StatusBadge';
import { useAuth } from '../context/AuthContext';
import {
  CODE_TYPES,
  CodeType,
  ConfigCode,
  Discom,
  DiscomInput,
  DiscomOfficer,
  DiscomRegion,
  IntegrationConfig,
  RegionLevel,
  TariffProfile,
  discomApi,
} from '../api/discomApi';
import {
  Alert,
  Field,
  ManualBadge,
  Tabs,
  errorMessage,
  fmtDate,
  fmtDateTime,
  inputClass,
  primaryButton,
  rowClass,
  secondaryButton,
  tableClass,
  theadClass,
} from '../components/discom/DiscomUi';

const EMPTY_DISCOM: DiscomInput = { code: '', name: '', stateCode: '', legalName: '', contactEmail: '', contactPhone: '', website: '' };

/** DISCOM master data: list, and per DISCOM regions, officers, configuration codes, tariff references and integration. */
export const DiscomsPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const canManage = hasPermission('DISCOM_MANAGE');
  const [discoms, setDiscoms] = useState<Discom[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<Discom | null>(null);
  const [modal, setModal] = useState<{ mode: 'create' | 'edit'; form: DiscomInput; id?: string } | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await discomApi.list();
      setDiscoms(list);
      setSelected((cur) => (cur ? list.find((d) => d.id === cur.id) || null : null));
    } catch (err) {
      setError(errorMessage(err, 'Failed to load DISCOMs.'));
      setDiscoms([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const flash = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(null), 3500);
  };

  const save = async () => {
    if (!modal) return;
    setSaving(true);
    setFormError(null);
    try {
      const body: DiscomInput = {
        ...modal.form,
        code: modal.form.code.trim().toUpperCase(),
        stateCode: modal.form.stateCode.trim().toUpperCase(),
        legalName: modal.form.legalName || undefined,
        contactEmail: modal.form.contactEmail || undefined,
        contactPhone: modal.form.contactPhone || undefined,
        website: modal.form.website || undefined,
      };
      if (modal.mode === 'create') await discomApi.create(body);
      else await discomApi.update(modal.id!, body);
      setModal(null);
      flash(modal.mode === 'create' ? 'DISCOM created.' : 'DISCOM updated.');
      await load();
    } catch (err) {
      setFormError(errorMessage(err, 'Could not save the DISCOM.'));
    } finally {
      setSaving(false);
    }
  };

  if (selected) {
    return (
      <DiscomDetail
        discom={selected}
        canManage={canManage}
        onBack={() => setSelected(null)}
        onEdit={() => {
          setFormError(null);
          setModal({
            mode: 'edit',
            id: selected.id,
            form: {
              code: selected.code,
              name: selected.name,
              stateCode: selected.stateCode,
              status: selected.status,
              legalName: selected.legalName || '',
              contactEmail: selected.contactEmail || '',
              contactPhone: selected.contactPhone || '',
              website: selected.website || '',
            },
          });
        }}
        modal={modal && (
          <DiscomModal modal={modal} setModal={setModal} save={save} saving={saving} formError={formError} />
        )}
        toast={toast}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">DISCOMs</h1>
          <p className="mt-1 text-sm text-slate-400">
            Electricity distribution companies, their service regions, officers and per-DISCOM configuration.
          </p>
        </div>
        <div className="flex gap-2">
          <button className={secondaryButton} onClick={load} disabled={loading}>
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
          </button>
          {canManage && (
            <button
              className={primaryButton}
              onClick={() => {
                setFormError(null);
                setModal({ mode: 'create', form: { ...EMPTY_DISCOM } });
              }}
            >
              <Plus className="h-4 w-4" /> Add DISCOM
            </button>
          )}
        </div>
      </div>

      {toast && <Alert kind="success">{toast}</Alert>}
      <Alert kind="info">
        DISCOM processes are recorded manually in ORELSE. No DISCOM system is connected: requests, readings and decisions entered here are
        not sent to or received from any utility.
      </Alert>

      <Card>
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
        ) : discoms.length === 0 ? (
          <EmptyState
            icon={Building2}
            title="No DISCOMs yet"
            description={
              canManage
                ? 'Add the first electricity distribution company to start recording connections and requests.'
                : 'No DISCOM is visible to your account.'
            }
          />
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead className={theadClass}>
                <tr>
                  <th className="pb-3 font-semibold">DISCOM</th>
                  <th className="pb-3 font-semibold">State</th>
                  <th className="pb-3 font-semibold">Regions</th>
                  <th className="pb-3 font-semibold">Officers</th>
                  <th className="pb-3 font-semibold">Status</th>
                </tr>
              </thead>
              <tbody>
                {discoms.map((d) => (
                  <tr
                    key={d.id}
                    className={`${rowClass} cursor-pointer hover:bg-slate-800/40`}
                    onClick={() => setSelected(d)}
                    tabIndex={0}
                    onKeyDown={(e) => e.key === 'Enter' && setSelected(d)}
                  >
                    <td className="py-3">
                      <div className="font-semibold text-heading">{d.name}</div>
                      <div className="text-[11px] text-slate-500">{d.code}</div>
                    </td>
                    <td className="py-3 text-slate-300">{d.stateCode}</td>
                    <td className="py-3 text-slate-300">{d.regionCount}</td>
                    <td className="py-3 text-slate-300">{d.officerCount}</td>
                    <td className="py-3">
                      <StatusBadge status={d.status} size="sm" />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
      {modal && <DiscomModal modal={modal} setModal={setModal} save={save} saving={saving} formError={formError} />}
    </div>
  );
};

const DiscomModal: React.FC<{
  modal: { mode: 'create' | 'edit'; form: DiscomInput };
  setModal: (m: { mode: 'create' | 'edit'; form: DiscomInput; id?: string } | null) => void;
  save: () => void;
  saving: boolean;
  formError: string | null;
}> = ({ modal, setModal, save, saving, formError }) => {
  const set = (k: keyof DiscomInput, v: string) => setModal({ ...modal, form: { ...modal.form, [k]: v } } as never);
  return (
    <Modal isOpen onClose={() => setModal(null)} title={modal.mode === 'create' ? 'Add DISCOM' : 'Edit DISCOM'} maxWidth="lg">
      <div className="space-y-3">
        {formError && <Alert kind="error">{formError}</Alert>}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Code" hint="2–30 upper-case letters, digits, _ or -. Cannot be changed later.">
            <input className={inputClass} value={modal.form.code} disabled={modal.mode === 'edit'} onChange={(e) => set('code', e.target.value)} />
          </Field>
          <Field label="State code" hint="e.g. MH, KA, TN">
            <input className={inputClass} value={modal.form.stateCode} onChange={(e) => set('stateCode', e.target.value)} />
          </Field>
        </div>
        <Field label="Name">
          <input className={inputClass} value={modal.form.name} onChange={(e) => set('name', e.target.value)} />
        </Field>
        <Field label="Legal name">
          <input className={inputClass} value={modal.form.legalName || ''} onChange={(e) => set('legalName', e.target.value)} />
        </Field>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Contact email">
            <input className={inputClass} type="email" value={modal.form.contactEmail || ''} onChange={(e) => set('contactEmail', e.target.value)} />
          </Field>
          <Field label="Contact phone">
            <input className={inputClass} value={modal.form.contactPhone || ''} onChange={(e) => set('contactPhone', e.target.value)} />
          </Field>
        </div>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Website">
            <input className={inputClass} value={modal.form.website || ''} onChange={(e) => set('website', e.target.value)} />
          </Field>
          {modal.mode === 'edit' && (
            <Field label="Status">
              <select className={inputClass} value={modal.form.status} onChange={(e) => set('status', e.target.value)}>
                <option value="ACTIVE">ACTIVE</option>
                <option value="INACTIVE">INACTIVE</option>
              </select>
            </Field>
          )}
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <button className={secondaryButton} onClick={() => setModal(null)}>
            Cancel
          </button>
          <button className={primaryButton} onClick={save} disabled={saving || !modal.form.code || !modal.form.name || !modal.form.stateCode}>
            {saving ? 'Saving…' : 'Save'}
          </button>
        </div>
      </div>
    </Modal>
  );
};

// ---------------------------------------------------------------- detail

const DiscomDetail: React.FC<{
  discom: Discom;
  canManage: boolean;
  onBack: () => void;
  onEdit: () => void;
  modal: React.ReactNode;
  toast: string | null;
}> = ({ discom, canManage, onBack, onEdit, modal, toast }) => {
  const { hasPermission, hasRole } = useAuth();
  const [tab, setTab] = useState('regions');
  const canViewOfficers = hasRole('SUPER_ADMIN') || hasRole('AUDITOR') || hasRole('CPO_ADMIN') || hasRole('DISCOM_OFFICER');
  const tabs = useMemo(
    () =>
      [
        { key: 'regions', label: 'Regions', show: true },
        { key: 'codes', label: 'Configuration codes', show: true },
        { key: 'officers', label: 'Officers', show: canViewOfficers && hasPermission('DISCOM_VIEW') },
        { key: 'tariffs', label: 'Tariff references', show: hasPermission('DISCOM_VIEW') },
        { key: 'integration', label: 'Integration', show: hasPermission('DISCOM_VIEW') },
      ].filter((t) => t.show),
    [canViewOfficers, hasPermission]
  );

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
        <div>
          <button className="mb-2 inline-flex items-center gap-1 text-xs text-slate-400 hover:text-slate-200" onClick={onBack}>
            <ArrowLeft className="h-3.5 w-3.5" /> All DISCOMs
          </button>
          <h1 className="text-2xl font-bold tracking-tight text-heading">{discom.name}</h1>
          <div className="mt-1 flex flex-wrap items-center gap-2 text-sm text-slate-400">
            <span>{discom.code}</span>
            <span>·</span>
            <span>State {discom.stateCode}</span>
            <StatusBadge status={discom.status} size="sm" />
          </div>
        </div>
        {canManage && (
          <button className={secondaryButton} onClick={onEdit}>
            Edit details
          </button>
        )}
      </div>
      {toast && <Alert kind="success">{toast}</Alert>}
      <Tabs tabs={tabs} active={tab} onChange={setTab} />
      {tab === 'regions' && <RegionsTab discom={discom} canManage={canManage} />}
      {tab === 'codes' && <CodesTab discom={discom} canManage={canManage} />}
      {tab === 'officers' && <OfficersTab discom={discom} canManage={canManage} />}
      {tab === 'tariffs' && <TariffsTab discom={discom} />}
      {tab === 'integration' && <IntegrationTab discom={discom} canManage={canManage} />}
      {modal}
    </div>
  );
};

/** Generic loader for a tab: loading / error / data. */
function useLoad<T>(fn: () => Promise<T>, deps: unknown[]) {
  const [data, setData] = useState<T | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const reload = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await fn());
    } catch (err) {
      setError(errorMessage(err, 'Failed to load.'));
      setData(null);
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(() => {
    reload();
  }, [reload]);
  return { data, loading, error, reload };
}

const TabState: React.FC<{ loading: boolean; error: string | null; onRetry: () => void; children: React.ReactNode }> = ({
  loading,
  error,
  onRetry,
  children,
}) =>
  loading ? (
    <div className="flex justify-center py-10">
      <LoadingSpinner />
    </div>
  ) : error ? (
    <div className="space-y-3">
      <Alert kind="error">{error}</Alert>
      <button className={secondaryButton} onClick={onRetry}>
        Try again
      </button>
    </div>
  ) : (
    <>{children}</>
  );

const LEVELS: RegionLevel[] = ['ZONE', 'CIRCLE', 'DIVISION', 'SUBDIVISION'];

const RegionsTab: React.FC<{ discom: Discom; canManage: boolean }> = ({ discom, canManage }) => {
  const { data, loading, error, reload } = useLoad(() => discomApi.regions(discom.id), [discom.id]);
  const [form, setForm] = useState({ level: 'ZONE' as RegionLevel, code: '', name: '', parentId: '' });
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  const [pin, setPin] = useState<{ regionId: string; value: string } | null>(null);
  const byId = new Map((data || []).map((r) => [r.id, r]));

  const add = async () => {
    setMsg(null);
    try {
      await discomApi.createRegion(discom.id, { ...form, parentId: form.parentId || undefined });
      setForm({ ...form, code: '', name: '' });
      setMsg({ kind: 'success', text: 'Region added.' });
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not add the region.') });
    }
  };
  const addPin = async () => {
    if (!pin) return;
    setMsg(null);
    try {
      await discomApi.addPincode(discom.id, pin.regionId, pin.value.trim());
      setMsg({ kind: 'success', text: `PIN code ${pin.value} mapped.` });
      setPin(null);
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not map the PIN code.') });
    }
  };

  const depth = (r: DiscomRegion): number => (r.parentId && byId.get(r.parentId) ? depth(byId.get(r.parentId)!) + 1 : 0);
  const ordered = [...(data || [])].sort((a, b) => path(a).localeCompare(path(b)));
  function path(r: DiscomRegion): string {
    const parent = r.parentId ? byId.get(r.parentId) : undefined;
    return (parent ? path(parent) + '/' : '') + r.code;
  }

  return (
    <div className="space-y-4">
      {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
      <Card title="Service regions" subtitle="Officers are scoped to regions; a region includes everything beneath it.">
        <TabState loading={loading} error={error} onRetry={reload}>
          {ordered.length === 0 ? (
            <EmptyState title="No regions" description="Add the DISCOM's zones, circles, divisions or sub-divisions." />
          ) : (
            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead className={theadClass}>
                  <tr>
                    <th className="pb-3 font-semibold">Region</th>
                    <th className="pb-3 font-semibold">Level</th>
                    <th className="pb-3 font-semibold">Code</th>
                    <th className="pb-3 font-semibold">Status</th>
                    {canManage && <th className="pb-3 font-semibold">PIN codes</th>}
                  </tr>
                </thead>
                <tbody>
                  {ordered.map((r) => (
                    <tr key={r.id} className={rowClass}>
                      <td className="py-2.5 text-heading" style={{ paddingLeft: depth(r) * 16 }}>
                        {r.name}
                      </td>
                      <td className="py-2.5 text-slate-400">{r.level}</td>
                      <td className="py-2.5 text-slate-400">{r.code}</td>
                      <td className="py-2.5">
                        <StatusBadge status={r.active ? 'ACTIVE' : 'INACTIVE'} size="sm" />
                      </td>
                      {canManage && (
                        <td className="py-2.5">
                          {pin?.regionId === r.id ? (
                            <span className="flex items-center gap-1">
                              <input
                                aria-label="PIN code"
                                className={`${inputClass} mt-0 w-24`}
                                value={pin.value}
                                maxLength={6}
                                onChange={(e) => setPin({ regionId: r.id, value: e.target.value })}
                              />
                              <button className={secondaryButton} onClick={addPin} disabled={!/^[1-9][0-9]{5}$/.test(pin.value)}>
                                Add
                              </button>
                            </span>
                          ) : (
                            <button className="text-xs text-primary-fg hover:underline" onClick={() => setPin({ regionId: r.id, value: '' })}>
                              Map PIN code
                            </button>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </TabState>
      </Card>
      {canManage && (
        <Card title="Add region">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
            <Field label="Level">
              <select className={inputClass} value={form.level} onChange={(e) => setForm({ ...form, level: e.target.value as RegionLevel })}>
                {LEVELS.map((l) => (
                  <option key={l}>{l}</option>
                ))}
              </select>
            </Field>
            <Field label="Parent">
              <select className={inputClass} value={form.parentId} onChange={(e) => setForm({ ...form, parentId: e.target.value })}>
                <option value="">— none —</option>
                {ordered
                  .filter((r) => LEVELS.indexOf(r.level) < LEVELS.indexOf(form.level))
                  .map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.level}: {r.name}
                    </option>
                  ))}
              </select>
            </Field>
            <Field label="Code">
              <input className={inputClass} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} />
            </Field>
            <Field label="Name">
              <input className={inputClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            </Field>
          </div>
          <div className="mt-3 flex justify-end">
            <button className={primaryButton} onClick={add} disabled={!form.code || !form.name}>
              <Plus className="h-4 w-4" /> Add region
            </button>
          </div>
        </Card>
      )}
    </div>
  );
};

const CodesTab: React.FC<{ discom: Discom; canManage: boolean }> = ({ discom, canManage }) => {
  const { data, loading, error, reload } = useLoad(() => discomApi.configCodes(discom.id), [discom.id]);
  const [form, setForm] = useState({ codeType: 'CONNECTION_TYPE' as CodeType, code: '', label: '' });
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);

  const add = async () => {
    setMsg(null);
    try {
      await discomApi.createConfigCode(discom.id, form);
      setForm({ ...form, code: '', label: '' });
      setMsg({ kind: 'success', text: 'Code added.' });
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not add the code.') });
    }
  };
  const toggle = async (c: ConfigCode) => {
    setMsg(null);
    try {
      await discomApi.updateConfigCode(discom.id, c.id, { codeType: c.codeType, code: c.code, label: c.label, active: !c.active });
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not update the code.') });
    }
  };

  return (
    <div className="space-y-4">
      {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
      <Card
        title="Configuration codes"
        subtitle="Each DISCOM uses its own connection types, consumer categories, request types and meter types. Nothing is hard-coded per state."
      >
        <TabState loading={loading} error={error} onRetry={reload}>
          {(data || []).length === 0 ? (
            <EmptyState title="No codes configured" description="Connections and requests need this DISCOM's codes before they can be recorded." />
          ) : (
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
              {CODE_TYPES.filter((t) => (data || []).some((c) => c.codeType === t)).map((t) => (
                <div key={t}>
                  <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-400">{t.replace(/_/g, ' ')}</h3>
                  <ul className="space-y-1">
                    {(data || [])
                      .filter((c) => c.codeType === t)
                      .map((c) => (
                        <li key={c.id} className="flex items-center justify-between gap-2 rounded-lg border border-slate-800 px-3 py-2 text-xs">
                          <span className={c.active ? 'text-heading' : 'text-slate-500 line-through'}>
                            <span className="font-mono">{c.code}</span> — {c.label}
                          </span>
                          {canManage && (
                            <button className="text-[11px] text-primary-fg hover:underline" onClick={() => toggle(c)}>
                              {c.active ? 'Deactivate' : 'Activate'}
                            </button>
                          )}
                        </li>
                      ))}
                  </ul>
                </div>
              ))}
            </div>
          )}
        </TabState>
      </Card>
      {canManage && (
        <Card title="Add code">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Field label="Type">
              <select className={inputClass} value={form.codeType} onChange={(e) => setForm({ ...form, codeType: e.target.value as CodeType })}>
                {CODE_TYPES.map((t) => (
                  <option key={t} value={t}>
                    {t.replace(/_/g, ' ')}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Code" hint="As used by the DISCOM, e.g. LT-X(B)">
              <input className={inputClass} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} />
            </Field>
            <Field label="Label">
              <input className={inputClass} value={form.label} onChange={(e) => setForm({ ...form, label: e.target.value })} />
            </Field>
          </div>
          <div className="mt-3 flex justify-end">
            <button className={primaryButton} onClick={add} disabled={!form.code || !form.label}>
              <Plus className="h-4 w-4" /> Add code
            </button>
          </div>
        </Card>
      )}
    </div>
  );
};

const OfficersTab: React.FC<{ discom: Discom; canManage: boolean }> = ({ discom, canManage }) => {
  const officers = useLoad(() => discomApi.officers(discom.id), [discom.id]);
  const regions = useLoad(() => discomApi.regions(discom.id), [discom.id]);
  const regionName = (id: string) => regions.data?.find((r) => r.id === id)?.name || id.slice(0, 8);
  const [form, setForm] = useState({ userId: '', designation: '', regionIds: [] as string[] });
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);

  const assign = async () => {
    setMsg(null);
    try {
      await discomApi.assignOfficer(discom.id, { userId: form.userId.trim(), designation: form.designation || undefined, regionIds: form.regionIds });
      setForm({ userId: '', designation: '', regionIds: [] });
      setMsg({ kind: 'success', text: 'Officer assigned.' });
      officers.reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not assign the officer.') });
    }
  };
  const toggleActive = async (o: DiscomOfficer) => {
    setMsg(null);
    try {
      await discomApi.updateOfficer(discom.id, o.id, { userId: o.userId, designation: o.designation || undefined, active: !o.active, regionIds: o.regionIds });
      officers.reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not update the officer.') });
    }
  };

  return (
    <div className="space-y-4">
      {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
      <Card title="DISCOM officers" subtitle="An officer sees and decides only requests and connections in the assigned regions.">
        <TabState loading={officers.loading} error={officers.error} onRetry={officers.reload}>
          {(officers.data || []).length === 0 ? (
            <EmptyState title="No officers" description="Users with the DISCOM_OFFICER role can be assigned to this DISCOM's regions." />
          ) : (
            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead className={theadClass}>
                  <tr>
                    <th className="pb-3 font-semibold">Officer</th>
                    <th className="pb-3 font-semibold">Designation</th>
                    <th className="pb-3 font-semibold">Regions</th>
                    <th className="pb-3 font-semibold">Status</th>
                    {canManage && <th className="pb-3" />}
                  </tr>
                </thead>
                <tbody>
                  {(officers.data || []).map((o) => (
                    <tr key={o.id} className={rowClass}>
                      <td className="py-2.5">
                        <div className="text-heading">{o.fullName || '—'}</div>
                        <div className="text-[11px] text-slate-500">{o.email}</div>
                      </td>
                      <td className="py-2.5 text-slate-300">{o.designation || '—'}</td>
                      <td className="py-2.5 text-slate-300">{o.regionIds.map(regionName).join(', ') || '—'}</td>
                      <td className="py-2.5">
                        <StatusBadge status={o.active ? 'ACTIVE' : 'INACTIVE'} size="sm" />
                      </td>
                      {canManage && (
                        <td className="py-2.5 text-right">
                          <button className="text-[11px] text-primary-fg hover:underline" onClick={() => toggleActive(o)}>
                            {o.active ? 'Deactivate' : 'Activate'}
                          </button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </TabState>
      </Card>
      {canManage && (
        <Card title="Assign officer" subtitle="The user must already hold the DISCOM_OFFICER role (User Management).">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="User ID">
              <input className={inputClass} value={form.userId} onChange={(e) => setForm({ ...form, userId: e.target.value })} placeholder="UUID of the user" />
            </Field>
            <Field label="Designation">
              <input className={inputClass} value={form.designation} onChange={(e) => setForm({ ...form, designation: e.target.value })} />
            </Field>
          </div>
          <fieldset className="mt-3">
            <legend className="text-xs font-medium text-slate-300">Regions</legend>
            <div className="mt-1 flex flex-wrap gap-2">
              {(regions.data || []).map((r) => (
                <label key={r.id} className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 px-2 py-1 text-xs text-slate-300">
                  <input
                    type="checkbox"
                    checked={form.regionIds.includes(r.id)}
                    onChange={(e) =>
                      setForm({ ...form, regionIds: e.target.checked ? [...form.regionIds, r.id] : form.regionIds.filter((x) => x !== r.id) })
                    }
                  />
                  {r.level}: {r.name}
                </label>
              ))}
              {(regions.data || []).length === 0 && <span className="text-xs text-slate-500">Add regions first.</span>}
            </div>
          </fieldset>
          <div className="mt-3 flex justify-end">
            <button className={primaryButton} onClick={assign} disabled={!form.userId || form.regionIds.length === 0}>
              Assign
            </button>
          </div>
        </Card>
      )}
    </div>
  );
};

const TariffsTab: React.FC<{ discom: Discom }> = ({ discom }) => {
  const { hasPermission } = useAuth();
  const canManage = hasPermission('DISCOM_TARIFF_MANAGE');
  const { data, loading, error, reload } = useLoad(() => discomApi.tariffs(discom.id), [discom.id]);
  const categories = useLoad(() => discomApi.configCodes(discom.id, 'CONSUMER_CATEGORY'), [discom.id]);
  const [form, setForm] = useState({ categoryCode: '', effectiveFrom: '', effectiveTo: '', components: '{\n  "energyChargePerKwh": 0\n}', sourceReference: '' });
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);

  const add = async () => {
    setMsg(null);
    let components: Record<string, unknown>;
    try {
      components = JSON.parse(form.components);
    } catch {
      setMsg({ kind: 'error', text: 'Components must be valid JSON, e.g. {"energyChargePerKwh": 7.25}.' });
      return;
    }
    try {
      await discomApi.createTariff(discom.id, {
        categoryCode: form.categoryCode,
        effectiveFrom: form.effectiveFrom,
        effectiveTo: form.effectiveTo || undefined,
        components,
        sourceReference: form.sourceReference,
      });
      setMsg({ kind: 'success', text: 'Tariff reference profile added.' });
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not add the tariff profile.') });
    }
  };

  return (
    <div className="space-y-4">
      {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
      <Alert kind="info">
        Tariff profiles are reference data copied from the DISCOM's published tariff order, used for energy-cost reporting only. They are never
        used to price driver charging sessions.
      </Alert>
      <Card title="Tariff reference profiles">
        <TabState loading={loading} error={error} onRetry={reload}>
          {(data || []).length === 0 ? (
            <EmptyState title="No tariff profiles" description="Profiles are versioned by effective date per consumer category." />
          ) : (
            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead className={theadClass}>
                  <tr>
                    <th className="pb-3 font-semibold">Category</th>
                    <th className="pb-3 font-semibold">Effective</th>
                    <th className="pb-3 font-semibold">Components</th>
                    <th className="pb-3 font-semibold">Source</th>
                  </tr>
                </thead>
                <tbody>
                  {(data || []).map((t: TariffProfile) => (
                    <tr key={t.id} className={rowClass}>
                      <td className="py-2.5 font-mono text-heading">{t.categoryCode}</td>
                      <td className="py-2.5 text-slate-300">
                        {fmtDate(t.effectiveFrom)} → {t.effectiveTo ? fmtDate(t.effectiveTo) : 'open'}
                      </td>
                      <td className="py-2.5">
                        <code className="block max-w-xs whitespace-pre-wrap break-words text-[11px] text-slate-400">{JSON.stringify(t.components)}</code>
                      </td>
                      <td className="py-2.5 text-slate-400">{t.sourceReference}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </TabState>
      </Card>
      {canManage && (
        <Card title="Add tariff profile" subtitle="Date ranges for the same category may not overlap.">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Field label="Consumer category">
              <select className={inputClass} value={form.categoryCode} onChange={(e) => setForm({ ...form, categoryCode: e.target.value })}>
                <option value="">Select…</option>
                {(categories.data || []).filter((c) => c.active).map((c) => (
                  <option key={c.id} value={c.code}>
                    {c.code} — {c.label}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Effective from">
              <input type="date" className={inputClass} value={form.effectiveFrom} onChange={(e) => setForm({ ...form, effectiveFrom: e.target.value })} />
            </Field>
            <Field label="Effective to (optional)">
              <input type="date" className={inputClass} value={form.effectiveTo} onChange={(e) => setForm({ ...form, effectiveTo: e.target.value })} />
            </Field>
          </div>
          <Field label="Components (JSON object, as published)" className="mt-3">
            <textarea rows={4} className={`${inputClass} font-mono`} value={form.components} onChange={(e) => setForm({ ...form, components: e.target.value })} />
          </Field>
          <Field label="Source reference" hint="Tariff order number and date" className="mt-3">
            <input className={inputClass} value={form.sourceReference} onChange={(e) => setForm({ ...form, sourceReference: e.target.value })} />
          </Field>
          <div className="mt-3 flex justify-end">
            <button className={primaryButton} onClick={add} disabled={!form.categoryCode || !form.effectiveFrom || !form.sourceReference}>
              Add profile
            </button>
          </div>
        </Card>
      )}
    </div>
  );
};

const IntegrationTab: React.FC<{ discom: Discom; canManage: boolean }> = ({ discom, canManage }) => {
  const { data, loading, error, reload } = useLoad<IntegrationConfig>(() => discomApi.integration(discom.id), [discom.id]);
  const [form, setForm] = useState<{ credentialRef: string; notes: string } | null>(null);
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  useEffect(() => {
    if (data) setForm({ credentialRef: data.credentialRef || '', notes: data.notes || '' });
  }, [data]);

  const save = async () => {
    if (!form) return;
    setMsg(null);
    try {
      await discomApi.updateIntegration(discom.id, { adapterType: 'MANUAL', credentialRef: form.credentialRef || undefined, notes: form.notes || undefined });
      setMsg({ kind: 'success', text: 'Integration settings saved.' });
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errorMessage(err, 'Could not save.') });
    }
  };

  return (
    <TabState loading={loading} error={error} onRetry={reload}>
      {data && (
        <div className="space-y-4">
          {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
          <Card title="Integration adapter" action={<ManualBadge text="Manual process" />}>
            <div className="flex items-start gap-3">
              <PlugZap className="mt-0.5 h-5 w-5 shrink-0 text-slate-400" />
              <div className="space-y-2 text-xs">
                <div className="text-heading">
                  Adapter: <span className="font-semibold">{data.adapterType}</span>
                </div>
                <p className="text-slate-400">{data.capabilityDescription}</p>
                <ul className="grid grid-cols-1 gap-1 text-slate-400 sm:grid-cols-3">
                  <li>Electronic submission: {data.submitsElectronically ? 'yes' : 'no'}</li>
                  <li>Status sync: {data.syncsStatus ? 'yes' : 'no'}</li>
                  <li>Meter reading fetch: {data.fetchesMeterReadings ? 'yes' : 'no'}</li>
                </ul>
                <p className="text-slate-500">
                  Document and REST adapters will be added only once this DISCOM provides an official interface specification and credentials.
                </p>
              </div>
            </div>
          </Card>
          <Card title="Open integration errors">
            {data.openErrors.length === 0 ? (
              <p className="text-xs text-slate-400">No open errors.</p>
            ) : (
              <ul className="space-y-2 text-xs">
                {data.openErrors.map((e) => (
                  <li key={e.id} className="rounded-lg border border-rose-500/30 p-2 text-rose-300">
                    {fmtDateTime(e.occurredAt)} · {e.operation} · {e.errorMessage}
                  </li>
                ))}
              </ul>
            )}
          </Card>
          {canManage && form && (
            <Card title="Settings" subtitle="Store only the NAME of the environment variable or secret-manager key — never a secret value.">
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <Field label="Credential reference name" hint="e.g. DISCOM_MH_API_KEY">
                  <input className={inputClass} value={form.credentialRef} onChange={(e) => setForm({ ...form, credentialRef: e.target.value })} />
                </Field>
                <Field label="Notes">
                  <input className={inputClass} value={form.notes} onChange={(e) => setForm({ ...form, notes: e.target.value })} />
                </Field>
              </div>
              <div className="mt-3 flex justify-end">
                <button className={primaryButton} onClick={save}>
                  Save
                </button>
              </div>
            </Card>
          )}
        </div>
      )}
    </TabState>
  );
};
