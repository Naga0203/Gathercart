import { createContext } from 'react';
import type { AuthUser, LoginPayload, RegisterPayload } from '../../types/auth';

export interface AuthNotice {
  type: 'success' | 'info';
  message: string;
}

export interface AuthContextType {
  user: AuthUser | null;
  token: string | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  authNotice: AuthNotice | null;
  clearAuthNotice: () => void;
  login: (payload: LoginPayload) => Promise<void>;
  register: (payload: RegisterPayload) => Promise<void>;
  logout: () => Promise<void>;
  updateUser: (user: AuthUser) => void;
}

export const AuthContext = createContext<AuthContextType | undefined>(undefined);

