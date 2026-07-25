import React from 'react';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { NavigationContainer, NavigationContainerRef } from '@react-navigation/native';

import IncidentFeedScreen from '../screens/IncidentFeedScreen';
import IncidentDetailScreen from '../screens/IncidentDetailScreen';
import ResolutionReportScreen from '../screens/ResolutionReportScreen';

const Stack = createNativeStackNavigator();

interface Props {
  navigationRef?: React.RefObject<NavigationContainerRef<any>>;
}

export default function AppNavigator({ navigationRef }: Props) {
  return (
    <NavigationContainer ref={navigationRef}>
      <Stack.Navigator
        screenOptions={{
          headerStyle: { backgroundColor: '#0f172a' },
          headerTintColor: '#f8fafc',
        }}>
        <Stack.Screen
          name="IncidentFeed"
          component={IncidentFeedScreen}
          options={{ title: 'Your Incidents', headerShown: false }}
        />
        <Stack.Screen
          name="IncidentDetail"
          component={IncidentDetailScreen}
          options={{ title: 'Incident Detail' }}
        />
        <Stack.Screen
          name="ResolutionReport"
          component={ResolutionReportScreen}
          options={{ title: 'Log Resolution' }}
        />
      </Stack.Navigator>
    </NavigationContainer>
  );
}
