import axiosClient from './axiosClient';
import { PageResponse } from '../types';

// ---------------------------------------------------------------- types (mirror DiscomDtos.java)

export interface Discom {
  id: string;
  code: string;
  name: string;
  legalName?: string | null;
  stateCode: string;
  status: 'ACTIVE' | 'INACTIVE';
  contactEmail?: string | null;
  contactPhone?: string | null;
  website?: string | null;
  organizationId?: string | null;
  regionCount: number;
  officerCount: number;
}

export interface DiscomInput {
  code: string;
  name: string;
  legalName?: string;
  stateCode: string;
  status?: 'ACTIVE' | 'INACTIVE';
  contactEmail?: string;
  contactPhone?: string;
  website?: string;
}

export type RegionLevel = 'ZONE' | 'CIRCLE' | 'DIVISION' | 'SUBDIVISION';
export interface DiscomRegion {
  id: string;
  discomId: string;
  parentId?: string | null;
  level: RegionLevel;
  code: string;
  name: string;
  active: boolean;
}

export interface DiscomOfficer {
  id: string;
  userId: string;
  fullName?: string | null;
  email?: string | null;
  discomId: string;
  designation?: string | null;
  active: boolean;
  regionIds: string[];
}

export type CodeType = 'CONNECTION_TYPE' | 'CONSUMER_CATEGORY' | 'REQUEST_TYPE' | 'METER_TYPE' | 'DOCUMENT_TYPE';
export const CODE_TYPES: CodeType[] = ['CONNECTION_TYPE', 'CONSUMER_CATEGORY', 'REQUEST_TYPE', 'METER_TYPE', 'DOCUMENT_TYPE'];
export interface ConfigCode {
  id: string;
  discomId: string;
  codeType: CodeType;
  code: string;
  label: string;
  active: boolean;
}

export interface IntegrationError {
  id: string;
  operation: string;
  errorCode?: string | null;
  errorMessage: string;
  occurredAt: string;
}

export interface IntegrationConfig {
  discomId: string;
  adapterType: 'MANUAL' | 'DOCUMENT' | 'REST';
  credentialRef?: string | null;
  credentialRotatedAt?: string | null;
  notes?: string | null;
  submitsElectronically: boolean;
  syncsStatus: boolean;
  fetchesMeterReadings: boolean;
  capabilityDescription: string;
  openErrors: IntegrationError[];
}

export interface TariffProfile {
  id: string;
  discomId: string;
  categoryCode: string;
  effectiveFrom: string;
  effectiveTo?: string | null;
  components: Record<string, unknown>;
  sourceReference: string;
  approvedByUserId?: string | null;
  createdAt: string;
}

export type ConnectionStatus = 'APPLIED' | 'ACTIVE' | 'DISCONNECTED' | 'CLOSED';
export interface ElectricityConnection {
  id: string;
  discomId: string;
  discomCode: string;
  discomName: string;
  regionId?: string | null;
  regionName?: string | null;
  organizationId: string;
  siteId?: string | null;
  siteName?: string | null;
  consumerNumber: string;
  connectionTypeCode: string;
  consumerCategoryCode: string;
  supplyVoltageKv: number;
  phase: number;
  sanctionedLoadKw?: number | null;
  contractDemandKva?: number | null;
  status: ConnectionStatus;
  appliedOn?: string | null;
  energizedOn?: string | null;
  updatedAt: string;
}

export interface ConnectionInput {
  discomId: string;
  regionId?: string;
  organizationId?: string;
  siteId?: string;
  consumerNumber: string;
  connectionTypeCode: string;
  consumerCategoryCode: string;
  supplyVoltageKv: number;
  phase: number;
  sanctionedLoadKw?: number;
  contractDemandKva?: number;
  appliedOn?: string;
}

export interface ConnectionUpdate {
  regionId?: string;
  siteId?: string;
  sanctionedLoadKw?: number;
  contractDemandKva?: number;
  status?: ConnectionStatus;
  appliedOn?: string;
  energizedOn?: string;
}

export interface MeterReading {
  id: string;
  meterId: string;
  readingAt: string;
  kwh: number;
  kvah?: number | null;
  kvarh?: number | null;
  maxDemandKva?: number | null;
  source: 'MANUAL' | 'CSV' | 'API' | 'BILL';
  verified: boolean;
  enteredBy?: string | null;
}

