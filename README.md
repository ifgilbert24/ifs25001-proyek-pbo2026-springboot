# SATI v2 — Sistem Akademik Terpadu Institut (Spring Boot Web)

Aplikasi web SSR (Spring Boot 4.2.0 + Thymeleaf + Spring Security + JDBC) untuk manajemen akademik terpadu: data master, KRS, penilaian dan transkrip (IP/IPK + ekspor CSV), ruang kelas (materi, tugas, pengumpulan, draf penilaian AI), saran belajar AI, asisten akademik ber-guardrail ("Tanya SATI"), dan log audit.

## Prasyarat

- Java 17+ (build teruji dengan Maven Wrapper `./mvnw` / `mvnw.cmd`)
- Opsional: PostgreSQL untuk mode produksi (default development menggunakan H2 file `./data/sati`)

## Cara Menjalankan

1. Salin `.env.example` menjadi `.env` (jangan commit `.env` ke repositori), lalu sesuaikan bila perlu:
   - `APP_PORT`: port HTTP (default `8080`)
   - `DB_CONNECTION`: `h2` (default) atau `pgsql`
   - `DB_HOST`, `DB_PORT`, `DB_DATABASE`, `DB_USERNAME`, `DB_PASSWORD`: koneksi PostgreSQL saat `DB_CONNECTION=pgsql`
   - `ROOT_USERNAME`, `ROOT_PASSWORD`: akun admin awal (default `admin` / `admin`)
   - `DEMO_ENABLED`, `DEMO_ACCESS_CODE`: mengaktifkan data contoh & login demo (set `false` di produksi)
   - `UPLOAD_DIR`: direktori penyimpanan berkas lampiran & pengumpulan (default `uploads`)
   - `OPENAI_ENDPOINT`, `OPENAI_KEY`, `OPENAI_MODEL`: endpoint & kunci OpenAI-compatible (biarkan kosong/`key` jika fitur AI dinonaktifkan; alur manual tetap berjalan)
2. Jalankan aplikasi:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
3. Jalankan seluruh verifikasi & laporan cakupan JaCoCo:
   ```powershell
   .\mvnw.cmd -B clean verify
   ```

## Akun Demo (`DEMO_ENABLED=true`)

| Peran | Username / Login | Kata Sandi Demo |
|---|---|---|
| Administrator | `admin` (atau sesuai `ROOT_USERNAME`) | sesuai `ROOT_PASSWORD` (default `admin`) |
| Dosen | `0401018801` | `0401018801@<DEMO_ACCESS_CODE>` |
| Mahasiswa | `ifs25001` | `ifs25001@<DEMO_ACCESS_CODE>` |

Atau gunakan tombol **Coba akun demo** pada halaman `/login` saat `DEMO_ENABLED=true`.

## Arsitektur (Clean Architecture)

Ketergantungan selalu mengarah ke dalam (`domain <- usecase <- adapter / framework`), dijaga otomatis oleh `ArchitectureRuleTest`:

- `domain/{model,exception,port,service}`: model record imutabel, validasi bisnis, port antarmuka, dan kalkulator/policy murni tanpa dependensi Spring/SQL/HTTP.
- `usecase/`: orkestrasi logika aplikasi sebagai POJO murni, dirakit secara eksplisit melalui `@Bean` di `framework/config/BeanConfig.java`.
- `adapter/{web,persistence,security,ai,storage}`: controller Thymeleaf SSR, repositori `JdbcClient`, autentikasi BCrypt(12) & rate limiter, klien HTTP OpenAI-compatible, serta penyimpanan berkas terisolasi.
- `framework/config/`: konfigurasi Spring Boot, keamanan (CSP `'self'`, CSRF, `X-Frame-Options: DENY`, remember-me DB), datasource H2/PostgreSQL, dan seeding awal.

## Pemetaan Konsep PBO

| Konsep PBO | Penerapan di SATI v2 |
|---|---|
| Enkapsulasi & Imutabilitas | `User`, `Student`, `Lecturer`, `Course`, `Schedule`, `Enrollment`, `Submission`, `AuditLog` memakai `record` dengan normalisasi dan validasi di compact constructor |
| Abstraksi | Antarmuka port di `domain/port` (`UserRepository`, `PasswordHasher`, `FileStorage`, `AiGateway`, `AiGrader`, `StudySuggestionAi`, `TransactionRunner`) memisahkan aturan akademik dari teknologi |
| Polimorfisme | Implementasi beragam port (mis. `Jdbc*Repository` vs `InMemoryRepos` saat pengujian, `H2` vs `PostgreSQL`, adapter AI vs cadangan deterministik, perilaku per `Role`) |
| Komposisi | `Student` dan `Lecturer` berkomposisi dengan `User` (menggantikan hierarki pewarisan kaku pada model domain lama) |

## Daftar Periksa Produksi

- Tetapkan `DEMO_ENABLED=false`, gunakan `ROOT_PASSWORD` kuat, dan isi `REMEMBER_ME_KEY` acak yang panjang.
- Gunakan `DB_CONNECTION=pgsql` dan arahkan `UPLOAD_DIR` ke volume persisten di luar repositori.
- Layani aplikasi di balik reverse proxy HTTPS dan aktifkan `SESSION_COOKIE_SECURE=true`.
