import axiosClient from './axiosClient';
import { ChargingSession, PageResponse } from '../types';

export interface SessionFilterParams {
  userId?: string;
  fleetId?: string;
  siteId?: string;
  chargerId?: string;
  connectorId?: string;
  status?: string;
  startDate?: string;
  endDate?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: string;
}

export interface StartSessionRequest {
  connectorId: string;
  vehicleId?: string;
  fleetId?: string;
  authMethod?: string;
}

export interface StopSessionRequest {
  stopReason?: string;
}

export interface SessionEnergyResponse {
  sessionId: string;
  sessionCode: string;
  cmsSessionReference?: string;
  siteId?: string;
  siteName: string;
  chargerCmsId: string;
  connectorIndex?: number;
  connectorType?: string;
  startMeterKwh?: number;
  stopMeterKwh?: number;
  totalEnergyKwh: number;
  peakPowerKw: number;
  durationMinutes: number;
  initialSocPercent?: number;
  finalSocPercent?: number;
  status: string;
  startTime?: string;
  stopTime?: string;
}

export interface NetworkEnergyConsumptionResponse {
  totalEnergyConsumedKwh: number;
  currentActivePowerDrawKw: number;
  totalSessionsRecorded: number;
  siteId?: string;
  startDate?: string;
  endDate?: string;
}

export const sessionsApi = {
  getSessions: async (params?: SessionFilterParams): Promise<PageResponse<ChargingSession>> => {
    return await axiosClient.get('/sessions', { params });
  },

  getSessionById: async (id: string): Promise<ChargingSession> => {
    return await axiosClient.get(`/sessions/${id}`);
  },

  getSessionEnergy: async (id: string): Promise<SessionEnergyResponse> => {
    return await axiosClient.get(`/sessions/${id}/energy`);
  },

  getNetworkEnergySummary: async (params?: { siteId?: string; startDate?: string; endDate?: string }): Promise<NetworkEnergyConsumptionResponse> => {
    return await axiosClient.get('/sessions/energy-summary', { params });
  },

  getActiveSessions: async (): Promise<ChargingSession[]> => {
    return await axiosClient.get('/sessions/active');
  },

  startSession: async (data: StartSessionRequest): Promise<ChargingSession> => {
    return await axiosClient.post('/sessions/start', data);
  },

  stopSession: async (id: string, data?: StopSessionRequest): Promise<ChargingSession> => {
    return await axiosClient.post(`/sessions/${id}/stop`, data || {});
  },

  unlockConnector: async (id: string): Promise<void> => {
    return await axiosClient.post(`/sessions/${id}/unlock`);
  },
};
