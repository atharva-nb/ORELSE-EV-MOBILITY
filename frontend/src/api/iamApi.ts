import axiosClient from './axiosClient';
import {
  AuditLogEntry,
  Organization,
  PageResponse,
  PermissionItem,
  RoleItem,
  User,
} from '../types';

export interface CreateUserPayload {
  email: string;
  password: string;
  fullName: string;
  phoneNumber?: string;
  organizationId?: string;
  roles: string[];
  assignedSiteIds?: string[];
  assignedFleetIds?: string[];
  enabled?: boolean;
}

export interface UpdateUserPayload {
  fullName?: string;
  phoneNumber?: string;
  password?: string;
  organizationId?: string;
  roles?: string[];
  assignedSiteIds?: string[];
  assignedFleetIds?: string[];
  enabled?: boolean;
  status?: string;
}

export const iamApi = {
  getUsers: async (params?: {
    organizationId?: string;
    enabled?: boolean;
    role?: string;
    query?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<User>> => {
    return await axiosClient.get('/users', { params });
  },

  getUserById: async (id: string): Promise<User> => {
    return await axiosClient.get(`/users/${id}`);
  },

  createUser: async (payload: CreateUserPayload): Promise<User> => {
    return await axiosClient.post('/users', payload);
  },

  updateUser: async (id: string, payload: UpdateUserPayload): Promise<User> => {
    return await axiosClient.put(`/users/${id}`, payload);
  },

  updateUserStatus: async (id: string, enabled: boolean, status?: string): Promise<User> => {
    return await axiosClient.patch(`/users/${id}/status`, { enabled, status });
  },

  assignUserAccess: async (
    id: string,
    payload: {
      organizationId?: string;
      roles?: string[];
      assignedSiteIds?: string[];
      assignedFleetIds?: string[];
    }
  ): Promise<User> => {
    return await axiosClient.put(`/users/${id}/access`, payload);
  },

  getRoles: async (): Promise<RoleItem[]> => {
    return await axiosClient.get('/roles');
  },

  /** Role names the current user may assign, as decided by the backend RoleGrantPolicy. */
  getAssignableRoles: async (): Promise<string[]> => {
    return await axiosClient.get('/roles/assignable');
  },

  getPermissions: async (): Promise<PermissionItem[]> => {
    return await axiosClient.get('/roles/permissions');
  },

  updateRolePermissions: async (roleId: string, permissionNames: string[]): Promise<RoleItem> => {
    return await axiosClient.put(`/roles/${roleId}/permissions`, { permissionNames });
  },

  getOrganizations: async (): Promise<Organization[]> => {
    return await axiosClient.get('/organizations');
  },

  createOrganization: async (payload: { orgCode: string; name: string; description?: string }): Promise<Organization> => {
    return await axiosClient.post('/organizations', payload);
  },

  getAuditLogs: async (params?: {
    organizationId?: string;
    action?: string;
    resourceType?: string;
    outcome?: string;
    query?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<AuditLogEntry>> => {
    return await axiosClient.get('/audit-logs', { params });
  },
};
