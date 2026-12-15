import axiosClient from './axiosClient';
import {
  NotificationCategory,
  NotificationItem,
  NotificationPreferenceItem,
  NotificationSeverity,
  PageResponse,
} from '../types';

export interface UpdateNotificationPreferencePayload {
  organizationId?: string;
  category: NotificationCategory;
  enabled: boolean;
  minSeverity: NotificationSeverity;
  offlineThresholdSeconds: number;
}

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

export const notificationApi = {
  getNotifications: async (params?: {
    category?: NotificationCategory;
    severity?: NotificationSeverity;
    unreadOnly?: boolean;
    organizationId?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<NotificationItem>> => {
    return await axiosClient.get('/notifications', { params });
  },

  getUnreadCount: async (): Promise<{ unreadCount: number }> => {
    return await axiosClient.get('/notifications/unread-count');
  },

  markAsRead: async (id: string): Promise<NotificationItem> => {
    return await axiosClient.patch(`/notifications/${id}/read`);
  },

  markAsUnread: async (id: string): Promise<NotificationItem> => {
    return await axiosClient.patch(`/notifications/${id}/unread`);
  },

  markAllAsRead: async (): Promise<{ markedCount: number }> => {
    return await axiosClient.post('/notifications/mark-all-read');
  },

  getPreferences: async (organizationId?: string): Promise<NotificationPreferenceItem[]> => {
    return await axiosClient.get('/notifications/preferences', {
      params: organizationId ? { organizationId } : undefined,
    });
  },

  updatePreference: async (
    payload: UpdateNotificationPreferencePayload
  ): Promise<NotificationPreferenceItem> => {
    return await axiosClient.put('/notifications/preferences', payload);
  },

  subscribeStream: (
    onNotification: (item: NotificationItem) => void,
    onStateChange?: (connected: boolean) => void
  ): (() => void) => {
    const token = localStorage.getItem('orelse_token');
    if (!token || typeof fetch === 'undefined') {
      onStateChange?.(false);
      return () => {};
    }

    const controller = new AbortController();
    let closed = false;

    const connect = async () => {
      try {
        const response = await fetch(`${baseURL}/notifications/stream`, {
          method: 'GET',
          headers: {
            Authorization: `Bearer ${token}`,
            Accept: 'text/event-stream',
          },
          signal: controller.signal,
        });

        if (!response.ok || !response.body) {
          onStateChange?.(false);
          return;
        }

        onStateChange?.(true);
        const reader = response.body.getReader();
        const decoder = new TextDecoder('utf-8');
        let buffer = '';

        while (!closed) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });

          const events = buffer.split(/\r?\n\r?\n/);
          buffer = events.pop() || '';

          for (const rawEvent of events) {
            let eventName = 'message';
            const dataLines: string[] = [];

            for (const line of rawEvent.split(/\r?\n/)) {
              if (line.startsWith('event:')) {
                eventName = line.slice(6).trim();
              } else if (line.startsWith('data:')) {
                dataLines.push(line.slice(5).trim());
              }
            }

            if (eventName === 'notification' && dataLines.length > 0) {
              try {
                const parsed = JSON.parse(dataLines.join('\n')) as NotificationItem;
                onNotification(parsed);
              } catch {
                // ignore malformed SSE chunk
              }
            }
          }
        }
      } catch {
        // abort or disconnect falls back seamlessly to polling
      } finally {
        if (!closed) {
          onStateChange?.(false);
        }
      }
    };

    connect();

    return () => {
      closed = true;
      onStateChange?.(false);
      controller.abort();
    };
  },
};
