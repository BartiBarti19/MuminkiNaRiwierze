// connectr-mesh.js - wrapper for Developer 2 (React, plain web). Copy into src/.
// In the Android WebView it talks to window.ConnectrNative; in a normal browser it falls back to a mock,
// so the UI can be developed in Visual Studio without a phone.
//
//   import mesh from './connectr-mesh';
//   mesh.on('alert', a => saveToIndexedDB(a));
//   await mesh.start();
//   await mesh.sendAlert({ lat, lon, category: mesh.constants.categories.FIRE, severity: 2 });

const native = typeof window !== 'undefined' ? window.ConnectrNative : undefined;
const listeners = {};
const emit = (type, payload) => (listeners[type] || []).forEach(cb => { try { cb(payload); } catch (e) { console.error(e); } });
window.__connectrNativeEvent = emit;   // native -> JS events: alert | status | error | mapProgress | mapDone

const call = (fn, ...args) => JSON.parse(native[fn](...args));

const nativeApi = {
  isNative: true,
  constants: call('getConstants'),
  start: async () => native.startMesh(),                  // asks for permissions, starts foreground service
  stop: async () => native.stopMesh(),
  getStatus: async () => call('getStatus'),
  sendAlert: async (a) => {
    const r = call('sendAlert', JSON.stringify(a));       // {lat, lon, category, severity, radiusM?, ttl?}
    if (!r.ok) throw new Error(r.error);
    return r;                                             // {id, timestamp, ttl, senderId}
  },
  setPowerMode: async (m) => call('setPowerMode', m),     // auto | performance | balanced | saver
  setGroupKey: async (keyId, base64, makeActive = true) => call('setGroupKey', keyId, base64, makeActive),
  drainPending: async () => call('drainPending'),
  ackPending: async (ids) => native.ackPending(JSON.stringify(ids)),
  requestBatteryExemption: () => native.requestBatteryExemption(),
  listMapPacks: async () => call('listMapPacks'),
  deleteMapPack: async (name) => call('deleteMapPack', name),
  downloadMapPack: async (url, name, sha256 = '') => call('downloadMapPack', url, name, sha256),
  mapPackUrl: (name) => `${location.origin}/maps/${encodeURIComponent(name)}`,   // use with PMTiles
};

const mockApi = {
  isNative: false,
  constants: { categories: { OTHER: 0, CROWD_CRUSH: 1, FIRE: 2, VIOLENCE: 3, MEDICAL: 4, BLOCKED_ROUTE: 5, HAZARD: 6, SUSPICIOUS: 7, SAFE_POINT: 8, STATUS: 9 },
               severities: { INFO: 0, CAUTION: 1, DANGER: 2, CRITICAL: 3 }, defaultTtl: 6, maxAgeSeconds: 7200 },
  start: async () => setTimeout(() => emit('status', { running: true, peers: 2, hasKey: true, powerMode: 'BALANCED', battery: 80 }), 300),
  stop: async () => emit('status', { running: false, peers: 0 }),
  getStatus: async () => ({ running: true, peers: 2, hasKey: true, powerMode: 'BALANCED', battery: 80, stats: {} }),
  sendAlert: async (a) => {
    const id = Math.random().toString(16).slice(2, 18).padEnd(16, '0');
    // simulate a neighbour echoing a nearby alert 1.5 s later
    setTimeout(() => emit('alert', { id: Math.random().toString(16).slice(2, 18).padEnd(16, '0'), senderId: 'deadbeef',
      timestamp: Math.floor(Date.now() / 1000), lat: a.lat + 0.0003, lon: a.lon + 0.0003, category: a.category,
      severity: a.severity, radiusM: a.radiusM || 0, ttl: 4, keyId: 1, receivedAt: Date.now() }), 1500);
    return { ok: true, id, timestamp: Math.floor(Date.now() / 1000), ttl: 6, senderId: 'mock0000' };
  },
  setPowerMode: async () => ({ ok: true }), setGroupKey: async () => ({ ok: true }),
  drainPending: async () => [], ackPending: async () => {}, requestBatteryExemption: () => {},
  listMapPacks: async () => [], deleteMapPack: async () => ({ ok: true }), downloadMapPack: async () => ({ ok: true }),
  mapPackUrl: (name) => `/maps/${name}`,
};

const api = native ? nativeApi : mockApi;
export default {
  ...api,
  on(type, cb) { (listeners[type] = listeners[type] || []).push(cb); return () => { listeners[type] = listeners[type].filter(x => x !== cb); }; },
};
