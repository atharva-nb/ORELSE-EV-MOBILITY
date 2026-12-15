import axiosClient from './axiosClient';
import { DashboardSummary, ChargingSession } from '../types';

export interface ChargerStatusSummary {
  totalChargers: number;
  onlineChargers: number;
  offlineChargers: number;
  uptimePercentage: number;
}

export interface ExecutiveKpis {
  totalSites: number;
  totalChargers: number;
  onlineChargers: number;
  chargerUptimePercentage: number;
  totalConnectors: number;
  availableConnectors: number;
  chargingConnectors: number;
  faultedConnectors: number;
  activeChargingSessions: number;
  currentTotalPowerDrawKw: number;
  totalEnergyDispensedTodayKwh: number;
  totalRevenueCollected: number;
  totalFleets: number;
  totalVehicles: number;
}

export interface StationOccupancy {
  stationId: string;
  stationCode: string;
  stationName: string;
  totalConnectors: number;
  occupiedConnectors: number;
  availableConnectors: number;
  occupancyPercentage: number;
}

export const dashboardApi = {
  getSummary: async (): Promise<DashboardSummary> => {
    return await axiosClient.get('/dashboard/summary');
  },

  getSitesCount: async (): Promise<{ totalSites: number }> => {
    return await axiosClient.get('/dashboard/sites-count');
  },

  getChargersCount: async (): Promise<{ totalChargers: number }> => {
    return await axiosClient.get('/dashboard/chargers-count');
  },

  getChargersStatus: async (): Promise<ChargerStatusSummary> => {
    return await axiosClient.get('/dashboard/chargers-status');
  },

  getActiveSessionsCount: async (): Promise<{ activeChargingSessions: number }> => {
    return await axiosClient.get('/dashboard/active-sessions');
  },

  getTotalEnergyConsumption: async (): Promise<{ totalEnergyConsumptionKwh: number }> => {
    return await axiosClient.get('/dashboard/total-energy');
  },

  getRecentActivity: async (): Promise<ChargingSession[]> => {
    return await axiosClient.get('/dashboard/recent-activity');
  },

  getExecutiveKpis: async (): Promise<ExecutiveKpis> => {
    return await axiosClient.get('/dashboard/kpis');
  },

  getStationOccupancyBreakdown: async (): Promise<StationOccupancy[]> => {
    return await axiosClient.get('/dashboard/occupancy');
  },
};
