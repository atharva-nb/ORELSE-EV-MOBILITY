import React, { useCallback, useEffect, useState } from 'react';
import { ArrowLeft, FileText, Plus, RefreshCw } from 'lucide-react';
import { Card } from '../components/common/Card';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { Modal } from '../components/common/Modal';
import { Pagination } from '../components/common/Pagination';
import { StatusBadge } from '../components/common/StatusBadge';
import { useAuth } from '../context/AuthContext';
import {
  ConfigCode,
  Discom,
  DiscomRegion,
  DiscomRequest,
  DiscomRequestActionName,
  DiscomRequestInput,
  ElectricityConnection,
  discomApi,
  discomRequestApi,
  electricityApi,
} from '../api/discomApi';
import {
  Alert,
  Field,
  ManualBadge,
  errorMessage,
  fmtDateTime,
  fmtNum,
  inputClass,
  primaryButton,
  rowClass,
  secondaryButton,
  tableClass,
  theadClass,
} from '../components/discom/DiscomUi';

const STATUSES = ['DRAFT', 'SUBMITTED', 'ACKNOWLEDGED', 'UNDER_REVIEW', 'INFO_REQUESTED', 'APPROVED', 'REJECTED', 'CLOSED', 'CANCELLED'];

const ACTION_LABELS: Record<DiscomRequestActionName, string> = {
  SUBMIT: 'Mark submitted to DISCOM',
  ACKNOWLEDGE: 'Acknowledge',
  START_REVIEW: 'Start review',
  REQUEST_INFO: 'Request information',
  RESPOND: 'Respond to information request',
  APPROVE: 'Approve',
  REJECT: 'Reject',
  CLOSE: 'Close',
  CANCEL: 'Cancel request',
};
const COMMENT_REQUIRED: DiscomRequestActionName[] = ['REQUEST_INFO', 'RESPOND', 'REJECT', 'CANCEL'];

