# TunnelKu — catatan proyek

Aplikasi VPN WireGuard (Kotlin + Jetpack Compose + Material 3). Package `com.munawar.tunnelku`.

## Struktur
- `MainActivity.kt` — entry Compose, host `HomeScreen`.
- `ui/HomeScreen.kt` — layar utama (daftar tunnel, form konfigurasi, tombol connect).
- `ui/TunnelViewModel.kt` — state UI, aksi CRUD + connect/disconnect, panggil repository & VpnManager.
- `ui/Theme.kt`, `res/values/themes.xml`, `res/drawable/ic_launcher.xml` — tema & ikon.
- `data/Db.kt` — Room (entity/DAO/AppDatabase) untuk konfigurasi tunnel.
- `data/TunnelRepository.kt` — akses Room + pembuatan config WireGuard.
- `vpn/WgConf.kt` — parser/validator config WireGuard (nama tunnel disanitasi ≤15 karakter).
- `vpn/VpnManager.kt` — jembatan ke library WireGuard (`com.wireguard.android:tunnel:1.0.20230706`), termasuk helper refleksi `longOf`.
- `vpn/VpnForegroundService.kt` — foreground service + notifikasi status VPN.
- `AndroidManifest.xml` — izin VPN service, foreground service, notifikasi; deklarasi service & receiver.

## Build
- Workflow: `.github/workflows/android.yml` (push ke `main` atau manual).
- Toolchain terkunci: AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Gradle 8.10.2, JDK 17, compileSdk 35, minSdk 24.
- Perintah lokal/CI: `gradle assembleDebug --stacktrace --no-daemon`.
- Hasil: artifact Actions `app-debug` + GitHub Release tag `build-<run_number>` berisi `app-debug.apk`.
- Unduh langsung: `https://github.com/edulazycreator-beep/tunnelku/releases/download/build-<n>/app-debug.apk` (build 14 ≈ 26,7 MB, publik, terverifikasi 200 OK).
- Dependensi tambahan di luar template: wireguard-android-tunnel 1.0.20230706, gson 2.11.0, Room 2.6.1 (kapt).

## Error & solusi
- `GoBackend.setState` unresolved/mismatch → pada versi 1.0.20230706 signature-nya `setState(tunnel, state, config)` (3 argumen, config bisa `null`). Perbaiki pemanggilan di `VpnManager.kt`.
- Nama tunnel ditolak backend → nama harus disanitasi/dipotong maksimal 15 karakter (lihat `WgConf.kt`).
- Method library tidak tersedia di versi ini → jangan panggil langsung; pakai helper refleksi `longOf` / pola refleksi yang sudah ada di `VpnManager.kt`, bukan menambah dependency baru.
- Room perlu kapt → plugin `org.jetbrains.kotlin.kapt` sudah aktif di `app/build.gradle.kts`; jangan hapus.
- Status run Actions kadang masih `in_progress` walau build sudah selesai → cek ulang dengan `wait=true`, lalu konfirmasi lewat halaman rilis/API `releases/tags/build-<n>`.

## Pelajaran
- Versi library WireGuard dikunci; perubahan API harus dicek ke signature asli, bukan ditebak → gunakan refleksi.
- Verifikasi APK: GET URL rilis harus 200 dan API `releases/tags/build-<n>` menunjukkan aset `app-debug.apk` dengan state `uploaded`.
- Ikon launcher & notifikasi masih drawable vektor bawaan template.

## Belum terverifikasi
- Koneksi WireGuard sungguhan di perangkat (handshake, routing, DNS) belum diuji; hanya build & publikasi yang terverifikasi.
