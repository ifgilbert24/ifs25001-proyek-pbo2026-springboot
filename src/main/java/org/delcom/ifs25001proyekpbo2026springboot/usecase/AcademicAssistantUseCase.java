package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiAnswer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.DashboardSummary;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGateway;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.AiGuardrail;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

public class AcademicAssistantUseCase {
    private static final int MAX_QUESTIONS_PER_MINUTE = 20;
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter
            .ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"));

    private static final String SYSTEM_PROMPT = """
            Anda adalah asisten akademik SATI.
            Aturan ketat:
            1. Jawab dalam Bahasa Indonesia yang jelas, ringkas (maksimal 4 kalimat), tanpa karakter em dash.
            2. Gunakan HANYA angka dan fakta yang ada di konteks data pengguna. Jangan mengarang angka baru.
            3. DILARANG mengerjakan tugas, memberi jawaban ujian/kuis, atau menyebut data pengguna lain.
            4. Tulis teks polos saja tanpa format Markdown (jangan pakai **, __, #, atau backtick).
            """;

    private final DashboardUseCase dashboardUseCase;
    private final AuditLogRepository auditLogRepository;
    private final AiGateway aiGateway;
    private final BooleanSupplier aiEnabledSupplier;
    private final ConcurrentHashMap<String, Deque<Instant>> rateBuckets = new ConcurrentHashMap<>();

    public AcademicAssistantUseCase(
            DashboardUseCase dashboardUseCase,
            AuditLogRepository auditLogRepository,
            AiGateway aiGateway,
            BooleanSupplier aiEnabledSupplier
    ) {
        this.dashboardUseCase = Objects.requireNonNull(dashboardUseCase);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.aiGateway = Objects.requireNonNull(aiGateway);
        this.aiEnabledSupplier = Objects.requireNonNull(aiEnabledSupplier);
    }

    public AiAnswer ask(User actor, String rawQuestion) {
        if (actor == null) {
            throw new DomainValidationException("Silakan masuk terlebih dahulu untuk bertanya.");
        }
        String sanitized = AiGuardrail.sanitize(rawQuestion);
        if (sanitized.isBlank()) {
            throw new DomainValidationException("Pertanyaan tidak boleh kosong.");
        }
        if (sanitized.length() > 300) {
            sanitized = sanitized.substring(0, 300);
        }

        enforceRateLimit(actor.username());

        if (AiGuardrail.isAcademicIntegrityViolation(sanitized)) {
            auditLogRepository.append(AuditLog.of(
                    "AI_ASK_BLOCK", actor.username(), actor.role().name(),
                    "AcademicAssistant", "guardrail",
                    "Permintaan terkait integritas akademik atau privasi ditolak"
            ));
            return new AiAnswer(
                    sanitized,
                    "SATI menjaga integritas akademik dan privasi data, sehingga tidak dapat mengerjakan tugas, memberi jawaban ujian, atau menampilkan data mahasiswa lain. "
                            + "Gunakan menu Saran Belajar untuk berlatih memahami materi secara mandiri.",
                    "Kebijakan integritas akademik SATI",
                    false,
                    true
            );
        }

        DashboardSummary summary = dashboardUseCase.getDashboard(actor, false);
        LocalDate today = LocalDate.now(JAKARTA_ZONE);
        String intent = detectIntent(sanitized);
        String factsContext = buildFactsContext(actor.role(), summary);
        String deterministicAnswer = buildDeterministicAnswer(actor.role(), intent, summary);
        String basis = "Data " + today.format(DATE_FMT);

        boolean usedLlm = false;
        String finalAnswer = deterministicAnswer;

        if (aiEnabledSupplier.getAsBoolean()) {
            String userPrompt = "Peran penanya: " + actor.role().label() + "\n"
                    + "Pertanyaan: " + sanitized + "\n\n"
                    + "Konteks data terverifikasi:\n" + factsContext;
            String rawReply = aiGateway.complete(SYSTEM_PROMPT, userPrompt).orElse(null);
            if (rawReply != null) {
                String candidate = AiGuardrail.stripMarkdownFormatting(rawReply);
                if (!candidate.isBlank() && !AiGuardrail.hasUngroundedNumbers(candidate, factsContext)) {
                    finalAnswer = candidate;
                    usedLlm = true;
                }
            }
        }

        auditLogRepository.append(AuditLog.of(
                "AI_ASK", actor.username(), actor.role().name(),
                "AcademicAssistant", usedLlm ? "llm" : "deterministic",
                "Pertanyaan asisten akademik (" + intent + ")"
        ));
        return new AiAnswer(sanitized, finalAnswer, basis, usedLlm, false);
    }

