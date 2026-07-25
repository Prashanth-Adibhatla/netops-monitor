import React, { useEffect, useState } from 'react';
import { View, Text, StyleSheet } from 'react-native';
import { fetchResilienceStatus } from '../api/netopsApi';
import { ResilienceStatus } from '../types';

/**
 * Polls /api/health/resilience-status. Per the architecture decision, if
 * PostgreSQL or the SNS service is unreachable, the Desktop frontend must be
 * alerted directly and shown the count of incidents queued for retry.
 */
export default function ResilienceBanner() {
  const [status, setStatus] = useState<ResilienceStatus | null>(null);

  useEffect(() => {
    let mounted = true;

    async function poll() {
      try {
        const data = await fetchResilienceStatus();
        if (mounted) setStatus(data);
      } catch (e) {
        // Gateway/backend itself unreachable - treat as an alert condition too
        if (mounted) {
          setStatus({ alertActive: true, queuedMessageCount: -1 });
        }
      }
    }

    poll();
    const interval = setInterval(poll, 8000);
    return () => {
      mounted = false;
      clearInterval(interval);
    };
  }, []);

  if (!status || !status.alertActive) {
    return null;
  }

  const message =
    status.queuedMessageCount >= 0
      ? `Dependency unavailable - ${status.queuedMessageCount} notification(s) queued for retry.`
      : 'Backend unreachable - unable to confirm system health.';

  return (
    <View style={styles.banner}>
      <Text style={styles.text}>⚠ {message}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    backgroundColor: '#7c2d12',
    borderRadius: 8,
    padding: 10,
    marginBottom: 12,
  },
  text: { color: '#fed7aa', fontWeight: '600', fontSize: 13 },
});
