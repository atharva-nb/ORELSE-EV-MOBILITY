import axiosClient from './axiosClient';

export interface ReportFilterRequest {
  siteId?: string;
  fleetId?: string;
  startDate?: string;
  endDate?: string;
}

export interface ReportDataResponse {
  reportType: string;
  generatedAt: string;
  totalSessionsAnalyzed: number;
  totalEnergyDispensedKwh: number;
  totalRevenueGenerated: number;
  averageEnergyPerSessionKwh: number;
  records: Array<Record<string, unknown>>;
}

export const reportsApi = {
  generateEnergyReport: async (filter?: ReportFilterRequest): Promise<ReportDataResponse> => {
    return await axiosClient.post('/reports/energy', filter || {});
  },

  generateFleetReport: async (filter?: ReportFilterRequest): Promise<ReportDataResponse> => {
    return await axiosClient.post('/reports/fleets', filter || {});
  },

  generateFinancialReport: async (filter?: ReportFilterRequest): Promise<ReportDataResponse> => {
    return await axiosClient.post('/reports/financial', filter || {});
  },
};