    public List<String> suggestionsFor(Role role) {
        if (role == Role.MAHASISWA) {
            return List.of(
                    "Apa jadwal kuliah saya hari ini?",
                    "Tugas apa yang tenggatnya paling dekat?",
                    "Berapa IPK dan SKS saya saat ini?"
            );
        }
        if (role == Role.DOSEN) {
            return List.of(
                    "Apa jadwal mengajar saya hari ini?",
                    "Berapa pengumpulan tugas yang menunggu persetujuan?",
                    "Berapa jumlah mahasiswa di kelas saya?"
            );
        }
        return List.of(
                "Bagaimana ringkasan data akademik saat ini?",
                "Apakah ada mata kuliah tanpa jadwal atau peserta?"
        );
    }

    private void enforceRateLimit(String username) {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(60);
        Deque<Instant> timestamps = rateBuckets.computeIfAbsent(username, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_QUESTIONS_PER_MINUTE) {
                throw new DomainValidationException("Terlalu banyak pertanyaan dalam 1 menit. Tunggu sebentar lalu coba lagi.");
            }
            timestamps.addLast(now);
        }
    }

    private static final String INTENT_JADWAL = "jadwal";
    private static final String INTENT_TUGAS = "tugas";

    private String detectIntent(String question) {
        String lower = question.toLowerCase(Locale.ROOT);
        if (lower.contains(INTENT_JADWAL) || lower.contains("hari ini") || lower.contains("ruang")) {
            return INTENT_JADWAL;
        }
        if (lower.contains(INTENT_TUGAS) || lower.contains("tenggat") || lower.contains("persetujuan") || lower.contains("draf")) {
            return INTENT_TUGAS;
        }
        if (lower.contains("ipk") || lower.contains("sks") || lower.contains("nilai") || lower.contains("predikat")) {
            return "nilai";
        }
        return "ringkasan";
    }

    private String buildFactsContext(Role role, DashboardSummary summary) {
        if (role == Role.MAHASISWA && summary.student() != null) {
            var s = summary.student();
            return String.format(Locale.US,
                    "IPK=%.2f (%s), SKS lulus=%d, SKS aktif=%d, jadwal hari ini=%d, tugas terdekat=%d. ",
                    s.ipk(), s.predicate(), s.passedCredits(), s.activeCredits(),
                    s.todaySchedules().size(), s.upcomingAssignments().size())
                    + "Jadwal hari ini: " + formatSchedules(s.todaySchedules()) + ". "
                    + "Tugas terdekat: " + s.upcomingAssignments().stream()
                    .map(a -> a.courseCode() + " " + a.title() + " (tenggat " + a.dueDate() + ", "
                            + (a.submitted() ? "sudah dikumpulkan" : "belum dikumpulkan") + ")")
                    .collect(Collectors.joining("; "));
        }
        if (role == Role.DOSEN && summary.lecturer() != null) {
            var d = summary.lecturer();
            return "Mata kuliah diampu=" + d.courseCount()
                    + ", total peserta=" + d.totalParticipants()
                    + ", menunggu persetujuan AI=" + d.pendingApprovalCount()
                    + ", tugas aktif=" + d.activeAssignmentCount()
                    + ", jadwal hari ini: " + formatSchedules(d.todaySchedules());
        }
        var a = summary.admin();
        return "Mahasiswa=" + a.studentCount()
                + ", Dosen=" + a.lecturerCount()
                + ", Mata kuliah=" + a.courseCount()
                + ", Jadwal=" + a.scheduleCount()
                + ", Akun aktif=" + a.activeUserCount()
                + ", Perlu dicek=" + a.needsCheckItems().size();
    }

    private String buildDeterministicAnswer(Role role, String intent, DashboardSummary summary) {
        if (role == Role.MAHASISWA && summary.student() != null) {
            return buildStudentAnswer(intent, summary.student());
        }
        if (role == Role.DOSEN && summary.lecturer() != null) {
            return buildLecturerAnswer(intent, summary.lecturer());
        }
        return buildAdminAnswer(summary.admin());
    }

    private String buildStudentAnswer(String intent, DashboardSummary.StudentDashboard s) {
        if (INTENT_JADWAL.equals(intent)) {
            return s.todaySchedules().isEmpty()
                    ? "Tidak ada jadwal kuliah untuk Anda hari ini."
                    : "Jadwal kuliah Anda hari ini: " + formatSchedules(s.todaySchedules()) + ".";
        }
        if (INTENT_TUGAS.equals(intent)) {
            if (s.upcomingAssignments().isEmpty()) {
                return "Belum ada daftar tugas pada kelas yang Anda ambil.";
            }
            return "Tugas terdekat Anda: " + s.upcomingAssignments().stream()
                    .limit(3)
                    .map(AcademicAssistantUseCase::formatAssignmentSummary)
                    .collect(Collectors.joining("; ")) + ".";
        }
        return String.format(Locale.forLanguageTag("id-ID"),
                "IPK Anda saat ini %.2f (%s) dengan %d SKS lulus dan %d SKS aktif yang sedang diambil.",
                s.ipk(), s.predicate(), s.passedCredits(), s.activeCredits());
    }

    private static String formatAssignmentSummary(DashboardSummary.UpcomingAssignmentItem item) {
        String state = item.submitted() ? "sudah dikumpulkan" : "belum dikumpulkan";
        return item.courseCode() + " " + item.title() + " (" + item.dueDate() + ", " + state + ")";
    }

    private String buildLecturerAnswer(String intent, DashboardSummary.LecturerDashboard d) {
        if (INTENT_JADWAL.equals(intent)) {
            return d.todaySchedules().isEmpty()
                    ? "Tidak ada jadwal mengajar untuk Anda hari ini."
                    : "Jadwal mengajar Anda hari ini: " + formatSchedules(d.todaySchedules()) + ".";
        }
        if (INTENT_TUGAS.equals(intent)) {
            return "Saat ini ada " + d.pendingApprovalCount()
                    + " pengumpulan berstatus Draf AI yang menunggu persetujuan Anda, dan "
                    + d.activeAssignmentCount() + " tugas aktif.";
        }
        return "Anda mengampu " + d.courseCount() + " mata kuliah dengan total "
                + d.totalParticipants() + " peserta dan " + d.pendingApprovalCount()
                + " draf AI menunggu persetujuan.";
    }

    private static String buildAdminAnswer(DashboardSummary.AdminDashboard a) {
        if (a == null) {
            return "Ringkasan sistem belum tersedia.";
        }
        String checkNote = a.needsCheckItems().isEmpty()
                ? "Semua pemeriksaan rutin dalam kondisi baik."
                : "Hal yang perlu dicek: " + a.needsCheckItems().stream()
                .map(DashboardSummary.AdminCheckItem::title)
                .collect(Collectors.joining("; ")) + ".";
        return "Saat ini terdapat " + a.studentCount() + " mahasiswa, " + a.lecturerCount()
                + " dosen, " + a.courseCount() + " mata kuliah, dan " + a.scheduleCount()
                + " jadwal kuliah. " + checkNote;
    }

    private String formatSchedules(List<DashboardSummary.TodayScheduleItem> items) {
        if (items.isEmpty()) {
            return "tidak ada";
        }
        return items.stream()
                .map(i -> i.courseCode() + " " + i.startTime() + "-" + i.endTime() + " (" + i.room() + ")")
                .collect(Collectors.joining(", "));
    }
}
