import axios, { AxiosInstance } from 'axios';
import AsyncStorage from '@react-native-async-storage/async-storage';

// All traffic goes through the gateway (:8000) - the desktop app never talks
// directly to netops-backend or auth-server, per the architecture decision.
// Update to your local machine's LAN IP if running the Windows app against a
// Docker Compose stack on a different host.
const GATEWAY_BASE_URL = 'http://localhost:8000';

const TOKEN_STORAGE_KEY = 'netops.accessToken';

export const apiClient: AxiosInstance = axios.create({
  baseURL: GATEWAY_BASE_URL,
  timeout: 10000,
});

apiClient.interceptors.request.use(async config => {
  const token = await AsyncStorage.getItem(TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  response => response,
  error => {
    if (error.response?.status === 401) {
      // Token expired/invalid - calling code should redirect to Login
      AsyncStorage.removeItem(TOKEN_STORAGE_KEY);
    }
    return Promise.reject(error);
  },
);

export async function persistToken(token: string): Promise<void> {
  await AsyncStorage.setItem(TOKEN_STORAGE_KEY, token);
}

export async function clearToken(): Promise<void> {
  await AsyncStorage.removeItem(TOKEN_STORAGE_KEY);
}

export async function getStoredToken(): Promise<string | null> {
  return AsyncStorage.getItem(TOKEN_STORAGE_KEY);
}

export { GATEWAY_BASE_URL };
