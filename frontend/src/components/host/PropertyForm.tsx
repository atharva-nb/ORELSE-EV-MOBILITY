import React, { useState } from 'react';
import { Crosshair, Loader2 } from 'lucide-react';
import { HostProperty, HostPropertyInput, PROPERTY_TYPES, label } from '../../api/hostApi';
import { Alert, Field, errorMessage, inputClass, primaryButton, secondaryButton } from '../discom/DiscomUi';

interface Props {
  initial?: HostProperty;
  submitLabel: string;
  onSubmit: (body: HostPropertyInput) => Promise<void>;
  onCancel: () => void;
}

type FormState = Record<keyof HostPropertyInput, string>;

const toForm = (p?: HostProperty): FormState => ({
  name: p?.name ?? '',
  propertyType: p?.propertyType ?? 'SHOPPING_MALL',
  address: p?.address ?? '',
  city: p?.city ?? '',
  state: p?.state ?? '',
  pincode: p?.pincode ?? '',
  latitude: p ? String(p.latitude) : '',
  longitude: p ? String(p.longitude) : '',
  parkingTotal: p ? String(p.parkingTotal) : '',
  parkingOffered: p ? String(p.parkingOffered) : '',
  ownershipBasis: p?.ownershipBasis ?? 'OWNED',
  expectedCapacityKw: p?.expectedCapacityKw != null ? String(p.expectedCapacityKw) : '',
  preferredChargerType: p?.preferredChargerType ?? '',
  preferredPowerKw: p?.preferredPowerKw != null ? String(p.preferredPowerKw) : '',
  existingConsumerNumber: p?.existingConsumerNumber ?? '',
  existingSanctionedLoadKw: p?.existingSanctionedLoadKw != null ? String(p.existingSanctionedLoadKw) : '',
});

const num = (s: string) => (s.trim() === '' ? null : Number(s));

/** Property details form. Validation mirrors the backend; the backend remains authoritative. */
export const PropertyForm: React.FC<Props> = ({ initial, submitLabel, onSubmit, onCancel }) => {
  const [f, setF] = useState<FormState>(toForm(initial));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [locating, setLocating] = useState(false);

  const set = (k: keyof FormState) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setF({ ...f, [k]: e.target.value });

  const useLocation = () => {
    if (!navigator.geolocation) {
      setError('Location is not available in this browser; enter coordinates manually.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setF((cur) => ({ ...cur, latitude: pos.coords.latitude.toFixed(6), longitude: pos.coords.longitude.toFixed(6) }));
        setLocating(false);
      },
      () => {
        setError('Location permission was denied; enter coordinates manually.');
        setLocating(false);
      },
      { timeout: 10000 },
    );
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (Number(f.parkingOffered) > Number(f.parkingTotal)) {
      setError('Parking spaces offered cannot exceed the total parking spaces.');
      return;
    }
    setSaving(true);
    try {
      await onSubmit({
        name: f.name.trim(), propertyType: f.propertyType as HostPropertyInput['propertyType'], address: f.address.trim(), city: f.city.trim(),
        state: f.state.trim(), pincode: f.pincode.trim(), latitude: Number(f.latitude), longitude: Number(f.longitude),
        parkingTotal: Number(f.parkingTotal), parkingOffered: Number(f.parkingOffered),
        ownershipBasis: f.ownershipBasis as HostPropertyInput['ownershipBasis'], expectedCapacityKw: num(f.expectedCapacityKw),
        preferredChargerType: (f.preferredChargerType || null) as HostPropertyInput['preferredChargerType'], preferredPowerKw: num(f.preferredPowerKw),
        existingConsumerNumber: f.existingConsumerNumber.trim() || null, existingSanctionedLoadKw: num(f.existingSanctionedLoadKw),
      });
    } catch (err) {
      setError(errorMessage(err, 'Could not save the property.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="grid gap-3 sm:grid-cols-2" onSubmit={submit}>
      {error && <div className="sm:col-span-2"><Alert kind="error">{error}</Alert></div>}
      <Field label="Property name *"><input className={inputClass} required maxLength={200} value={f.name} onChange={set('name')} /></Field>
      <Field label="Property type *">
        <select className={inputClass} value={f.propertyType} onChange={set('propertyType')}>
          {PROPERTY_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}
        </select>
      </Field>
      <Field label="Full address *" className="sm:col-span-2"><input className={inputClass} required maxLength={500} value={f.address} onChange={set('address')} /></Field>
      <Field label="City *"><input className={inputClass} required value={f.city} onChange={set('city')} /></Field>
      <Field label="State *"><input className={inputClass} required value={f.state} onChange={set('state')} /></Field>
      <Field label="PIN code *"><input className={inputClass} required inputMode="numeric" pattern="[1-9][0-9]{5}" maxLength={6} value={f.pincode} onChange={set('pincode')} /></Field>
      <div className="flex items-end">
        <button type="button" className={secondaryButton} onClick={useLocation} disabled={locating}>
          {locating ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Crosshair className="h-3.5 w-3.5" />} Use my current location
        </button>
      </div>
      <Field label="Latitude *"><input className={inputClass} required type="number" step="0.000001" min={-90} max={90} value={f.latitude} onChange={set('latitude')} /></Field>
      <Field label="Longitude *"><input className={inputClass} required type="number" step="0.000001" min={-180} max={180} value={f.longitude} onChange={set('longitude')} /></Field>
      <Field label="Total parking spaces *"><input className={inputClass} required type="number" min={1} value={f.parkingTotal} onChange={set('parkingTotal')} /></Field>
      <Field label="Spaces offered for charging *"><input className={inputClass} required type="number" min={1} value={f.parkingOffered} onChange={set('parkingOffered')} /></Field>
      <Field label="Ownership *">
        <select className={inputClass} value={f.ownershipBasis} onChange={set('ownershipBasis')}>
          <option value="OWNED">Owned</option>
          <option value="LEASED">Leased</option>
          <option value="AUTHORIZED">Authorized by owner</option>
        </select>
      </Field>
      <Field label="Expected charging capacity (kW)"><input className={inputClass} type="number" min={0.1} step="0.1" value={f.expectedCapacityKw} onChange={set('expectedCapacityKw')} /></Field>
      <Field label="Preferred charger type">
        <select className={inputClass} value={f.preferredChargerType} onChange={set('preferredChargerType')}>
          <option value="">No preference</option>
          <option value="AC">AC</option>
          <option value="DC">DC</option>
          <option value="BOTH">AC and DC</option>
        </select>
      </Field>
      <Field label="Preferred charger power (kW)"><input className={inputClass} type="number" min={0.1} step="0.1" value={f.preferredPowerKw} onChange={set('preferredPowerKw')} /></Field>
      <Field label="Existing electricity consumer number"><input className={inputClass} maxLength={50} value={f.existingConsumerNumber} onChange={set('existingConsumerNumber')} /></Field>
      <Field label="Existing sanctioned load (kW)"><input className={inputClass} type="number" min={0.001} step="0.001" value={f.existingSanctionedLoadKw} onChange={set('existingSanctionedLoadKw')} /></Field>
      <div className="flex justify-end gap-2 sm:col-span-2">
        <button type="button" className={secondaryButton} onClick={onCancel}>Cancel</button>
        <button type="submit" className={primaryButton} disabled={saving}>
          {saving && <Loader2 className="h-4 w-4 animate-spin" />} {submitLabel}
        </button>
      </div>
    </form>
  );
};
