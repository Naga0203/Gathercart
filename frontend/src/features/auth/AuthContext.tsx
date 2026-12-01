import React, { useState, useEffect, useCallback, useRef } from 'react';
import type { AuthUser, LoginPayload, RegisterPayload } from '../../types/auth';
import { authService } from '../../services/authService';
import { getAuthToken, setAuthToken } from './tokenStorage';
import { AuthContext } from './authContextDef';
import type { AuthNotice } from './authContextDef';

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [token, setTokenState] = useState<string | null>(() => getAuthToken());
  const [isLoading, setIsLoading] = useState<boolean>(() => !!getAuthToken());
  const [authNotice, setAuthNotice] = useState<AuthNotice | null>(null);
  const initialized = useRef(false);

  const setToken = useCallback((newToken: string | null) => {
    setAuthToken(newToken);
    setTokenState(newToken);
  }, []);

  const clearAuthNotice = useCallback(() => {
    setAuthNotice(null);
  }, []);

  useEffect(() => {
    if (!authNotice) return;
    const timer = setTimeout(() => setAuthNotice(null), 4000);
    return () => clearTimeout(timer);
  }, [authNotice]);

  const logout = useCallback(async () => {
    await authService.logout().catch(() => {});
    setToken(null);
    setUser(null);
    setAuthNotice({ type: 'info', message: 'You have been signed out safely.' });
  }, [setToken]);

  // Listen for global auth-expired event from API client
  useEffect(() => {
    const handleAuthExpired = () => {
      setToken(null);
      setUser(null);
      setAuthNotice({ type: 'info', message: 'Your session expired. Please log in again.' });
    };
    window.addEventListener('gathercart:auth-expired', handleAuthExpired);
    return () => window.removeEventListener('gathercart:auth-expired', handleAuthExpired);
  }, [setToken]);

  // On mount, verify existing session token
  useEffect(() => {
    if (initialized.current) return;
    initialized.current = true;

    const savedToken = getAuthToken();
    if (savedToken) {
      authService.getMe()
        .then((userData) => {
          setUser(userData);
        })
        .catch(() => {
          setToken(null);
        })
        .finally(() => setIsLoading(false));
    }
  }, [setToken]);

  const login = useCallback(async (payload: LoginPayload) => {
    const response = await authService.login(payload);
    setToken(response.token);
    setUser({
      id: response.id,
      fullName: response.fullName,
      email: response.email,
      phone: response.phone,
      role: response.role as 'CUSTOMER' | 'ADMIN',
    });
    setAuthNotice({ type: 'success', message: `Signed in as ${response.fullName}. Welcome back!` });
  }, [setToken]);

  const register = useCallback(async (payload: RegisterPayload) => {
    const response = await authService.register(payload);
    setToken(response.token);
    setUser({
      id: response.id,
      fullName: response.fullName,
      email: response.email,
      phone: response.phone,
      role: response.role as 'CUSTOMER' | 'ADMIN',
    });
    setAuthNotice({ type: 'success', message: `Welcome to NeighbourBuy, ${response.fullName}!` });
  }, [setToken]);

  const updateUser = useCallback((updatedUser: AuthUser) => {
    setUser(updatedUser);
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isAuthenticated: !!user && !!token,
        isLoading,
        authNotice,
        clearAuthNotice,
        login,
        register,
        logout,
        updateUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};
