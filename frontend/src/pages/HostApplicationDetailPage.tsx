import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Circle, Loader2, RefreshCw, ShieldCheck, XCircle } from 'lucide-react';
import { ActivationReport, ApplicationDetail, ApprovalStep, HistoryEntry, hostApi, label } from '../api/hostApi';
import { discomRequestApi, DiscomRequest } from '../api/discomApi';
import { chargersApi } from '../api/chargersApi';
import { Charger } from '../types';
import { StatusBadge } from '../components/common/StatusBadge';
import { Modal } from '../components/common/Modal';
import { Alert, Field, ManualBadge, errorMessage, fmtDateTime, inputClass, primaryButton, secondaryButton } from '../components/discom/DiscomUi';
import { DocumentsPanel } from '../components/host/DocumentsPanel';

type Dialog =
  | { kind: 'comment'; action: string; title: string; description: string; confirm: string }
  | { kind: 'decide' }
  | { kind: 'link' }
  | { kind: 'not-required' }
  | { kind: 'milestone'; type: string; status: string }
  | { kind: 'cms-add' }
  | { kind: 'cms-update'; registrationId: string; status: string }
  | null;

const ENDPOINT: Record<string, string> = {
  SUBMIT: 'submit', START_REVIEW: 'start-review', START_INSTALLATION: 'start-installation',
  CREATE_COMMISSIONING_SITE: 'commissioning-site', READY_FOR_ACTIVATION: 'ready-for-activation', ACTIVATE: 'activate',
};

const StepCard: React.FC<{ title: string; step?: ApprovalStep | null; note: string; children?: React.ReactNode }> = ({ title, step, note, children }) => (
  <div className="flex-1 rounded-xl border border-slate-800 bg-slate-900 p-4">
    <div className="flex items-center justify-between gap-2">
      <h3 className="text-sm font-semibold text-heading">{title}</h3>
      <StatusBadge status={step?.status ?? 'NOT_STARTED'} />
    </div>
    <p className="mt-1 text-[11px] text-slate-500">{note}</p>
    {step?.discomRequestNumber && (
      <p className="mt-2 text-xs text-slate-300">
        DISCOM request <Link className="text-primary hover:underline" to="/discom-requests">{step.discomRequestNumber}</Link>{' '}
        {step.discomRequestStatus && <StatusBadge status={step.discomRequestStatus} size="sm" />}
      </p>
    )}
    {step?.decidedAt && <p className="mt-2 text-xs text-slate-400">Decided {fmtDateTime(step.decidedAt)}</p>}
    {step?.comment && <p className="mt-1 whitespace-pre-wrap text-xs text-slate-300">“{step.comment}”</p>}
    {children && <div className="mt-3 flex flex-wrap gap-2">{children}</div>}
  </div>
);

/**
 * One host application. ORELSE and DISCOM approvals are shown and decided separately; activation is only offered
 * when the backend lifecycle service says every check passes. Buttons follow the backend's allowedActions.
 */
