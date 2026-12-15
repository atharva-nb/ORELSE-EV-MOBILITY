import axiosClient from './axiosClient';

// ---------------------------------------------------------------- types (mirror HostDtos.java / DocumentDtos.java)

export type HostType = 'INDIVIDUAL' | 'BUSINESS';
export const PROPERTY_TYPES = [
  'SHOPPING_MALL', 'HOTEL', 'RESTAURANT', 'PETROL_PUMP', 'OFFICE', 'COMMERCIAL_BUILDING', 'APARTMENT_COMPLEX', 'PARKING_OPERATOR', 'OTHER',
] as const;
export type PropertyType = (typeof PROPERTY_TYPES)[number];

export interface HostProfile {
  id: string;
  userId: string;
  organizationId: string;
  hostType: HostType;
  legalName: string;
  contactName: string;
  contactEmail: string;
  contactPhone: string;
  address?: string | null;
  city?: string | null;
  state?: string | null;
  pincode?: string | null;
  gstin?: string | null;
  propertyCount: number;
}

export interface HostProfileInput {
  hostType: HostType;
  legalName: string;
  contactName: string;
  contactEmail: string;
  contactPhone: string;
  address?: string;
  city?: string;
  state?: string;
  pincode?: string;
  gstin?: string;
}

export interface DocumentRequirement {
  documentTypeCode: string;
  mandatory: boolean;
  description?: string | null;
  currentStatus?: string | null;
}

export interface HostProperty {
  id: string;
  hostProfileId: string;
  organizationId: string;
  name: string;
  propertyType: PropertyType;
  address: string;
  city: string;
  state: string;
  pincode: string;
  latitude: number;
  longitude: number;
  parkingTotal: number;
  parkingOffered: number;
  ownershipBasis: 'OWNED' | 'LEASED' | 'AUTHORIZED';
  expectedCapacityKw?: number | null;
  preferredChargerType?: 'AC' | 'DC' | 'BOTH' | null;
  preferredPowerKw?: number | null;
  existingConsumerNumber?: string | null;
  existingSanctionedLoadKw?: number | null;
  discomId?: string | null;
  discomCode?: string | null;
  discomRegionId?: string | null;
  discomRegionName?: string | null;
  electricityConnectionId?: string | null;
  electricityConsumerNumber?: string | null;
  connectionSanctionedLoadKw?: number | null;
  status: 'DRAFT' | 'ACTIVE_LISTING' | 'LIVE' | 'ARCHIVED';
  siteId?: string | null;
  siteName?: string | null;
  siteStatus?: string | null;
  latestApplicationId?: string | null;
  latestApplicationStatus?: string | null;
  editable: boolean;
  documentRequirements: DocumentRequirement[];
}

export interface HostPropertyInput {
  name: string;
  propertyType: PropertyType;
  address: string;
  city: string;
  state: string;
  pincode: string;
  latitude: number;
  longitude: number;
  parkingTotal: number;
  parkingOffered: number;
  ownershipBasis: 'OWNED' | 'LEASED' | 'AUTHORIZED';
  expectedCapacityKw?: number | null;
  preferredChargerType?: 'AC' | 'DC' | 'BOTH' | null;
  preferredPowerKw?: number | null;
  existingConsumerNumber?: string | null;
  existingSanctionedLoadKw?: number | null;
}

export interface ApprovalStep {
  track: 'ORELSE' | 'DISCOM';
  status: string;
  discomRequestId?: string | null;
  discomRequestNumber?: string | null;
  discomRequestStatus?: string | null;
  evidenceDocumentId?: string | null;
  decidedBy?: string | null;
  decidedAt?: string | null;
  comment?: string | null;
}

export interface Milestone {
  milestoneType: string;
  mandatory: boolean;
  status: 'NOT_STARTED' | 'IN_PROGRESS' | 'DONE' | 'BLOCKED' | 'WAIVED';
  notes?: string | null;
  completedAt?: string | null;
  updatedAt?: string | null;
}

export interface CmsRegistration {
  id: string;
  chargerId: string;
  chargerCmsId?: string | null;
  status: string;
  verificationSource: 'MANUAL' | 'CMS_API';
  heartbeatVerifiedAt?: string | null;
  notes?: string | null;
  updatedAt?: string | null;
}

