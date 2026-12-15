import React, { useCallback, useEffect, useState } from 'react';
import { Copy, RefreshCw, Send, XCircle } from 'lucide-react';
import { Modal } from '../common/Modal';
import { StatusBadge } from '../common/StatusBadge';
import { activationLink, Invitation, invitationApi } from '../../api/invitationApi';
import { Alert, errorMessage, fmtDateTime, inputClass, rowClass, secondaryButton, tableClass, theadClass } from '../discom/DiscomUi';

/** Shows a freshly issued activation link once. The link is not kept anywhere after the dialog closes. */
export const InvitationLinkModal: React.FC<{ invitation: Invitation | null; onClose: () => void }> = ({ invitation, onClose }) => {
  const [copied, setCopied] = useState(false);
  const link = invitation?.activationToken ? activationLink(invitation.activationToken) : '';
  useEffect(() => setCopied(false), [invitation]);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(link);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  };
  return (
    <Modal isOpen={!!invitation} onClose={onClose} title="Invitation created" description={invitation ? `For ${invitation.email}` : ''}>
      <div className="space-y-3 text-xs">
        <Alert kind="info">
          Send this link to the person yourself (no email service is configured). It is shown <strong>only once</strong>,
          works once, and expires {invitation ? fmtDateTime(invitation.expiresAt) : ''}. The person chooses their own password.
        </Alert>
        <div className="flex gap-2">
          <input readOnly aria-label="Activation link" value={link} className={`${inputClass} font-mono`} onFocus={(e) => e.target.select()} />
          <button type="button" onClick={copy} className={secondaryButton}>
            <Copy className="h-3.5 w-3.5" />
            <span>{copied ? 'Copied' : 'Copy'}</span>
          </button>
        </div>
        <div className="flex justify-end">
          <button type="button" onClick={onClose} className={secondaryButton}>Done</button>
        </div>
      </div>
    </Modal>
  );
};

export const InvitationsPanel: React.FC<{ canManage: boolean; reloadKey: number; onChanged: () => void }> = ({ canManage, reloadKey, onChanged }) => {
  const [items, setItems] = useState<Invitation[]>([]);
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [issued, setIssued] = useState<Invitation | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await invitationApi.list({ status: status || undefined, page, size: 20 });
      setItems(res.content);
      setTotalPages(Math.max(res.totalPages, 1));
    } catch (err) {
      setError(errorMessage(err, 'Failed to load invitations.'));
    } finally {
      setLoading(false);
    }
  }, [status, page]);

  useEffect(() => {
    load();
  }, [load, reloadKey]);

  const act = async (inv: Invitation, action: 'revoke' | 'resend') => {
    if (action === 'revoke' && !window.confirm(`Revoke the invitation for ${inv.email}? The link will stop working.`)) return;
    setBusyId(inv.id);
    setError(null);
    setNotice(null);
    try {
      if (action === 'revoke') {
        await invitationApi.revoke(inv.id);
        setNotice(`Invitation for ${inv.email} revoked.`);
      } else {
        setIssued(await invitationApi.resend(inv.id));
        setNotice(`New invitation link issued for ${inv.email}. The previous link no longer works.`);
      }
      await load();
      onChanged();
    } catch (err) {
      setError(errorMessage(err, `Failed to ${action} invitation.`));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-3">
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      <div className="flex flex-wrap items-center gap-2">
        <select aria-label="Invitation status" value={status} onChange={(e) => { setPage(0); setStatus(e.target.value); }} className={`${inputClass} w-44`}>
          <option value="">All statuses</option>
          <option value="PENDING">Pending</option>
          <option value="ACCEPTED">Accepted</option>
          <option value="REVOKED">Revoked</option>
          <option value="EXPIRED">Expired</option>
        </select>
        <button type="button" onClick={load} className={secondaryButton}>
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
          <span>Refresh</span>
        </button>
      </div>
      <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/40">
        <table className={tableClass}>
          <thead className={theadClass}>
            <tr>
              <th className="p-3">Invitee</th>
              <th className="p-3">Organization</th>
              <th className="p-3">Roles</th>
              <th className="p-3">Status</th>
              <th className="p-3">Expires</th>
              {canManage && <th className="p-3 text-right">Actions</th>}
            </tr>
          </thead>
          <tbody>
            {loading && items.length === 0 ? (
              <tr><td colSpan={6} className="p-6 text-center text-slate-400">Loading invitations…</td></tr>
            ) : items.length === 0 ? (
              <tr><td colSpan={6} className="p-6 text-center text-slate-400">No invitations{status ? ` with status ${status.toLowerCase()}` : ''}.</td></tr>
            ) : (
              items.map((inv) => (
                <tr key={inv.id} className={rowClass}>
                  <td className="p-3">
                    <div className="font-medium text-slate-200">{inv.fullName || '—'}</div>
                    <div className="text-slate-400">{inv.email}</div>
                  </td>
                  <td className="p-3 text-slate-300">{inv.organizationName || '—'}</td>
                  <td className="p-3 text-slate-300">{inv.roleNames.split(',').join(', ')}</td>
                  <td className="p-3"><StatusBadge status={inv.status} /></td>
                  <td className="p-3 text-slate-400">{fmtDateTime(inv.status === 'ACCEPTED' ? inv.acceptedAt : inv.expiresAt)}</td>
                  {canManage && (
                    <td className="p-3">
                      <div className="flex justify-end gap-2">
                        {inv.status === 'PENDING' && (
                          <button type="button" disabled={busyId === inv.id} onClick={() => act(inv, 'revoke')} className={secondaryButton}>
                            <XCircle className="h-3.5 w-3.5" /><span>Revoke</span>
                          </button>
                        )}
                        {inv.status !== 'ACCEPTED' && (
                          <button type="button" disabled={busyId === inv.id} onClick={() => act(inv, 'resend')} className={secondaryButton}>
                            <Send className="h-3.5 w-3.5" /><span>New link</span>
                          </button>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
      {totalPages > 1 && (
        <div className="flex items-center justify-end gap-2 text-xs text-slate-400">
          <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)} className={secondaryButton}>Previous</button>
          <span>Page {page + 1} of {totalPages}</span>
          <button type="button" disabled={page + 1 >= totalPages} onClick={() => setPage(page + 1)} className={secondaryButton}>Next</button>
        </div>
      )}
      <InvitationLinkModal invitation={issued} onClose={() => setIssued(null)} />
    </div>
  );
};
