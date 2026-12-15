import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { notificationApi } from '../api/notificationApi';
import { useAuth } from './AuthContext';
import { NotificationItem } from '../types';

interface NotificationContextType {
  recentNotifications: NotificationItem[];
  unreadCount: number;
  isStreamConnected: boolean;
  isLoading: boolean;
  lastEventRevision: number;
  refreshNotifications: () => Promise<void>;
  markAsRead: (id: string) => Promise<void>;
  markAsUnread: (id: string) => Promise<void>;
  markAllAsRead: () => Promise<void>;
}

const NotificationContext = createContext<NotificationContextType | undefined>(undefined);

export const NotificationProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { isAuthenticated, user, hasPermission } = useAuth();
  const canViewNotifications = isAuthenticated && hasPermission('NOTIFICATION_VIEW');

  const [recentNotifications, setRecentNotifications] = useState<NotificationItem[]>([]);
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [isStreamConnected, setIsStreamConnected] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [lastEventRevision, setLastEventRevision] = useState(0);

  const refreshNotifications = useCallback(async () => {
    if (!canViewNotifications) {
      setRecentNotifications([]);
      setUnreadCount(0);
      return;
    }

    setIsLoading(true);
    try {
      const [pageRes, countRes] = await Promise.all([
        notificationApi.getNotifications({ page: 0, size: 8 }),
        notificationApi.getUnreadCount(),
      ]);
      setRecentNotifications(pageRes?.content || []);
      setUnreadCount(countRes?.unreadCount ?? 0);
    } catch {
      // Keep last known notifications cleanly if backend temporarily offline
    } finally {
      setIsLoading(false);
    }
  }, [canViewNotifications]);

  useEffect(() => {
    if (!canViewNotifications) {
      setRecentNotifications([]);
      setUnreadCount(0);
      setIsStreamConnected(false);
      return;
    }

    refreshNotifications();

    const pollTimer = window.setInterval(() => {
      refreshNotifications();
    }, 15000);

    const unsubscribeStream = notificationApi.subscribeStream(
      (incoming) => {
        setRecentNotifications((prev) => {
          if (prev.some((n) => n.id === incoming.id)) {
            return prev;
          }
          return [incoming, ...prev].slice(0, 8);
        });
        if (!incoming.read) {
          setUnreadCount((c) => c + 1);
        }
        setLastEventRevision((r) => r + 1);
      },
      (connected) => setIsStreamConnected(connected)
    );

    return () => {
      window.clearInterval(pollTimer);
      unsubscribeStream();
    };
  }, [canViewNotifications, user?.id, refreshNotifications]);

  const markAsRead = async (id: string) => {
    const updated = await notificationApi.markAsRead(id);
    setRecentNotifications((prev) => {
      const target = prev.find((n) => n.id === id);
      if (target && !target.read) {
        setUnreadCount((c) => Math.max(0, c - 1));
      }
      return prev.map((n) => (n.id === id ? updated : n));
    });
    setLastEventRevision((r) => r + 1);
  };

  const markAsUnread = async (id: string) => {
    const updated = await notificationApi.markAsUnread(id);
    setRecentNotifications((prev) => {
      const target = prev.find((n) => n.id === id);
      if (target && target.read) {
        setUnreadCount((c) => c + 1);
      }
      return prev.map((n) => (n.id === id ? updated : n));
    });
    setLastEventRevision((r) => r + 1);
  };

  const markAllAsRead = async () => {
    await notificationApi.markAllAsRead();
    const now = new Date().toISOString();
    setRecentNotifications((prev) => prev.map((n) => ({ ...n, read: true, readAt: n.readAt || now })));
    setUnreadCount(0);
    setLastEventRevision((r) => r + 1);
  };

  return (
    <NotificationContext.Provider
      value={{
        recentNotifications,
        unreadCount,
        isStreamConnected,
        isLoading,
        lastEventRevision,
        refreshNotifications,
        markAsRead,
        markAsUnread,
        markAllAsRead,
      }}
    >
      {children}
    </NotificationContext.Provider>
  );
};

export const useNotifications = (): NotificationContextType => {
  const ctx = useContext(NotificationContext);
  if (!ctx) {
    throw new Error('useNotifications must be used within a NotificationProvider');
  }
  return ctx;
};
