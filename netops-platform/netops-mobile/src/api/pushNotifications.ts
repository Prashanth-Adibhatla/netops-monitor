import messaging from '@react-native-firebase/messaging';
import { registerFcmToken } from '../api/netopsApi';

export interface IncidentTrigger {
  snsMessageId: number;
  incidentId: number;
}

type TriggerHandler = (trigger: IncidentTrigger) => void;

/**
 * Registers device-token + notification-permission plumbing, and wires the
 * data-only message handler. Per the architecture's security design, the FCM
 * payload NEVER contains incident content - only identifiers. Content is
 * fetched separately via the authenticated /api/incidents/sns-message/{id}
 * endpoint once the user is inside the app.
 */
export async function initPushNotifications(
  supervisorId: number,
  onTrigger: TriggerHandler,
): Promise<void> {
  const authStatus = await messaging().requestPermission();
  const enabled =
    authStatus === messaging.AuthorizationStatus.AUTHORIZED ||
    authStatus === messaging.AuthorizationStatus.PROVISIONAL;

  if (!enabled) {
    return;
  }

  const token = await messaging().getToken();
  await registerFcmToken(supervisorId, token);

  // Foreground: app open, trigger arrives as a data message
  messaging().onMessage(async remoteMessage => {
    handleDataMessage(remoteMessage.data, onTrigger);
  });

  // Background/quit state tap-through
  messaging().onNotificationOpenedApp(remoteMessage => {
    handleDataMessage(remoteMessage.data, onTrigger);
  });

  const initialMessage = await messaging().getInitialNotification();
  if (initialMessage) {
    handleDataMessage(initialMessage.data, onTrigger);
  }

  // Token can rotate - keep the backend's copy current
  messaging().onTokenRefresh(async newToken => {
    await registerFcmToken(supervisorId, newToken);
  });
}

function handleDataMessage(
  data: { [key: string]: string } | undefined,
  onTrigger: TriggerHandler,
) {
  if (!data || data.type !== 'INCIDENT_TRIGGER') {
    return;
  }

  onTrigger({
    snsMessageId: Number(data.snsMessageId),
    incidentId: Number(data.incidentId),
  });
}
