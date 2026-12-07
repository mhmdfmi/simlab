# Panduan Smoke Test Manual APK Rilis (SIMLAB TKJ)

Dokumen ini menjelaskan mengapa langkah smoke test emulator di GitHub Actions dapat dilewati pada runner standar, serta langkah verifikasi manual pada perangkat Android atau emulator lokal sebelum rilis dipublikasikan ke pengguna.

---

## 1. Mengapa Emulator CI Dilewati

Runner standar GitHub Actions (`ubuntu-latest`, 2 core) berjalan di mesin virtual yang tidak menyediakan akselerasi perangkat keras `/dev/kvm`. Emulator Android API 34 (`x86_64`) tidak mendukung mode emulasi CPU perangkat lunak (`-accel off`), sehingga akan gagal boot hingga batas waktu (timeout 600 detik).

Oleh karena itu, workflow CI melakukan pengecekan `/dev/kvm` terlebih dahulu:
- Jika `/dev/kvm` **tidak ada**, langkah emulator dilewati (kecuali input `require_emulator_smoke` diaktifkan), ringkasan build menampilkan peringatan bahwa **APK R8 belum diuji menyala oleh CI**, dan catatan rilis menuliskan `Smoke test emulator: DILEWATI`.
- Jika `/dev/kvm` **tersedia** (misalnya di *larger runner* atau *self-hosted runner*), smoke test emulator berjalan otomatis dan hasil akhirnya dicatat sebagai `LULUS` atau gagal.

---

## 2. Uji Satu Perintah (Linux / macOS / Git Bash)

Setelah mengunduh berkas `app-release.apk` (atau `simlab-vX.Y.Z-release.apk`) dari artefak GitHub Actions dan menyambungkan perangkat/emulator yang terdeteksi oleh `adb devices`, jalankan:

```bash
bash scripts/ci-smoke-release.sh app-release.apk hasil-smoke
```

Skrip ini akan:
1. Membersihkan buffer logcat dan menginstal APK rilis (`adb install -r`).
2. Meluncurkan `com.aistudio.simlabtkj.wzqpfx/com.example.MainActivity`.
3. Menunggu 25 detik lalu memeriksa apakah PID proses masih aktif dan bebas `FATAL EXCEPTION` maupun entri crash pada logcat.
4. Menyimpan keluaran diagnostik ke `hasil-smoke/crash.txt` dan `hasil-smoke/logcat.txt`.

---

## 3. Uji Manual via `adb` (Windows PowerShell / CMD)

Jika menjalankan pengujian langsung di Windows tanpa Git Bash, pastikan `adb` tersedia di `PATH` dan perangkat sudah terhubung (`adb devices`), lalu jalankan perintah berikut secara berurutan:

### PowerShell
```powershell
adb logcat -c
adb install -r .\app-release.apk
adb shell am start -W -n com.aistudio.simlabtkj.wzqpfx/com.example.MainActivity
Start-Sleep -Seconds 25
adb shell pidof com.aistudio.simlabtkj.wzqpfx
adb logcat -d -b crash > crash.txt
```

### Command Prompt (CMD)
```cmd
adb logcat -c
adb install -r app-release.apk
adb shell am start -W -n com.aistudio.simlabtkj.wzqpfx/com.example.MainActivity
timeout /t 25 /nobreak
adb shell pidof com.aistudio.simlabtkj.wzqpfx
adb logcat -d -b crash > crash.txt
```

### Cara Membaca Hasil
- **`pidof` menampilkan angka PID** dan `crash.txt` tidak memuat `com.aistudio.simlabtkj.wzqpfx`: aplikasi berhasil menyala dan bertahan melewati fase startup R8. Lanjutkan pengecekan login, daftar lab/inventaris, serta Backup/Restore secara manual.
- **`pidof` kosong (tidak ada keluaran)**: aplikasi mengalami **force close** dalam 25 detik pertama.
- **Pelaporan bug**: Jika terjadi crash atau layar gagal muat, **kirimkan berkas `crash.txt`** (atau seluruh isi folder `hasil-smoke/` termasuk `logcat.txt`), bukan sekadar tangkapan layar (*screenshot*), agar stack trace dapat dipetakan memakai `mapping.txt` dari artefak rilis.

---

## 4. Uji Upgrade dari Rilis Lama (Tanpa Uninstall)

Untuk memastikan kompatibilitas upgrade *in-place* bagi pengguna yang sudah memasang versi sebelumnya (mis. `v3.3` atau `v3.4`):

1. Pastikan versi lama (`v3.3` / `v3.4`) sudah terpasang dan pernah dibuka di perangkat uji.
2. Instal APK baru **tanpa menghapus aplikasi lama terlebih dahulu**:
   ```bash
   adb install -r app-release.apk
   ```
3. Jalankan aplikasi, tunggu minimal 25 detik, dan pastikan tidak muncul layar hitam maupun *force close*.

### Jika Muncul `INSTALL_FAILED_UPDATE_INCOMPATIBLE`
Error **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`** berarti sertifikat penandatanganan APK baru **berbeda** dengan APK yang sudah terpasang di perangkat (keystore rilis tertukar atau versi sebelumnya ditandatangani dengan kunci berbeda/debug).
- **Jangan memaksa pengguna melakukan uninstall** sebelum memeriksa penyebabnya.
- Periksa apakah GitHub Secret `RELEASE_KEYSTORE_BASE64` dan Repository Variable `EXPECTED_RELEASE_CERT_SHA256` cocok dengan sertifikat rilis resmi sebelumnya (`docs/UPGRADE_NOTES.md`).

---

## 5. Opsi Otomatisasi Smoke Test di Cloud / Runner Lain

Jika ingin smoke test APK R8 tetap berjalan otomatis di pipeline:
- **Runner dengan KVM:** Gunakan GitHub *larger runner* Linux atau *self-hosted runner* yang mengaktifkan nested virtualization (`/dev/kvm`). Langkah `Detect KVM` di `ci-release.yml` akan otomatis mengenali `/dev/kvm` dan menjalankan emulator.
- **Firebase Test Lab:** Unggah `app-release.apk` ke Firebase Test Lab (uji *Robo* pada perangkat fisik Android API 34+) melalui proyek Firebase terkait untuk memverifikasi peluncuran APK rilis tanpa bergantung pada KVM di runner GitHub standar.
