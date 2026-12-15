import axiosClient from './axiosClient';
import { Vehicle, PageResponse } from '../types';

export interface VehicleFilterParams {
  fleetId?: string;
  status?: string;
  query?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: string;
}

export interface CreateVehicleRequest {
  licensePlate: string;
  vin: string;
  make: string;
  model: string;
  batteryCapacityKwh: number;
  supportedConnectors: string;
  rfidTag?: string;
  fleetId?: string;
}

export interface UpdateVehicleRequest {
  licensePlate?: string;
  make?: string;
  model?: string;
  batteryCapacityKwh?: number;
  supportedConnectors?: string;
  rfidTag?: string;
  status?: string;
}

export const vehiclesApi = {
  getVehicles: async (params?: VehicleFilterParams): Promise<PageResponse<Vehicle>> => {
    return await axiosClient.get('/vehicles', { params });
  },

  getVehicleById: async (id: string): Promise<Vehicle> => {
    return await axiosClient.get(`/vehicles/${id}`);
  },

  getVehicleByPlate: async (plate: string): Promise<Vehicle> => {
    return await axiosClient.get(`/vehicles/plate/${plate}`);
  },

  getVehiclesByFleet: async (fleetId: string): Promise<Vehicle[]> => {
    return await axiosClient.get(`/vehicles/fleet/${fleetId}`);
  },

  createVehicle: async (data: CreateVehicleRequest): Promise<Vehicle> => {
    return await axiosClient.post('/vehicles', data);
  },

  updateVehicle: async (id: string, data: UpdateVehicleRequest): Promise<Vehicle> => {
    return await axiosClient.put(`/vehicles/${id}`, data);
  },
};
