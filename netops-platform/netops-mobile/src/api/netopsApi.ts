import { apiClient } from './apiClient';
import { IncidentDetail, LoginResponse, ResolutionReportRequest } from '../types';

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

/**
 * Authenticated pull of the full incident content after a silent FCM trigger.
 * The backend derives the requesting supervisor from the JWT itself (not a
 * client-supplied ID), so this call only ever succeeds for the supervisor's
 * own assigned incidents.
 */
/** Full notification history for the logged-in supervisor - backs the incident feed screen */
export async function fetchMyMessages(): Promise<IncidentDetail[]> {
  const { data } = await apiClient.get<IncidentDetail[]>(
    '/api/incidents/sns-message/mine',
  );
  return data;
}

export async function fetchIncidentDetail(
  snsMessageId: number,
): Promise<IncidentDetail> {
  const { data } = await apiClient.get<IncidentDetail>(
    `/api/incidents/sns-message/${snsMessageId}`,
  );
  return data;
}

export async function acknowledgeIncident(snsMessageId: number): Promise<void> {
  await apiClient.post(`/api/incidents/sns-message/${snsMessageId}/acknowledge`);
}

/**
 * Submits the resolution report that closes the feedback loop into the RAG
 * knowledge base (see KnowledgeBaseIndexingService on the backend).
 */
export async function resolveIncident(
  request: ResolutionReportRequest,
): Promise<void> {
  await apiClient.post('/api/incidents/resolve', request);
}

export async function registerFcmToken(
  supervisorId: number,
  fcmToken: string,
): Promise<void> {
  await apiClient.put(`/api/admin/supervisors/${supervisorId}`, {
    fcmToken,
  });
}
