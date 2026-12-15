import axiosClient from './axiosClient';
import { PageResponse } from '../types';

export interface Invitation {
  id: string;
  userId: string;
  email: string;
  fullName?: string | null;
  organizationId?: string | null;
  organizationName?: string | null;
  roleNames: string;
  status: 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED';
  expiresAt: string;
  createdAt?: string | null;
  acceptedAt?: string | null;
  revokedAt?: string | null;
  invitedBy?: string | null;
  /** Only present in the response that creates or re-issues an invitation. Never stored client-side. */
  activationToken?: string | null;
}

export interface CreateInvitationPayload {
  email: string;
  fullName: string;
  phoneNumber?: string;
  organizationId?: string;
  roles: string[];
  assignedSiteIds?: string[];
  assignedFleetIds?: string[];
}

/** The token is put in the URL fragment, which browsers never send to a server. */
export const activationLink = (token: string): string => `${window.location.origin}/activate#token=${encodeURIComponent(token)}`;

export const invitationApi = {
  invite: (payload: CreateInvitationPayload): Promise<Invitation> => axiosClient.post('/users/invitations', payload),
  list: (params?: { organizationId?: string; status?: string; page?: number; size?: number }): Promise<PageResponse<Invitation>> =>
    axiosClient.get('/users/invitations', { params }),
  revoke: (id: string): Promise<Invitation> => axiosClient.post(`/users/invitations/${id}/revoke`),
  resend: (id: string): Promise<Invitation> => axiosClient.post(`/users/invitations/${id}/resend`),
  inspect: (token: string): Promise<Invitation> => axiosClient.post('/auth/invitations/inspect', { token }),
  accept: (token: string, password: string): Promise<unknown> =>
    axiosClient.post('/auth/invitations/accept', { token, password }),
};
