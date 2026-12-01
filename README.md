# Sampahku

Aplikasi Android (Kotlin) untuk mencatat setoran sampah: tambah, lihat, ubah, hapus, cari/filter, laporan statistik, dan ekspor PDF.

## Fitur utama
- **Autentikasi Firebase:** registrasi, login, logout, sesi tersimpan otomatis, ganti kata sandi, dan reset kata sandi tanpa email.
- CRUD setoran sampah (RecyclerView) dengan pencarian, filter jenis/status/tanggal, dan pengurutan.
- Detail setoran, bukti setoran PDF, laporan statistik PDF, notifikasi dalam aplikasi.
- Foto setoran/profil dari kamera atau galeri.

## Teknis
- **Autentikasi:** Firebase Authentication (email + password). Pesan error dipetakan ke bahasa Indonesia
  (email/password salah, email sudah terdaftar, password lemah, tidak ada internet, terlalu banyak percobaan, dll).
- **Penyimpanan persisten:** SQLite (`SQLiteOpenHelper`, tabel `setoran`, data dipisah per akun lewat kolom `uid`).
- **Izin runtime:** `CAMERA` (alasan -> permintaan -> alternatif galeri bila ditolak) dan `WRITE_EXTERNAL_STORAGE` hanya untuk Android 9 ke bawah.
- **UI:** Material 3, ConstraintLayout, teks di `strings.xml`, state loading/empty/error.
- **Validasi & stabilitas:** semua form divalidasi; kegagalan data, kamera/galeri, dan jaringan ditangani dengan pesan jelas.

## Catatan reset kata sandi
Untuk keperluan tugas/demo, reset kata sandi **tidak memakai email**. Kata sandi terakhir disimpan terenkripsi (Android Keystore, AES-GCM)
di perangkat saat daftar/login, sehingga reset hanya berhasil di perangkat yang pernah dipakai dengan akun tersebut.
Kelemahan: siapa pun yang memegang perangkat bisa mereset akun itu. Untuk aplikasi sungguhan, gunakan tautan reset via email
(`FirebaseAuth.sendPasswordResetEmail`) atau backend sendiri.

## Setup Firebase (wajib sebelum build)
1. Buka https://console.firebase.google.com -> **Add project**.
2. Tambahkan aplikasi **Android** dengan package name `com.sampahku.app`.
3. Unduh `google-services.json` dan letakkan di `app/google-services.json`.
4. Di Firebase Console: **Build -> Authentication -> Get started -> Sign-in method -> Email/Password -> Enable**.
5. Sync Gradle lalu Run (gunakan emulator/perangkat dengan Google Play services dan koneksi internet).

## Build
Android Studio (AGP 8.5.2, Kotlin 1.9.24). Untuk APK rilis: *Build -> Generate Signed Bundle / APK*.

## Rilis (APK bertanda tangan)
1. Buat keystore: *Build -> Generate Signed Bundle / APK -> APK -> Create new...* (simpan file `.jks` dan passwordnya dengan aman).
2. Pilih varian **release**, lalu Finish. Hasil: `app/release/app-release.apk` (atau `app/build/outputs/apk/release/`).
3. (Opsional, lewat command line) salin `keystore.properties.example` menjadi `keystore.properties`, isi, lalu jalankan `./gradlew assembleRelease`.
4. Unggah APK ke **GitHub Releases** dan tempel linknya di bawah.

**Link unduh APK:** _(isi setelah dirilis)_

