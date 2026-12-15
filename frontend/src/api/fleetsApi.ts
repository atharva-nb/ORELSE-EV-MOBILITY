import axiosClient from './axiosClient';
import { Fleet, PageResponse } from '../types';

export interface FleetFilterParams {
  status?: string;
  query?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: string;
}

export interface CreateFleetRequest {
  fleetCode: string;
  companyName: string;
  taxRegistrationNo?: string;
  billingModel: 'PREPAID' | 'POSTPAID_MONTHLY';
  creditLimit: number;
  managerUserId: string;
}

export interface UpdateFleetRequest {
  companyName?: string;
  taxRegistrationNo?: string;
  billingModel?: 'PREPAID' | 'POSTPAID_MONTHLY';
  creditLimit?: number;
  status?: string;
}

export interface AssignFleetVehicleRequest {
  vehicleId: string;
  dailyChargingKwhQuota?: number;
  notes?: string;
}

export interface FleetVehicleResponse {
  id: string;
  fleetId: string;
  fleetCode: string;
  vehicleId: string;
  licensePlate: string;
  vin: string;
  make: string;
  model: string;
  batteryCapacityKwh: number;
  supportedConnectors: string;
  dailyChargingKwhQuota?: number;
  isActive: boolean;
  assignedAt: string;
  unassignedAt?: string;
  notes?: string;
}

export interface FleetUtilizationResponse {
  fleetId: string;
  fleetCode: string;
  companyName: string;
  status: string;
  billingModel: string;
  creditLimit: number;
  currentBalance: number;
  creditUtilizationPercentage: number;
  totalAssignedVehicles: number;
  activeAssignedVehicles: number;
  activeChargingSessions: number;
  totalEnergyConsumedKwh: number;
  totalDailyQuotaAllocatedKwh: number;
}

export const fleetsApi = {
  getFleets: async (params?: FleetFilterParams): Promise<PageResponse<Fleet>> => {
    return await axiosClient.get('/fleets', { params });
  },

  getFleetById: async (id: string): Promise<Fleet> => {
    return await axiosClient.get(`/fleets/${id}`);
  },

  getFleetByCode: async (code: string): Promise<Fleet> => {
    return await axiosClient.get(`/fleets/code/${code}`);
  },

  getFleetUtilization: async (id: string): Promise<FleetUtilizationResponse> => {
    return await axiosClient.get(`/fleets/${id}/utilization`);
  },

  getFleetVehicles: async (fleetId: string): Promise<FleetVehicleResponse[]> => {
    return await axiosClient.get(`/fleets/${fleetId}/vehicles`);
  },

  createFleet: async (data: CreateFleetRequest): Promise<Fleet> => {
    return await axiosClient.post('/fleets', data);
  },

  updateFleet: async (id: string, data: UpdateFleetRequest): Promise<Fleet> => {
    return await axiosClient.put(`/fleets/${id}`, data);
  },

  assignVehicle: async (fleetId: string, data: AssignFleetVehicleRequest): Promise<FleetVehicleResponse> => {
    return await axiosClient.post(`/fleets/${fleetId}/vehicles`, data);
  },

  unassignVehicle: async (fleetId: string, vehicleId: string): Promise<void> => {
    return await axiosClient.delete(`/fleets/${fleetId}/vehicles/${vehicleId}`);
  },
};
