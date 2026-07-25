import axios, { AxiosInstance } from 'axios';
import AsyncStorage from '@react-native-async-storage/async-storage';

// All traffic goes through the gateway - the Android app never talks
// directly to netops-backend or auth-server. Use 10.0.2.2 for the Android
// emulator to reach a gateway running on your host machine's localhost;
// swap for your LAN IP when testing on a physical device.
const GATEWAY_BASE_URL = 'http://10.0.2.2:8000';

const TOKEN_STORAGE_KEY = 'netops.accessToken';
const SUPERVISOR_ID_KEY = 'netops.supervisorId';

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
      AsyncStorage.multiRemove([TOKEN_STORAGE_KEY, SUPERVISOR_ID_KEY]);
    }
    return Promise.reject(error);
  },
);

export async function persistSession(
  token: string,
  supervisorId: number,
): Promise<void> {
  await AsyncStorage.multiSet([
    [TOKEN_STORAGE_KEY, token],
    [SUPERVISOR_ID_KEY, supervisorId.toString()],
  ]);
}

export async function clearSession(): Promise<void> {
  await AsyncStorage.multiRemove([TOKEN_STORAGE_KEY, SUPERVISOR_ID_KEY]);
}

export async function getStoredToken(): Promise<string | null> {
  return AsyncStorage.getItem(TOKEN_STORAGE_KEY);
}

export { GATEWAY_BASE_URL };
