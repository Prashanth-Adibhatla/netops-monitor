import React from 'react';
import { View, StyleSheet } from 'react-native';
import { WebView } from 'react-native-webview';

// Points at a Grafana dashboard configured for anonymous/embedded viewing
// (or pass an auth token via the URL if Grafana auth is enforced). Update
// the host if Grafana isn't reachable at localhost from the Windows machine
// running this app (e.g. use the Docker host's LAN IP).
const GRAFANA_DASHBOARD_URL =
  'http://localhost:3000/d/netops-overview/netops-overview?orgId=1&kiosk';

export default function MetricsScreen() {
  return (
    <View style={styles.container}>
      <WebView source={{ uri: GRAFANA_DASHBOARD_URL }} style={styles.webview} />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a' },
  webview: { flex: 1 },
});
