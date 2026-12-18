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
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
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
                new MasterDataUseCase.MasterStores(
                        repos.users, repos.students, repos.lecturers, repos.courses, repos.schedules
                ),
                new MasterDataUseCase.MasterServices(
                        repos.enrollments, repos.audit, repos.hasher, repos.tx
                )
        );
        enrollmentUseCase = new EnrollmentUseCase(
                repos.enrollments, repos.courses, repos.schedules, repos.users, repos.audit, repos.tx
        );
        dashboardUseCase = new DashboardUseCase(
                new DashboardUseCase.AcademicStores(
                        repos.users, repos.students, repos.lecturers, repos.courses, repos.schedules
                ),
                new DashboardUseCase.ActivityStores(
                        repos.enrollments, repos.materials, repos.assignments, repos.submissions, repos.audit
                )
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
                new StudySuggestionUseCase.SuggestionStores(
                        repos.materials, repos.assignments, repos.enrollments, repos.suggestions
                ),
                new StudySuggestionUseCase.SuggestionServices(
                        repos.accessPolicy(), fakeAi, repos.audit, Runnable::run
                )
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
    }

    @Test
    void aiSettingsStatusSaveAndClearWorkCorrectly() {
        InMemoryAiConfigStore store = new InMemoryAiConfigStore();
        AiGateway fakeGateway = req -> Optional.of("OK");
        AiSettingsUseCase aiSettings = new AiSettingsUseCase(fakeGateway, repos.audit, store);

        AiSettingsUseCase.AiConfigSnapshot unconfigured = new AiSettingsUseCase.AiConfigSnapshot(false, "", "", "", false);
        AiSettingsUseCase.AiStatus emptyStatus = aiSettings.status(admin, unconfigured);
        assertThat(emptyStatus.host()).isEqualTo("-");
        assertThat(emptyStatus.maskedKey()).isEqualTo("Belum diatur");
        assertThat(emptyStatus.hasDbConfig()).isFalse();

        AiSettingsUseCase.AiConfigSnapshot shortKeyCfg = new AiSettingsUseCase.AiConfigSnapshot(
                true, "http://[bad", "short", "", true
        );
        AiSettingsUseCase.AiStatus shortStatus = aiSettings.status(admin, shortKeyCfg);
        assertThat(shortStatus.host()).isEqualTo("-");
        assertThat(shortStatus.maskedKey()).isEqualTo("********");

        AiConfigStore.StoredAiConfig savedHttps = aiSettings.saveConfig(
                admin, "https://delcom.org/api/v1", "test-api-key-9876", "deepseek-v4-flash", false, ""
        );
        assertThat(savedHttps.endpoint()).isEqualTo("https://delcom.org/api/v1");
        assertThat(aiSettings.saveConfig(admin, "http://localhost:11434/v1", "", "llama3", true, "existing-key").apiKey())
                .isEqualTo("existing-key");
        assertThat(aiSettings.saveConfig(admin, "http://127.0.0.1:8080/v1", "local-key", "", false, "").model())
                .isEmpty();

        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "", "k", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "http://example.com/v1", "k", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "http://[invalid", "k", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "https://delcom.org/api/v1", "", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> aiSettings.saveConfig(admin, "https://delcom.org/api/v1", "changeme", "m", false, ""))
                .isInstanceOf(DomainValidationException.class);

        AiSettingsUseCase.AiConfigSnapshot cfg = new AiSettingsUseCase.AiConfigSnapshot(
                true, "https://api.openai.com/v1/chat/completions", "sk-secret-key-9876", "gpt-4o-mini", false
        );
        AiSettingsUseCase.AiStatus status = aiSettings.status(admin, cfg);
        assertThat(status.maskedKey()).doesNotContain("secret-key");
        assertThat(status.host()).isEqualTo("api.openai.com");
        assertThat(status.hasDbConfig()).isTrue();

        aiSettings.clearConfig(admin);
        assertThat(store.load()).isEmpty();
    }

    @Test
    void aiSettingsTestConnectionEnforcesRateLimit() {
        AtomicReference<String> llmReply = new AtomicReference<>("OK");
        AiGateway fakeGateway = req -> Optional.ofNullable(llmReply.get());
        AiSettingsUseCase aiSettings = new AiSettingsUseCase(fakeGateway, repos.audit, new InMemoryAiConfigStore());

        AiSettingsUseCase.AiConfigSnapshot unconfigured = new AiSettingsUseCase.AiConfigSnapshot(false, "", "", "", false);
        assertThatThrownBy(() -> aiSettings.testConnection(admin, unconfigured))
                .isInstanceOf(DomainValidationException.class);

        AiSettingsUseCase.AiConfigSnapshot cfg = new AiSettingsUseCase.AiConfigSnapshot(
                true, "https://api.openai.com/v1/chat/completions", "sk-secret-key-9876", "gpt-4o-mini", false
        );
        assertThat(aiSettings.testConnection(admin, cfg).success()).isTrue();
        llmReply.set(null);
        assertThat(aiSettings.testConnection(admin, cfg).success()).isFalse();
        llmReply.set("OK");
        for (int i = 0; i < 3; i++) {
            assertThat(aiSettings.testConnection(admin, cfg).success()).isTrue();
        }
        assertThatThrownBy(() -> aiSettings.testConnection(admin, cfg))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("maksimal 5");
    }

    @Test
    void academicAssistantAndDashboardCoverLecturerAndAdminBranches() {
        repos.assignments.save(new org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment(
                null, course1.id(), "Tugas Tanpa Rubrik", "Kerjakan", java.time.LocalDate.now().plusDays(3),
                "", null, null, Instant.now()
        ));
        AcademicAssistantUseCase assistant = new AcademicAssistantUseCase(
                dashboardUseCase, repos.audit, req -> Optional.empty(), () -> false
        );

        AiAnswer lecSched = assistant.ask(lecturer, "Apa jadwal mengajar hari ini?");
        AiAnswer lecTask = assistant.ask(lecturer, "Bagaimana status tugas?");
        AiAnswer lecSummary = assistant.ask(lecturer, "Ringkasan kelas saya?");
        AiAnswer admSummary = assistant.ask(admin, "Ringkasan sistem?");

        assertThat(lecSched.answer()).contains("jadwal");
        assertThat(lecTask.answer()).contains("Draf AI");
        assertThat(lecSummary.answer()).contains("mata kuliah");
        assertThat(admSummary.answer()).contains("mahasiswa");
    }

    private static final class InMemoryAiConfigStore implements AiConfigStore {
        private final AtomicReference<StoredAiConfig> storedConfig = new AtomicReference<>();

        @Override
        public Optional<StoredAiConfig> load() {
            return Optional.ofNullable(storedConfig.get());
        }

        @Override
        public void save(StoredAiConfig config) {
            storedConfig.set(config);
        }

        @Override
        public void clear() {
            storedConfig.set(null);
        }
    }
}
