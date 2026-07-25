import React, { useEffect, useState } from 'react';
import {
  View,
  Text,
  FlatList,
  TextInput,
  TouchableOpacity,
  StyleSheet,
} from 'react-native';
import {
  fetchVlans,
  fetchSupervisors,
  createSupervisor,
} from '../api/netopsApi';
import { Vlan, Supervisor } from '../types';

export default function AdminScreen() {
  const [vlans, setVlans] = useState<Vlan[]>([]);
  const [supervisors, setSupervisors] = useState<Supervisor[]>([]);

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [username, setUsername] = useState('');
  const [vlanNumber, setVlanNumber] = useState('');

  async function load() {
    const [v, s] = await Promise.all([fetchVlans(), fetchSupervisors()]);
    setVlans(v);
    setSupervisors(s);
  }

  useEffect(() => {
    load();
  }, []);

  async function handleCreateSupervisor() {
    const vlan = vlans.find(v => v.vlanNumber === Number(vlanNumber));
    if (!vlan) return;

    await createSupervisor({
      name,
      email,
      username,
      vlan,
    } as Partial<Supervisor>);

    setName('');
    setEmail('');
    setUsername('');
    setVlanNumber('');
    load();
  }

  return (
    <View style={styles.container}>
      <Text style={styles.header}>VLANs</Text>
      <FlatList
        data={vlans}
        keyExtractor={v => v.id.toString()}
        horizontal
        renderItem={({ item }) => (
          <View style={styles.vlanChip}>
            <Text style={styles.vlanChipText}>
              VLAN {item.vlanNumber} — {item.name}
            </Text>
          </View>
        )}
      />

      <Text style={[styles.header, { marginTop: 24 }]}>Supervisors</Text>
      <FlatList
        data={supervisors}
        keyExtractor={s => s.id.toString()}
        renderItem={({ item }) => (
          <View style={styles.supervisorRow}>
            <Text style={styles.supervisorName}>{item.name}</Text>
            <Text style={styles.supervisorMeta}>
              {item.email} · VLAN {item.vlan.vlanNumber}
            </Text>
          </View>
        )}
      />

      <Text style={[styles.header, { marginTop: 24 }]}>
        Add Supervisor
      </Text>
      <View style={styles.form}>
        <TextInput
          style={styles.input}
          placeholder="Name"
          value={name}
          onChangeText={setName}
        />
        <TextInput
          style={styles.input}
          placeholder="Email"
          value={email}
          onChangeText={setEmail}
          autoCapitalize="none"
        />
        <TextInput
          style={styles.input}
          placeholder="Username"
          value={username}
          onChangeText={setUsername}
          autoCapitalize="none"
        />
        <TextInput
          style={styles.input}
          placeholder="VLAN Number (e.g. 10)"
          value={vlanNumber}
          onChangeText={setVlanNumber}
          keyboardType="numeric"
        />
        <TouchableOpacity style={styles.button} onPress={handleCreateSupervisor}>
          <Text style={styles.buttonText}>Add Supervisor</Text>
        </TouchableOpacity>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#0f172a', padding: 20 },
  header: { fontSize: 16, fontWeight: '700', color: '#f8fafc', marginBottom: 10 },
  vlanChip: {
    backgroundColor: '#1e293b',
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 8,
    marginRight: 8,
  },
  vlanChipText: { color: '#a5b4fc', fontSize: 13 },
  supervisorRow: {
    backgroundColor: '#1e293b',
    padding: 12,
    borderRadius: 8,
    marginBottom: 6,
  },
  supervisorName: { color: '#f8fafc', fontWeight: '600' },
  supervisorMeta: { color: '#94a3b8', fontSize: 12, marginTop: 2 },
  form: { marginTop: 8 },
  input: {
    backgroundColor: '#1e293b',
    color: '#f8fafc',
    borderRadius: 8,
    paddingHorizontal: 12,
    paddingVertical: 10,
    marginBottom: 8,
    borderWidth: 1,
    borderColor: '#334155',
  },
  button: {
    backgroundColor: '#2563eb',
    borderRadius: 8,
    paddingVertical: 12,
    alignItems: 'center',
    marginTop: 4,
  },
  buttonText: { color: '#fff', fontWeight: '600' },
});
