import React, { useEffect, useRef } from 'react';
import { View, ActivityIndicator, StyleSheet } from 'react-native';
import { NavigationContainerRef } from '@react-navigation/native';
import { AuthProvider, useAuth } from './src/context/AuthContext';
import AppNavigator from './src/navigation/AppNavigator';
import LoginScreen from './src/screens/LoginScreen';
import { initPushNotifications } from './src/api/pushNotifications';

function Root() {
  const { isAuthenticated, isLoading, supervisorId } = useAuth();
  const navigationRef = useRef<NavigationContainerRef<any>>(null);

  useEffect(() => {
    if (isAuthenticated && supervisorId) {
      initPushNotifications(supervisorId, trigger => {
        // Silent trigger received - navigate straight to the authenticated
        // pull screen for this incident. No content was in the push payload.
        navigationRef.current?.navigate('IncidentDetail', {
          snsMessageId: trigger.snsMessageId,
        });
      });
    }
  }, [isAuthenticated, supervisorId]);

  if (isLoading) {
    return (
      <View style={styles.loading}>
        <ActivityIndicator size="large" color="#60a5fa" />
      </View>
    );
  }

  return isAuthenticated ? (
    <AppNavigator navigationRef={navigationRef} />
  ) : (
    <LoginScreen />
  );
}

export default function App() {
  return (
    <AuthProvider>
      <Root />
    </AuthProvider>
  );
}

const styles = StyleSheet.create({
  loading: {
    flex: 1,
    backgroundColor: '#0f172a',
    justifyContent: 'center',
    alignItems: 'center',
  },
});
