import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { User } from '../types';
import { authApi } from '../api/authApi';

interface AuthContextType {
  user: User | null;
  isAuthenticated: boolean;
  isAuthLoading: boolean;
  token: string | null;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<void>;
  hasPermission: (permission: string) => boolean;
  hasAnyPermission: (permissions: string[]) => boolean;
  hasAllPermissions: (permissions: string[]) => boolean;
  hasRole: (role: string) => boolean;
  hasAnyRole: (roles: string[]) => boolean;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

function normalizeRole(role?: string): string {
  if (!role) return '';
  return role.trim().toUpperCase().replace(/^ROLE_/, '');
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [token, setToken] = useState<string | null>(() => {
    return localStorage.getItem('orelse_token') || null;
  });
  const [isAuthLoading, setIsAuthLoading] = useState<boolean>(() => {
    return Boolean(localStorage.getItem('orelse_token'));
  });

  const refreshProfile = useCallback(async () => {
    const activeToken = localStorage.getItem('orelse_token');
    if (!activeToken) {
      setUser(null);
      setIsAuthLoading(false);
      return;
    }

    setIsAuthLoading(true);
    try {
      const profile = await authApi.getCurrentUser();
      setUser(profile);
    } catch {
      localStorage.removeItem('orelse_token');
      localStorage.removeItem('orelse_refresh_token');
      setToken(null);
      setUser(null);
    } finally {
      setIsAuthLoading(false);
    }
  }, []);

  useEffect(() => {
    if (token) {
      localStorage.setItem('orelse_token', token);
      if (!user) {
        refreshProfile();
      } else {
        setIsAuthLoading(false);
      }
    } else {
      localStorage.removeItem('orelse_token');
      setUser(null);
      setIsAuthLoading(false);
    }
  }, [token, refreshProfile]);

  const login = async (email: string, password: string) => {
    const authResponse = await authApi.login({ email, password });
    localStorage.setItem('orelse_token', authResponse.accessToken);
    if (authResponse.refreshToken) {
      localStorage.setItem('orelse_refresh_token', authResponse.refreshToken);
    }
    setToken(authResponse.accessToken);
    setUser(authResponse.user);
    setIsAuthLoading(false);
  };

  const logout = async () => {
    try {
      if (localStorage.getItem('orelse_token')) {
        await authApi.logout(localStorage.getItem('orelse_refresh_token'));
      }
    } catch {
      // ignore network failure during logout cleanup
    } finally {
      setUser(null);
      setToken(null);
      localStorage.removeItem('orelse_token');
      localStorage.removeItem('orelse_refresh_token');
      localStorage.removeItem('orelse_user');
    }
  };

  const hasPermission = useCallback(
    (permission: string) => {
      if (!user) return false;
      const perms = user.permissions || [];
      return perms.includes(permission);
    },
    [user]
  );

  const hasAnyPermission = useCallback(
    (permissions: string[]) => {
      if (!user) return false;
      if (permissions.length === 0) return true;
      const perms = user.permissions || [];
      return permissions.some((p) => perms.includes(p));
    },
    [user]
  );

  const hasAllPermissions = useCallback(
    (permissions: string[]) => {
      if (!user) return false;
      const perms = user.permissions || [];
      return permissions.every((p) => perms.includes(p));
    },
    [user]
  );

  const hasRole = useCallback(
    (role: string) => {
      if (!user) return false;
      const target = normalizeRole(role);
      const userRoles = user.roles && user.roles.length > 0 ? user.roles : [user.role];
      return userRoles.some((r) => normalizeRole(r) === target);
    },
    [user]
  );

  const hasAnyRole = useCallback(
    (roles: string[]) => {
      if (!user) return false;
      if (roles.length === 0) return true;
      return roles.some((r) => hasRole(r));
    },
    [user, hasRole]
  );

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: !!token && !!user,
        isAuthLoading,
        token,
        login,
        logout,
        refreshProfile,
        hasPermission,
        hasAnyPermission,
        hasAllPermissions,
        hasRole,
        hasAnyRole,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
