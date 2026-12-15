import React from 'react';

interface StatusBadgeProps {
  status: string;
  size?: 'sm' | 'md';
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status, size = 'md' }) => {
  const normalized = status?.toUpperCase() || 'UNKNOWN';

  let colorClasses = 'bg-slate-800 text-slate-300 border-slate-700';
  let dotClass = 'bg-slate-400';

  switch (normalized) {
    case 'ACTIVE':
    case 'ONLINE':
    case 'AVAILABLE':
    case 'SYNCED':
    case 'PUBLISHED':
    case 'COMPLETED':
    case 'APPROVED':
    case 'ACCEPTED':
    case 'VERIFIED':
    case 'DONE':
    case 'LIVE':
    case 'LINKED':
    case 'HEARTBEAT_VERIFIED':
    case 'APPROVED_FOR_INSTALLATION':
    case 'READY_FOR_ACTIVATION':
      colorClasses = 'bg-emerald-500/10 text-emerald-400 border-emerald-500/20';
      dotClass = 'bg-emerald-400';
      break;

    case 'CHARGING':
    case 'IN_PROGRESS':
    case 'STARTING':
    case 'PREPARING':
    case 'SUBMITTED':
    case 'ACKNOWLEDGED':
    case 'UNDER_REVIEW':
    case 'IN_REVIEW':
    case 'UPLOADED':
    case 'INSTALLATION_IN_PROGRESS':
    case 'REGISTERED_IN_CMS':
    case 'REQUESTED':
    case 'ACTIVE_LISTING':
    case 'COMMISSIONING':
      colorClasses = 'bg-cyan-500/10 text-cyan-400 border-cyan-500/20';
      dotClass = 'bg-cyan-400 animate-pulse';
      break;

    case 'PENDING':
    case 'INVITED':
    case 'APPLIED':
    case 'DRAFT':
    case 'INFO_REQUESTED':
    case 'MAINTENANCE':
    case 'NOT_STARTED':
    case 'BLOCKED':
    case 'WAIVED':
    case 'NOT_REQUIRED':
    case 'NOT_SCANNED':
    case 'SUSPENDED_EV':
    case 'SUSPENDED_EVSE':
      colorClasses = 'bg-amber-500/10 text-amber-400 border-amber-500/20';
      dotClass = 'bg-amber-400';
      break;

    case 'OFFLINE':
    case 'INACTIVE':
    case 'DECOMMISSIONED':
    case 'SUSPENDED':
    case 'CANCELLED':
    case 'CLOSED':
    case 'DISCONNECTED':
    case 'REVOKED':
    case 'EXPIRED':
    case 'WITHDRAWN':
    case 'SUPERSEDED':
    case 'ARCHIVED':
      colorClasses = 'bg-slate-500/10 text-slate-400 border-slate-500/20';
      dotClass = 'bg-slate-400';
      break;

    case 'FAULTED':
    case 'FAILED':
    case 'UNAVAILABLE':
    case 'REJECTED':
      colorClasses = 'bg-rose-500/10 text-rose-400 border-rose-500/20';
      dotClass = 'bg-rose-400';
      break;
  }

  const sizeClasses = size === 'sm' ? 'px-2 py-0.5 text-xs' : 'px-2.5 py-1 text-xs font-medium';

  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full border ${sizeClasses} ${colorClasses}`}>
      <span className={`h-1.5 w-1.5 rounded-full ${dotClass}`} />
      <span>{normalized.replace(/_/g, ' ')}</span>
    </span>
  );
};
