import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  fetchProfile,
  loginUser,
  logoutUser,
  refreshAccessToken,
  registerSessionCallbacks,
  registerUser,
  setAccessToken,
} from '../api/client.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [initializing, setInitializing] = useState(true);
  const [sessionExpiredNotice, setSessionExpiredNotice] = useState('');

  useEffect(() => {
    registerSessionCallbacks({
      onRefreshed: (data) => {
        if (data?.user) setUser(data.user);
      },
      onExpired: () => {
        setAccessToken(null);
        setUser(null);
        setSessionExpiredNotice('Your session expired. Please sign in again.');
      },
    });

    let cancelled = false;
    refreshAccessToken()
      .then((data) => {
        if (!cancelled && data?.access && data?.user) {
          setUser(data.user);
          setSessionExpiredNotice('');
        }
      })
      .finally(() => {
        if (!cancelled) setInitializing(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const login = useCallback(async ({ identifier, password }) => {
    const data = await loginUser({ identifier, password });
    setUser(data.user);
    setSessionExpiredNotice('');
    return data.user;
  }, []);

  const register = useCallback(async (payload) => {
    const data = await registerUser(payload);
    setUser(data.user);
    setSessionExpiredNotice('');
    return data.user;
  }, []);

  const logout = useCallback(async () => {
    await logoutUser();
    setUser(null);
    setSessionExpiredNotice('');
  }, []);

  const reloadProfile = useCallback(async () => {
    const profile = await fetchProfile();
    setUser(profile);
    return profile;
  }, []);

  const value = {
    user,
    initializing,
    sessionExpiredNotice,
    login,
    register,
    logout,
    reloadProfile,
    setUser,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return ctx;
}
