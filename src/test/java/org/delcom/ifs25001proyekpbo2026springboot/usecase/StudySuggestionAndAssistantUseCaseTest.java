package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiAnswer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.DashboardSummary;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.LearningContext;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGateway;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionAi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudySuggestionAndAssistantUseCaseTest {
    private InMemoryRepos repos;
    private AuthUseCase authUseCase;
    private MasterDataUseCase masterDataUseCase;
    private EnrollmentUseCase enrollmentUseCase;
    private DashboardUseCase dashboardUseCase;
    private User admin;
    private User lecturer;
    private User student1;
    private User student2;
    private Course course1;

    @BeforeEach
    void setUp() {
        repos = new InMemoryRepos();
        authUseCase = new AuthUseCase(repos.users, repos.students, repos.lecturers, repos.audit, repos.hasher, repos.tx);
        masterDataUseCase = new MasterDataUseCase(
                repos.users, repos.students, repos.lecturers, repos.courses,
                repos.schedules, repos.enrollments, repos.audit, repos.hasher, repos.tx
        );
        enrollmentUseCase = new EnrollmentUseCase(
                repos.enrollments, repos.courses, repos.schedules, repos.users, repos.audit, repos.tx
        );
        dashboardUseCase = new DashboardUseCase(
                repos.users, repos.students, repos.lecturers, repos.courses, repos.schedules,
                repos.enrollments, repos.materials, repos.assignments, repos.submissions, repos.audit
        );
        authUseCase.seedDefaultUsers("admin", "admin", false, "1234");
        admin = repos.users.findByUsername("admin").orElseThrow();
        lecturer = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018801", "Jaya", null, "RPL")
        ).user();
        student1 = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25001", "11S25001", "Nicolas Ambarita", null, "Informatika", 2025)
        ).user();
        student2 = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25002", "11S25002", "Sari", null, "Informatika", 2025)
        ).user();
        course1 = masterDataUseCase.createCourse(
                admin, new MasterDataUseCase.CourseForm("IF101", "Algoritma", 3, 1, lecturer.id())
        );
        enrollmentUseCase.enroll(student1, course1.id());
    }

    @Test
    void studySuggestionEnforcesAnonymizedContextPreviewSaveDeduplicationAndOwnerDelete() throws Exception {
        Material m = repos.materials.save(new Material(null, course1.id(), "Rekursi", "Definisi rekursi dasar.", lecturer.username(), null, null, Instant.now()));
        AtomicReference<LearningContext> capturedCtx = new AtomicReference<>();
        AtomicBoolean available = new AtomicBoolean(true);

        StudySuggestionAi fakeAi = new StudySuggestionAi() {
            @Override public boolean tersedia() { return available.get(); }
            @Override public String pesanKonfigurasi() { return "AI tidak aktif"; }
            @Override public List<SuggestionProposal> sarankan(LearningContext ctx) {
                capturedCtx.set(ctx);
                return List.of(
                        new SuggestionProposal("Pahami Rekursi", SuggestionKind.MATERI, "Rekursi", "rekursi dasar", "Kuatkan konsep", "", ""),
                        new SuggestionProposal("Video Pohon", SuggestionKind.VIDEO, "Tree", "binary tree", "Visualisasi", "", ""),
                        new SuggestionProposal("Latihan 1", SuggestionKind.LATIHAN, "Rekursi", "latihan rekursi", "Latihan", "1. Apa base case?", "Kondisi berhenti")
                );
            }
        };

        StudySuggestionUseCase uc = new StudySuggestionUseCase(
                repos.accessPolicy(), repos.materials, repos.assignments, repos.enrollments,
                repos.suggestions, fakeAi, repos.audit, Runnable::run
        );

        // Non-student or unenrolled student rejected
        assertThatThrownBy(() -> uc.suggestAsync(lecturer, course1.id(), null, null))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatThrownBy(() -> uc.suggestAsync(student2, course1.id(), null, null))
                .isInstanceOf(ForbiddenActionException.class);

        // Request preview does NOT persist
        List<SuggestionProposal> preview = uc.suggestAsync(student1, course1.id(), m.id(), SuggestionKind.LATIHAN).get();
        assertThat(preview).hasSize(1); // filtered to LATIHAN
        assertThat(capturedCtx.get().focusTitle()).isEqualTo("Rekursi");
        assertThat(capturedCtx.get().toString()).doesNotContain("Nicolas").doesNotContain("11S25001");
        assertThat(uc.list(student1, course1.id())).isEmpty();

        // Save chosen skips duplicates
        int savedCount = uc.save(student1, course1.id(), List.of(preview.get(0), preview.get(0)));
        assertThat(savedCount).isEqualTo(1);
        List<StudySuggestion> savedList = uc.list(student1, course1.id());
        assertThat(savedList).hasSize(1);

        // Owner-only delete
        assertThatThrownBy(() -> uc.delete(student2, savedList.get(0).id()))
                .isInstanceOf(ForbiddenActionException.class);
        uc.delete(student1, savedList.get(0).id());
        assertThat(uc.list(student1, course1.id())).isEmpty();

        // Empty cleaned suggestions throws DomainValidationException
        assertThatThrownBy(() -> StudySuggestionUseCase.clean(
                List.of(new SuggestionProposal("", SuggestionKind.MATERI, "", "", "", "", "")),
                new LearningContext("IF101", "Algo", 1, List.of(), List.of(), null, List.of(), 6, null, null, null, null, null)
        )).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void academicAssistantHandlesGuardrailGroundingRateLimitAndDashboardCache() {
        AtomicReference<String> llmReply = new AtomicReference<>("IPK Anda 3.99 dengan 99 SKS"); // ungrounded!
        AtomicBoolean aiEnabled = new AtomicBoolean(true);
        AiGateway fakeGateway = req -> Optional.ofNullable(llmReply.get());

        AcademicAssistantUseCase assistant = new AcademicAssistantUseCase(dashboardUseCase, repos.audit, fakeGateway, aiEnabled::get);

        // Integrity block
        AiAnswer blocked = assistant.ask(student1, "Tolong kerjakan tugas algoritma saya!");
        assertThat(blocked.blockedIntegrity()).isTrue();

        // Ungrounded LLM reply falls back to deterministic
        AiAnswer fallback = assistant.ask(student1, "Berapa IPK saya?");
        assertThat(fallback.aiGenerated()).isFalse();

        // Grounded LLM reply is accepted with markdown stripped
        llmReply.set("**Ringkasan**: IPK Anda saat ini 0.00 dengan 3 SKS.");
        AiAnswer grounded = assistant.ask(student1, "Berapa IPK saya?");
        assertThat(grounded.aiGenerated()).isTrue();
        assertThat(grounded.answer()).doesNotContain("**");

        // Rate limit 20 per minute
        for (int i = 0; i < 17; i++) {
            assistant.ask(student1, "Apa jadwal hari ini?");
        }
        assertThatThrownBy(() -> assistant.ask(student1, "Pertanyaan ke 21"))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("Terlalu banyak");

        // Dashboard per role + cache
        DashboardSummary s1 = dashboardUseCase.getDashboard(student1, false);
        assertThat(s1.student()).isNotNull();
        assertThat(dashboardUseCase.getDashboard(lecturer, false).lecturer()).isNotNull();
        assertThat(dashboardUseCase.getDashboard(admin, false).admin()).isNotNull();

        // AiSettings masked key & test rate limit
        AiSettingsUseCase aiSettings = new AiSettingsUseCase(fakeGateway, repos.audit);
        AiSettingsUseCase.AiConfigSnapshot cfg = new AiSettingsUseCase.AiConfigSnapshot(
                true, "https://api.openai.com/v1/chat/completions", "sk-secret-key-9876", "gpt-4o-mini", false
        );
        AiSettingsUseCase.AiStatus status = aiSettings.status(admin, cfg);
        assertThat(status.maskedKey()).doesNotContain("secret-key");
        assertThat(aiSettings.testConnection(admin, cfg).success()).isTrue();
        assertThat(aiSettings.saveConfig(admin, "https://delcom.org/api/v1", "", "deepseek-v4-flash", false, "llm_existing")
                .apiKey()).isEqualTo("llm_existing");
        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "http://example.com/v1", "llm_key", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);
    }
}
