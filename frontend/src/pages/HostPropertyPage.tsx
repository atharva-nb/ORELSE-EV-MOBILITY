import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, FileCheck2, Loader2, Pencil, Send } from 'lucide-react';
import { HostProperty, hostApi, label } from '../api/hostApi';
import { discomApi, electricityApi, Discom, DiscomRegion, ElectricityConnection } from '../api/discomApi';
import { StatusBadge } from '../components/common/StatusBadge';
import { Modal } from '../components/common/Modal';
import { Alert, Field, ManualBadge, errorMessage, inputClass, primaryButton, secondaryButton } from '../components/discom/DiscomUi';
import { DocumentsPanel } from '../components/host/DocumentsPanel';
import { PropertyForm } from '../components/host/PropertyForm';
import { useAuth } from '../context/AuthContext';

const Row: React.FC<{ k: string; v: React.ReactNode }> = ({ k, v }) => (
  <div>
    <dt className="text-slate-500">{k}</dt>
    <dd className="break-words text-slate-200">{v ?? '—'}</dd>
  </div>
);

/** One property: details, electricity routing, documents and its application. Used by hosts and by staff. */
export const HostPropertyPage: React.FC = () => {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const { hasRole, hasPermission } = useAuth();
  const isHost = hasRole('HOST');
  const canRoute = !isHost && hasPermission('ELEC_CONNECTION_MANAGE');
  const [routing, setRouting] = useState(false);
  const [p, setP] = useState<HostProperty | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setError(null);
    try {
      setP(await hostApi.property(id));
    } catch (err) {
      setError(errorMessage(err, 'Could not load the property.'));
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const startApplication = async () => {
    if (!p) return;
    setBusy(true);
    setError(null);
    try {
      const app = await hostApi.createApplication(p.id);
      navigate(`/host-applications/${app.id}`);
    } catch (err) {
      setError(errorMessage(err, 'Could not create the application.'));
      setBusy(false);
    }
  };

  if (loading) {
    return <div className="flex items-center gap-2 p-8 text-sm text-slate-400"><Loader2 className="h-4 w-4 animate-spin" /> Loading property…</div>;
  }
  if (!p) {
    return (
      <div className="mx-auto max-w-3xl space-y-3">
        <Link to={isHost ? '/host' : '/host-applications'} className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-heading"><ArrowLeft className="h-3.5 w-3.5" /> Back</Link>
        <Alert kind="error">{error ?? 'Property not found.'}</Alert>
      </div>
    );
  }

  const missing = p.documentRequirements.filter((r) => r.mandatory && !r.currentStatus);
  const latestOpen = p.latestApplicationStatus && !['REJECTED', 'WITHDRAWN', 'CANCELLED'].includes(p.latestApplicationStatus);

  return (
    <div className="mx-auto max-w-4xl space-y-4">
      <Link to={isHost ? '/host' : '/host-applications'} className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-heading">
        <ArrowLeft className="h-3.5 w-3.5" /> {isHost ? 'My properties' : 'Host applications'}
      </Link>
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 className="truncate text-xl font-bold text-heading">{p.name}</h1>
          <p className="text-xs text-slate-400">{label(p.propertyType)} · {p.address}, {p.city}, {p.state} {p.pincode}</p>
          <div className="mt-2 flex flex-wrap gap-2">
            <StatusBadge status={p.status} />
            {p.siteStatus && <span className="text-xs text-slate-400">Site: <StatusBadge status={p.siteStatus} size="sm" /></span>}
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          {isHost && p.editable && <button className={secondaryButton} onClick={() => setEditing(true)}><Pencil className="h-3.5 w-3.5" /> Edit</button>}
          {p.latestApplicationId && (
            <Link className={secondaryButton} to={`/host-applications/${p.latestApplicationId}`}><FileCheck2 className="h-3.5 w-3.5" /> View application</Link>
          )}
          {isHost && !latestOpen && (
            <button className={primaryButton} onClick={startApplication} disabled={busy}>
              {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />} Start application
            </button>
          )}
        </div>
      </header>

      {error && <Alert kind="error">{error}</Alert>}
      {isHost && missing.length > 0 && (
        <Alert kind="info">Upload the mandatory documents ({missing.map((m) => label(m.documentTypeCode)).join(', ')}) before submitting an application.</Alert>
      )}

      <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
        <h2 className="mb-3 text-sm font-semibold text-heading">Property details</h2>
        <dl className="grid gap-3 text-xs sm:grid-cols-3">
          <Row k="Coordinates" v={`${p.latitude}, ${p.longitude}`} />
          <Row k="Parking" v={`${p.parkingOffered} of ${p.parkingTotal} spaces offered`} />
          <Row k="Ownership" v={label(p.ownershipBasis)} />
          <Row k="Expected capacity" v={p.expectedCapacityKw != null ? `${p.expectedCapacityKw} kW` : '—'} />
          <Row k="Preferred charger" v={p.preferredChargerType ? `${p.preferredChargerType}${p.preferredPowerKw ? ` · ${p.preferredPowerKw} kW` : ''}` : '—'} />
          <Row k="Site" v={p.siteName ?? 'Not created'} />
        </dl>
      </section>

      <section className="rounded-xl border border-slate-800 bg-slate-900 p-4">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-sm font-semibold text-heading">Electricity</h2>
          <div className="flex flex-wrap items-center gap-2">
            <ManualBadge text="Recorded manually – no DISCOM system connected" />
            {canRoute && <button className={secondaryButton} onClick={() => setRouting(true)}>Set DISCOM / connection</button>}
          </div>
        </div>
        <dl className="grid gap-3 text-xs sm:grid-cols-3">
          <Row k="DISCOM" v={p.discomCode ?? 'Not routed yet'} />
          <Row k="Region" v={p.discomRegionName} />
          <Row k="Consumer number (host-stated)" v={p.existingConsumerNumber} />
          <Row k="Sanctioned load (host-stated)" v={p.existingSanctionedLoadKw != null ? `${p.existingSanctionedLoadKw} kW` : '—'} />
          <Row k="Linked connection" v={p.electricityConsumerNumber} />
          <Row k="Connection sanctioned load" v={p.connectionSanctionedLoadKw != null ? `${p.connectionSanctionedLoadKw} kW` : '—'} />
        </dl>
      </section>

      <DocumentsPanel ownerType="HOST_PROPERTY" ownerId={p.id} canUpload={isHost && p.editable} requirements={p.documentRequirements} onChanged={load}
        title="Property documents" />

      {canRoute && (
        <Modal isOpen={routing} onClose={() => setRouting(false)} title="DISCOM and electricity connection"
          description="Route the property to a DISCOM region and, once it exists, link the electricity connection.">
          <ElectricityForm property={p} onCancel={() => setRouting(false)}
            onSaved={(np) => { setP(np); setRouting(false); }} />
        </Modal>
      )}

      <Modal isOpen={editing} onClose={() => setEditing(false)} title="Edit property" maxWidth="2xl">
        <PropertyForm initial={p} submitLabel="Save changes" onCancel={() => setEditing(false)}
          onSubmit={async (body) => {
            setP(await hostApi.updateProperty(p.id, body));
            setEditing(false);
          }} />
      </Modal>
    </div>
  );
};

const ElectricityForm: React.FC<{ property: HostProperty; onCancel: () => void; onSaved: (p: HostProperty) => void }> = ({ property, onCancel, onSaved }) => {
  const [discoms, setDiscoms] = useState<Discom[]>([]);
  const [regions, setRegions] = useState<DiscomRegion[]>([]);
  const [connections, setConnections] = useState<ElectricityConnection[]>([]);
  const [discomId, setDiscomId] = useState(property.discomId ?? '');
  const [regionId, setRegionId] = useState(property.discomRegionId ?? '');
  const [connectionId, setConnectionId] = useState(property.electricityConnectionId ?? '');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    discomApi.list().then(setDiscoms).catch((err) => setError(errorMessage(err, 'Could not load DISCOMs.')));
  }, []);
  useEffect(() => {
    if (!discomId) { setRegions([]); setConnections([]); return; }
    discomApi.regions(discomId).then(setRegions).catch(() => setRegions([]));
    electricityApi.list({ discomId, size: 100 }).then((pg) => setConnections(pg.content)).catch(() => setConnections([]));
  }, [discomId]);

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      onSaved(await hostApi.setElectricity(property.id, { discomId: discomId || null, regionId: regionId || null, electricityConnectionId: connectionId || null }));
    } catch (err) {
      setError(errorMessage(err, 'Could not save.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="space-y-3" onSubmit={save}>
      {error && <Alert kind="error">{error}</Alert>}
      <Field label="DISCOM">
        <select className={inputClass} value={discomId} onChange={(e) => { setDiscomId(e.target.value); setRegionId(''); setConnectionId(''); }}>
          <option value="">Not set</option>
          {discoms.map((d) => <option key={d.id} value={d.id}>{d.code} · {d.name}</option>)}
        </select>
      </Field>
      <Field label="Region">
        <select className={inputClass} value={regionId} onChange={(e) => setRegionId(e.target.value)} disabled={!discomId}>
          <option value="">Not set</option>
          {regions.map((r) => <option key={r.id} value={r.id}>{r.code} · {r.name}</option>)}
        </select>
      </Field>
      <Field label="Electricity connection" hint="Only connections of the selected DISCOM in your organization are listed.">
        <select className={inputClass} value={connectionId} onChange={(e) => setConnectionId(e.target.value)} disabled={!discomId}>
          <option value="">Not linked</option>
          {connections.map((c) => <option key={c.id} value={c.id}>{c.consumerNumber}</option>)}
        </select>
      </Field>
      <div className="flex justify-end gap-2">
        <button type="button" className={secondaryButton} onClick={onCancel}>Cancel</button>
        <button type="submit" className={primaryButton} disabled={saving}>{saving && <Loader2 className="h-4 w-4 animate-spin" />} Save</button>
      </div>
    </form>
  );
};
