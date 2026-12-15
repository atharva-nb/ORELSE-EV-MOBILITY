import axiosClient from './axiosClient';
import { Site, PageResponse } from '../types';

export interface SiteFilterParams {
  city?: string;
  status?: string;
  query?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: string;
}

export interface CreateSiteRequest {
  siteCode: string;
  name: string;
  address: string;
  city: string;
  state: string;
  postalCode: string;
  latitude: number;
  longitude: number;
  totalGridCapacityKw: number;
  status?: string;
}

export interface UpdateSiteRequest {
  name?: string;
  address?: string;
  city?: string;
  state?: string;
  postalCode?: string;
  latitude?: number;
  longitude?: number;
  totalGridCapacityKw?: number;
  status?: string;
}

export const sitesApi = {
  getSites: async (params?: SiteFilterParams): Promise<PageResponse<Site>> => {
    return await axiosClient.get('/sites', { params });
  },

  getSiteById: async (id: string): Promise<Site> => {
    return await axiosClient.get(`/sites/${id}`);
  },

  getSiteByCode: async (siteCode: string): Promise<Site> => {
    return await axiosClient.get(`/sites/code/${siteCode}`);
  },

  createSite: async (data: CreateSiteRequest): Promise<Site> => {
    return await axiosClient.post('/sites', data);
  },

  updateSite: async (id: string, data: UpdateSiteRequest): Promise<Site> => {
    return await axiosClient.put(`/sites/${id}`, data);
  },

  deleteSite: async (id: string): Promise<void> => {
    return await axiosClient.delete(`/sites/${id}`);
  },
};
