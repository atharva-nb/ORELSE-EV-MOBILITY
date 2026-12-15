import React, { useState, useEffect, useCallback } from 'react';
import {
  Users,
  Plus,
  Edit2,
  Shield,
  Eye,
  KeyRound,
  Power,
  RefreshCw,
  AlertTriangle,
  CheckCircle2,
  Building2,
  MapPin,
  Truck,
  Mail,
} from 'lucide-react';
import { Card } from '../components/common/Card';
import { StatusBadge } from '../components/common/StatusBadge';
import { SearchInput } from '../components/common/SearchInput';
import { Pagination } from '../components/common/Pagination';
import { Modal } from '../components/common/Modal';
import { InvitationLinkModal, InvitationsPanel } from '../components/users/InvitationsPanel';
import { Invitation, invitationApi } from '../api/invitationApi';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { PermissionGuard } from '../components/auth/PermissionGuard';
import { useAuth } from '../context/AuthContext';
import { iamApi } from '../api/iamApi';
import { sitesApi } from '../api/sitesApi';
import { fleetsApi } from '../api/fleetsApi';
import {
  Fleet,
  Organization,
  PermissionItem,
  RoleItem,
  Site,
  User,
} from '../types';

const ALL_ROLE_NAMES = [
  'SUPER_ADMIN',
  'ORGANIZATION_ADMIN',
  'CPO_ADMIN',
  'SITE_MANAGER',
  'EV_OPERATOR',
  'FLEET_MANAGER',
  'FINANCE_VIEWER',
  'AUDITOR',
  'HOST',
  'DISCOM_OFFICER',
  'DRIVER',
];

