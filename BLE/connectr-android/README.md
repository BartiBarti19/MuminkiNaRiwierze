# Connectr - Android (Developer 1)
Pakiet: `com.connectr.app`, minSdk 26, Java 17, bez Kotlina.

## Budowanie Reacta i APK w Windows

Z katalogu `BLE\connectr-android` uruchom:

```powershell
.\build-react.ps1
```

Skrypt instaluje zależności Reacta przez `npm ci`, jeśli brakuje `node_modules`,
buduje aplikację Vite z względnymi ścieżkami, kopiuje build do
`app\src\main\assets\www` i uruchamia `assembleDebug`.
APK powstaje w `app\build\outputs\apk\debug\app-debug.apk`.

Można też wykonać kroki osobno:

```powershell
Set-Location ..\..\muminki
npm.cmd ci
npm.cmd run build -- --base=./
Copy-Item .\dist\* ..\BLE\connectr-android\app\src\main\assets\www -Recurse -Force
Set-Location ..\BLE\connectr-android
.\gradlew.bat assembleDebug
```

WebView serwuje Reacta lokalnie pod HTTPS i blokuje zewnętrzne żądania.
Obecny komponent mapy Reacta wskazuje kafelki OpenStreetMap online, więc
kafelki nie będą dostępne offline, dopóki frontend nie użyje lokalnych PMTiles.

Szczegóły protokołu: `docs/PROTOCOL.md`, most JS: `docs/connectr-mesh.js`.
Testy jednostkowe: `.\gradlew.bat test` (Frame, HMAC, SeenCache).
