import React, { useState } from 'react';
import {
  View,
  Text,
  TextInput,
  TouchableOpacity,
  StyleSheet,
  ActivityIndicator,
  ScrollView,
} from 'react-native';
import { resolveIncident } from '../api/netopsApi';

interface Props {
  route: any;
  navigation: any;
}

export default function ResolutionReportScreen({ route, navigation }: Props) {
  const { incidentId } = route.params;
  const [resolutionNotes, setResolutionNotes] = useState('');
  const [rootCauseConfirmed, setRootCauseConfirmed] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit() {
    if (!resolutionNotes.trim()) {
      setError('Resolution notes are required.');
      return;
    }

    setSubmitting(true);
    setError(null);
    try {
      await resolveIncident({
        incidentId,
        resolutionNotes,
        rootCauseConfirmed: rootCauseConfirmed || undefined,
      });
      navigation.navigate('IncidentFeed');
    } catch (e) {
      setError('Failed to submit resolution report. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <ScrollView style={styles.container}>
      <Text style={styles.title}>Log Resolution</Text>
      <Text style={styles.subtitle}>
        This report is added to the knowledge base used to explain future
        incidents — be specific about what fixed it.
      </Text>

      <Text style={styles.label}>Resolution Notes *</Text>
      <TextInput
        style={styles.textArea}
        multiline
        numberOfLines={5}
        placeholder="e.g. Replaced faulty uplink cable on node-3, restarted interface..."
        placeholderTextColor="#64748b"
        value={resolutionNotes}
        onChangeText={setResolutionNotes}
      />

      <Text style={styles.label}>Confirmed Root Cause (optional)</Text>
      <TextInput
        style={styles.input}
        placeholder="e.g. Physical cable fault"
        placeholderTextColor="#64748b"
        value={rootCauseConfirmed}
        onChangeText={setRootCauseConfirmed}
      />

      {error && <Text style={styles.error}>{error}</Text>}

      <TouchableOpacity
        style={styles.submitButton}
        onPress={handleSubmit}
        disabled={submitting}>
        {submitting ? (
          <ActivityIndicator color="#fff" />
        ) : (
          <Text style={styles.submitButtonText}>Submit Resolution</Text>
        )}
      </TouchableOpacity>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a', padding: 20 },
  title: { fontSize: 20, fontWeight: '800', color: '#f8fafc' },
  subtitle: { fontSize: 13, color: '#94a3b8', marginTop: 6, marginBottom: 24 },
  label: { color: '#60a5fa', fontSize: 13, fontWeight: '700', marginBottom: 6 },
  input: {
    backgroundColor: '#1e293b',
    color: '#f8fafc',
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 12,
    marginBottom: 20,
    borderWidth: 1,
    borderColor: '#334155',
  },
  textArea: {
    backgroundColor: '#1e293b',
    color: '#f8fafc',
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 12,
    marginBottom: 20,
    borderWidth: 1,
    borderColor: '#334155',
    textAlignVertical: 'top',
    minHeight: 110,
  },
  submitButton: {
    backgroundColor: '#16a34a',
    borderRadius: 10,
    paddingVertical: 15,
    alignItems: 'center',
    marginTop: 4,
  },
  submitButtonText: { color: '#fff', fontWeight: '700', fontSize: 15 },
  error: { color: '#f87171', marginBottom: 12, fontSize: 13 },
});
