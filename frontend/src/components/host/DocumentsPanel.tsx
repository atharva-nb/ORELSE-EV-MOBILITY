import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Download, FileText, History, Loader2, RefreshCw, ShieldCheck, Upload, XCircle } from 'lucide-react';
import { DocumentInfo, DocumentRequirement, DocumentType, documentsApi, label } from '../../api/hostApi';
import { StatusBadge } from '../common/StatusBadge';
import { Alert, errorMessage, fmtDateTime, inputClass, primaryButton, secondaryButton, tableClass, theadClass, rowClass } from '../discom/DiscomUi';
import { Modal } from '../common/Modal';

interface Props {
  ownerType: 'HOST_PROPERTY' | 'HOST_APPLICATION' | 'ELECTRICITY_CONNECTION';
  ownerId: string;
  /** Whether the caller may upload new documents here (the backend decides again on every request). */
  canUpload: boolean;
  /** Restrict the upload picker to these document types (e.g. host-only types on an application). */
  uploadTypes?: string[];
  requirements?: DocumentRequirement[];
  onChanged?: () => void;
  title?: string;
}

const fmtSize = (n: number) => (n > 1024 * 1024 ? `${(n / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1024))} KB`);

/**
 * Private documents of one owner. Files are streamed through the authenticated API; no public URL is ever shown.
 * Buttons follow the per-document allowedActions returned by the backend.
 */
