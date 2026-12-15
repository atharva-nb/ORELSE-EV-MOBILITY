import axiosClient from './axiosClient';
import { FinanceSyncRecord, OutboxEvent, PageResponse } from '../types';

export interface BillingRecordResponse {
  id: string;
  sessionId: string;
  sessionCode: string;
  energyCharge: number;
  idleCharge: number;
  taxAmount: number;
  totalAmount: number;
  currency: string;
  idempotencyKey: string;
  southboundInvoiceId?: string;
  southboundPaymentId?: string;
  billingStatus: 'PENDING' | 'SUBMITTED' | 'INVOICED' | 'PAID' | 'SYNCED' | 'REFUNDED' | 'FAILED';
  reconciliationStatus: string;
  createdAt: string;
}

export const financeApi = {
  getBillingRecords: async (params?: {
    status?: string;
    page?: number;
    size?: number;
    sortBy?: string;
    sortDir?: string;
  }): Promise<PageResponse<BillingRecordResponse>> => {
    return await axiosClient.get('/finance', { params });
  },

  getSyncRecords: async (params?: { status?: string; page?: number; size?: number }): Promise<FinanceSyncRecord[]> => {
    const res: PageResponse<BillingRecordResponse> = await axiosClient.get('/finance', { params });
    if (res && res.content) {
      return res.content.map((b) => ({
        id: b.id,
        sessionId: b.sessionId,
        sessionCode: b.sessionCode,
        financeInvoiceRef: b.southboundInvoiceId,
        financeTransactionRef: b.southboundPaymentId,
        syncStatus:
          b.billingStatus === 'PAID' || b.billingStatus === 'SYNCED'
            ? 'SYNCED'
            : b.billingStatus === 'REFUNDED'
            ? 'RECONCILED'
            : b.billingStatus === 'FAILED'
            ? 'FAILED'
            : 'PENDING',
        totalAmountBilled: b.totalAmount || 0,
        currency: b.currency || 'INR',
        idempotencyKey: b.idempotencyKey,
        syncAttempts: 1,
        createdAt: b.createdAt,
        lastSyncedAt:
          b.billingStatus === 'PAID' || b.billingStatus === 'SYNCED' ? b.createdAt : undefined,
      }));
    }
    return [];
  },

  processRefund: async (id: string, refundAmount: number, reason: string): Promise<BillingRecordResponse> => {
    return await axiosClient.post(`/finance/${id}/refund`, { refundAmount, reason });
  },

  getOutboxEvents: async (): Promise<OutboxEvent[]> => {
    return await axiosClient.get('/integration/outbox');
  },

  triggerManualSync: async (): Promise<{ status: string; processedCount: number }> => {
    return await axiosClient.post('/integration/outbox/dispatch');
  },
};
