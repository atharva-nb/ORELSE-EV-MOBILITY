import React from 'react';
import { Link } from 'react-router-dom';
import { BatteryCharging, Building2, ClipboardCheck, FileText, Mail, PlugZap, ShieldCheck, Zap } from 'lucide-react';

const steps = [
  { icon: Mail, title: 'Invitation', text: 'ORELSE sends you an invitation to create your host account.' },
  { icon: Building2, title: 'Register properties', text: 'Add each property with its location, parking and electricity details.' },
  { icon: FileText, title: 'Upload documents', text: 'Ownership or authorization proof, an electricity bill and photographs.' },
  { icon: ClipboardCheck, title: 'Two approvals', text: 'ORELSE and the DISCOM each review the application independently.' },
  { icon: PlugZap, title: 'Inspection & installation', text: 'Site inspection, installation, commissioning and charger registration.' },
  { icon: BatteryCharging, title: 'Go live', text: 'The site opens for charging only after every check has passed.' },
];

const types = ['Shopping malls', 'Hotels', 'Restaurants', 'Petrol pumps', 'Offices', 'Commercial buildings', 'Apartment complexes', 'Parking operators'];

/** Public information page. There is no self sign-up yet: no email provider is configured, so hosts join by invitation. */
export const BecomeHostPage: React.FC = () => (
  <div className="min-h-screen bg-slate-950 text-slate-200">
    <header className="border-b border-slate-800">
      <div className="mx-auto flex max-w-5xl items-center justify-between px-4 py-4">
        <span className="flex items-center gap-2 text-sm font-bold text-heading"><Zap className="h-5 w-5 text-primary" /> ORELSE EV Mobility</span>
        <Link to="/login" className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-300 hover:bg-slate-800">Sign in</Link>
      </div>
    </header>

    <main className="mx-auto max-w-5xl space-y-10 px-4 py-10">
      <section className="space-y-4 text-center">
        <h1 className="text-3xl font-bold text-heading sm:text-4xl">Become an ORELSE host</h1>
        <p className="mx-auto max-w-2xl text-sm text-slate-400">
          Have parking space at a mall, hotel, office or apartment complex? Host EV charging with ORELSE. You provide the location;
          ORELSE handles the approvals, installation and charger operations with you.
        </p>
        <div className="mx-auto max-w-xl rounded-xl border border-cyan-500/30 bg-cyan-500/10 p-4 text-left text-xs text-cyan-300">
          <p className="font-semibold">How to join</p>
          <p className="mt-1">Host accounts are currently created by invitation. Contact your ORELSE representative to receive one, then use the link in your invitation to set your password.</p>
        </div>
      </section>

      <section>
        <h2 className="mb-4 text-center text-lg font-semibold text-heading">From application to live site</h2>
        <ol className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {steps.map((s, i) => (
            <li key={s.title} className="rounded-xl border border-slate-800 bg-slate-900 p-4">
              <s.icon className="h-5 w-5 text-primary" />
              <p className="mt-2 text-sm font-semibold text-heading">{i + 1}. {s.title}</p>
              <p className="mt-1 text-xs text-slate-400">{s.text}</p>
            </li>
          ))}
        </ol>
      </section>

      <section className="grid gap-4 md:grid-cols-2">
        <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
          <h2 className="text-sm font-semibold text-heading">Who can host</h2>
          <ul className="mt-2 grid grid-cols-2 gap-1 text-xs text-slate-400">
            {types.map((t) => <li key={t}>• {t}</li>)}
          </ul>
        </div>
        <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
          <h2 className="flex items-center gap-2 text-sm font-semibold text-heading"><ShieldCheck className="h-4 w-4 text-emerald-400" /> Your documents stay private</h2>
          <p className="mt-2 text-xs text-slate-400">
            Documents are stored privately and are only visible to you and the ORELSE and DISCOM staff reviewing your application. Hosting does not give you
            access to charger operations; those remain with the charging operator.
          </p>
        </div>
      </section>
    </main>
  </div>
);
