export interface IncidentDetail {
  incidentId: number;
  snsMessageId: number;
  nodeHostname: string;
  vlanNumber: number;
  incidentType: string;
  severity: string;
  detectedAt: string;
  ragNarrative: string | null; // null if RAG was unreachable at generation time
  structuredDetails: string;
  status: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  supervisorId: number;
  vlanId: number;
}

export interface ResolutionReportRequest {
  incidentId: number;
  resolutionNotes: string;
  rootCauseConfirmed?: string;
}
