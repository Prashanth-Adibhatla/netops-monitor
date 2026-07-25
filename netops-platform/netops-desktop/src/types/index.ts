export interface Vlan {
  id: number;
  vlanNumber: number;
  name: string;
  description?: string;
}

export interface Supervisor {
  id: number;
  name: string;
  email: string;
  phoneNumber?: string;
  fcmToken?: string;
  vlan: Vlan;
  username: string;
}

export interface NetworkNode {
  id: number;
  hostname: string;
  ipAddress: string;
  gns3NodeId?: string;
  vlan: Vlan;
  status: 'UP' | 'DOWN' | 'DEGRADED' | 'UNKNOWN';
  lastHeartbeat: string;
}

export type IncidentType =
  | 'NODE_INACTIVITY'
  | 'LINK_INACTIVITY'
  | 'PACKET_LOSS'
  | 'LATENCY_SPIKE';

export type Severity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export type IncidentStatus = 'OPEN' | 'NOTIFIED' | 'ACKNOWLEDGED' | 'RESOLVED';

export interface Incident {
  id: number;
  node: NetworkNode;
  vlan: Vlan;
  type: IncidentType;
  severity: Severity;
  detectedAt: string;
  status: IncidentStatus;
  rawDiagnostics?: string;
}

export interface ResilienceStatus {
  alertActive: boolean;
  queuedMessageCount: number;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  supervisorId: number;
  vlanId: number;
}
