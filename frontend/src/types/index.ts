// ============================================================================
// ORELSE EV Mobility: TypeScript Domain Types
// ============================================================================

export type UserRole =
  | 'SUPER_ADMIN'
  | 'ORGANIZATION_ADMIN'
  | 'CPO_ADMIN'
  | 'HOST'
  | 'DISCOM_OFFICER'
  | 'SITE_MANAGER'
  | 'EV_OPERATOR'
  | 'FLEET_MANAGER'
  | 'FINANCE_VIEWER'
  | 'AUDITOR'
  | 'DRIVER'
  | 'ROLE_SUPER_ADMIN'
  | 'ROLE_FLEET_MANAGER'
  | 'ROLE_OPERATOR'
  | 'ROLE_DRIVER';

export interface User {
  id: string;
  email: string;
  fullName: string;
  phoneNumber?: string;
  role: UserRole;
  roles?: string[];
  permissions?: string[];
  organizationId?: string;
  organizationCode?: string;
  organizationName?: string;
  assignedSiteIds?: string[];
  assignedFleetIds?: string[];
  /** STAFF, DRIVER, HOST or DISCOM (portal type, from the backend). */
  userType?: string;
  status: 'ACTIVE' | 'INACTIVE' | 'SUSPENDED' | 'INVITED';
  enabled?: boolean;
  lastLoginAt?: string;
  createdAt: string;
}

export interface Organization {
  id: string;
  orgCode: string;
  name: string;
  description?: string;
  status: string;
  createdAt: string;
}

export interface PermissionItem {
  id: string;
  name: string;
  module: string;
  description?: string;
}

export interface RoleItem {
  id: string;
  name: string;
  description?: string;
  permissions: PermissionItem[];
}

export interface AuditLogEntry {
  id: string;
  actorUserId?: string;
  actorEmail?: string;
  actorRoles?: string;
  organizationId?: string;
  action: string;
  resourceType: string;
  resourceId?: string;
  outcome: 'SUCCESS' | 'DENIED' | 'FAILURE' | string;
  details?: string;
  ipAddress?: string;
  httpMethod?: string;
  requestPath?: string;
  createdAt: string;
}

export type SiteStatus = 'ACTIVE' | 'INACTIVE' | 'MAINTENANCE' | 'DECOMMISSIONED' | 'COMMISSIONING';

export interface Site {
  id: string;
  siteCode: string;
  name: string;
  address: string;
  city: string;
  state: string;
  postalCode: string;
  latitude: number;
  longitude: number;
  totalGridCapacityKw: number;
  status: SiteStatus;
  stationCount?: number;
  chargerCount?: number;
  activeLoadKw?: number;
  createdAt: string;
  updatedAt: string;
}

export type ChargerStatus = 'ONLINE' | 'OFFLINE' | 'FAULTED' | 'MAINTENANCE';
export type PowerType = 'AC' | 'DC';
export type ConnectorType = 'CCS2' | 'TYPE_2' | 'CHADEMO' | 'GB_T';
export type ConnectorStatus = 'AVAILABLE' | 'PREPARING' | 'CHARGING' | 'SUSPENDED_EV' | 'SUSPENDED_EVSE' | 'FAULTED' | 'UNAVAILABLE';

export interface Connector {
  id: string;
  chargerId: string;
  connectorIndex: number;
  type: ConnectorType;
  maxPowerKw: number;
  currentStatus: ConnectorStatus;
  tariffCode?: string;
}

export interface Charger {
  id: string;
  stationId: string;
  stationName?: string;
  siteId: string;
  siteName?: string;
  cmsChargerId: string;
  serialNumber?: string;
  vendor?: string;
  model?: string;
  firmwareVersion?: string;
  maxPowerOutputKw: number;
  powerType: PowerType;
  connectivityStatus: ChargerStatus;
  lastHeartbeatAt?: string;
  connectors?: Connector[];
  createdAt: string;
}

export type SessionStatus = 'STARTING' | 'IN_PROGRESS' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
export type AuthMethod = 'APP_REMOTE' | 'RFID' | 'AUTOCHARGE';
export type StopReason = 'REMOTE' | 'USER_STOP' | 'VEHICLE_FULL' | 'EMERGENCY_STOP' | 'FAULT' | 'OTHER';

