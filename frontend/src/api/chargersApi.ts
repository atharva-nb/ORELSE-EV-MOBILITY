import axiosClient from './axiosClient';
import { Charger, PageResponse } from '../types';

export interface ChargerFilterParams {
  siteId?: string;
  status?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: string;
}

export interface CreateChargerRequest {
  siteId?: string;
  stationId?: string;
  cmsChargerId: string;
  serialNumber?: string;
  vendor?: string;
  model?: string;
  firmwareVersion?: string;
  maxPowerOutputKw: number;
  powerType: 'AC' | 'DC';
}

export interface UpdateChargerRequest {
  serialNumber?: string;
  vendor?: string;
  model?: string;
  firmwareVersion?: string;
  maxPowerOutputKw?: number;
  connectivityStatus?: string;
}

export interface ChargerStatusResponse {
  chargerId: string;
  cmsChargerId: string;
  serialNumber?: string;
  vendor?: string;
  model?: string;
  connectivityStatus: string;
  lastHeartbeatAt?: string;
  maxPowerOutputKw: number;
  powerType: string;
  siteId?: string;
  siteName?: string;
  connectors: Array<{
    connectorId: string;
    connectorIndex: number;
    type: string;
    currentStatus: string;
    maxPowerKw: number;
    tariffCode?: string;
  }>;
}

export const chargersApi = {
  getChargers: async (params?: ChargerFilterParams): Promise<PageResponse<Charger>> => {
    return await axiosClient.get('/chargers', { params });
  },

  getChargerById: async (id: string): Promise<Charger> => {
    return await axiosClient.get(`/chargers/${id}`);
  },

  getChargerStatus: async (id: string): Promise<ChargerStatusResponse> => {
    return await axiosClient.get(`/chargers/${id}/status`);
  },

  getChargerByCmsId: async (cmsChargerId: string): Promise<Charger> => {
    return await axiosClient.get(`/chargers/cms/${cmsChargerId}`);
  },

  getChargersBySite: async (siteId: string): Promise<Charger[]> => {
    return await axiosClient.get(`/chargers/site/${siteId}`);
  },

  createCharger: async (data: CreateChargerRequest): Promise<Charger> => {
    return await axiosClient.post('/chargers', data);
  },

  updateCharger: async (id: string, data: UpdateChargerRequest): Promise<Charger> => {
    return await axiosClient.put(`/chargers/${id}`, data);
  },
};
