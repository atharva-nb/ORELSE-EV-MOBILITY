import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, KeyRound, Zap } from 'lucide-react';
import { Invitation, invitationApi } from '../api/invitationApi';
import { Alert, errorMessage, Field, fmtDateTime, inputClass, primaryButton } from '../components/discom/DiscomUi';

const readTokenFromFragment = (): string => {
  const params = new URLSearchParams(window.location.hash.replace(/^#/, ''));
  return params.get('token') ?? '';
};

/** Public page: an invitee chooses their own password. The token never leaves the URL fragment except in request bodies. */
export const ActivateAccountPage: React.FC = () => {
  const [token] = useState<string>(readTokenFromFragment);
  const [invitation, setInvitation] = useState<Invitation | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [done, setDone] = useState(false);

  useEffect(() => {
    // Remove the token from the address bar and history as soon as it has been read.
    if (window.location.hash) window.history.replaceState(null, '', window.location.pathname);
    if (!token) {
      setError('This page needs the full invitation link. Ask your administrator for a new one.');
      setLoading(false);
      return;
    }
    invitationApi
      .inspect(token)
      .then(setInvitation)
      .catch((err) => setError(errorMessage(err, 'This invitation link is invalid, has expired or has already been used.')))
      .finally(() => setLoading(false));
  }, [token]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (password !== confirm) {
      setError('The two passwords do not match.');
      return;
    }
    setSubmitting(true);
    try {
      await invitationApi.accept(token, password);
      setDone(true);
      setPassword('');
      setConfirm('');
    } catch (err) {
      setError(errorMessage(err, 'Could not activate the account.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-950 px-4 py-10">
      <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-xl sm:p-8">
        <div className="mb-5 text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary">
            <Zap className="h-6 w-6 text-white" />
          </div>
          <h1 className="mt-4 text-xl font-bold text-heading">Activate your ORELSE account</h1>
        </div>

        {loading && <p className="text-center text-xs text-slate-400">Checking your invitation…</p>}

        {!loading && done && (
          <div className="space-y-4 text-center">
            <CheckCircle2 className="mx-auto h-10 w-10 text-emerald-400" />
            <p className="text-sm text-slate-300">Your account is active. Sign in with your email and the password you just chose.</p>
            <Link to="/login" className={`${primaryButton} justify-center`}>Go to sign in</Link>
          </div>
        )}

        {!loading && !done && error && !invitation && (
          <div className="space-y-4">
            <Alert kind="error">{error}</Alert>
            <Link to="/login" className="block text-center text-xs text-slate-400 hover:text-slate-200">Back to sign in</Link>
          </div>
        )}

        {!loading && !done && invitation && (
          <form onSubmit={submit} className="space-y-4">
            <dl className="grid grid-cols-3 gap-y-1 rounded-xl border border-slate-800 bg-slate-950/50 p-3 text-xs">
              <dt className="text-slate-400">Name</dt><dd className="col-span-2 text-slate-200">{invitation.fullName}</dd>
              <dt className="text-slate-400">Email</dt><dd className="col-span-2 break-all text-slate-200">{invitation.email}</dd>
              <dt className="text-slate-400">Organization</dt><dd className="col-span-2 text-slate-200">{invitation.organizationName || '—'}</dd>
              <dt className="text-slate-400">Roles</dt><dd className="col-span-2 text-slate-200">{invitation.roleNames.split(',').join(', ')}</dd>
              <dt className="text-slate-400">Link expires</dt><dd className="col-span-2 text-slate-200">{fmtDateTime(invitation.expiresAt)}</dd>
            </dl>
            {error && <Alert kind="error">{error}</Alert>}
            <Field label="Choose a password" hint="10–128 characters, with at least one letter and one digit.">
              <input type="password" autoComplete="new-password" required minLength={10} maxLength={128}
                value={password} onChange={(e) => setPassword(e.target.value)} className={inputClass} />
            </Field>
            <Field label="Repeat the password">
              <input type="password" autoComplete="new-password" required minLength={10} maxLength={128}
                value={confirm} onChange={(e) => setConfirm(e.target.value)} className={inputClass} />
            </Field>
            <button type="submit" disabled={submitting} className={`${primaryButton} w-full justify-center`}>
              <KeyRound className="h-4 w-4" />
              <span>{submitting ? 'Activating…' : 'Activate account'}</span>
            </button>
          </form>
        )}
      </div>
    </div>
  );
};