export interface ChargingSession {
  id: string;
  sessionCode: string;
  cmsSessionReference?: string;
  chargerId: string;
  chargerCmsId: string;
  connectorId: string;
  connectorIndex: number;
  connectorType: ConnectorType;
  siteId: string;
  siteName: string;
  userId: string;
  userName: string;
  userEmail: string;
  vehicleId?: string;
  vehiclePlate?: string;
  fleetId?: string;
  fleetName?: string;
  authMethod: AuthMethod;
  status: SessionStatus;
  startTime?: string;
  stopTime?: string;
  startMeterKwh?: number;
  stopMeterKwh?: number;
  totalEnergyKwh: number;
  peakPowerKw: number;
  initialSocPercent?: number;
  finalSocPercent?: number;
  stopReason?: StopReason;
  costEstimate?: number;
  createdAt: string;
}

export interface Vehicle {
  id: string;
  licensePlate: string;
  vin: string;
  make: string;
  model: string;
  batteryCapacityKwh: number;
  supportedConnectors: string;
  rfidTag?: string;
  fleetId?: string;
  fleetName?: string;
  status: 'ACTIVE' | 'MAINTENANCE' | 'INACTIVE';
  dailyQuotaKwh?: number;
  createdAt: string;
}

export type BillingModel = 'PREPAID' | 'POSTPAID_MONTHLY';
export type FleetStatus = 'ACTIVE' | 'SUSPENDED';

export interface Fleet {
  id: string;
  fleetCode: string;
  companyName: string;
  taxRegistrationNo?: string;
  billingModel: BillingModel;
  creditLimit: number;
  currentBalance: number;
  managerUserId: string;
  managerName?: string;
  status: FleetStatus;
  vehicleCount?: number;
  driverCount?: number;
  activeSessionsCount?: number;
  totalEnergyConsumedKwh?: number;
  createdAt: string;
}

export interface MeterReading {
  id: number;
  sessionId: string;
  chargerId: string;
  connectorId: string;
  recordedAt: string;
  energyMeterKwh: number;
  activePowerKw: number;
  currentAmperage?: number;
  voltage?: number;
  socPercent?: number;
}

export interface FinanceSyncRecord {
  id: string;
  sessionId: string;
  sessionCode: string;
  financeTransactionRef?: string;
  financeInvoiceRef?: string;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED' | 'RECONCILED';
  totalAmountBilled: number;
  currency: string;
  idempotencyKey: string;
  syncAttempts: number;
  lastSyncedAt?: string;
  lastErrorMessage?: string;
  createdAt: string;
}

export interface OutboxEvent {
  id: string;
  aggregateType: string;
  aggregateId: string;
  eventType: string;
  destination: string;
  status: 'PENDING' | 'PUBLISHED' | 'FAILED';
  retryCount: number;
  payload: string;
  createdAt: string;
  processedAt?: string;
}

export interface DashboardSummary {
  totalSites: number;
  totalChargers: number;
  onlineChargers: number;
  offlineChargers: number;
  chargerUptimePercentage: number;
  activeChargingSessions: number;
  totalEnergyConsumptionKwh: number;
  currentTotalPowerDrawKw: number;
  todayRevenue: number;
  recentChargingActivity: ChargingSession[];
}

export interface ApiResponse<T> {
  success: boolean;
  message?: string;
  timestamp: string;
  data: T;
  error?: {
    code: string;
    message: string;
    details?: Record<string, string>;
  };
}

export type NotificationCategory =
  | 'CHARGER_OFFLINE'
  | 'CHARGER_FAULT'
  | 'SESSION_COMPLETED'
  | 'INTEGRATION_FAILURE'
  | 'SYSTEM';

export type NotificationSeverity = 'INFO' | 'WARNING' | 'CRITICAL';

export interface NotificationItem {
  id: string;
  organizationId?: string;
  siteId?: string;
  fleetId?: string;
  targetUserId?: string;
  category: NotificationCategory;
  severity: NotificationSeverity;
  title: string;
  message: string;
  referenceType?: string;
  referenceId?: string;
  requiredPermission: string;
  read: boolean;
  readAt?: string;
  createdAt: string;
}

export interface NotificationPreferenceItem {
  id: string;
  organizationId: string;
  category: NotificationCategory;
  enabled: boolean;
  minSeverity: NotificationSeverity;
  offlineThresholdSeconds: number;
  updatedAt?: string;
}

export interface PageResponse<T> {
  content: T[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}