export interface ApplicationSummary {
  id: string;
  applicationNumber: string;
  status: string;
  propertyId: string;
  propertyName: string;
  propertyType: string;
  city: string;
  hostName?: string | null;
  orelseStatus?: string | null;
  discomStatus?: string | null;
  submittedAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ApplicationDetail {
  id: string;
  applicationNumber: string;
  status: string;
  previousApplicationId?: string | null;
  submittedAt?: string | null;
  decidedAt?: string | null;
  closedReason?: string | null;
  activatedAt?: string | null;
  viewer: 'SUPER' | 'HOST' | 'STAFF' | 'DISCOM';
  property: HostProperty;
  host?: { id: string; hostType: string; legalName: string; contactName: string; contactEmail: string; contactPhone: string } | null;
  orelseStep?: ApprovalStep | null;
  discomStep?: ApprovalStep | null;
  milestones: Milestone[];
  cmsRegistrations: CmsRegistration[];
  allowedActions: string[];
  createdAt: string;
  updatedAt: string;
}

export interface ActivationReport {
  ready: boolean;
  checks: { code: string; label: string; passed: boolean; detail?: string | null }[];
}

export interface HistoryEntry {
  entityType: string;
  entityId: string;
  fromStatus?: string | null;
  toStatus: string;
  actorType: string;
  comment?: string | null;
  at: string;
}

export interface DocumentInfo {
  id: string;
  ownerType: string;
  ownerId: string;
  documentTypeCode: string;
  originalFilename: string;
  contentType: string;
  sizeBytes: number;
  versionNo: number;
  replacesDocumentId?: string | null;
  status: 'UPLOADED' | 'VERIFIED' | 'REJECTED' | 'SUPERSEDED' | 'ARCHIVED';
  scanStatus: string;
  expiryDate?: string | null;
  uploadedAt: string;
  verifiedAt?: string | null;
  rejectionReason?: string | null;
  allowedActions: string[];
}

export interface DocumentType {
  code: string;
  acceptedFormats: string[];
}

// ---------------------------------------------------------------- calls

export const hostApi = {
  // The API omits `data` when there is no profile yet; treat anything without an id as "no profile".
  profile: async (): Promise<HostProfile | null> => {
    const p = (await axiosClient.get('/host/profile')) as unknown as HostProfile | null;
    return p && typeof p === 'object' && 'id' in p ? p : null;
  },
  saveProfile: (body: HostProfileInput): Promise<HostProfile> => axiosClient.put('/host/profile', body),
  properties: (): Promise<HostProperty[]> => axiosClient.get('/host/properties'),
  property: (id: string): Promise<HostProperty> => axiosClient.get(`/host-properties/${id}`),
  createProperty: (body: HostPropertyInput): Promise<HostProperty> => axiosClient.post('/host/properties', body),
  updateProperty: (id: string, body: HostPropertyInput): Promise<HostProperty> => axiosClient.put(`/host/properties/${id}`, body),
  setElectricity: (id: string, body: { discomId?: string | null; regionId?: string | null; electricityConnectionId?: string | null }): Promise<HostProperty> =>
    axiosClient.put(`/host-properties/${id}/electricity`, body),
  createApplication: (propertyId: string, previousApplicationId?: string): Promise<ApplicationDetail> =>
    axiosClient.post(`/host/properties/${propertyId}/applications`, previousApplicationId ? { previousApplicationId } : {}),
  profiles: (): Promise<HostProfile[]> => axiosClient.get('/host-profiles'),

  applications: (params?: { status?: string; propertyId?: string }): Promise<ApplicationSummary[]> =>
    axiosClient.get('/host-applications', { params }),
  application: (id: string): Promise<ApplicationDetail> => axiosClient.get(`/host-applications/${id}`),
  history: (id: string): Promise<HistoryEntry[]> => axiosClient.get(`/host-applications/${id}/history`),
  activationCheck: (id: string): Promise<ActivationReport> => axiosClient.get(`/host-applications/${id}/activation-check`),
  action: (id: string, action: string, body?: unknown): Promise<ApplicationDetail> =>
    axiosClient.post(`/host-applications/${id}/${action}`, body ?? {}),
  milestone: (id: string, type: string, body: { status: string; notes?: string }): Promise<ApplicationDetail> =>
    axiosClient.put(`/host-applications/${id}/milestones/${type}`, body),
  updateCms: (id: string, registrationId: string, body: { status: string; notes?: string }): Promise<ApplicationDetail> =>
    axiosClient.put(`/host-applications/${id}/cms-registrations/${registrationId}`, body),
};

const MULTIPART = { 'Content-Type': 'multipart/form-data' };

export const documentsApi = {
  types: (ownerType: string): Promise<DocumentType[]> => axiosClient.get('/documents/types', { params: { ownerType } }),
  list: (ownerType: string, ownerId: string, includeSuperseded = false): Promise<DocumentInfo[]> =>
    axiosClient.get('/documents', { params: { ownerType, ownerId, includeSuperseded } }),
  upload: (ownerType: string, ownerId: string, documentTypeCode: string, file: File): Promise<DocumentInfo> => {
    const form = new FormData();
    form.append('file', file);
    return axiosClient.post('/documents', form, { params: { ownerType, ownerId, documentTypeCode }, headers: MULTIPART });
  },
  replace: (id: string, file: File): Promise<DocumentInfo> => {
    const form = new FormData();
    form.append('file', file);
    return axiosClient.post(`/documents/${id}/replace`, form, { headers: MULTIPART });
  },
  verify: (id: string): Promise<DocumentInfo> => axiosClient.post(`/documents/${id}/verify`),
  reject: (id: string, reason: string): Promise<DocumentInfo> => axiosClient.post(`/documents/${id}/reject`, { reason }),
  history: (id: string): Promise<{ versionNo: number; fromStatus?: string; toStatus: string; actorType: string; comment?: string; at: string }[]> =>
    axiosClient.get(`/documents/${id}/history`),
  /** Streams the file through the authenticated API (no public URL) and saves it locally. */
  download: async (doc: DocumentInfo): Promise<void> => {
    const blob: Blob = await axiosClient.get(`/documents/${doc.id}/content`, { responseType: 'blob' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = doc.originalFilename;
    a.rel = 'noopener';
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  },
};

export const label = (code?: string | null): string =>
  code ? code.toLowerCase().split('_').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ') : '—';
