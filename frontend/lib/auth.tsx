'use client';

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, del, get, post, put, setDesktopToken } from './api';

function storedLang(): 'en' | 'bn' | null {
  try {
    const v = window.localStorage.getItem('lifora_lang');
    return v === 'bn' || v === 'en' ? v : null;
  } catch {
    return null;
  }
}

/**
 * Keeps the local interface language and the account preference in sync after authentication.
 * A choice made on this device (e.g. Bangla picked on the login page) is pushed to the account;
 * a fresh device with no local choice adopts the account preference.
 */
async function reconcileLanguage(serverPrefs: Preferences): Promise<Preferences> {
  if (typeof window === 'undefined') return serverPrefs;
  const serverLang: 'en' | 'bn' = serverPrefs.interfaceLanguage === 'bn' ? 'bn' : 'en';
  const local = storedLang();
  if (!local) {
    if (typeof document !== 'undefined') document.documentElement.lang = serverLang;
    window.dispatchEvent(new CustomEvent('lifora:lang', { detail: serverLang }));
    return serverPrefs;
  }
  if (local !== serverLang) {
    try {
      return await put<Preferences>('/api/v1/me/preferences', { ...serverPrefs, interfaceLanguage: local });
    } catch {
      return serverPrefs;
    }
  }
  return serverPrefs;
}

export type User = {
  id: number;
  email: string;
  fullName: string;
  role: string;
  createdAt?: string;
};

export type Preferences = {
  id?: number;
  userId?: number;
  interfaceLanguage: string;
  dateFormat: string;
  timeFormat: string;
  timezone: string;
  currency: string;
  weekStart: string;
  location?: string | null;
  primaryLanguage?: string | null;
  secondaryLanguage?: string | null;
  bio?: string | null;
  avatarUrl?: string | null;
  dashboardWidgets: string[];
  inAppEnabled: boolean;
  webPushEnabled: boolean;
  desktopEnabled: boolean;
  telegramEnabled: boolean;
  emailEnabled: boolean;
  quietHoursEnabled: boolean;
  quietHoursStart?: string | null;
  quietHoursEnd?: string | null;
  telegramChatId?: string | null;
  readingGoalBooksPerMonth: number;
  readingGoalMinutesPerDay: number;
  aiProviderEnabled: boolean;
  aiBaseUrl?: string | null;
  aiModel?: string | null;
  githubUsername?: string | null;
  updatedAt?: string;
};

type AuthContextValue = {
  user: User | null;
  prefs: Preferences | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  refresh: () => Promise<void>;
  updatePrefs: (patch: Partial<Preferences>) => Promise<Preferences>;
  setUser: (u: User | null) => void;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [prefs, setPrefs] = useState<Preferences | null>(null);
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(async () => {
    try {
      const me = await api<{ user: User; preferences: Preferences }>('/api/v1/me', { skipAuthRedirect: true });
      const prefs = await reconcileLanguage(me.preferences);
      setUser(me.user);
      setPrefs(prefs);
    } catch {
      setUser(null);
      setPrefs(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
    const onUnauthorized = () => {
      setUser(null);
      setPrefs(null);
    };
    window.addEventListener('lifora:unauthorized', onUnauthorized);
    return () => window.removeEventListener('lifora:unauthorized', onUnauthorized);
  }, [refresh]);

  const login = useCallback(async (email: string, password: string) => {
    const res = await post<{ token: string | null; user: User; preferences: Preferences }>('/api/v1/auth/login', { email, password });
    if (res.token) setDesktopToken(res.token);
    setUser(res.user);
    setPrefs(await reconcileLanguage(res.preferences));
  }, []);

  const register = useCallback(async (fullName: string, email: string, password: string) => {
    const res = await post<{ token: string | null; user: User; preferences: Preferences }>('/api/v1/auth/register', { fullName, email, password });
    if (res.token) setDesktopToken(res.token);
    setUser(res.user);
    setPrefs(await reconcileLanguage(res.preferences));
  }, []);

  const logout = useCallback(async () => {
    try {
      await post('/api/v1/auth/logout');
    } catch {
      /* ignore */
    }
    setDesktopToken(null);
    setUser(null);
    setPrefs(null);
  }, []);

  const updatePrefs = useCallback(async (patch: Partial<Preferences>) => {
    const base = prefs || (await get<Preferences>('/api/v1/me/preferences'));
    const merged = { ...base, ...patch };
    const saved = await put<Preferences>('/api/v1/me/preferences', merged);
    setPrefs(saved);
    return saved;
  }, [prefs]);

  const value = useMemo(
    () => ({ user, prefs, loading, login, register, logout, refresh, updatePrefs, setUser }),
    [user, prefs, loading, login, register, logout, refresh, updatePrefs],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
