import { apiClient } from './apiClient';
import {
  Incident,
  ResilienceStatus,
  Supervisor,
  Vlan,
  LoginResponse,
} from '../types';

export async function login(
  username: string,
  password: string,
): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/api/auth/login', {
    username,
    password,
  });
  return data;
}

export async function fetchOpenIncidents(): Promise<Incident[]> {
  const { data } = await apiClient.get<Incident[]>('/api/incidents/open');
  return data;
}

export async function fetchResilienceStatus(): Promise<ResilienceStatus> {
  const { data } = await apiClient.get<ResilienceStatus>(
    '/api/health/resilience-status',
  );
  return data;
}

export async function fetchVlans(): Promise<Vlan[]> {
  const { data } = await apiClient.get<Vlan[]>('/api/admin/vlans');
  return data;
}

export async function createVlan(vlan: Partial<Vlan>): Promise<Vlan> {
  const { data } = await apiClient.post<Vlan>('/api/admin/vlans', vlan);
  return data;
}

export async function fetchSupervisors(): Promise<Supervisor[]> {
  const { data } = await apiClient.get<Supervisor[]>('/api/admin/supervisors');
  return data;
}

export async function createSupervisor(
  supervisor: Partial<Supervisor>,
): Promise<Supervisor> {
  const { data } = await apiClient.post<Supervisor>(
    '/api/admin/supervisors',
    supervisor,
  );
  return data;
}

export async function updateSupervisor(
  id: number,
  supervisor: Partial<Supervisor>,
): Promise<Supervisor> {
  const { data } = await apiClient.put<Supervisor>(
    `/api/admin/supervisors/${id}`,
    supervisor,
  );
  return data;
}
