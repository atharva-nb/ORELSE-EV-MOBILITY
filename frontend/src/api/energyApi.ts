import axiosClient from './axiosClient';
import { MeterReading, PageResponse } from '../types';

export interface SiteEnergyUsageResponse {
  siteId: string;
  siteCode: string;
  siteName: string;
  totalGridCapacityKw: number;
  totalEnergyConsumedKwh: number;
  peakPowerRecordedKw: number;
  totalSessionsCount: number;
  startDate?: string;
  endDate?: string;
  dailyUsageBreakdown: Array<{
    date: string;
    energyKwh: number;
    peakPowerKw: number;
    sessionCount: number;
  }>;
}

export interface SiteLoadSummaryResponse {
  siteId: string;
  siteCode: string;
  siteName: string;
  totalGridCapacityKw: number;
  currentLoadKw: number;
  availableHeadroomKw: number;
  loadPercentage: number;
  totalChargers: number;
  activeChargingSessions: number;
}

export interface GridCapacityResponse {
  totalGridCapacityKw: number;
  totalActivePowerDrawKw: number;
  totalAvailableHeadroomKw: number;
  overallUtilizationPercentage: number;
  siteLoads: SiteLoadSummaryResponse[];
}

export const energyApi = {
  getSiteEnergyUsage: async (siteId: string, startDate?: string, endDate?: string): Promise<SiteEnergyUsageResponse> => {
    return await axiosClient.get('/energy/usage', { params: { siteId, startDate, endDate } });
  },

  getSiteLoadSummary: async (siteId: string): Promise<SiteLoadSummaryResponse> => {
    return await axiosClient.get(`/energy/site/${siteId}`);
  },

  getNetworkGridOverview: async (): Promise<GridCapacityResponse> => {
    return await axiosClient.get('/energy/overview');
  },

  getMeterReadings: async (params?: {
    sessionId?: string;
    chargerId?: string;
    connectorId?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<MeterReading>> => {
    return await axiosClient.get('/energy/meter-readings', { params });
  },
};