export interface UtilityMeter {
  id: string;
  connectionId: string;
  meterNumber: string;
  meterTypeCode: string;
  ctRatio?: string | null;
  ptRatio?: string | null;
  multiplyingFactor: number;
  installedOn?: string | null;
  removedOn?: string | null;
  latestReading?: MeterReading | null;
}

export interface MeterInput {
  meterNumber: string;
  meterTypeCode: string;
  ctRatio?: string;
  ptRatio?: string;
  multiplyingFactor?: number;
  installedOn?: string;
}

export interface ReadingInput {
  readingAt: string;
  kwh: number;
  kvah?: number;
  kvarh?: number;
  maxDemandKva?: number;
  source?: 'MANUAL' | 'BILL';
}

export interface MeterConsumption {
  meterId: string;
  meterNumber: string;
  multiplyingFactor: number;
  firstReadingAt?: string | null;
  lastReadingAt?: string | null;
  registerDeltaKwh?: number | null;
  consumptionKwh?: number | null;
  maxDemandKva?: number | null;
  readings: number;
}

export interface Consumption {
  connectionId: string;
  from: string;
  to: string;
  totalKwh: number;
  meters: MeterConsumption[];
  note: string;
}

export type DiscomRequestStatus =
  | 'DRAFT' | 'SUBMITTED' | 'ACKNOWLEDGED' | 'UNDER_REVIEW' | 'INFO_REQUESTED'
  | 'APPROVED' | 'REJECTED' | 'CLOSED' | 'CANCELLED';

export type DiscomRequestActionName =
  | 'SUBMIT' | 'ACKNOWLEDGE' | 'START_REVIEW' | 'REQUEST_INFO' | 'RESPOND' | 'APPROVE' | 'REJECT' | 'CLOSE' | 'CANCEL';

export interface WorkflowHistoryEntry {
  id: string;
  fromStatus?: string | null;
  toStatus: string;
  actorUserId?: string | null;
  actorType: string;
  comment?: string | null;
  at: string;
}

export interface DiscomRequest {
  id: string;
  requestNumber: string;
  discomId: string;
  discomCode: string;
  regionId: string;
  regionName?: string | null;
  organizationId: string;
  siteId?: string | null;
  siteName?: string | null;
  connectionId?: string | null;
  consumerNumber?: string | null;
  requestTypeCode: string;
  title: string;
  description?: string | null;
  requestedLoadKw?: number | null;
  status: DiscomRequestStatus;
  externalReference?: string | null;
  submittedAt?: string | null;
  decidedAt?: string | null;
  decidedBy?: string | null;
  decisionComment?: string | null;
  createdBy?: string | null;
  createdAt: string;
  updatedAt: string;
  availableActions: DiscomRequestActionName[];
  history: WorkflowHistoryEntry[];
}

export interface DiscomRequestInput {
  discomId: string;
  regionId: string;
  organizationId?: string;
  siteId?: string;
  connectionId?: string;
  requestTypeCode: string;
  title: string;
  description?: string;
  requestedLoadKw?: number;
}

// ---------------------------------------------------------------- API

