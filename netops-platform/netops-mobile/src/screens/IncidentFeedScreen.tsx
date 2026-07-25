import React, { useCallback, useEffect, useState } from 'react';
import {
  View,
  Text,
  FlatList,
  StyleSheet,
  TouchableOpacity,
  RefreshControl,
} from 'react-native';
import { fetchMyMessages } from '../api/netopsApi';
import { IncidentDetail } from '../types';
import { useAuth } from '../context/AuthContext';

const SEVERITY_COLORS: Record<string, string> = {
  LOW: '#22c55e',
  MEDIUM: '#eab308',
  HIGH: '#f97316',
  CRITICAL: '#ef4444',
};

interface Props {
  navigation: any;
}

export default function IncidentFeedScreen({ navigation }: Props) {
  const { logout } = useAuth();
  const [messages, setMessages] = useState<IncidentDetail[]>([]);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    try {
      const data = await fetchMyMessages();
      setMessages(data);
    } catch (e) {
      // network/token issue - AuthContext/apiClient interceptor handles 401 redirect
    }
  }, []);

  useEffect(() => {
    load();
    const interval = setInterval(load, 15000);
    return () => clearInterval(interval);
  }, [load]);

  async function onRefresh() {
    setRefreshing(true);
    await load();
    setRefreshing(false);
  }

  return (
    <View style={styles.container}>
      <View style={styles.headerRow}>
        <Text style={styles.header}>Your Incidents</Text>
        <TouchableOpacity onPress={logout}>
          <Text style={styles.signOut}>Sign Out</Text>
        </TouchableOpacity>
      </View>

      <FlatList
        data={messages}
        keyExtractor={item => item.snsMessageId.toString()}
        refreshControl={
          <RefreshControl refreshing={refreshing} onRefresh={onRefresh} />
        }
        ListEmptyComponent={
          <Text style={styles.empty}>
            No incidents yet. You'll be notified here as soon as one is
            detected on your VLAN.
          </Text>
        }
        renderItem={({ item }) => (
          <TouchableOpacity
            style={styles.card}
            onPress={() =>
              navigation.navigate('IncidentDetail', {
                snsMessageId: item.snsMessageId,
              })
            }>
            <View
              style={[
                styles.severityDot,
                { backgroundColor: SEVERITY_COLORS[item.severity] },
              ]}
            />
            <View style={{ flex: 1 }}>
              <Text style={styles.cardTitle}>
                {item.nodeHostname} — {item.incidentType.replace('_', ' ')}
              </Text>
              <Text style={styles.cardSubtitle}>
                VLAN {item.vlanNumber} · {item.status}
              </Text>
              <Text style={styles.cardTime}>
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
  container: { flex: 1, backgroundColor: '#0f172a', paddingHorizontal: 16, paddingTop: 8 },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 14,
  },
  header: { fontSize: 20, fontWeight: '800', color: '#f8fafc' },
  signOut: { color: '#f87171', fontWeight: '600' },
  card: {
    flexDirection: 'row',
    backgroundColor: '#1e293b',
    borderRadius: 12,
    padding: 14,
    marginBottom: 10,
    alignItems: 'flex-start',
  },
  severityDot: {
    width: 10,
    height: 10,
    borderRadius: 5,
    marginRight: 12,
    marginTop: 4,
  },
  cardTitle: { color: '#f8fafc', fontWeight: '700', fontSize: 15 },
  cardSubtitle: { color: '#94a3b8', fontSize: 12, marginTop: 2 },
  cardTime: { color: '#64748b', fontSize: 11, marginTop: 4 },
  empty: { color: '#64748b', textAlign: 'center', marginTop: 60, paddingHorizontal: 20 },
});
