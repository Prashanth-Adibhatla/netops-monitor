import React, { useCallback, useEffect, useState } from 'react';
import {
  View,
  Text,
  FlatList,
  StyleSheet,
  TouchableOpacity,
  RefreshControl,
} from 'react-native';
import { fetchOpenIncidents } from '../api/netopsApi';
import { Incident, Severity } from '../types';
import ResilienceBanner from '../components/ResilienceBanner';

const SEVERITY_COLORS: Record<Severity, string> = {
  LOW: '#22c55e',
  MEDIUM: '#eab308',
  HIGH: '#f97316',
  CRITICAL: '#ef4444',
};

interface Props {
  navigation: any;
}

export default function IncidentsScreen({ navigation }: Props) {
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    try {
      const data = await fetchOpenIncidents();
      setIncidents(data);
    } catch (e) {
      // ResilienceBanner surfaces the underlying dependency failure
    }
  }, []);

  useEffect(() => {
    load();
    const interval = setInterval(load, 10000);
    return () => clearInterval(interval);
  }, [load]);

  async function onRefresh() {
    setRefreshing(true);
    await load();
    setRefreshing(false);
  }

  return (
    <View style={styles.container}>
      <ResilienceBanner />
      <Text style={styles.header}>Open Incidents ({incidents.length})</Text>

      <FlatList
        data={incidents}
        keyExtractor={item => item.id.toString()}
        refreshControl={
          <RefreshControl refreshing={refreshing} onRefresh={onRefresh} />
        }
        ListEmptyComponent={
          <Text style={styles.empty}>No open incidents — mesh is healthy.</Text>
        }
        renderItem={({ item }) => (
          <TouchableOpacity
            style={styles.row}
            onPress={() =>
              navigation.navigate('IncidentDetail', { incident: item })
            }>
            <View
              style={[
                styles.severityDot,
                { backgroundColor: SEVERITY_COLORS[item.severity] },
              ]}
            />
            <View style={{ flex: 1 }}>
              <Text style={styles.rowTitle}>
                {item.node.hostname} — {item.type.replace('_', ' ')}
              </Text>
              <Text style={styles.rowSubtitle}>
                VLAN {item.vlan.vlanNumber} · {item.status} ·{' '}
                {new Date(item.detectedAt).toLocaleString()}
              </Text>
            </View>
          </TouchableOpacity>
        )}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a', padding: 16 },
  header: {
    fontSize: 18,
    fontWeight: '700',
    color: '#f8fafc',
    marginBottom: 12,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#1e293b',
    borderRadius: 10,
    padding: 14,
    marginBottom: 8,
  },
  severityDot: {
    width: 10,
    height: 10,
    borderRadius: 5,
    marginRight: 12,
  },
  rowTitle: { color: '#f8fafc', fontWeight: '600', fontSize: 14 },
  rowSubtitle: { color: '#94a3b8', fontSize: 12, marginTop: 2 },
  empty: { color: '#64748b', textAlign: 'center', marginTop: 40 },
});
