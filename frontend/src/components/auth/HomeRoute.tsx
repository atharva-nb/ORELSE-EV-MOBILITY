import React from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { DashboardPage } from '../../pages/DashboardPage';

/**
 * Landing route. Users with DASHBOARD_VIEW see the operations dashboard; everyone else is sent
 * to the first page their backend-issued permissions allow (e.g. a driver to their sessions),
 * instead of landing on "access denied".
 */
const LANDING_ORDER: Array<{ path: string; permission: string }> = [
  { path: '/host', permission: 'HOST_PROFILE_MANAGE_OWN' },
  { path: '/sessions', permission: 'SESSION_VIEW' },
  { path: '/sites', permission: 'SITE_VIEW' },
  { path: '/fleets', permission: 'FLEET_VIEW' },
  { path: '/finance', permission: 'FINANCE_VIEW' },
  { path: '/reports', permission: 'REPORT_VIEW' },
  { path: '/audit-logs', permission: 'AUDIT_LOG_VIEW' },
  { path: '/host-applications', permission: 'HOST_APPLICATION_VIEW' },
];

export const HomeRoute: React.FC = () => {
  const { hasPermission } = useAuth();
  if (hasPermission('DASHBOARD_VIEW')) {
    return <DashboardPage />;
  }
  const target = LANDING_ORDER.find((entry) => hasPermission(entry.permission));
  return <Navigate to={target ? target.path : '/access-denied'} replace />;
};