export const UserManagementPage: React.FC = () => {
  const { user: currentUser, hasPermission, hasRole, refreshProfile } = useAuth();
  const canViewUsers = hasPermission('USER_VIEW');
  const canViewRoles = hasPermission('ROLE_VIEW');
  const canManageRoles = hasPermission('ROLE_MANAGE');
  const isSuperAdmin = hasRole('SUPER_ADMIN');

  const [activeTab, setActiveTab] = useState<'USERS' | 'INVITATIONS' | 'ROLES'>(canViewUsers ? 'USERS' : 'ROLES');

  // Users state
  const [users, setUsers] = useState<User[]>([]);
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [allPermissions, setAllPermissions] = useState<PermissionItem[]>([]);
  const [organizations, setOrganizations] = useState<Organization[]>([]);
  const [sites, setSites] = useState<Site[]>([]);
  const [fleets, setFleets] = useState<Fleet[]>([]);

  const [searchTerm, setSearchTerm] = useState('');
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [orgFilter, setOrgFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'DISABLED'>('ALL');
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const pageSize = 8;

  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  // Modals state
  const [isFormOpen, setIsFormOpen] = useState(false);
  const [issuedInvitation, setIssuedInvitation] = useState<Invitation | null>(null);
  const [invitationsReloadKey, setInvitationsReloadKey] = useState(0);
  const [editingUser, setEditingUser] = useState<User | null>(null);
  const [accessModalUser, setAccessModalUser] = useState<User | null>(null);
  const [inspectingUser, setInspectingUser] = useState<User | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Role permission editing
  const [editingRole, setEditingRole] = useState<RoleItem | null>(null);
  const [selectedRolePerms, setSelectedRolePerms] = useState<string[]>([]);

  const [formState, setFormState] = useState({
    fullName: '',
    email: '',
    password: '',
    phoneNumber: '+91 ',
    organizationId: '',
    roles: ['EV_OPERATOR'] as string[],
    assignedSiteIds: [] as string[],
    assignedFleetIds: [] as string[],
    enabled: true,
  });

  const [accessState, setAccessState] = useState({
    organizationId: '',
    roles: [] as string[],
    assignedSiteIds: [] as string[],
    assignedFleetIds: [] as string[],
  });

  const loadReferenceData = useCallback(async () => {
    try {
      const [orgsRes, rolesRes, permsRes, sitesRes, fleetsRes] = await Promise.all([
        iamApi.getOrganizations().catch(() => []),
        canViewRoles ? iamApi.getRoles().catch(() => []) : Promise.resolve([]),
        canViewRoles ? iamApi.getPermissions().catch(() => []) : Promise.resolve([]),
        hasPermission('SITE_VIEW') ? sitesApi.getSites({ size: 100 }).then((r) => r.content).catch(() => []) : Promise.resolve([]),
        hasPermission('FLEET_VIEW') ? fleetsApi.getFleets({ size: 100 }).then((r) => r.content).catch(() => []) : Promise.resolve([]),
      ]);
      setOrganizations(orgsRes || []);
      setRoles(rolesRes || []);
      setAllPermissions(permsRes || []);
      setSites(sitesRes || []);
      setFleets(fleetsRes || []);
    } catch {
      // handled gracefully per request
    }
  }, [canViewRoles, hasPermission]);

  const fetchUsers = useCallback(async () => {
    if (!canViewUsers) {
      setIsLoading(false);
      return;
    }
    setIsLoading(true);
    setError(null);
    try {
      const res = await iamApi.getUsers({
        organizationId: orgFilter !== 'ALL' ? orgFilter : undefined,
        role: roleFilter !== 'ALL' ? roleFilter : undefined,
        enabled: statusFilter === 'ALL' ? undefined : statusFilter === 'ACTIVE',
        query: searchTerm.trim() || undefined,
        page: currentPage,
        size: pageSize,
      });
      setUsers(res.content || []);
      setTotalPages(res.totalPages || 1);
      setTotalElements(res.totalElements || 0);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to load users.');
      setUsers([]);
    } finally {
      setIsLoading(false);
    }
  }, [canViewUsers, orgFilter, roleFilter, statusFilter, searchTerm, currentPage]);

  useEffect(() => {
    loadReferenceData();
  }, [loadReferenceData]);

  useEffect(() => {
    fetchUsers();
  }, [fetchUsers]);

  const showToast = (msg: string) => {
    setSuccessMsg(msg);
    setTimeout(() => setSuccessMsg(null), 3500);
  };

  // The backend RoleGrantPolicy decides which roles this user may assign (GET /roles/assignable);
  // it also enforces the same rule on every create/assign request.
  const [assignableRoleNames, setAssignableRoleNames] = useState<string[]>([]);
  useEffect(() => {
    if (!hasPermission('USER_CREATE') && !hasPermission('USER_ACCESS_ASSIGN')) return;
    iamApi.getAssignableRoles().then(setAssignableRoleNames).catch(() => setAssignableRoleNames([]));
  }, [hasPermission]);

  const handleOpenCreate = () => {
    setFormError(null);
    setEditingUser(null);
    setFormState({
      fullName: '',
      email: '',
      password: '',
      phoneNumber: '+91 ',
      organizationId: currentUser?.organizationId || organizations[0]?.id || '',
      roles: ['EV_OPERATOR'],
      assignedSiteIds: [],
      assignedFleetIds: [],
      enabled: true,
    });
    setIsFormOpen(true);
  };

  const handleOpenEdit = (u: User) => {
    setFormError(null);
    setEditingUser(u);
    setFormState({
      fullName: u.fullName,
      email: u.email,
      password: '',
      phoneNumber: u.phoneNumber || '',
      organizationId: u.organizationId || currentUser?.organizationId || organizations[0]?.id || '',
      roles: u.roles && u.roles.length > 0 ? u.roles : [u.role.replace('ROLE_', '')],
      assignedSiteIds: u.assignedSiteIds || [],
      assignedFleetIds: u.assignedFleetIds || [],
      enabled: u.enabled ?? u.status === 'ACTIVE',
    });
    setIsFormOpen(true);
  };

  const handleOpenAccessModal = (u: User) => {
    setFormError(null);
    setAccessModalUser(u);
    setAccessState({
      organizationId: u.organizationId || currentUser?.organizationId || organizations[0]?.id || '',
      roles: u.roles && u.roles.length > 0 ? u.roles : [u.role.replace('ROLE_', '')],
      assignedSiteIds: u.assignedSiteIds || [],
      assignedFleetIds: u.assignedFleetIds || [],
    });
  };

  const toggleItem = (list: string[], value: string): string[] => {
    return list.includes(value) ? list.filter((i) => i !== value) : [...list, value];
  };

  const handleSaveUser = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);
    if (formState.roles.length === 0) {
      setFormError('Select at least one role.');
      return;
    }

    setIsSubmitting(true);
    try {
      if (editingUser) {
        const isSelf = editingUser.id === currentUser?.id;
        // The backend refuses changes to your own roles, organization, access or status, so a
        // self-edit only sends profile fields.
        await iamApi.updateUser(editingUser.id, {
          fullName: formState.fullName,
          phoneNumber: formState.phoneNumber || undefined,
          password: formState.password.trim() ? formState.password : undefined,
          ...(isSelf
            ? {}
            : {
                organizationId: formState.organizationId || undefined,
                roles: formState.roles,
                assignedSiteIds: formState.assignedSiteIds,
                assignedFleetIds: formState.assignedFleetIds,
                enabled: editingUser.status === 'INVITED' ? undefined : formState.enabled,
              }),
        });
        showToast(`User ${editingUser.email} updated successfully.`);
      } else {
        // New accounts are created by invitation: the invitee chooses their own password.
        const invitation = await invitationApi.invite({
          fullName: formState.fullName,
          email: formState.email,
          phoneNumber: formState.phoneNumber || undefined,
          organizationId: formState.organizationId || undefined,
          roles: formState.roles,
          assignedSiteIds: formState.assignedSiteIds,
          assignedFleetIds: formState.assignedFleetIds,
        });
        setIssuedInvitation(invitation);
        setInvitationsReloadKey((k) => k + 1);
        showToast(`Invitation created for ${formState.email}. The account stays inactive until they activate it.`);
      }
      setIsFormOpen(false);
      await fetchUsers();
      if (editingUser && editingUser.id === currentUser?.id) {
        await refreshProfile();
      }
    } catch (err: unknown) {
      setFormError(err instanceof Error ? err.message : 'Failed to save user.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleSaveAccess = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessModalUser) return;
    setFormError(null);
    if (accessState.roles.length === 0) {
      setFormError('At least one role is required.');
      return;
    }
    setIsSubmitting(true);
    try {
      await iamApi.assignUserAccess(accessModalUser.id, {
        organizationId: accessState.organizationId || undefined,
        roles: accessState.roles,
        assignedSiteIds: accessState.assignedSiteIds,
        assignedFleetIds: accessState.assignedFleetIds,
      });
      showToast(`Updated roles & access scope for ${accessModalUser.email}.`);
      setAccessModalUser(null);
      await fetchUsers();
      if (accessModalUser.id === currentUser?.id) {
        await refreshProfile();
      }
    } catch (err: unknown) {
      setFormError(err instanceof Error ? err.message : 'Failed to assign user access.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleToggleStatus = async (u: User) => {
    const currentlyEnabled = u.enabled ?? u.status === 'ACTIVE';
    setError(null);
    try {
      await iamApi.updateUserStatus(u.id, !currentlyEnabled);
      showToast(`${u.email} is now ${!currentlyEnabled ? 'ACTIVE' : 'DISABLED'}.`);
      await fetchUsers();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to update user status.');
    }
  };

  const handleSaveRolePermissions = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingRole) return;
    setIsSubmitting(true);
    setFormError(null);
    try {
      await iamApi.updateRolePermissions(editingRole.id, selectedRolePerms);
      showToast(`Permissions updated for role ${editingRole.name}.`);
      setEditingRole(null);
      await loadReferenceData();
      await refreshProfile();
    } catch (err: unknown) {
      setFormError(err instanceof Error ? err.message : 'Failed to update role permissions.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const groupedPermissions = allPermissions.reduce<Record<string, PermissionItem[]>>((acc, p) => {
    acc[p.module] = acc[p.module] || [];
    acc[p.module].push(p);
    return acc;
  }, {});

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-heading">User Management & Enterprise IAM</h1>
          <p className="mt-1 text-xs text-slate-400">
            Manage accounts, enterprise RBAC roles, permission matrices, organization boundaries, and resource access
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => {
              fetchUsers();
              loadReferenceData();
            }}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin text-emerald-400' : ''}`} />
            <span>Refresh</span>
          </button>

          <PermissionGuard permission="USER_CREATE">
            <button
              onClick={handleOpenCreate}
              className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2 text-xs font-semibold text-white shadow-lg shadow-primary/20 transition hover:bg-primary-hover"
            >
              <Plus className="h-4 w-4" />
              <span>Invite User</span>
            </button>
          </PermissionGuard>
        </div>
      </div>

      {successMsg && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/10 p-3 text-xs text-emerald-400">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{successMsg}</span>
        </div>
      )}

      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-500/20 bg-rose-500/10 p-3 text-xs text-rose-400">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="flex gap-6 border-b border-slate-800 text-sm font-medium">
        {canViewUsers && (
          <button
            onClick={() => setActiveTab('USERS')}
            className={`flex items-center gap-2 pb-3 transition ${
              activeTab === 'USERS'
                ? 'border-b-2 border-emerald-400 text-emerald-400'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Users className="h-4 w-4" />
            <span>Users & Resource Scope ({totalElements})</span>
          </button>
        )}
        {canViewUsers && (
          <button
            onClick={() => setActiveTab('INVITATIONS')}
            className={`flex items-center gap-2 pb-3 transition ${
              activeTab === 'INVITATIONS'
                ? 'border-b-2 border-emerald-400 text-emerald-400'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Mail className="h-4 w-4" />
            <span>Invitations</span>
          </button>
        )}
        {canViewRoles && (
          <button
            onClick={() => setActiveTab('ROLES')}
            className={`flex items-center gap-2 pb-3 transition ${
              activeTab === 'ROLES'
                ? 'border-b-2 border-emerald-400 text-emerald-400'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Shield className="h-4 w-4" />
            <span>Roles & Permission Matrix ({roles.length})</span>
          </button>
        )}
      </div>

      {activeTab === 'INVITATIONS' && canViewUsers && (
        <InvitationsPanel
          canManage={hasPermission('USER_CREATE')}
          reloadKey={invitationsReloadKey}
          onChanged={fetchUsers}
        />
      )}

      {activeTab === 'USERS' && canViewUsers && (
        <>
          {/* Filter Controls */}
          <div className="grid grid-cols-1 gap-3 md:grid-cols-4">
            <SearchInput
              value={searchTerm}
              onChange={(val) => {
                setSearchTerm(val);
                setCurrentPage(0);
              }}
              placeholder="Search name or email..."
            />

            <select
              value={roleFilter}
              onChange={(e) => {
                setRoleFilter(e.target.value);
                setCurrentPage(0);
              }}
              className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
            >
              <option value="ALL">All Roles</option>
              {ALL_ROLE_NAMES.map((r) => (
                <option key={r} value={r}>
                  {r}
                </option>
              ))}
            </select>

            <select
              value={orgFilter}
              onChange={(e) => {
                setOrgFilter(e.target.value);
                setCurrentPage(0);
              }}
              className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
            >
              <option value="ALL">All Authorized Organizations</option>
              {organizations.map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name} ({org.orgCode})
                </option>
              ))}
            </select>

            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as 'ALL' | 'ACTIVE' | 'DISABLED');
                setCurrentPage(0);
              }}
              className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-2 text-xs text-slate-200 focus:border-primary-hover focus:outline-none"
            >
              <option value="ALL">All Account States</option>
              <option value="ACTIVE">Enabled / Active</option>
              <option value="DISABLED">Disabled / Inactive</option>
            </select>
          </div>

          <Card>
            {isLoading ? (
              <LoadingSpinner message="Loading authorized user directory..." />
            ) : users.length === 0 ? (
              <EmptyState title="No users found" description="Adjust search filters or provision a new account." />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-800 text-slate-400">
                    <tr>
                      <th className="pb-3 font-semibold">User Profile</th>
                      <th className="pb-3 font-semibold">Organization</th>
                      <th className="pb-3 font-semibold">Assigned Roles</th>
                      <th className="pb-3 font-semibold">Resource Scope</th>
                      <th className="pb-3 font-semibold">Status</th>
                      <th className="pb-3 text-right font-semibold">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/60 text-slate-200">
                    {users.map((u) => {
                      const uRoles = u.roles && u.roles.length > 0 ? u.roles : [u.role.replace('ROLE_', '')];
                      const isEnabled = u.enabled ?? u.status === 'ACTIVE';
                      return (
                        <tr key={u.id} className="transition hover:bg-slate-800/30">
                          <td className="py-3.5">
                            <div className="font-semibold text-heading">{u.fullName}</div>
                            <div className="text-[11px] text-slate-400">{u.email}</div>
                          </td>
                          <td className="py-3.5 text-slate-300">
                            <div className="flex items-center gap-1.5">
                              <Building2 className="h-3.5 w-3.5 text-cyan-400" />
                              <span>{u.organizationName || 'Global HQ'}</span>
                            </div>
                          </td>
                          <td className="py-3.5">
                            <div className="flex flex-wrap gap-1">
                              {uRoles.map((r) => (
                                <span
                                  key={r}
                                  className="rounded-lg bg-slate-800 border border-slate-700 px-2 py-0.5 text-[10px] font-mono font-medium text-emerald-400"
                                >
                                  {r}
                                </span>
                              ))}
                            </div>
                          </td>
                          <td className="py-3.5 text-[11px] text-slate-400">
                            <div className="flex items-center gap-3">
                              <span className="flex items-center gap-1">
                                <MapPin className="h-3 w-3 text-slate-500" />
                                {u.assignedSiteIds?.length || 0} Sites
                              </span>
                              <span className="flex items-center gap-1">
                                <Truck className="h-3 w-3 text-slate-500" />
                                {u.assignedFleetIds?.length || 0} Fleets
                              </span>
                            </div>
                          </td>
                          <td className="py-3.5">
                            <StatusBadge status={isEnabled ? 'ACTIVE' : 'INACTIVE'} size="sm" />
                          </td>
                          <td className="py-3.5 text-right">
                            <div className="flex items-center justify-end gap-1">
                              <button
                                onClick={() => setInspectingUser(u)}
                                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-cyan-400"
                                title="View Details & Effective Permissions"
                              >
                                <Eye className="h-4 w-4" />
                              </button>

                              <PermissionGuard permission="USER_UPDATE">
                                <button
                                  onClick={() => handleOpenEdit(u)}
                                  className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
                                  title="Edit User"
                                >
                                  <Edit2 className="h-4 w-4" />
                                </button>
                              </PermissionGuard>

                              <PermissionGuard permission="USER_ACCESS_ASSIGN">
                                <button
                                  onClick={() => handleOpenAccessModal(u)}
                                  className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-emerald-400"
                                  title="Assign Roles, Org, Sites & Fleets"
                                >
                                  <KeyRound className="h-4 w-4" />
                                </button>
                              </PermissionGuard>

                              <PermissionGuard permission="USER_STATUS_UPDATE">
                                <button
                                  onClick={() => handleToggleStatus(u)}
                                  disabled={u.id === currentUser?.id}
                                  className={`rounded-lg p-1.5 transition disabled:opacity-30 ${
                                    isEnabled
                                      ? 'text-slate-400 hover:bg-rose-500/10 hover:text-rose-400'
                                      : 'text-emerald-400 hover:bg-primary-hover/10'
                                  }`}
                                  title={isEnabled ? 'Deactivate User' : 'Activate User'}
                                >
                                  <Power className="h-4 w-4" />
                                </button>
                              </PermissionGuard>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}

            <Pagination
              currentPage={currentPage}
              totalPages={totalPages}
              totalElements={totalElements}
              pageSize={pageSize}
              onPageChange={setCurrentPage}
            />
          </Card>
        </>
      )}

      {activeTab === 'ROLES' && canViewRoles && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
          {roles.map((r) => (
            <Card
              key={r.id}
              title={r.name}
              subtitle={r.description}
              action={
                canManageRoles &&
                r.name !== 'SUPER_ADMIN' && (
                  <button
                    onClick={() => {
                      setEditingRole(r);
                      setSelectedRolePerms(r.permissions.map((p) => p.name));
                      setFormError(null);
                    }}
                    className="rounded-lg border border-slate-700 bg-slate-800 px-3 py-1 text-[11px] font-medium text-emerald-400 hover:bg-slate-700"
                  >
                    Edit Permissions
                  </button>
                )
              }
            >
              <div className="flex flex-wrap gap-1.5">
                {r.permissions.map((p) => (
                  <span
                    key={p.id}
                    className="rounded-md border border-slate-800 bg-slate-950 px-2 py-0.5 font-mono text-[10px] text-slate-300"
                  >
                    {p.name}
                  </span>
                ))}
              </div>
            </Card>
          ))}
        </div>
      )}

      {/* Create / Edit User Modal */}
      <Modal
        isOpen={isFormOpen}
        onClose={() => setIsFormOpen(false)}
        title={editingUser ? `Edit User: ${editingUser.email}` : 'Invite User'}
        description="Configure identity credentials, organization tenant, roles, and scoped sites/fleets"
      >
        <form onSubmit={handleSaveUser} className="space-y-4 max-h-[75vh] overflow-y-auto pr-1">
          {formError && (
            <div className="rounded-lg border border-rose-500/30 bg-rose-950/40 p-2.5 text-xs text-rose-300">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-300">Full Name</label>
              <input
                type="text"
                required
                value={formState.fullName}
                onChange={(e) => setFormState({ ...formState, fullName: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300">Email Address</label>
              <input
                type="email"
                required
                disabled={!!editingUser}
                value={formState.email}
                onChange={(e) => setFormState({ ...formState, email: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-50"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            {/* Only SUPER_ADMIN (or the user themself) may set a password; everyone else onboards by invitation. */}
            {editingUser && (isSuperAdmin || editingUser.id === currentUser?.id) ? (
              <div>
                <label className="block text-xs font-medium text-slate-300">New Password (optional)</label>
                <input
                  type="password"
                  autoComplete="new-password"
                  minLength={8}
                  value={formState.password}
                  onChange={(e) => setFormState({ ...formState, password: e.target.value })}
                  className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
                  placeholder="••••••••"
                />
              </div>
            ) : !editingUser ? (
              <p className="self-end text-[11px] text-slate-400">
                The person receives a one-time activation link and chooses their own password.
              </p>
            ) : (
              <div />
            )}

            <div>
              <label className="block text-xs font-medium text-slate-300">Phone Number</label>
              <input
                type="text"
                value={formState.phoneNumber}
                onChange={(e) => setFormState({ ...formState, phoneNumber: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300">Organization</label>
            <select
              value={formState.organizationId}
              onChange={(e) => setFormState({ ...formState, organizationId: e.target.value })}
              disabled={!isSuperAdmin}
              className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-60"
            >
              {organizations.map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name} ({org.orgCode})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300 mb-1.5">Assign Roles</label>
            <div className="grid grid-cols-2 gap-2">
              {assignableRoleNames.map((roleName) => (
                <label
                  key={roleName}
                  className="flex items-center gap-2 rounded-lg border border-slate-800 bg-slate-950 px-2.5 py-1.5 text-[11px] text-slate-200 cursor-pointer"
                >
                  <input
                    type="checkbox"
                    checked={formState.roles.includes(roleName)}
                    onChange={() =>
                      setFormState({ ...formState, roles: toggleItem(formState.roles, roleName) })
                    }
                    className="rounded border-slate-700 bg-slate-900 text-emerald-500"
                  />
                  <span className="font-mono">{roleName}</span>
                </label>
              ))}
            </div>
          </div>

          {sites.length > 0 && (
            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1.5">
                Assign Sites Scope (for Site Managers / Scoped Operators)
              </label>
              <div className="max-h-28 overflow-y-auto space-y-1 rounded-lg border border-slate-800 bg-slate-950 p-2">
                {sites.map((site) => (
                  <label key={site.id} className="flex items-center gap-2 text-[11px] text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={formState.assignedSiteIds.includes(site.id)}
                      onChange={() =>
                        setFormState({
                          ...formState,
                          assignedSiteIds: toggleItem(formState.assignedSiteIds, site.id),
                        })
                      }
                    />
                    <span>
                      {site.name} ({site.siteCode})
                    </span>
                  </label>
                ))}
              </div>
            </div>
          )}

          {fleets.length > 0 && (
            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1.5">
                Assign Fleets Scope (for Fleet Managers)
              </label>
              <div className="max-h-28 overflow-y-auto space-y-1 rounded-lg border border-slate-800 bg-slate-950 p-2">
                {fleets.map((fleet) => (
                  <label key={fleet.id} className="flex items-center gap-2 text-[11px] text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={formState.assignedFleetIds.includes(fleet.id)}
                      onChange={() =>
                        setFormState({
                          ...formState,
                          assignedFleetIds: toggleItem(formState.assignedFleetIds, fleet.id),
                        })
                      }
                    />
                    <span>
                      {fleet.companyName} ({fleet.fleetCode})
                    </span>
                  </label>
                ))}
              </div>
            </div>
          )}

          {editingUser && editingUser.status !== 'INVITED' && (
          <label className="flex items-center gap-2 text-xs text-slate-300">
            <input
              type="checkbox"
              checked={formState.enabled}
              onChange={(e) => setFormState({ ...formState, enabled: e.target.checked })}
            />
            <span>Account Enabled (Allow Login & API Access)</span>
          </label>
          )}

          <div className="flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              onClick={() => setIsFormOpen(false)}
              className="rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-700"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="rounded-lg bg-primary px-4 py-2 text-xs font-semibold text-white hover:bg-primary-hover disabled:opacity-50"
            >
              {isSubmitting ? 'Saving...' : editingUser ? 'Update User' : 'Send Invitation'}
            </button>
          </div>
        </form>
      </Modal>

      <InvitationLinkModal invitation={issuedInvitation} onClose={() => setIssuedInvitation(null)} />

      {/* Assign Access Modal */}
      <Modal
        isOpen={!!accessModalUser}
        onClose={() => setAccessModalUser(null)}
        title={`Assign Roles & Resource Scope — ${accessModalUser?.fullName || ''}`}
        description="Bind organization, roles, authorized charging sites, and corporate fleets"
      >
        <form onSubmit={handleSaveAccess} className="space-y-4 max-h-[75vh] overflow-y-auto pr-1">
          {formError && (
            <div className="rounded-lg border border-rose-500/30 bg-rose-950/40 p-2.5 text-xs text-rose-300">
              {formError}
            </div>
          )}

          <div>
            <label className="block text-xs font-medium text-slate-300">Organization</label>
            <select
              value={accessState.organizationId}
              onChange={(e) => setAccessState({ ...accessState, organizationId: e.target.value })}
              disabled={!isSuperAdmin}
              className="mt-1 w-full rounded-lg border border-slate-800 bg-slate-950 p-2 text-xs text-slate-100 disabled:opacity-60"
            >
              {organizations.map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name} ({org.orgCode})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300 mb-1.5">Roles</label>
            <div className="grid grid-cols-2 gap-2">
              {assignableRoleNames.map((roleName) => (
                <label
                  key={roleName}
                  className="flex items-center gap-2 rounded-lg border border-slate-800 bg-slate-950 px-2.5 py-1.5 text-[11px] text-slate-200 cursor-pointer"
                >
                  <input
                    type="checkbox"
                    checked={accessState.roles.includes(roleName)}
                    onChange={() =>
                      setAccessState({ ...accessState, roles: toggleItem(accessState.roles, roleName) })
                    }
                  />
                  <span className="font-mono">{roleName}</span>
                </label>
              ))}
            </div>
          </div>

          {sites.length > 0 && (
            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1.5">Authorized Sites</label>
              <div className="max-h-28 overflow-y-auto space-y-1 rounded-lg border border-slate-800 bg-slate-950 p-2">
                {sites.map((site) => (
                  <label key={site.id} className="flex items-center gap-2 text-[11px] text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={accessState.assignedSiteIds.includes(site.id)}
                      onChange={() =>
                        setAccessState({
                          ...accessState,
                          assignedSiteIds: toggleItem(accessState.assignedSiteIds, site.id),
                        })
                      }
                    />
                    <span>
                      {site.name} ({site.siteCode})
                    </span>
                  </label>
                ))}
              </div>
            </div>
          )}

          {fleets.length > 0 && (
            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1.5">Authorized Fleets</label>
              <div className="max-h-28 overflow-y-auto space-y-1 rounded-lg border border-slate-800 bg-slate-950 p-2">
                {fleets.map((fleet) => (
                  <label key={fleet.id} className="flex items-center gap-2 text-[11px] text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={accessState.assignedFleetIds.includes(fleet.id)}
                      onChange={() =>
                        setAccessState({
                          ...accessState,
                          assignedFleetIds: toggleItem(accessState.assignedFleetIds, fleet.id),
                        })
                      }
                    />
                    <span>
                      {fleet.companyName} ({fleet.fleetCode})
                    </span>
                  </label>
                ))}
              </div>
            </div>
          )}

          <div className="flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              onClick={() => setAccessModalUser(null)}
              className="rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="rounded-lg bg-primary px-4 py-2 text-xs font-semibold text-white hover:bg-primary-hover disabled:opacity-50"
            >
              {isSubmitting ? 'Applying...' : 'Apply Access Scope'}
            </button>
          </div>
        </form>
      </Modal>

      {/* User Details Modal */}
      <Modal
        isOpen={!!inspectingUser}
        onClose={() => setInspectingUser(null)}
        title={inspectingUser?.fullName || 'User Access Profile'}
        description={inspectingUser?.email}
      >
        {inspectingUser && (
          <div className="space-y-4 text-xs">
            <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-800 bg-slate-950 p-3">
              <div>
                <span className="text-slate-400">Organization</span>
                <p className="font-semibold text-heading">{inspectingUser.organizationName || 'Global HQ'}</p>
              </div>
              <div>
                <span className="text-slate-400">Account Status</span>
                <p className="mt-0.5">
                  <StatusBadge status={inspectingUser.enabled ? 'ACTIVE' : 'INACTIVE'} size="sm" />
                </p>
              </div>
              <div>
                <span className="text-slate-400">Phone</span>
                <p className="text-slate-200">{inspectingUser.phoneNumber || 'N/A'}</p>
              </div>
              <div>
                <span className="text-slate-400">Last Authenticated</span>
                <p className="text-slate-200">
                  {inspectingUser.lastLoginAt ? new Date(inspectingUser.lastLoginAt).toLocaleString() : 'Never'}
                </p>
              </div>
            </div>

            <div>
              <h4 className="mb-1.5 font-semibold text-slate-300">Effective Permissions ({inspectingUser.permissions?.length || 0})</h4>
              <div className="flex flex-wrap gap-1.5 max-h-36 overflow-y-auto rounded-lg border border-slate-800 bg-slate-950 p-2.5">
                {(inspectingUser.permissions || []).map((perm) => (
                  <span key={perm} className="rounded bg-slate-900 px-1.5 py-0.5 font-mono text-[10px] text-emerald-400">
                    {perm}
                  </span>
                ))}
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* Role Permissions Matrix Modal */}
      <Modal
        isOpen={!!editingRole}
        onClose={() => setEditingRole(null)}
        title={`Edit Permissions — ${editingRole?.name || ''}`}
        description="Changes take effect immediately on backend API authorization"
      >
        <form onSubmit={handleSaveRolePermissions} className="space-y-4 max-h-[70vh] overflow-y-auto pr-1">
          {Object.entries(groupedPermissions).map(([module, perms]) => (
            <div key={module} className="rounded-xl border border-slate-800 bg-slate-950 p-3">
              <div className="mb-2 text-[11px] font-bold uppercase tracking-wider text-cyan-400">{module}</div>
              <div className="grid grid-cols-2 gap-1.5">
                {perms.map((p) => (
                  <label key={p.id} className="flex items-center gap-2 text-[11px] text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={selectedRolePerms.includes(p.name)}
                      onChange={() => setSelectedRolePerms(toggleItem(selectedRolePerms, p.name))}
                    />
                    <span className="font-mono">{p.name}</span>
                  </label>
                ))}
              </div>
            </div>
          ))}

          <div className="flex justify-end gap-2 border-t border-slate-800 pt-4">
            <button
              type="button"
              onClick={() => setEditingRole(null)}
              className="rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-xs font-medium text-slate-300"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="rounded-lg bg-primary px-4 py-2 text-xs font-semibold text-white hover:bg-primary-hover disabled:opacity-50"
            >
              Save Role Permissions
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
