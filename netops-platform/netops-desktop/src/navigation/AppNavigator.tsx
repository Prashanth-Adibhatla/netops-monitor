import React from 'react';
import { NavigationContainer } from '@react-navigation/native';
import { createDrawerNavigator } from '@react-navigation/drawer';
import { createNativeStackNavigator } from '@react-navigation/native-stack';

import TopologyScreen from '../screens/TopologyScreen';
import IncidentsScreen from '../screens/IncidentsScreen';
import IncidentDetailScreen from '../screens/IncidentDetailScreen';
import AdminScreen from '../screens/AdminScreen';
import MetricsScreen from '../screens/MetricsScreen';
import { useAuth } from '../context/AuthContext';
import { TouchableOpacity, Text } from 'react-native';

const Drawer = createDrawerNavigator();
const IncidentsStack = createNativeStackNavigator();

function IncidentsStackNavigator() {
  return (
    <IncidentsStack.Navigator screenOptions={{ headerStyle: { backgroundColor: '#0f172a' }, headerTintColor: '#f8fafc' }}>
      <IncidentsStack.Screen
        name="IncidentsList"
        component={IncidentsScreen}
        options={{ title: 'Open Incidents' }}
      />
      <IncidentsStack.Screen
        name="IncidentDetail"
        component={IncidentDetailScreen}
        options={{ title: 'Incident Detail' }}
      />
    </IncidentsStack.Navigator>
  );
}

function LogoutButton() {
  const { logout } = useAuth();
  return (
    <TouchableOpacity onPress={logout} style={{ marginRight: 16 }}>
      <Text style={{ color: '#f87171', fontWeight: '600' }}>Sign Out</Text>
    </TouchableOpacity>
  );
}

export default function AppNavigator() {
  return (
    <NavigationContainer>
      <Drawer.Navigator
        screenOptions={{
          headerStyle: { backgroundColor: '#0f172a' },
          headerTintColor: '#f8fafc',
          drawerStyle: { backgroundColor: '#1e293b' },
          drawerActiveTintColor: '#60a5fa',
          drawerInactiveTintColor: '#94a3b8',
          headerRight: () => <LogoutButton />,
        }}>
        <Drawer.Screen name="Topology" component={TopologyScreen} />
        <Drawer.Screen name="Incidents" component={IncidentsStackNavigator} options={{ title: 'Incidents' }} />
        <Drawer.Screen name="Admin" component={AdminScreen} />
        <Drawer.Screen name="Metrics" component={MetricsScreen} />
      </Drawer.Navigator>
    </NavigationContainer>
  );
}
