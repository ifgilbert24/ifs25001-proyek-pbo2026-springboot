package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

public final class Formatters {
    private static final Locale ID_LOCALE = Locale.forLanguageTag("id-ID");
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");

    private static final DateTimeFormatter DATE_SHORT = DateTimeFormatter.ofPattern("d MMM yyyy", ID_LOCALE);
    private static final DateTimeFormatter DATE_LONG = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", ID_LOCALE);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter
            .ofPattern("d MMM yyyy, HH:mm", ID_LOCALE)
            .withZone(JAKARTA_ZONE);
    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("HH:mm");

    private static final Map<String, String> AUDIT_LABELS = Map.ofEntries(
            Map.entry("AUTH_LOGIN_SUCCESS", "Berhasil masuk"),
            Map.entry("AUTH_LOGIN_FAILURE", "Gagal masuk"),
            Map.entry("AUTH_LOGIN_LOCKED", "Login terkunci sementara"),
            Map.entry("AUTH_LOGOUT", "Keluar dari sistem"),
            Map.entry("USER_REGISTER", "Registrasi akun baru"),
            Map.entry("USER_CREATE", "Pembuatan akun oleh admin"),
            Map.entry("USER_STATUS_CHANGE", "Perubahan status akun"),
            Map.entry("PASSWORD_CHANGE", "Penggantian kata sandi"),
            Map.entry("PASSWORD_RESET", "Reset kata sandi oleh admin"),
            Map.entry("SYSTEM_SEED", "Inisialisasi data sistem"),
            Map.entry("STUDENT_SAVE", "Simpan data mahasiswa"),
            Map.entry("STUDENT_DELETE", "Hapus data mahasiswa"),
            Map.entry("LECTURER_SAVE", "Simpan data dosen"),
            Map.entry("LECTURER_DELETE", "Hapus data dosen"),
            Map.entry("COURSE_SAVE", "Simpan mata kuliah"),
            Map.entry("COURSE_DELETE", "Hapus mata kuliah"),
            Map.entry("SCHEDULE_SAVE", "Simpan jadwal kuliah"),
            Map.entry("SCHEDULE_DELETE", "Hapus jadwal kuliah"),
            Map.entry("ENROLL", "Ambil KRS mata kuliah"),
            Map.entry("ENROLL_DROP", "Batal KRS mata kuliah"),
            Map.entry("GRADE_SAVE", "Simpan nilai mata kuliah"),
            Map.entry("GRADE_DELETE", "Hapus nilai mata kuliah"),
            Map.entry("MATERIAL_CREATE", "Unggah materi kelas"),
            Map.entry("ASSIGNMENT_CREATE", "Buat tugas kelas"),
            Map.entry("SUBMISSION_UPLOAD", "Kumpul tugas mahasiswa"),
            Map.entry("SUBMISSION_AI_REQUEST", "Mulai penilaian AI"),
            Map.entry("SUBMISSION_AI_DONE", "Draf penilaian AI selesai"),
            Map.entry("SUBMISSION_AI_FAILED", "Penilaian AI gagal"),
            Map.entry("SUBMISSION_APPROVE", "Persetujuan nilai tugas"),
            Map.entry("SUGGESTION_SAVE", "Simpan saran belajar"),
            Map.entry("SUGGESTION_DELETE", "Hapus saran belajar"),
            Map.entry("AI_ASK", "Pertanyaan ke Tanya SATI"),
            Map.entry("AI_ASK_BLOCK", "Pertanyaan diblokir penjagaan integritas")
    );

    public static final Helper INSTANCE = new Helper();

    public static final class Helper {
        private Helper() {
        }

        public String dateShort(LocalDate date) {
            return Formatters.dateShort(date);
        }

        public String dateShort(Instant instant) {
            return Formatters.dateShort(instant);
        }

        public String dateLong(LocalDate date) {
            return Formatters.dateLong(date);
        }

        public String timestamp(Instant instant) {
            return Formatters.timestamp(instant);
        }

        public String time(LocalTime time) {
            return Formatters.time(time);
        }

        public String decimal2(double value) {
            return Formatters.decimal2(value);
        }

        public String decimal2(Double value) {
            return value == null ? "-" : Formatters.decimal2(value);
        }

        public String decimal1(double value) {
            return Formatters.decimal1(value);
        }

        public String decimal1(Double value) {
            return value == null ? "-" : Formatters.decimal1(value);
        }

        public String auditActionLabel(String action) {
            return Formatters.auditActionLabel(action);
        }

        public String dayLabel(int dayOfWeek) {
            return Formatters.dayLabel(dayOfWeek);
        }
    }

    private Formatters() {
    }

    public static String dateShort(LocalDate date) {
        return date == null ? "-" : DATE_SHORT.format(date);
    }

    public static String dateLong(LocalDate date) {
        return date == null ? "-" : DATE_LONG.format(date);
    }

    public static String timestamp(Instant instant) {
        return instant == null ? "-" : DATE_TIME.format(instant);
    }

    public static String dateShort(Instant instant) {
        return instant == null ? "-" : DATE_SHORT.format(instant.atZone(JAKARTA_ZONE).toLocalDate());
    }

    public static String time(LocalTime time) {
        return time == null ? "-" : TIME_HM.format(time);
    }

    public static String decimal2(double value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(ID_LOCALE);
        return new DecimalFormat("0.00", symbols).format(value);
    }

    public static String decimal1(double value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(ID_LOCALE);
        return new DecimalFormat("0.0", symbols).format(value);
    }

    public static String auditActionLabel(String action) {
        if (action == null) {
            return "-";
        }
        return AUDIT_LABELS.getOrDefault(action, action);
    }

    public static Map<String, String> allAuditLabels() {
        return AUDIT_LABELS;
    }

    public static String dayLabel(int dayOfWeek) {
        return switch (dayOfWeek) {
            case 1 -> "Senin";
            case 2 -> "Selasa";
            case 3 -> "Rabu";
            case 4 -> "Kamis";
            case 5 -> "Jumat";
            case 6 -> "Sabtu";
            default -> "Hari " + dayOfWeek;
        };
    }
}
