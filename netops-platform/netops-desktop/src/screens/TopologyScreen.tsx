import React, { useCallback, useEffect, useState } from 'react';
import {
  View,
  Text,
  FlatList,
  StyleSheet,
  RefreshControl,
} from 'react-native';
import { fetchOpenIncidents } from '../api/netopsApi';
import { Incident } from '../types';
import ResilienceBanner from '../components/ResilienceBanner';

// The topology view renders the 8-node mesh as a status grid. Node/link
// live-status would normally stream from a websocket or short-poll endpoint
// backed by the Spring Boot core monitoring service; here it's derived from
// open incidents as a simple proxy so the screen is functional standalone.
const ALL_HOSTNAMES = [
  'node-1',
  'node-2',
  'node-3',
  'node-4',
  'node-5',
  'node-6',
  'node-7',
  'node-8',
];

export default function TopologyScreen() {
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    try {
      const data = await fetchOpenIncidents();
      setIncidents(data);
    } catch (e) {
      // swallow - ResilienceBanner surfaces backend/db unavailability separately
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

  function statusForHost(hostname: string): 'DOWN' | 'UP' {
    return incidents.some(i => i.node.hostname === hostname) ? 'DOWN' : 'UP';
  }

  return (
    <View style={styles.container}>
      <ResilienceBanner />
      <Text style={styles.header}>8-Node Mesh Topology</Text>
      <FlatList
        data={ALL_HOSTNAMES}
        keyExtractor={item => item}
        numColumns={4}
        refreshControl={
          <RefreshControl refreshing={refreshing} onRefresh={onRefresh} />
        }
        contentContainerStyle={styles.grid}
        renderItem={({ item }) => {
          const status = statusForHost(item);
          return (
            <View
              style={[
                styles.nodeCard,
                status === 'DOWN' ? styles.nodeDown : styles.nodeUp,
              ]}>
              <Text style={styles.nodeName}>{item}</Text>
              <Text style={styles.nodeStatus}>{status}</Text>
            </View>
          );
        }}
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
    marginBottom: 16,
  },
  grid: { gap: 12 },
  nodeCard: {
    flex: 1,
    margin: 6,
    height: 90,
    borderRadius: 10,
    justifyContent: 'center',
    alignItems: 'center',
  },
  nodeUp: { backgroundColor: '#14532d', borderWidth: 1, borderColor: '#22c55e' },
  nodeDown: { backgroundColor: '#7f1d1d', borderWidth: 1, borderColor: '#ef4444' },
  nodeName: { color: '#f8fafc', fontWeight: '600' },
  nodeStatus: { color: '#e2e8f0', fontSize: 12, marginTop: 4 },
});