/** DISCOM requests (new connection, load enhancement, …) and their approval workflow. */
export const DiscomRequestsPage: React.FC = () => {
  const { hasPermission } = useAuth();
  const canCreate = hasPermission('DISCOM_REQUEST_CREATE');
  const [items, setItems] = useState<DiscomRequest[]>([]);
  const [discoms, setDiscoms] = useState<Discom[]>([]);
  const [discomFilter, setDiscomFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const size = 15;

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await discomRequestApi.list({ discomId: discomFilter || undefined, status: statusFilter || undefined, page, size });
      setItems(res.content || []);
      setTotalPages(res.totalPages || 1);
      setTotal(res.totalElements || 0);
    } catch (err) {
      setError(errorMessage(err, 'Failed to load DISCOM requests.'));
      setItems([]);
    } finally {
      setLoading(false);
    }
  }, [discomFilter, statusFilter, page]);

  useEffect(() => {
    load();
  }, [load]);
  useEffect(() => {
    discomApi.list().then(setDiscoms).catch(() => setDiscoms([]));
  }, []);

  if (selectedId) {
    return (
      <RequestDetail
        id={selectedId}
        onBack={() => {
          setSelectedId(null);
          load();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">DISCOM Requests</h1>
          <p className="mt-1 text-sm text-slate-400">New connections, load enhancements and other requests, with an auditable approval trail.</p>
        </div>
        <div className="flex gap-2">
          <button className={secondaryButton} onClick={load} disabled={loading}>
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} /> Refresh
          </button>
          {canCreate && (
            <button className={primaryButton} onClick={() => setCreating(true)} disabled={discoms.length === 0}>
              <Plus className="h-4 w-4" /> New request
            </button>
          )}
        </div>
      </div>
      <Alert kind="info">
        Requests are tracked manually: submitting here does not send anything to the DISCOM. Record each step as it happens in the DISCOM’s own
        process (portal, letter or visit), including the DISCOM’s reference number.
      </Alert>

      <Card>
        <div className="mb-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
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
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {s.replace(/_/g, ' ')}
              </option>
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
          <EmptyState icon={FileText} title="No DISCOM requests" description={canCreate ? 'Create a request to start tracking it.' : 'No request is visible to your account.'} />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead className={theadClass}>
                  <tr>
                    <th className="pb-3 font-semibold">Request</th>
                    <th className="pb-3 font-semibold">Type</th>
                    <th className="pb-3 font-semibold">DISCOM / region</th>
                    <th className="pb-3 font-semibold">Site</th>
                    <th className="pb-3 font-semibold">Updated</th>
                    <th className="pb-3 font-semibold">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((r) => (
                    <tr
                      key={r.id}
                      className={`${rowClass} cursor-pointer hover:bg-slate-800/40`}
                      tabIndex={0}
                      onClick={() => setSelectedId(r.id)}
                      onKeyDown={(e) => e.key === 'Enter' && setSelectedId(r.id)}
                    >
                      <td className="py-3">
                        <div className="font-semibold text-heading">{r.title}</div>
                        <div className="font-mono text-[11px] text-slate-500">{r.requestNumber}</div>
                      </td>
                      <td className="py-3 text-slate-300">{r.requestTypeCode}</td>
                      <td className="py-3 text-slate-300">
                        {r.discomCode}
                        <div className="text-[11px] text-slate-500">{r.regionName}</div>
                      </td>
                      <td className="py-3 text-slate-300">{r.siteName || '—'}</td>
                      <td className="py-3 text-slate-400">{fmtDateTime(r.updatedAt)}</td>
                      <td className="py-3">
                        <StatusBadge status={r.status} size="sm" />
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
        <CreateRequestModal
          discoms={discoms.filter((d) => d.status === 'ACTIVE')}
          onClose={() => setCreating(false)}
          onCreated={(r) => {
            setCreating(false);
            setSelectedId(r.id);
          }}
        />
      )}
    </div>
  );
};

const CreateRequestModal: React.FC<{ discoms: Discom[]; onClose: () => void; onCreated: (r: DiscomRequest) => void }> = ({ discoms, onClose, onCreated }) => {
  const { hasPermission } = useAuth();
  const [form, setForm] = useState<DiscomRequestInput>({ discomId: discoms[0]?.id || '', regionId: '', requestTypeCode: '', title: '' });
  const [regions, setRegions] = useState<DiscomRegion[]>([]);
  const [types, setTypes] = useState<ConfigCode[]>([]);
  const [connections, setConnections] = useState<ElectricityConnection[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!form.discomId) return;
    Promise.all([discomApi.regions(form.discomId), discomApi.configCodes(form.discomId, 'REQUEST_TYPE')])
      .then(([r, t]) => {
        setRegions(r.filter((x) => x.active));
        setTypes(t.filter((x) => x.active));
      })
      .catch((err) => setError(errorMessage(err, 'Could not load the DISCOM’s regions and request types.')));
    if (hasPermission('ELEC_CONNECTION_VIEW')) {
      electricityApi
        .list({ discomId: form.discomId, size: 100 })
        .then((r) => setConnections(r.content || []))
        .catch(() => setConnections([]));
    }
  }, [form.discomId, hasPermission]);

  const save = async () => {
    setSaving(true);
    setError(null);
    try {
      const created = await discomRequestApi.create({
        ...form,
        connectionId: form.connectionId || undefined,
        description: form.description || undefined,
      });
      onCreated(created);
    } catch (err) {
      setError(errorMessage(err, 'Could not create the request.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal isOpen onClose={onClose} title="New DISCOM request" description="The request starts as a draft." maxWidth="xl">
      <div className="space-y-3">
        {error && <Alert kind="error">{error}</Alert>}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="DISCOM">
            <select className={inputClass} value={form.discomId} onChange={(e) => setForm({ ...form, discomId: e.target.value, regionId: '', requestTypeCode: '', connectionId: undefined })}>
              {discoms.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.code} — {d.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Region">
            <select className={inputClass} value={form.regionId} onChange={(e) => setForm({ ...form, regionId: e.target.value })}>
              <option value="">Select…</option>
              {regions.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.level}: {r.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Request type">
            <select className={inputClass} value={form.requestTypeCode} onChange={(e) => setForm({ ...form, requestTypeCode: e.target.value })}>
              <option value="">Select…</option>
              {types.map((t) => (
                <option key={t.id} value={t.code}>
                  {t.code} — {t.label}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Electricity connection (optional)">
            <select className={inputClass} value={form.connectionId || ''} onChange={(e) => setForm({ ...form, connectionId: e.target.value || undefined })}>
              <option value="">— new connection / none —</option>
              {connections.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.consumerNumber} {c.siteName ? `· ${c.siteName}` : ''}
                </option>
              ))}
            </select>
          </Field>
        </div>
        <Field label="Title">
          <input className={inputClass} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
        </Field>
        <Field label="Description">
          <textarea rows={3} className={inputClass} value={form.description || ''} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <Field label="Requested load (kW, optional)">
          <input
            type="number"
            step="0.001"
            min="0"
            className={inputClass}
            value={form.requestedLoadKw ?? ''}
            onChange={(e) => setForm({ ...form, requestedLoadKw: e.target.value === '' ? undefined : Number(e.target.value) })}
          />
        </Field>
        {types.length === 0 && form.discomId && <Alert kind="info">This DISCOM has no active request types configured yet.</Alert>}
        <div className="flex justify-end gap-2 pt-2">
          <button className={secondaryButton} onClick={onClose}>
            Cancel
          </button>
          <button className={primaryButton} onClick={save} disabled={saving || !form.regionId || !form.requestTypeCode || !form.title.trim()}>
            {saving ? 'Saving…' : 'Create draft'}
          </button>
        </div>
      </div>
    </Modal>
  );
};

const RequestDetail: React.FC<{ id: string; onBack: () => void }> = ({ id, onBack }) => {
  const [r, setR] = useState<DiscomRequest | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState<DiscomRequestActionName | null>(null);
  const [comment, setComment] = useState('');
  const [externalReference, setExternalReference] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setR(await discomRequestApi.get(id));
    } catch (err) {
      setError(errorMessage(err, 'Failed to load the request.'));
    } finally {
      setLoading(false);
    }
  }, [id]);
  useEffect(() => {
    load();
  }, [load]);

  const act = async () => {
    if (!pending) return;
    setBusy(true);
    setActionError(null);
    try {
      const updated = await discomRequestApi.act(id, {
        action: pending,
        comment: comment.trim() || undefined,
        externalReference: externalReference.trim() || undefined,
      });
      setR(updated);
      setPending(null);
      setToast(`${ACTION_LABELS[pending]}: request is now ${updated.status.replace(/_/g, ' ')}.`);
      setTimeout(() => setToast(null), 4000);
    } catch (err) {
      setActionError(errorMessage(err, 'The action failed.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <button className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-slate-200" onClick={onBack}>
        <ArrowLeft className="h-3.5 w-3.5" /> All requests
      </button>
      {loading ? (
        <div className="flex justify-center py-12">
          <LoadingSpinner />
        </div>
      ) : error || !r ? (
        <div className="space-y-3">
          <Alert kind="error">{error || 'Request not found.'}</Alert>
          <button className={secondaryButton} onClick={load}>
            Try again
          </button>
        </div>
      ) : (
        <>
          <div>
            <div className="flex flex-wrap items-center gap-3">
              <h1 className="text-2xl font-bold tracking-tight text-heading">{r.title}</h1>
              <StatusBadge status={r.status} />
              <ManualBadge text="Tracked manually" />
            </div>
            <p className="mt-1 font-mono text-xs text-slate-500">{r.requestNumber}</p>
          </div>
          {toast && <Alert kind="success">{toast}</Alert>}

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <Card title="Details" className="lg:col-span-2">
              <dl className="grid grid-cols-2 gap-x-4 gap-y-3 text-xs sm:grid-cols-3">
                {[
                  ['Type', r.requestTypeCode],
                  ['DISCOM', r.discomCode],
                  ['Region', r.regionName || '—'],
                  ['Site', r.siteName || '—'],
                  ['Connection', r.consumerNumber || '—'],
                  ['Requested load', r.requestedLoadKw != null ? `${fmtNum(r.requestedLoadKw)} kW` : '—'],
                  ['DISCOM reference', r.externalReference || '—'],
                  ['Submitted', fmtDateTime(r.submittedAt)],
                  ['Decided', fmtDateTime(r.decidedAt)],
                ].map(([k, v]) => (
                  <div key={k}>
                    <dt className="text-slate-500">{k}</dt>
                    <dd className="mt-0.5 break-words text-heading">{v}</dd>
                  </div>
                ))}
              </dl>
              {r.description && <p className="mt-4 whitespace-pre-wrap text-xs text-slate-300">{r.description}</p>}
              {r.decisionComment && (
                <div className="mt-4">
                  <Alert kind={r.status === 'REJECTED' ? 'error' : 'info'}>Decision note: {r.decisionComment}</Alert>
                </div>
              )}
              {r.status === 'APPROVED' && (
                <p className="mt-3 text-[11px] text-slate-500">
                  Approval is recorded only. The electricity connection’s sanctioned load is not changed automatically; update it once the DISCOM
                  has implemented the change.
                </p>
              )}
            </Card>
            <Card title="Next steps">
              {r.availableActions.length === 0 ? (
                <p className="text-xs text-slate-400">No action is available to you at this stage.</p>
              ) : (
                <div className="flex flex-col gap-2">
                  {r.availableActions.map((a) => (
                    <button
                      key={a}
                      className={a === 'REJECT' || a === 'CANCEL' ? secondaryButton : primaryButton}
                      onClick={() => {
                        setPending(a);
                        setComment('');
                        setExternalReference(r.externalReference || '');
                        setActionError(null);
                      }}
                    >
                      {ACTION_LABELS[a]}
                    </button>
                  ))}
                </div>
              )}
            </Card>
          </div>

          <Card title="Status history" subtitle="Append-only; every step is also in the audit log.">
            <ol className="space-y-3">
              {r.history.map((h) => (
                <li key={h.id} className="flex gap-3 text-xs">
                  <span className="mt-1 h-2 w-2 shrink-0 rounded-full bg-primary" />
                  <div>
                    <div className="text-heading">
                      {h.fromStatus ? `${h.fromStatus.replace(/_/g, ' ')} → ` : ''}
                      <span className="font-semibold">{h.toStatus.replace(/_/g, ' ')}</span>
                      <span className="ml-2 text-slate-500">
                        {fmtDateTime(h.at)} · {h.actorType.replace(/_/g, ' ').toLowerCase()}
                      </span>
                    </div>
                    {h.comment && <div className="mt-0.5 whitespace-pre-wrap text-slate-400">{h.comment}</div>}
                  </div>
                </li>
              ))}
            </ol>
          </Card>
        </>
      )}

      {pending && (
        <Modal isOpen onClose={() => setPending(null)} title={ACTION_LABELS[pending]} maxWidth="md">
          <div className="space-y-3">
            {actionError && <Alert kind="error">{actionError}</Alert>}
            <Field label={COMMENT_REQUIRED.includes(pending) ? 'Comment (required)' : 'Comment (optional)'}>
              <textarea rows={3} className={inputClass} value={comment} onChange={(e) => setComment(e.target.value)} />
            </Field>
            <Field label="DISCOM reference number (optional)" hint="e.g. the DISCOM portal application number or letter reference">
              <input className={inputClass} value={externalReference} onChange={(e) => setExternalReference(e.target.value)} />
            </Field>
            <div className="flex justify-end gap-2">
              <button className={secondaryButton} onClick={() => setPending(null)}>
                Back
              </button>
              <button className={primaryButton} onClick={act} disabled={busy || (COMMENT_REQUIRED.includes(pending) && !comment.trim())}>
                {busy ? 'Saving…' : 'Confirm'}
              </button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
};
