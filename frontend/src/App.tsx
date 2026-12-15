import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { AppLayout } from './components/layout/AppLayout';
import { ProtectedRoute } from './components/auth/ProtectedRoute';
import { HomeRoute } from './components/auth/HomeRoute';
import { ActivateAccountPage } from './pages/ActivateAccountPage';

// Page Imports
import { LoginPage } from './pages/LoginPage';
import { AccessDeniedPage } from './pages/AccessDeniedPage';
import { SitesPage } from './pages/SitesPage';
import { ChargersPage } from './pages/ChargersPage';
import { ChargingSessionsPage } from './pages/ChargingSessionsPage';
import { VehiclesPage } from './pages/VehiclesPage';
import { FleetManagementPage } from './pages/FleetManagementPage';
import { EnergyManagementPage } from './pages/EnergyManagementPage';
import { FinanceStatusPage } from './pages/FinanceStatusPage';
import { ReportsPage } from './pages/ReportsPage';
import { UserManagementPage } from './pages/UserManagementPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { DiscomsPage } from './pages/DiscomsPage';
import { ElectricityConnectionsPage } from './pages/ElectricityConnectionsPage';
import { DiscomRequestsPage } from './pages/DiscomRequestsPage';
import { SettingsPage } from './pages/SettingsPage';
import { BecomeHostPage } from './pages/BecomeHostPage';
import { HostPortalPage } from './pages/HostPortalPage';
import { HostPropertyPage } from './pages/HostPropertyPage';
import { HostApplicationsPage } from './pages/HostApplicationsPage';
import { HostApplicationDetailPage } from './pages/HostApplicationDetailPage';

export const App: React.FC = () => {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          {/* Public Auth Route */}
          <Route path="/login" element={<LoginPage />} />
          <Route path="/activate" element={<ActivateAccountPage />} />
          <Route path="/become-a-host" element={<BecomeHostPage />} />

          {/* Protected Application Routes */}
          <Route
            element={
              <ProtectedRoute>
                <AppLayout />
              </ProtectedRoute>
            }
          >
            <Route
              path="/"
              element={
                <ProtectedRoute>
                  <HomeRoute />
                </ProtectedRoute>
              }
            />
            <Route
              path="/sites"
              element={
                <ProtectedRoute requiredPermission="SITE_VIEW">
                  <SitesPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/chargers"
              element={
                <ProtectedRoute requiredPermission="CHARGER_VIEW">
                  <ChargersPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/sessions"
              element={
                <ProtectedRoute requiredPermission="SESSION_VIEW">
                  <ChargingSessionsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/vehicles"
              element={
                <ProtectedRoute requiredPermission="VEHICLE_VIEW">
                  <VehiclesPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/fleets"
              element={
                <ProtectedRoute requiredPermission="FLEET_VIEW">
                  <FleetManagementPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/energy"
              element={
                <ProtectedRoute requiredPermission="ENERGY_VIEW">
                  <EnergyManagementPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/discoms"
              element={
                <ProtectedRoute requiredPermissions={['DISCOM_VIEW', 'DISCOM_REQUEST_CREATE', 'ELEC_CONNECTION_VIEW']}>
                  <DiscomsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/electricity-connections"
              element={
                <ProtectedRoute requiredPermission="ELEC_CONNECTION_VIEW">
                  <ElectricityConnectionsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/discom-requests"
              element={
                <ProtectedRoute requiredPermissions={['DISCOM_REQUEST_CREATE', 'DISCOM_REQUEST_DECIDE', 'DISCOM_VIEW']}>
                  <DiscomRequestsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/finance"
              element={
                <ProtectedRoute requiredPermission="FINANCE_VIEW">
                  <FinanceStatusPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/reports"
              element={
                <ProtectedRoute requiredPermission="REPORT_VIEW">
                  <ReportsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/users"
              element={
                <ProtectedRoute requiredPermissions={['USER_VIEW', 'ROLE_VIEW']}>
                  <UserManagementPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/audit-logs"
              element={
                <ProtectedRoute requiredPermission="AUDIT_LOG_VIEW">
                  <AuditLogsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/host"
              element={
                <ProtectedRoute requiredPermission="HOST_PROFILE_MANAGE_OWN">
                  <HostPortalPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/host/properties/:id"
              element={
                <ProtectedRoute requiredPermissions={['PROPERTY_MANAGE_OWN', 'HOST_APPLICATION_VIEW']}>
                  <HostPropertyPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/host-applications"
              element={
                <ProtectedRoute requiredPermission="HOST_APPLICATION_VIEW">
                  <HostApplicationsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/host-applications/:id"
              element={
                <ProtectedRoute requiredPermission="HOST_APPLICATION_VIEW">
                  <HostApplicationDetailPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/settings"
              element={
                <ProtectedRoute requiredPermission="SETTINGS_MANAGE">
                  <SettingsPage />
                </ProtectedRoute>
              }
            />
            <Route path="/access-denied" element={<AccessDeniedPage />} />
          </Route>

          {/* Catch-all redirect */}
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
};

export default App;