export const HostApplicationDetailPage: React.FC = () => {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const [app, setApp] = useState<ApplicationDetail | null>(null);
  const [history, setHistory] = useState<HistoryEntry[]>([]);
  const [report, setReport] = useState<ActivationReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [dialog, setDialog] = useState<Dialog>(null);
  const [text, setText] = useState('');
  const [choice, setChoice] = useState('');
  const [options, setOptions] = useState<{ id: string; label: string }[]>([]);

  const load = useCallback(async () => {
    setError(null);
    try {
      const a = await hostApi.application(id);
      setApp(a);
      const [h, r] = await Promise.all([
        hostApi.history(id).catch(() => []),
        a.allowedActions.includes('VIEW_ACTIVATION_CHECK') ? hostApi.activationCheck(id).catch(() => null) : Promise.resolve(null),
      ]);
      setHistory(h);
      setReport(r);
    } catch (err) {
      setError(errorMessage(err, 'Could not load the application.'));
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const can = (a: string) => app?.allowedActions.includes(a) ?? false;

  const run = async (fn: () => Promise<ApplicationDetail>, ok: string) => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const a = await fn();
      setDialog(null);
      setNotice(ok);
      if (a.id !== id) {
        navigate(`/host-applications/${a.id}`);
        return;
      }
      await load();
    } catch (err) {
      setError(errorMessage(err, 'The action failed.'));
    } finally {
      setBusy(false);
    }
  };

  const open = async (d: Dialog) => {
    setText('');
    setChoice('');
    setOptions([]);
    setError(null);
    setDialog(d);
    if (!app || !d) return;
    try {
      if (d.kind === 'link' && app.property.discomId) {
        const page = await discomRequestApi.list({ discomId: app.property.discomId, size: 100 });
        setOptions(page.content.map((r: DiscomRequest) => ({ id: r.id, label: `${r.requestNumber} · ${r.title} (${label(r.status)})` })));
      }
      if (d.kind === 'not-required') {
        const docs = await import('../api/hostApi').then((m) => m.documentsApi.list('HOST_APPLICATION', app.id));
        setOptions(docs.filter((x) => x.documentTypeCode === 'DISCOM_EVIDENCE').map((x) => ({ id: x.id, label: `${x.originalFilename} (v${x.versionNo})` })));
      }
      if (d.kind === 'cms-add' && app.property.siteId) {
        const page = await chargersApi.getChargers({ siteId: app.property.siteId, size: 100 });
        setOptions(page.content.map((c: Charger) => ({ id: c.id, label: `${c.cmsChargerId}${c.serialNumber ? ` · ${c.serialNumber}` : ''}` })));
      }
    } catch (err) {
      setError(errorMessage(err, 'Could not load the choices for this action.'));
    }
  };

  const simple = (action: string, ok: string, confirmText?: string) => {
    if (confirmText && !window.confirm(confirmText)) return;
    run(() => hostApi.action(id, ENDPOINT[action]), ok);
  };

  const submitDialog = (e: React.FormEvent) => {
    e.preventDefault();
    if (!dialog) return;
    const c = text.trim();
    switch (dialog.kind) {
      case 'comment':
        run(() => hostApi.action(id, dialog.action, { comment: c || undefined }), `${dialog.confirm} done.`);
        break;
      case 'decide':
        run(() => hostApi.action(id, 'orelse-decision', { decision: choice, comment: c || undefined }), `ORELSE decision recorded: ${label(choice)}.`);
        break;
      case 'link':
        run(() => hostApi.action(id, 'discom/link', { discomRequestId: choice }), 'DISCOM request linked.');
        break;
      case 'not-required':
        run(() => hostApi.action(id, 'discom/not-required', { reason: c, evidenceDocumentId: choice }), 'DISCOM approval marked as not required.');
        break;
      case 'milestone':
        run(() => hostApi.milestone(id, dialog.type, { status: dialog.status, notes: c || undefined }), `${label(dialog.type)} updated.`);
        break;
      case 'cms-add':
        run(() => hostApi.action(id, 'cms-registrations', { chargerId: choice, notes: c || undefined }), 'CMS registration added.');
        break;
      case 'cms-update':
        run(() => hostApi.updateCms(id, dialog.registrationId, { status: dialog.status, notes: c || undefined }), 'CMS registration updated.');
        break;
    }
  };

  if (loading) {
    return <div className="flex items-center gap-2 p-8 text-sm text-slate-400"><Loader2 className="h-4 w-4 animate-spin" /> Loading application…</div>;
  }
  if (!app) {
    return (
      <div className="mx-auto max-w-3xl space-y-3">
        <Link to="/" className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-heading"><ArrowLeft className="h-3.5 w-3.5" /> Back</Link>
        <Alert kind="error">{error ?? 'Application not found.'}</Alert>
      </div>
    );
  }

  const isHost = app.viewer === 'HOST';
  const p = app.property;
  const hostDocTypes = ['INFO_RESPONSE', 'OTHER'];
  const staffDocTypes = ['SITE_INSPECTION_REPORT', 'COMMERCIAL_AGREEMENT', 'INSTALLATION_CERTIFICATE', 'COMMISSIONING_REPORT', 'DISCOM_EVIDENCE'];
  const canStaffUpload = can('UPDATE_MILESTONE') || can('DECIDE_ORELSE') || can('DISCOM_NOT_REQUIRED');
  const canHostUpload = isHost && ['DRAFT', 'INFO_REQUESTED'].includes(app.status);
  const needsComment = dialog?.kind === 'not-required' || (dialog?.kind === 'comment' && dialog.action !== 'withdraw')
    || (dialog?.kind === 'decide' && choice === 'REJECT') || (dialog?.kind === 'milestone' && dialog.status === 'WAIVED');

  return (
    <div className="mx-auto max-w-5xl space-y-4">
      <Link to={isHost ? '/host' : '/host-applications'} className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-heading">
        <ArrowLeft className="h-3.5 w-3.5" /> {isHost ? 'Host portal' : 'Host applications'}
      </Link>

      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="font-mono text-xs text-slate-500">{app.applicationNumber}</p>
          <h1 className="truncate text-xl font-bold text-heading">{p.name}</h1>
          <p className="text-xs text-slate-400">
            {label(p.propertyType)} · {p.city} {p.pincode}
            {app.host && !isHost && <> · {app.host.legalName}</>}
          </p>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <StatusBadge status={app.status} />
            {app.submittedAt && <span className="text-xs text-slate-500">Submitted {fmtDateTime(app.submittedAt)}</span>}
            <Link className="text-xs text-primary hover:underline" to={`/host/properties/${p.id}`}>Property &amp; documents</Link>
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button className={secondaryButton} onClick={load} aria-label="Refresh"><RefreshCw className="h-3.5 w-3.5" /></button>
          {can('SUBMIT') && <button className={primaryButton} disabled={busy} onClick={() => simple('SUBMIT', 'Application submitted.')}>Submit application</button>}
          {can('RESPOND') && (
            <button className={primaryButton} disabled={busy} onClick={() => open({ kind: 'comment', action: 'respond', title: 'Respond to the information request', description: 'Explain what you changed or uploaded.', confirm: 'Response' })}>
              Respond
            </button>
          )}
          {can('RESUBMIT') && (
            <button className={primaryButton} disabled={busy} onClick={() => run(() => hostApi.createApplication(p.id, app.id), 'New application created from this one.')}>Resubmit as new application</button>
          )}
          {can('START_REVIEW') && <button className={primaryButton} disabled={busy} onClick={() => simple('START_REVIEW', 'Review started.')}>Start review</button>}
          {can('START_INSTALLATION') && <button className={primaryButton} disabled={busy} onClick={() => simple('START_INSTALLATION', 'Installation started.')}>Start installation</button>}
          {can('CREATE_COMMISSIONING_SITE') && (
            <button className={secondaryButton} disabled={busy}
              onClick={() => simple('CREATE_COMMISSIONING_SITE', 'Commissioning site created. It cannot take charging sessions until activation.', 'Create a site in COMMISSIONING status for this property? It will not accept charging until activation.')}>
              Create commissioning site
            </button>
          )}
          {can('READY_FOR_ACTIVATION') && <button className={secondaryButton} disabled={busy} onClick={() => simple('READY_FOR_ACTIVATION', 'Marked ready for activation.')}>Mark ready for activation</button>}
          {can('ACTIVATE') && (
            <button className={primaryButton} disabled={busy || !report?.ready}
              title={report?.ready ? undefined : 'All activation checks must pass first'}
              onClick={() => simple('ACTIVATE', 'Site activated.', 'Activate this site for charging? All activation checks have passed.')}>
              <ShieldCheck className="h-4 w-4" /> Activate site
            </button>
          )}
          {can('WITHDRAW') && (
            <button className={secondaryButton} disabled={busy} onClick={() => open({ kind: 'comment', action: 'withdraw', title: 'Withdraw application', description: 'You can start a new application for this property later.', confirm: 'Withdrawal' })}>
              Withdraw
            </button>
          )}
          {can('CANCEL') && (
            <button className={secondaryButton} disabled={busy} onClick={() => open({ kind: 'comment', action: 'cancel', title: 'Cancel application', description: 'Cancelling stops installation work; the reason is shown to the host.', confirm: 'Cancellation' })}>
              Cancel
            </button>
          )}
        </div>
      </header>

      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      {app.closedReason && <Alert kind="info">Closing note: {app.closedReason}</Alert>}
      {app.status === 'INFO_REQUESTED' && isHost && <Alert kind="info">ORELSE asked for more information. Upload documents below or update the property, then respond.</Alert>}

      <div className="flex flex-col gap-3 md:flex-row">
        <StepCard title="ORELSE approval" step={app.orelseStep} note="Commercial and technical review by ORELSE. Independent of the DISCOM decision.">
          {can('REQUEST_INFO') && (
            <button className={secondaryButton} onClick={() => open({ kind: 'comment', action: 'request-info', title: 'Request information', description: 'The host sees this message and can respond.', confirm: 'Information request' })}>
              Request info
            </button>
          )}
          {can('DECIDE_ORELSE') && <button className={primaryButton} onClick={() => open({ kind: 'decide' })}>Record decision</button>}
        </StepCard>
        <StepCard title="DISCOM approval" step={app.discomStep} note="Decided by the electricity distribution company through a linked DISCOM request. Never implied by ORELSE approval.">
          {can('LINK_DISCOM_REQUEST') && <button className={secondaryButton} onClick={() => open({ kind: 'link' })}>Link DISCOM request</button>}
          {can('DISCOM_NOT_REQUIRED') && <button className={secondaryButton} onClick={() => open({ kind: 'not-required' })}>Not required (with evidence)</button>}
          <ManualBadge text="Manual – no DISCOM API" />
        </StepCard>
      </div>

      {app.milestones.length > 0 && (
        <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
          <h2 className="mb-3 text-sm font-semibold text-heading">Checks and installation</h2>
          <ul className="divide-y divide-slate-800">
            {app.milestones.map((m) => (
              <li key={m.milestoneType} className="flex flex-col gap-2 py-2 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0">
                  <p className="text-xs font-medium text-slate-200">{label(m.milestoneType)}{m.mandatory && <span className="text-rose-400"> *</span>}</p>
                  {m.notes && <p className="text-[11px] text-slate-400">{m.notes}</p>}
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge status={m.status} size="sm" />
                  {can('UPDATE_MILESTONE') && (
                    <select aria-label={`Update ${label(m.milestoneType)}`} className={`${inputClass} !mt-0 w-auto`} value=""
                      onChange={(e) => e.target.value && open({ kind: 'milestone', type: m.milestoneType, status: e.target.value })}>
                      <option value="">Update…</option>
                      {['NOT_STARTED', 'IN_PROGRESS', 'DONE', 'BLOCKED', 'WAIVED'].filter((s) => s !== m.status).map((s) => <option key={s} value={s}>{label(s)}</option>)}
                    </select>
                  )}
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}

      {(app.cmsRegistrations.length > 0 || can('MANAGE_CMS_REGISTRATION')) && (
        <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-heading">CMS charger registration</h2>
            <div className="flex flex-wrap items-center gap-2">
              <ManualBadge text="Recorded manually – CMS API not connected" />
              {can('MANAGE_CMS_REGISTRATION') && <button className={secondaryButton} disabled={!p.siteId} title={p.siteId ? undefined : 'Create the commissioning site first'} onClick={() => open({ kind: 'cms-add' })}>Add charger</button>}
            </div>
          </div>
          {app.cmsRegistrations.length === 0 ? (
            <p className="text-xs text-slate-500">No chargers registered yet.</p>
          ) : (
            <ul className="divide-y divide-slate-800">
              {app.cmsRegistrations.map((r) => (
                <li key={r.id} className="flex flex-col gap-2 py-2 sm:flex-row sm:items-center sm:justify-between">
                  <div className="text-xs">
                    <p className="font-mono text-slate-200">{r.chargerCmsId ?? r.chargerId}</p>
                    <p className="text-[11px] text-slate-500">
                      Source: {label(r.verificationSource)}{r.heartbeatVerifiedAt ? ` · heartbeat confirmed ${fmtDateTime(r.heartbeatVerifiedAt)}` : ''}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge status={r.status} size="sm" />
                    {can('MANAGE_CMS_REGISTRATION') && (
                      <select aria-label="Update CMS registration" className={`${inputClass} !mt-0 w-auto`} value=""
                        onChange={(e) => e.target.value && open({ kind: 'cms-update', registrationId: r.id, status: e.target.value })}>
                        <option value="">Update…</option>
                        {['REQUESTED', 'REGISTERED_IN_CMS', 'HEARTBEAT_VERIFIED', 'FAILED'].filter((s) => s !== r.status).map((s) => <option key={s} value={s}>{label(s)}</option>)}
                      </select>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      {report && (
        <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-heading">Activation checks</h2>
            {report.ready ? <StatusBadge status="READY_FOR_ACTIVATION" /> : <span className="text-xs text-amber-400">Not ready</span>}
          </div>
          <ul className="grid gap-2 sm:grid-cols-2">
            {report.checks.map((c) => (
              <li key={c.code} className="flex items-start gap-2 text-xs">
                {c.passed ? <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" /> : <XCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />}
                <span>
                  <span className="text-slate-200">{c.label}</span>
                  {c.detail && <span className="block text-[11px] text-slate-500">{c.detail}</span>}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}

      <DocumentsPanel ownerType="HOST_APPLICATION" ownerId={app.id} title="Application documents"
        canUpload={canHostUpload || (!isHost && canStaffUpload)} uploadTypes={isHost ? hostDocTypes : staffDocTypes} onChanged={load} />

      <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
        <h2 className="mb-3 text-sm font-semibold text-heading">History</h2>
        {history.length === 0 ? (
          <p className="text-xs text-slate-500">No history yet.</p>
        ) : (
          <ol className="space-y-2">
            {history.map((h, i) => (
              <li key={i} className="flex gap-2 text-xs">
                <Circle className="mt-1 h-2.5 w-2.5 shrink-0 fill-current text-primary" />
                <span>
                  <span className="text-slate-200">
                    {label(h.entityType)}: {h.fromStatus ? `${label(h.fromStatus)} → ` : ''}{label(h.toStatus)}
                  </span>
                  <span className="block text-[11px] text-slate-500">{fmtDateTime(h.at)} · {label(h.actorType)}</span>
                  {h.comment && <span className="block whitespace-pre-wrap text-slate-400">{h.comment}</span>}
                </span>
              </li>
            ))}
          </ol>
        )}
      </section>

      <Modal isOpen={dialog !== null} onClose={() => setDialog(null)}
        title={dialog?.kind === 'comment' ? dialog.title : dialog?.kind === 'decide' ? 'ORELSE decision' : dialog?.kind === 'link' ? 'Link DISCOM request'
          : dialog?.kind === 'not-required' ? 'DISCOM approval not required' : dialog?.kind === 'milestone' ? `${label(dialog.type)} → ${label(dialog.status)}`
          : dialog?.kind === 'cms-add' ? 'Add charger to CMS registration' : dialog?.kind === 'cms-update' ? `CMS registration → ${label(dialog.status)}` : ''}
        description={dialog?.kind === 'comment' ? dialog.description : dialog?.kind === 'not-required' ? 'Requires an uploaded DISCOM_EVIDENCE document on this application.'
          : dialog?.kind === 'cms-update' && dialog.status === 'HEARTBEAT_VERIFIED' ? 'Recorded manually: confirm you saw the charger heartbeat in the CMS console.' : undefined}>
        <form className="space-y-3" onSubmit={submitDialog}>
          {error && <Alert kind="error">{error}</Alert>}
          {dialog?.kind === 'decide' && (
            <Field label="Decision">
              <select className={inputClass} required value={choice} onChange={(e) => setChoice(e.target.value)}>
                <option value="">Choose…</option>
                <option value="APPROVE">Approve</option>
                <option value="REJECT">Reject</option>
              </select>
            </Field>
          )}
          {(dialog?.kind === 'link' || dialog?.kind === 'not-required' || dialog?.kind === 'cms-add') && (
            <Field label={dialog.kind === 'link' ? 'DISCOM request' : dialog.kind === 'cms-add' ? 'Charger at this site' : 'Evidence document'}>
              <select className={inputClass} required value={choice} onChange={(e) => setChoice(e.target.value)}>
                <option value="">{options.length ? 'Choose…' : 'Nothing available'}</option>
                {options.map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
              </select>
            </Field>
          )}
          {dialog?.kind === 'link' && !p.discomId && <Alert kind="info">The property has no DISCOM yet. Route it on the property first.</Alert>}
          <Field label={needsComment ? 'Comment (required)' : 'Comment (optional)'}>
            <textarea className={inputClass} rows={3} maxLength={2000} required={needsComment} value={text} onChange={(e) => setText(e.target.value)} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" className={secondaryButton} onClick={() => setDialog(null)}>Cancel</button>
            <button type="submit" className={primaryButton} disabled={busy}>{busy && <Loader2 className="h-4 w-4 animate-spin" />} Confirm</button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
