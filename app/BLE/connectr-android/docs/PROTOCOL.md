# Connectr mesh - protokół i kontrakt (v1)

## Ramka (big-endian, 32 B nagłówka + podpis 0..64 B)
| off | len | pole |
|---|---|---|
| 0 | 1 | wersja (=1) |
| 1 | 1 | ttl (poza podpisem - zmienia się na każdym przeskoku) |
| 2 | 1 | kategoria |
| 3 | 1 | powaga |
| 4 | 8 | msgId (losowe, klucz deduplikacji) |
| 12 | 4 | senderId (losowe, per instalacja) |
| 16 | 4 | timestamp (unix, sekundy) |
| 20 | 4 | lat * 1e7 |
| 24 | 4 | lon * 1e7 |
| 28 | 2 | radiusM |
| 30 | 1 | keyId |
| 31 | 1 | sigLen |
| 32 | n | podpis |

Podpisywane bajty = nagłówek z ttl=0 i sigLen=0 (`Frame.signedBytes()`).
Domyślnie: HMAC-SHA256(prefiks "CONNECTR-FRAME-V1" + bajty) obcięty do 16 B -> ramka 48 B.

## Kategorie / powaga
OTHER 0, CROWD_CRUSH 1, FIRE 2, VIOLENCE 3, MEDICAL 4, BLOCKED_ROUTE 5, HAZARD 6, SUSPICIOUS 7, SAFE_POINT 8, STATUS 9
INFO 0, CAUTION 1, DANGER 2, CRITICAL 3  (`getConstants()` zwraca to samo - nie hardkoduj w Reactcie).

## Zasady mesh
- Odrzucane: złe/niekompletne ramki, timestamp starszy niż 2 h lub >5 min w przyszłość, zły podpis, duplikat msgId.
- Weryfikacja podpisu następuje PRZED wpisaniem do cache, więc fałszywka nie zablokuje prawdziwej ramki.
- Przekazanie dalej: ttl > 1 -> ttl-1, losowy jitter (30-200 / 60-400 / 150-800 ms zależnie od trybu), bez wysyłania
  do sąsiadów, od których ramkę już dostaliśmy.
- Store-and-forward: nowo połączony sąsiad dostaje ramki z ostatnich 15 min (max 32).
- Domyślny TTL 6, max 15.

## BLE
Każdy telefon jest jednocześnie GATT server + advertiser i skaner + GATT client. Service UUID
`6e7c0001-0b1e-4c3a-9f4d-3c0e5a7d0001`, characteristic `...0002` (WRITE + NOTIFY). Wymagane MTU >= ramka+3 (żądamy 247).

## Most JS (window.ConnectrNative, użyj connectr-mesh.js)
Metody: startMesh, stopMesh, getStatus, sendAlert, setPowerMode, setGroupKey, drainPending, ackPending,
requestBatteryExemption, getConstants, listMapPacks, deleteMapPack, downloadMapPack.
Zdarzenia: `alert`, `status`, `error`, `mapProgress`, `mapDone`.
Alert: `{id, senderId, timestamp(s), lat, lon, category, severity, radiusM, ttl, keyId, receivedAt(ms)}`.

**Ważne dla Reacta:** gdy WebView jest wstrzymany, zdarzenia giną, ale natywna skrzynka trzyma alerty do `ackPending`.
Wywołuj `drainPending()` przy starcie i przy `visibilitychange -> visible`, zapisz do IndexedDB, potem `ackPending(ids)`.
Własne alerty (wynik `sendAlert`) NIE wracają jako zdarzenie `alert` - zapisuje je React.
Deduplikuj po `id`.

## Mapa offline
Pliki `.pmtiles` leżą w `Android/data/com.connectr.app/files/maps/` (do testów: `adb push mapa.pmtiles` tam).
URL w Reactcie: `https://appassets.androidplatform.net/maps/mapa.pmtiles` (obsługa HTTP Range).
Build Reacta kopiujemy do `app/src/main/assets/www/` (Vite: `base: './'`, HashRouter lub bez routera).
