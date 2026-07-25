import React, { useCallback, useEffect, useState } from 'react';
import {
  View,
  Text,
  ScrollView,
  StyleSheet,
  TouchableOpacity,
  ActivityIndicator,
} from 'react-native';
import { fetchIncidentDetail, acknowledgeIncident } from '../api/netopsApi';
import { IncidentDetail } from '../types';

interface Props {
  route: any;
  navigation: any;
}

export default function IncidentDetailScreen({ route, navigation }: Props) {
  const { snsMessageId } = route.params;
  const [detail, setDetail] = useState<IncidentDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [acknowledging, setAcknowledging] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await fetchIncidentDetail(snsMessageId);
      setDetail(data);
    } finally {
      setLoading(false);
    }
  }, [snsMessageId]);

  useEffect(() => {
    load();
  }, [load]);

  async function handleAcknowledge() {
    setAcknowledging(true);
    try {
      await acknowledgeIncident(snsMessageId);
      await load();
    } finally {
      setAcknowledging(false);
    }
  }

  if (loading || !detail) {
    return (
      <View style={styles.loading}>
        <ActivityIndicator size="large" color="#60a5fa" />
      </View>
    );
  }

  let structured: Record<string, unknown> = {};
  try {
    structured = JSON.parse(detail.structuredDetails);
  } catch {
    // fall through - render raw string below if parsing fails
  }

  return (
    <ScrollView style={styles.container}>
      <Text style={styles.title}>
        {detail.nodeHostname} · {detail.incidentType.replace('_', ' ')}
      </Text>
      <Text style={styles.subtitle}>
        VLAN {detail.vlanNumber} · Severity: {detail.severity} · {detail.status}
      </Text>

      {detail.ragNarrative ? (
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>What happened</Text>
          <Text style={styles.narrative}>{detail.ragNarrative}</Text>
        </View>
      ) : (
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>What happened</Text>
          <Text style={styles.fallbackNote}>
            The explanation service was unavailable when this incident was
            generated — showing raw diagnostic data only.
          </Text>
        </View>
      )}

      <View style={styles.section}>
        <Text style={styles.sectionLabel}>Structured Error Details</Text>
        <View style={styles.codeBox}>
          {Object.keys(structured).length > 0 ? (
            Object.entries(structured).map(([key, value]) => (
              <Text key={key} style={styles.codeLine}>
                <Text style={styles.codeKey}>{key}:</Text> {String(value)}
              </Text>
            ))
          ) : (
            <Text style={styles.codeLine}>{detail.structuredDetails}</Text>
          )}
        </View>
      </View>

      {detail.status !== 'ACKNOWLEDGED' && detail.status !== 'RESOLVED' && (
        <TouchableOpacity
          style={styles.ackButton}
          onPress={handleAcknowledge}
          disabled={acknowledging}>
          {acknowledging ? (
            <ActivityIndicator color="#fff" />
          ) : (
            <Text style={styles.ackButtonText}>Acknowledge</Text>
          )}
        </TouchableOpacity>
      )}

      <TouchableOpacity
        style={styles.resolveButton}
        onPress={() =>
          navigation.navigate('ResolutionReport', {
            incidentId: detail.incidentId,
          })
        }>
        <Text style={styles.resolveButtonText}>Log Resolution</Text>
      </TouchableOpacity>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a', padding: 20 },
  loading: {
    flex: 1,
    backgroundColor: '#0f172a',
    justifyContent: 'center',
    alignItems: 'center',
  },
  title: { fontSize: 20, fontWeight: '800', color: '#f8fafc' },
  subtitle: { fontSize: 13, color: '#94a3b8', marginTop: 4, marginBottom: 20 },
  section: { marginBottom: 20 },
  sectionLabel: {
    fontSize: 13,
    fontWeight: '700',
    color: '#60a5fa',
    marginBottom: 6,
    textTransform: 'uppercase',
  },
  narrative: { color: '#e2e8f0', fontSize: 14, lineHeight: 21 },
  fallbackNote: { color: '#fbbf24', fontSize: 13, fontStyle: 'italic' },
  codeBox: { backgroundColor: '#1e293b', borderRadius: 10, padding: 12 },
  codeLine: { color: '#a5b4fc', fontSize: 13, marginBottom: 4, fontFamily: 'monospace' },
  codeKey: { color: '#94a3b8' },
  ackButton: {
    backgroundColor: '#2563eb',
    borderRadius: 10,
    paddingVertical: 14,
    alignItems: 'center',
    marginBottom: 10,
  },
  ackButtonText: { color: '#fff', fontWeight: '700' },
  resolveButton: {
    backgroundColor: '#16a34a',
    borderRadius: 10,
    paddingVertical: 14,
    alignItems: 'center',
    marginBottom: 30,
  },
  resolveButtonText: { color: '#fff', fontWeight: '700' },
});