export const discomApi = {
  list: (): Promise<Discom[]> => axiosClient.get('/discoms'),
  get: (id: string): Promise<Discom> => axiosClient.get(`/discoms/${id}`),
  create: (body: DiscomInput): Promise<Discom> => axiosClient.post('/discoms', body),
  update: (id: string, body: DiscomInput): Promise<Discom> => axiosClient.put(`/discoms/${id}`, body),

  regions: (id: string): Promise<DiscomRegion[]> => axiosClient.get(`/discoms/${id}/regions`),
  createRegion: (id: string, body: { level: RegionLevel; code: string; name: string; parentId?: string }): Promise<DiscomRegion> =>
    axiosClient.post(`/discoms/${id}/regions`, body),
  pincodes: (id: string, regionId: string): Promise<{ id: string; regionId: string; pincode: string }[]> =>
    axiosClient.get(`/discoms/${id}/regions/${regionId}/pincodes`),
  addPincode: (id: string, regionId: string, pincode: string) =>
    axiosClient.post(`/discoms/${id}/regions/${regionId}/pincodes`, { pincode }),

  officers: (id: string): Promise<DiscomOfficer[]> => axiosClient.get(`/discoms/${id}/officers`),
  assignOfficer: (id: string, body: { userId: string; designation?: string; regionIds: string[] }): Promise<DiscomOfficer> =>
    axiosClient.post(`/discoms/${id}/officers`, body),
  updateOfficer: (id: string, officerId: string, body: { userId: string; designation?: string; active?: boolean; regionIds: string[] }) =>
    axiosClient.put(`/discoms/${id}/officers/${officerId}`, body),

  configCodes: (id: string, codeType?: CodeType): Promise<ConfigCode[]> =>
    axiosClient.get(`/discoms/${id}/config-codes`, { params: codeType ? { codeType } : undefined }),
  createConfigCode: (id: string, body: { codeType: CodeType; code: string; label: string }): Promise<ConfigCode> =>
    axiosClient.post(`/discoms/${id}/config-codes`, body),
  updateConfigCode: (id: string, codeId: string, body: { codeType: CodeType; code: string; label: string; active: boolean }) =>
    axiosClient.put(`/discoms/${id}/config-codes/${codeId}`, body),

  integration: (id: string): Promise<IntegrationConfig> => axiosClient.get(`/discoms/${id}/integration`),
  updateIntegration: (id: string, body: { adapterType: string; credentialRef?: string; notes?: string }): Promise<IntegrationConfig> =>
    axiosClient.put(`/discoms/${id}/integration`, body),

  tariffs: (id: string): Promise<TariffProfile[]> => axiosClient.get(`/discoms/${id}/tariff-profiles`),
  createTariff: (id: string, body: { categoryCode: string; effectiveFrom: string; effectiveTo?: string; components: Record<string, unknown>; sourceReference: string }): Promise<TariffProfile> =>
    axiosClient.post(`/discoms/${id}/tariff-profiles`, body),
  closeTariff: (id: string, tariffId: string, effectiveTo: string): Promise<TariffProfile> =>
    axiosClient.post(`/discoms/${id}/tariff-profiles/${tariffId}/close`, { effectiveTo }),
};

export const electricityApi = {
  list: (params: { discomId?: string; status?: string; query?: string; page?: number; size?: number }): Promise<PageResponse<ElectricityConnection>> =>
    axiosClient.get('/electricity-connections', { params }),
  get: (id: string): Promise<ElectricityConnection> => axiosClient.get(`/electricity-connections/${id}`),
  create: (body: ConnectionInput): Promise<ElectricityConnection> => axiosClient.post('/electricity-connections', body),
  update: (id: string, body: ConnectionUpdate): Promise<ElectricityConnection> => axiosClient.put(`/electricity-connections/${id}`, body),
  consumption: (id: string, from: string, to: string): Promise<Consumption> =>
    axiosClient.get(`/electricity-connections/${id}/consumption`, { params: { from, to } }),
  meters: (id: string): Promise<UtilityMeter[]> => axiosClient.get(`/electricity-connections/${id}/meters`),
  addMeter: (id: string, body: MeterInput): Promise<UtilityMeter> => axiosClient.post(`/electricity-connections/${id}/meters`, body),
  readings: (meterId: string, limit = 50): Promise<MeterReading[]> =>
    axiosClient.get(`/utility-meters/${meterId}/readings`, { params: { limit } }),
  addReading: (meterId: string, body: ReadingInput): Promise<MeterReading> => axiosClient.post(`/utility-meters/${meterId}/readings`, body),
  importReadings: (meterId: string, file: File): Promise<{ imported: number; errors: string[] }> => {
    const form = new FormData();
    form.append('file', file);
    return axiosClient.post(`/utility-meters/${meterId}/readings/import`, form, { headers: { 'Content-Type': 'multipart/form-data' } });
  },
};

export const discomRequestApi = {
  list: (params: { discomId?: string; status?: string; page?: number; size?: number }): Promise<PageResponse<DiscomRequest>> =>
    axiosClient.get('/discom-requests', { params }),
  get: (id: string): Promise<DiscomRequest> => axiosClient.get(`/discom-requests/${id}`),
  create: (body: DiscomRequestInput): Promise<DiscomRequest> => axiosClient.post('/discom-requests', body),
  act: (id: string, body: { action: DiscomRequestActionName; comment?: string; externalReference?: string }): Promise<DiscomRequest> =>
    axiosClient.post(`/discom-requests/${id}/actions`, body),
};
