import axiosClient from './axiosClient';
import { User } from '../types';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export const authApi = {
  login: async (credentials: LoginRequest): Promise<AuthResponse> => {
    return await axiosClient.post('/auth/login', credentials);
  },

  refreshToken: async (token: string): Promise<AuthResponse> => {
    return await axiosClient.post('/auth/refresh', { refreshToken: token });
  },

  /** Revokes the given refresh token server-side and records the sign-out. */
  logout: async (refreshToken?: string | null): Promise<void> => {
    return await axiosClient.post('/auth/logout', refreshToken ? { refreshToken } : {});
  },

  getCurrentUser: async (): Promise<User> => {
    return await axiosClient.get('/auth/me');
  },
};
