import React from 'react';
import { useAuth } from '../../context/AuthContext';

interface PermissionGuardProps {
  permission?: string;
  anyPermissions?: string[];
  allPermissions?: string[];
  role?: string;
  anyRoles?: string[];
  fallback?: React.ReactNode;
  children: React.ReactNode;
}

export const PermissionGuard: React.FC<PermissionGuardProps> = ({
  permission,
  anyPermissions,
  allPermissions,
  role,
  anyRoles,
  fallback = null,
  children,
}) => {
  const { hasPermission, hasAnyPermission, hasAllPermissions, hasRole, hasAnyRole } = useAuth();

  if (permission && !hasPermission(permission)) {
    return <>{fallback}</>;
  }
  if (anyPermissions && !hasAnyPermission(anyPermissions)) {
    return <>{fallback}</>;
  }
  if (allPermissions && !hasAllPermissions(allPermissions)) {
    return <>{fallback}</>;
  }
  if (role && !hasRole(role)) {
    return <>{fallback}</>;
  }
  if (anyRoles && !hasAnyRole(anyRoles)) {
    return <>{fallback}</>;
  }

  return <>{children}</>;
};
