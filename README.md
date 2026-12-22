# RinganTV

Pemutar IPTV ringan untuk HP Android dan Android TV (Android 5.0 ke atas).

- `core/`: inti Rust untuk membaca M3U, mencari, menyaring grup, dan favorit
- `app/`: tampilan Android tipis, video diputar oleh Media3 ExoPlayer

Aplikasi ini hanya pemutar. Playlist M3U atau akun Xtream disiapkan sendiri dari sumber yang sah.

## Build lewat GitHub

Setiap push menjalankan workflow **Build APK**. Buka tab Actions, pilih hasil terbaru, lalu unduh `RinganTV-apk`.

## Build di komputer

Butuh Rust, JDK 17, Gradle 8.9, Android SDK 35, dan NDK r23+.

    export ANDROID_NDK_HOME=/path/ke/ndk
    ./build-rust.sh
    gradle :app:assembleRelease

## Sebelum disebarkan

APK ditandatangani dengan kunci uji. Buat kunci rilis sendiri dan ganti `signingConfig` di `app/build.gradle`.
Untuk Play Store, periksa juga syarat `targetSdk` yang berlaku.
