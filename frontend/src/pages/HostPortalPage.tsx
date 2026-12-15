import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Building, ChevronRight, Home, Loader2, MapPin, Plus, RefreshCw } from 'lucide-react';
import { HostProfile, HostProfileInput, HostProperty, hostApi, label } from '../api/hostApi';
import { StatusBadge } from '../components/common/StatusBadge';
import { Modal } from '../components/common/Modal';
import { Alert, Field, errorMessage, inputClass, primaryButton, secondaryButton } from '../components/discom/DiscomUi';
import { PropertyForm } from '../components/host/PropertyForm';

const emptyProfile: HostProfileInput = { hostType: 'BUSINESS', legalName: '', contactName: '', contactEmail: '', contactPhone: '' };

/** Host self-service: profile, properties and their application status. Mobile-first single column. */
export const HostPortalPage: React.FC = () => {
  const [profile, setProfile] = useState<HostProfile | null>(null);
  const [properties, setProperties] = useState<HostProperty[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editingProfile, setEditingProfile] = useState(false);
  const [form, setForm] = useState<HostProfileInput>(emptyProfile);
  const [saving, setSaving] = useState(false);
  const [creating, setCreating] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const p = await hostApi.profile();
      setProfile(p);
      setProperties(p ? await hostApi.properties() : []);
      if (!p) setEditingProfile(true);
    } catch (err) {
      setError(errorMessage(err, 'Could not load your host account.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const startEdit = () => {
    if (profile) {
      setForm({
        hostType: profile.hostType, legalName: profile.legalName, contactName: profile.contactName, contactEmail: profile.contactEmail,
        contactPhone: profile.contactPhone, address: profile.address ?? '', city: profile.city ?? '', state: profile.state ?? '',
        pincode: profile.pincode ?? '', gstin: profile.gstin ?? '',
      });
    }
    setEditingProfile(true);
  };

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const clean = Object.fromEntries(Object.entries(form).map(([k, v]) => [k, typeof v === 'string' && v.trim() === '' ? undefined : v])) as HostProfileInput;
      setProfile(await hostApi.saveProfile(clean));
      setEditingProfile(false);
      setNotice('Profile saved.');
      setProperties(await hostApi.properties());
    } catch (err) {
      setError(errorMessage(err, 'Could not save the profile.'));
    } finally {
      setSaving(false);
    }
  };

  const set = (k: keyof HostProfileInput) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setForm({ ...form, [k]: e.target.value });

  if (loading) {
    return (
      <div className="flex items-center gap-2 p-8 text-sm text-slate-400">
        <Loader2 className="h-4 w-4 animate-spin" /> Loading your host account…
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-4xl space-y-5">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 text-xl font-bold text-heading">
            <Home className="h-5 w-5 text-primary" /> Host portal
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Register your properties for EV charging. ORELSE and the electricity distribution company (DISCOM) review each application
            separately; a property only goes live after inspection, installation and charger registration are complete.
          </p>
        </div>
        <button className={secondaryButton} onClick={load} aria-label="Refresh">
          <RefreshCw className="h-3.5 w-3.5" />
        </button>
      </header>

      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-semibold text-heading">Host profile</h2>
          {profile && !editingProfile && <button className={secondaryButton} onClick={startEdit}>Edit</button>}
        </div>
        {!editingProfile && profile ? (
          <dl className="mt-3 grid gap-3 text-xs sm:grid-cols-2">
            <div><dt className="text-slate-500">Name</dt><dd className="text-slate-200">{profile.legalName} ({label(profile.hostType)})</dd></div>
            <div><dt className="text-slate-500">Contact</dt><dd className="text-slate-200">{profile.contactName} · {profile.contactPhone}</dd></div>
            <div><dt className="text-slate-500">Email</dt><dd className="break-all text-slate-200">{profile.contactEmail}</dd></div>
            <div><dt className="text-slate-500">GSTIN</dt><dd className="text-slate-200">{profile.gstin || '—'}</dd></div>
          </dl>
        ) : (
          <form className="mt-3 grid gap-3 sm:grid-cols-2" onSubmit={saveProfile}>
            {!profile && <div className="sm:col-span-2"><Alert kind="info">Complete your profile to register properties.</Alert></div>}
            <Field label="Host type">
              <select className={inputClass} value={form.hostType} onChange={set('hostType')}>
                <option value="BUSINESS">Business</option>
                <option value="INDIVIDUAL">Individual</option>
              </select>
            </Field>
            <Field label="Legal name *"><input className={inputClass} required maxLength={200} value={form.legalName} onChange={set('legalName')} /></Field>
            <Field label="Contact person *"><input className={inputClass} required maxLength={150} value={form.contactName} onChange={set('contactName')} /></Field>
            <Field label="Contact email *"><input className={inputClass} type="email" required value={form.contactEmail} onChange={set('contactEmail')} /></Field>
            <Field label="Contact phone *"><input className={inputClass} type="tel" required value={form.contactPhone} onChange={set('contactPhone')} /></Field>
            <Field label="GSTIN" hint="15 characters, optional"><input className={inputClass} maxLength={15} value={form.gstin ?? ''} onChange={set('gstin')} /></Field>
            <Field label="Address" className="sm:col-span-2"><input className={inputClass} maxLength={500} value={form.address ?? ''} onChange={set('address')} /></Field>
            <Field label="City"><input className={inputClass} value={form.city ?? ''} onChange={set('city')} /></Field>
            <Field label="State"><input className={inputClass} value={form.state ?? ''} onChange={set('state')} /></Field>
            <Field label="PIN code"><input className={inputClass} inputMode="numeric" maxLength={6} value={form.pincode ?? ''} onChange={set('pincode')} /></Field>
            <div className="flex items-end justify-end gap-2 sm:col-span-2">
              {profile && <button type="button" className={secondaryButton} onClick={() => setEditingProfile(false)}>Cancel</button>}
              <button type="submit" className={primaryButton} disabled={saving}>
                {saving && <Loader2 className="h-4 w-4 animate-spin" />} Save profile
              </button>
            </div>
          </form>
        )}
      </section>

      {profile && (
        <section className="space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-sm font-semibold text-heading">My properties</h2>
            <button className={primaryButton} onClick={() => setCreating(true)}>
              <Plus className="h-4 w-4" /> Add property
            </button>
          </div>
          {properties.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-700 p-8 text-center text-xs text-slate-400">
              <Building className="mx-auto mb-2 h-6 w-6 text-slate-500" />
              No properties yet. Add your first property to start an application.
            </div>
          ) : (
            <ul className="space-y-2">
              {properties.map((p) => {
                const missing = p.documentRequirements.filter((r) => r.mandatory && !r.currentStatus).length;
                return (
                  <li key={p.id}>
                    <Link to={`/host/properties/${p.id}`}
                      className="flex items-center gap-3 rounded-xl border border-slate-800 bg-slate-900 p-4 transition hover:border-primary">
                      <MapPin className="h-5 w-5 shrink-0 text-primary" />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-medium text-heading">{p.name}</p>
                        <p className="truncate text-xs text-slate-400">{label(p.propertyType)} · {p.city} {p.pincode}</p>
                        <div className="mt-2 flex flex-wrap gap-2">
                          <StatusBadge status={p.status} size="sm" />
                          {p.latestApplicationStatus && <StatusBadge status={p.latestApplicationStatus} size="sm" />}
                          {missing > 0 && <span className="text-[11px] text-amber-400">{missing} mandatory document{missing > 1 ? 's' : ''} missing</span>}
                        </div>
                      </div>
                      <ChevronRight className="h-4 w-4 text-slate-500" />
                    </Link>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      )}

      <Modal isOpen={creating} onClose={() => setCreating(false)} title="Add property" maxWidth="2xl"
        description="ORELSE routes the property to its DISCOM region from the PIN code where possible.">
        <PropertyForm submitLabel="Register property" onCancel={() => setCreating(false)}
          onSubmit={async (body) => {
            const p = await hostApi.createProperty(body);
            setCreating(false);
            setNotice(`${p.name} registered. Upload the mandatory documents next.`);
            setProperties(await hostApi.properties());
          }} />
      </Modal>
    </div>
  );
};
