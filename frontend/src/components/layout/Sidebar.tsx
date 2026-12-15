import React from 'react';
import { NavLink } from 'react-router-dom';

// Until the real CMS adapter exists (decision D1), the backend runs the simulated
// adapter. Only an explicit VITE_CMS_MODE=live build may show the gateway as live.
const CMS_SIMULATED = import.meta.env.VITE_CMS_MODE !== 'live';
import {
  LayoutDashboard,
  MapPin,
  Zap,
  Activity,
  Car,
  Truck,
  BatteryCharging,
  CircleDollarSign,
  FileBarChart2,
  Users,
  Settings,
  ChevronLeft,
  ChevronRight,
  ShieldCheck,
  ScrollText,
  Building2,
  Gauge,
  FileCheck2,
  Home,
  ClipboardList,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

interface SidebarProps {
  collapsed: boolean;
  onToggle: () => void;
  /** Called after a navigation link is chosen (closes the mobile drawer). */
  onNavigate?: () => void;
  className?: string;
}

interface NavItemConfig {
  name: string;
  path: string;
  icon: React.ComponentType<{ className?: string }>;
  requiredPermissions?: string[];
  requiredRoles?: string[];
}

export const Sidebar: React.FC<SidebarProps> = ({ collapsed, onToggle, onNavigate, className = '' }) => {
  const { hasAnyPermission, hasAnyRole } = useAuth();

  const navItems: NavItemConfig[] = [
    { name: 'Dashboard', path: '/', icon: LayoutDashboard, requiredPermissions: ['DASHBOARD_VIEW'] },
    { name: 'Sites', path: '/sites', icon: MapPin, requiredPermissions: ['SITE_VIEW'] },
    { name: 'Chargers (EVSE)', path: '/chargers', icon: Zap, requiredPermissions: ['CHARGER_VIEW'] },
    { name: 'Charging Sessions', path: '/sessions', icon: Activity, requiredPermissions: ['SESSION_VIEW'] },
    { name: 'Vehicles', path: '/vehicles', icon: Car, requiredPermissions: ['VEHICLE_VIEW'] },
    { name: 'Fleets', path: '/fleets', icon: Truck, requiredPermissions: ['FLEET_VIEW'] },
    { name: 'Energy Management', path: '/energy', icon: BatteryCharging, requiredPermissions: ['ENERGY_VIEW'] },
    { name: 'DISCOMs', path: '/discoms', icon: Building2, requiredPermissions: ['DISCOM_VIEW', 'DISCOM_REQUEST_CREATE', 'ELEC_CONNECTION_VIEW'] },
    { name: 'Electricity Connections', path: '/electricity-connections', icon: Gauge, requiredPermissions: ['ELEC_CONNECTION_VIEW'] },
    { name: 'DISCOM Requests', path: '/discom-requests', icon: FileCheck2, requiredPermissions: ['DISCOM_REQUEST_CREATE', 'DISCOM_REQUEST_DECIDE', 'DISCOM_VIEW'] },
    { name: 'Host Portal', path: '/host', icon: Home, requiredPermissions: ['HOST_PROFILE_MANAGE_OWN'], requiredRoles: ['HOST'] },
    { name: 'Host Applications', path: '/host-applications', icon: ClipboardList, requiredPermissions: ['HOST_APPLICATION_REVIEW', 'HOST_MILESTONE_MANAGE', 'DISCOM_REQUEST_DECIDE', 'AUDIT_LOG_VIEW'] },
    { name: 'Finance Integration', path: '/finance', icon: CircleDollarSign, requiredPermissions: ['FINANCE_VIEW'] },
    { name: 'Reports & Audits', path: '/reports', icon: FileBarChart2, requiredPermissions: ['REPORT_VIEW'] },
    { name: 'User Management', path: '/users', icon: Users, requiredPermissions: ['USER_VIEW', 'ROLE_VIEW'] },
    { name: 'Audit Logs', path: '/audit-logs', icon: ScrollText, requiredPermissions: ['AUDIT_LOG_VIEW'] },
    { name: 'Settings', path: '/settings', icon: Settings, requiredPermissions: ['SETTINGS_MANAGE'] },
  ];

  const visibleItems = navItems.filter((item) => {
    const permOk = !item.requiredPermissions || hasAnyPermission(item.requiredPermissions);
    const roleOk = !item.requiredRoles || hasAnyRole(item.requiredRoles);
    return permOk && roleOk;
  });

  return (
    <aside
      className={`${className} relative flex h-full flex-col border-r border-slate-800 bg-slate-950 [[data-theme=light]_&]:bg-surface transition-all duration-300 ease-in-out ${
        collapsed ? 'w-20' : 'w-64'
      }`}
    >
      {/* Brand Header */}
      <div className="flex h-16 items-center justify-between border-b border-slate-800/80 px-4">
        <div className="flex items-center gap-3 overflow-hidden">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-primary to-cyan-500 shadow-lg shadow-primary-hover/20">
            <Zap className="h-5 w-5 text-white" />
          </div>
          {!collapsed && (
            <div className="flex flex-col">
              <span className="text-base font-bold tracking-tight text-heading">
                ORELSE <span className="text-primary-fg">EV</span>
              </span>
              <span className="text-[10px] font-medium tracking-widest text-slate-400 uppercase">
                Mobility Cloud
              </span>
            </div>
          )}
        </div>

        <button
          onClick={onToggle}
          className="hidden rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-900 hover:text-slate-100 lg:flex"
        >
          {collapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-4 w-4" />}
        </button>
      </div>

      {/* Navigation Menu */}
      <div className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
        {!collapsed && (
          <div className="px-3 pb-2 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
            Platform Operations
          </div>
        )}

        {visibleItems.map((item) => (
          <NavLink
            key={item.path}
            to={item.path}
            onClick={onNavigate}
            className={({ isActive }) =>
              `group flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition-all ${
                isActive
                  ? 'bg-primary-soft/10 text-primary-fg border border-primary-soft/20 shadow-sm'
                  : 'text-slate-400 hover:bg-slate-900 hover:text-slate-200'
              } ${collapsed ? 'justify-center' : ''}`
            }
            title={collapsed ? item.name : undefined}
          >
            <item.icon className="h-5 w-5 shrink-0 transition-transform group-hover:scale-105" />
            {!collapsed && <span className="truncate">{item.name}</span>}
          </NavLink>
        ))}
      </div>

      {/* Footer System Status */}
      <div className="border-t border-slate-800/80 p-3">
        {!collapsed ? (
          <div className="rounded-xl border border-slate-800/80 bg-slate-900/60 p-3">
            <div className="flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-emerald-400" />
              <span className="text-xs font-semibold text-slate-200">RBAC Enforced</span>
            </div>
            <div className="mt-1 flex items-center justify-between text-[11px] text-slate-400">
              <span>CMS Gateway</span>
              {CMS_SIMULATED ? (
                <span className="text-amber-400" title="Development: CMS responses are simulated, not real charger activity">
                  Simulated
                </span>
              ) : (
                <span className="text-emerald-400">Live</span>
              )}
            </div>
          </div>
        ) : (
          <div className="flex justify-center" title={CMS_SIMULATED ? 'CMS gateway: simulated' : 'CMS gateway: live'}>
            <div className={`h-2.5 w-2.5 rounded-full ${CMS_SIMULATED ? 'bg-amber-400' : 'bg-emerald-400 animate-pulse'}`} />
          </div>
        )}
      </div>
    </aside>
  );
};
