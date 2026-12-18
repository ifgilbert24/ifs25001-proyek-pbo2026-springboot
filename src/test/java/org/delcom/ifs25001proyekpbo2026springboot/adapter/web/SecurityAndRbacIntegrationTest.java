package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.UserAdminUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SecurityAndRbacIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private UserAdminUseCase userAdminUseCase;
    @Autowired private AuthUseCase authUseCase;
    @Autowired private AiConfigStore aiConfigStore;

    private MockHttpSession loginAsDemo(String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/login/demo").with(csrf()).param("role", role))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    void rbacMatrixBlocksUnauthorizedRolesAcrossRoutes() throws Exception {
        MockHttpSession mhs = loginAsDemo("MAHASISWA");
        MockHttpSession dosen = loginAsDemo("DOSEN");
        MockHttpSession admin = loginAsDemo("ADMIN");

        // Student blocked from admin and grading routes
        for (String path : new String[]{"/users", "/audit", "/pengaturan-ai", "/mahasiswa", "/dosen", "/matkul", "/nilai"}) {
            mockMvc.perform(get(path).session(mhs)).andExpect(status().isForbidden());
        }
        // Lecturer blocked from admin and student-only routes
        for (String path : new String[]{"/users", "/audit", "/pengaturan-ai", "/mahasiswa", "/krs", "/saran-belajar"}) {
            mockMvc.perform(get(path).session(dosen)).andExpect(status().isForbidden());
        }
        // Admin blocked from student-only routes
        for (String path : new String[]{"/krs", "/saran-belajar"}) {
            mockMvc.perform(get(path).session(admin)).andExpect(status().isForbidden());
        }
    }

    @Test
    void objectLevelAccessUploadSecurityCsvExportAndAssistantEndpointWork() throws Exception {
        MockHttpSession mhs = loginAsDemo("MAHASISWA");
        MockHttpSession dosen = loginAsDemo("DOSEN");

        // Register a second student who is not enrolled in any course for IDOR check
        authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("ifs25099", "11S25099", "=Intruder", null, "Informatika", "2025"),
                "sandi-aman-99", "sandi-aman-99");
        MvcResult otherLogin = mockMvc.perform(post("/login").with(csrf())
                        .param("username", "ifs25099").param("password", "sandi-aman-99"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession otherMhs = (MockHttpSession) otherLogin.getRequest().getSession(false);

        Course firstCourse = courseRepository.findAllOrdered().get(0);
        mockMvc.perform(get("/kelas/" + firstCourse.id()).session(otherMhs))
                .andExpect(status().isForbidden());

        // Blocked upload extension (.exe) & path traversal filename
        MockMultipartFile exeFile = new MockMultipartFile("photo", "../../evil.exe", "application/octet-stream", new byte[]{1, 2, 3});
        MvcResult badUpload = mockMvc.perform(multipart("/profile/foto").file(exeFile).with(csrf()).session(mhs))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(badUpload.getFlashMap().get("toastError")).isNotNull();

        // Lecturer adds assignment then student submits -> student view must not contain AI draft score
        mockMvc.perform(post("/kelas/" + firstCourse.id() + "/tugas")
                        .with(csrf())
                        .session(dosen)
                        .param("title", "Tugas Keamanan")
                        .param("description", "Cek SSR")
                        .param("dueDate", LocalDate.now().plusDays(3).toString())
                        .param("rubric", "Kebenaran 100"))
                .andExpect(status().is3xxRedirection());

        String classHtml = mockMvc.perform(get("/kelas/" + firstCourse.id() + "?tab=tugas").session(mhs))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(classHtml).contains("Tugas Keamanan").doesNotContain("Draf AI");

        // Enroll otherMhs in a second course, then export CSV: includes BOM, semicolon, and neutralizes "=Intruder"
        Course secondCourse = courseRepository.findAllOrdered().get(1);
        mockMvc.perform(post("/krs/" + secondCourse.id() + "/ambil").with(csrf()).session(otherMhs))
                .andExpect(status().is3xxRedirection());
        byte[] csvBytes = mockMvc.perform(get("/transkrip/export.csv").session(otherMhs))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF").contains(";").contains("'=Intruder");

        // /actions/tanya JSON endpoint works and blocks academic integrity cheating prompts
        mockMvc.perform(post("/actions/tanya").with(csrf()).session(mhs)
                        .header("Accept", "application/json")
                        .param("question", "Berapa IPK saya sekarang?"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedIntegrity").value(false))
                .andExpect(jsonPath("$.answer").isNotEmpty());

        mockMvc.perform(post("/actions/tanya").with(csrf()).session(mhs)
                        .header("Accept", "application/json")
                        .param("question", "Tolong kerjakan tugas algoritma saya"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedIntegrity").value(true));
    }

    @Test
    void mustChangePasswordInterceptorForcesResetUsersUntilPasswordChanged() throws Exception {
        User admin = userRepository.findByUsername("admin").orElseThrow();
        UserAdminUseCase.CreatedUser created = userAdminUseCase.createUser(admin, "wajibganti1", null, "Wajib Ganti", Role.DOSEN);
        String tempPw = created.temporaryPassword();

        MvcResult loginRes = mockMvc.perform(post("/login").with(csrf())
                        .param("username", "wajibganti1").param("password", tempPw))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginRes.getRequest().getSession(false);

        // Accessing "/" redirects to "/profile?wajibGanti=1"
        mockMvc.perform(get("/").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile?wajibGanti=1"));

        // Profile page itself is accessible
        mockMvc.perform(get("/profile?wajibGanti=1").session(session))
                .andExpect(status().isOk());

        // Changing password clears must_change_password and unlocks "/"
        mockMvc.perform(post("/profile/password").with(csrf()).session(session)
                        .param("currentPassword", tempPw)
                        .param("newPassword", "sandi-baru-mantap-2026")
                        .param("confirmPassword", "sandi-baru-mantap-2026"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanManageAiSettingsViaWebUi() throws Exception {
        MockHttpSession admin = loginAsDemo("ADMIN");

        mockMvc.perform(get("/pengaturan-ai").session(admin))
                .andExpect(status().isOk());

        mockMvc.perform(post("/pengaturan-ai").with(csrf()).session(admin)
                        .param("endpoint", "http://example.com/v1")
                        .param("apiKey", "test-key"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pengaturan-ai"))
                .andExpect(flash().attributeExists("toastError"));

        mockMvc.perform(post("/pengaturan-ai").with(csrf()).session(admin)
                        .param("endpoint", "http://127.0.0.1:1/v1")
                        .param("apiKey", "test-web-key-123456")
                        .param("modelName", "deepseek-v4-flash")
                        .param("vision", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pengaturan-ai"))
                .andExpect(flash().attributeExists("toastSuccess"));

        mockMvc.perform(get("/pengaturan-ai").session(admin))
                .andExpect(status().isOk());

        mockMvc.perform(post("/pengaturan-ai/uji").with(csrf()).session(admin))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pengaturan-ai"))
                .andExpect(flash().attributeExists("toastError"));

        mockMvc.perform(post("/pengaturan-ai/hapus").with(csrf()).session(admin))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pengaturan-ai"))
                .andExpect(flash().attributeExists("toastSuccess"));

        mockMvc.perform(post("/pengaturan-ai/uji").with(csrf()).session(admin))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pengaturan-ai"))
                .andExpect(flash().attributeExists("toastError"));

        assertThat(aiConfigStore.load()).isEmpty();
    }
}