export const DocumentsPanel: React.FC<Props> = ({ ownerType, ownerId, canUpload, uploadTypes, requirements, onChanged, title = 'Documents' }) => {
  const [docs, setDocs] = useState<DocumentInfo[]>([]);
  const [types, setTypes] = useState<DocumentType[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [uploadType, setUploadType] = useState('');
  const [rejecting, setRejecting] = useState<DocumentInfo | null>(null);
  const [reason, setReason] = useState('');
  const [history, setHistory] = useState<{ doc: DocumentInfo; rows: Awaited<ReturnType<typeof documentsApi.history>> } | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const replaceRef = useRef<HTMLInputElement>(null);
  const [replaceTarget, setReplaceTarget] = useState<DocumentInfo | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [d, t] = await Promise.all([documentsApi.list(ownerType, ownerId), canUpload ? documentsApi.types(ownerType) : Promise.resolve([])]);
      setDocs(d);
      const allowed = uploadTypes ? t.filter((x) => uploadTypes.includes(x.code)) : t;
      setTypes(allowed);
      setUploadType((cur) => cur || allowed[0]?.code || '');
    } catch (err) {
      setError(errorMessage(err, 'Could not load documents.'));
    } finally {
      setLoading(false);
    }
  }, [ownerType, ownerId, canUpload, uploadTypes]);

  useEffect(() => {
    load();
  }, [load]);

  const run = async (key: string, fn: () => Promise<unknown>, ok: string) => {
    setBusy(key);
    setError(null);
    setNotice(null);
    try {
      await fn();
      setNotice(ok);
      await load();
      onChanged?.();
    } catch (err) {
      setError(errorMessage(err, 'The action failed.'));
    } finally {
      setBusy(null);
    }
  };

  const onPick = (e: React.ChangeEvent<HTMLInputElement>) => {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (f && uploadType) run('upload', () => documentsApi.upload(ownerType, ownerId, uploadType, f), `${f.name} uploaded.`);
  };

  const onReplace = (e: React.ChangeEvent<HTMLInputElement>) => {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (f && replaceTarget) run(`replace-${replaceTarget.id}`, () => documentsApi.replace(replaceTarget.id, f), `New version of ${label(replaceTarget.documentTypeCode)} uploaded.`);
  };

  const accept = types.find((t) => t.code === uploadType)?.acceptedFormats ?? [];
  const acceptAttr = accept.map((f) => (f === 'PDF' ? '.pdf,application/pdf' : f === 'PNG' ? '.png,image/png' : '.jpg,.jpeg,image/jpeg')).join(',');

  return (
    <section className="space-y-3 rounded-xl border border-slate-800 bg-slate-900 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-semibold text-heading">{title}</h3>
        <button className={secondaryButton} onClick={load} disabled={loading} aria-label="Refresh documents">
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {requirements && requirements.length > 0 && (
        <ul className="grid gap-2 sm:grid-cols-2">
          {requirements.map((r) => (
            <li key={r.documentTypeCode} className="flex items-center justify-between gap-2 rounded-lg border border-slate-800 px-3 py-2 text-xs">
              <span className="text-slate-300">
                {label(r.documentTypeCode)} {r.mandatory ? <span className="text-rose-400">*</span> : <span className="text-slate-500">(optional)</span>}
              </span>
              {r.currentStatus ? <StatusBadge status={r.currentStatus} /> : <span className="text-slate-500">Missing</span>}
            </li>
          ))}
        </ul>
      )}

      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      {canUpload && types.length > 0 && (
        <div className="flex flex-col gap-2 sm:flex-row sm:items-end">
          <label className="block flex-1">
            <span className="block text-xs font-medium text-slate-300">Document type</span>
            <select className={inputClass} value={uploadType} onChange={(e) => setUploadType(e.target.value)}>
              {types.map((t) => (
                <option key={t.code} value={t.code}>
                  {label(t.code)} ({t.acceptedFormats.join(', ')})
                </option>
              ))}
            </select>
          </label>
          <input ref={fileRef} type="file" className="hidden" accept={acceptAttr} onChange={onPick} />
          <button className={primaryButton} onClick={() => fileRef.current?.click()} disabled={busy !== null || !uploadType}>
            {busy === 'upload' ? <Loader2 className="h-4 w-4 animate-spin" /> : <Upload className="h-4 w-4" />} Upload file
          </button>
        </div>
      )}
      {canUpload && <p className="text-[11px] text-slate-500">PDF, PNG or JPEG up to 25 MB. Files are stored privately; malware scanning is not yet integrated.</p>}
      <input ref={replaceRef} type="file" className="hidden" accept=".pdf,.png,.jpg,.jpeg" onChange={onReplace} />

      {loading ? (
        <div className="flex items-center gap-2 py-6 text-xs text-slate-400">
          <Loader2 className="h-4 w-4 animate-spin" /> Loading documents…
        </div>
      ) : docs.length === 0 ? (
        <p className="py-6 text-center text-xs text-slate-500">No documents yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className={tableClass}>
            <thead className={theadClass}>
              <tr>
                <th className="py-2 pr-3">Type</th>
                <th className="py-2 pr-3">File</th>
                <th className="py-2 pr-3">Status</th>
                <th className="py-2 pr-3">Uploaded</th>
                <th className="py-2 text-right">Actions</th>
              </tr>
            </thead>
            <tbody>
              {docs.map((d) => (
                <tr key={d.id} className={rowClass}>
                  <td className="py-2 pr-3 text-slate-200">{label(d.documentTypeCode)}</td>
                  <td className="py-2 pr-3 text-slate-300">
                    <span className="inline-flex items-center gap-1">
                      <FileText className="h-3.5 w-3.5 text-slate-500" />
                      <span className="max-w-[14rem] truncate">{d.originalFilename}</span>
                    </span>
                    <span className="block text-[11px] text-slate-500">
                      v{d.versionNo} · {fmtSize(d.sizeBytes)} · scan: {label(d.scanStatus)}
                    </span>
                  </td>
                  <td className="py-2 pr-3">
                    <StatusBadge status={d.status} />
                    {d.rejectionReason && <span className="mt-1 block text-[11px] text-rose-400">{d.rejectionReason}</span>}
                  </td>
                  <td className="py-2 pr-3 text-slate-400">{fmtDateTime(d.uploadedAt)}</td>
                  <td className="py-2 text-right">
                    <div className="inline-flex flex-wrap justify-end gap-1">
                      <button className={secondaryButton} title="Download" aria-label={`Download ${d.originalFilename}`}
                        onClick={() => run(`dl-${d.id}`, () => documentsApi.download(d), 'Download started.')}>
                        <Download className="h-3.5 w-3.5" />
                      </button>
                      <button className={secondaryButton} title="Version history" aria-label="Version history"
                        onClick={async () => {
                          try {
                            setHistory({ doc: d, rows: await documentsApi.history(d.id) });
                          } catch (err) {
                            setError(errorMessage(err, 'Could not load history.'));
                          }
                        }}>
                        <History className="h-3.5 w-3.5" />
                      </button>
                      {d.allowedActions.includes('REPLACE') && (
                        <button className={secondaryButton} disabled={busy !== null}
                          onClick={() => { setReplaceTarget(d); replaceRef.current?.click(); }}>
                          Replace
                        </button>
                      )}
                      {d.allowedActions.includes('VERIFY') && (
                        <button className={secondaryButton} disabled={busy !== null}
                          onClick={() => run(`v-${d.id}`, () => documentsApi.verify(d.id), `${label(d.documentTypeCode)} verified.`)}>
                          <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" /> Verify
                        </button>
                      )}
                      {d.allowedActions.includes('REJECT') && (
                        <button className={secondaryButton} disabled={busy !== null} onClick={() => { setRejecting(d); setReason(''); }}>
                          <XCircle className="h-3.5 w-3.5 text-rose-400" /> Reject
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <Modal isOpen={rejecting !== null} onClose={() => setRejecting(null)} title="Reject document"
        description="The host sees this reason and can upload a new version.">
        <form className="space-y-3" onSubmit={(e) => {
          e.preventDefault();
          if (rejecting) run(`r-${rejecting.id}`, () => documentsApi.reject(rejecting.id, reason.trim()), 'Document rejected.').then(() => setRejecting(null));
        }}>
          <textarea className={inputClass} rows={3} maxLength={1000} required value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Reason" />
          <div className="flex justify-end gap-2">
            <button type="button" className={secondaryButton} onClick={() => setRejecting(null)}>Cancel</button>
            <button type="submit" className={primaryButton} disabled={!reason.trim() || busy !== null}>Reject</button>
          </div>
        </form>
      </Modal>

      <Modal isOpen={history !== null} onClose={() => setHistory(null)} title="Document history"
        description={history ? `${label(history.doc.documentTypeCode)} — all versions` : undefined}>
        <ol className="space-y-2 text-xs">
          {history?.rows.map((h, i) => (
            <li key={i} className="rounded-lg border border-slate-800 p-2">
              <span className="font-medium text-heading">v{h.versionNo}: {h.fromStatus ? `${label(h.fromStatus)} → ` : ''}{label(h.toStatus)}</span>
              <span className="block text-slate-400">{fmtDateTime(h.at)} · {label(h.actorType)}</span>
              {h.comment && <span className="block text-slate-300">{h.comment}</span>}
            </li>
          ))}
        </ol>
      </Modal>
    </section>
  );
};
