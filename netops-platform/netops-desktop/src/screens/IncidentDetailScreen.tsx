import React from 'react';
import { View, Text, ScrollView, StyleSheet } from 'react-native';

interface Props {
  route: any;
}

/**
 * Desktop shows the raw incident record for operational visibility. The
 * RAG-generated supervisor narrative is intentionally Android-only (see
 * architecture decision: supervisors view RAG messages in-app via the
 * authenticated SNS pull, not through a shared desktop view), so this
 * screen surfaces the structured diagnostic data instead.
 */
export default function IncidentDetailScreen({ route }: Props) {
  const { incident } = route.params;

  return (
    <ScrollView style={styles.container}>
      <Text style={styles.title}>
        {incident.node.hostname} · {incident.type.replace('_', ' ')}
      </Text>

      <View style={styles.section}>
        <Text style={styles.label}>Status</Text>
        <Text style={styles.value}>{incident.status}</Text>
      </View>

      <View style={styles.section}>
        <Text style={styles.label}>Severity</Text>
        <Text style={styles.value}>{incident.severity}</Text>
      </View>

      <View style={styles.section}>
        <Text style={styles.label}>VLAN</Text>
        <Text style={styles.value}>{incident.vlan.vlanNumber} — {incident.vlan.name}</Text>
      </View>

      <View style={styles.section}>
        <Text style={styles.label}>Detected At</Text>
        <Text style={styles.value}>
          {new Date(incident.detectedAt).toLocaleString()}
        </Text>
      </View>

      <View style={styles.section}>
        <Text style={styles.label}>Node IP</Text>
        <Text style={styles.value}>{incident.node.ipAddress}</Text>
      </View>

      <View style={styles.section}>
        <Text style={styles.label}>Raw Diagnostics</Text>
        <Text style={styles.code}>{incident.rawDiagnostics}</Text>
      </View>

      <Text style={styles.note}>
        The RAG-generated explanation and resolution workflow for this incident
        are available to the assigned supervisor in the Android app.
      </Text>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a', padding: 20 },
  title: {
    fontSize: 20,
    fontWeight: '700',
    color: '#f8fafc',
    marginBottom: 20,
  },
  section: { marginBottom: 16 },
  label: { color: '#94a3b8', fontSize: 12, marginBottom: 2 },
  value: { color: '#f8fafc', fontSize: 15, fontWeight: '500' },
  code: {
    color: '#a5b4fc',
    fontFamily: 'Consolas',
    fontSize: 13,
    backgroundColor: '#1e293b',
    padding: 10,
    borderRadius: 8,
  },
  note: {
    color: '#64748b',
    fontSize: 12,
    marginTop: 12,
    fontStyle: 'italic',
  },
});
