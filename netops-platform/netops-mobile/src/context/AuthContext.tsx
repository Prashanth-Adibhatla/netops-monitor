import React, {
  createContext,
  useContext,
  useEffect,
  useState,
  ReactNode,
} from 'react';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { login as loginApi } from '../api/netopsApi';
import { persistSession, clearSession, getStoredToken } from '../api/apiClient';

interface AuthContextValue {
  isAuthenticated: boolean;
  isLoading: boolean;
  supervisorId: number | null;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

const SUPERVISOR_ID_KEY = 'netops.supervisorId';

export function AuthProvider({ children }: { children: ReactNode }) {
  const [isAuthenticated, setIsAuthenticated] = useState(false);
  const [isLoading, setIsLoading] = useState(true);
  const [supervisorId, setSupervisorId] = useState<number | null>(null);

  useEffect(() => {
    (async () => {
      const token = await getStoredToken();
      const storedId = await AsyncStorage.getItem(SUPERVISOR_ID_KEY);
      setIsAuthenticated(!!token);
      setSupervisorId(storedId ? Number(storedId) : null);
      setIsLoading(false);
    })();
  }, []);

  async function login(username: string, password: string) {
    const result = await loginApi(username, password);
    await persistSession(result.accessToken, result.supervisorId);
    setSupervisorId(result.supervisorId);
    setIsAuthenticated(true);
  }

  async function logout() {
    await clearSession();
    setIsAuthenticated(false);
    setSupervisorId(null);
  }

  return (
    <AuthContext.Provider
      value={{ isAuthenticated, isLoading, supervisorId, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
