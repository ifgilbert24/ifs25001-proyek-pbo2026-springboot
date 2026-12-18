package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import com.sun.net.httpserver.HttpServer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AiEnabledWebFlowTest {
    private static final String GRADE_JSON =
            "{\"skor\":82,\"keyakinan\":\"tinggi\",\"kriteria\":[{\"nama\":\"A\",\"skor\":82,\"maks\":100,\"catatan\":\"ok\"}],"
                    + "\"umpan_balik\":\"Bagus\"}";
    private static final String SUGGESTION_JSON =
            "[{\"judul\":\"Materi Dasar\",\"jenis\":\"MATERI\",\"topik\":\"Dasar\",\"kataKunci\":\"dasar\",\"alasan\":\"Cocok\"},"
                    + "{\"judul\":\"Latihan Dasar\",\"jenis\":\"LATIHAN\",\"topik\":\"Dasar\",\"kataKunci\":\"latihan\",\"alasan\":\"Uji\","
                    + "\"soal\":[\"Soal 1\"],\"kunci\":[\"Kunci 1\"]}]";

    @Autowired private MockMvc mockMvc;
    @Autowired private SatiProperties properties;
    @Autowired private CourseRepository courseRepository;
    @Autowired private AssignmentRepository assignmentRepository;
    @Autowired private SubmissionRepository submissionRepository;
    @Autowired private StudySuggestionRepository suggestionRepository;
    @Autowired private UserRepository userRepository;

    private MockHttpSession loginDemo(String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/login/demo").with(csrf()).param("role", role))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private static void awaitTrue(BooleanSupplier condition) {
        long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!condition.getAsBoolean() && System.nanoTime() < deadlineNanos) {
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private HttpServer startFakeAi(AtomicBoolean failGrading) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean grading = request.contains("objek JSON");
            String content = grading
                    ? (failGrading.get() ? "bukan json sama sekali" : GRADE_JSON)
                    : SUGGESTION_JSON;
            byte[] body = ("{\"choices\":[{\"message\":{\"content\":" + mapper.writeValueAsString(content) + "}}]}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return server;
    }

    @Test
    void studySuggestionAsyncPreviewSaveAndDeleteFlow() throws Exception {
        HttpServer server = startFakeAi(new AtomicBoolean(false));
        try {
            properties.applyDbAiConfig("http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "token-uji-1234", "m", false);
            MockHttpSession mhs = loginDemo("MAHASISWA");
            Long studentId = userRepository.findByUsername("ifs25001").orElseThrow().id();
            Course course = courseRepository.findAllOrdered().get(0);
            String courseId = String.valueOf(course.id());

            mockMvc.perform(get("/saran-belajar").param("courseId", courseId).session(mhs))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/saran-belajar/minta").with(csrf()).session(mhs)
                            .param("courseId", courseId).param("mode", "LATIHAN"))
                    .andExpect(status().is3xxRedirection());
            MvcResult pending = mockMvc.perform(get("/saran-belajar").param("courseId", courseId).session(mhs))
                    .andExpect(status().isOk()).andReturn();
            Object token = pending.getModelAndView().getModel().get("pendingJobToken");
            if (token != null) {
                mockMvc.perform(get("/saran-belajar/status").param("token", token.toString()).session(mhs))
                        .andExpect(status().isOk());
            }

            Object[] preview = new Object[1];
            awaitTrue(() -> {
                try {
                    MvcResult r = mockMvc.perform(get("/saran-belajar").param("courseId", courseId).session(mhs)).andReturn();
                    preview[0] = r.getModelAndView().getModel().get("previewList");
                    return preview[0] != null;
                } catch (Exception ex) {
                    return false;
                }
            });

            mockMvc.perform(post("/saran-belajar/simpan").with(csrf()).session(mhs)
                            .param("courseId", courseId).param("chosenIndex", "0", "99"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attributeExists("toastSuccess"));
            mockMvc.perform(post("/saran-belajar/simpan").with(csrf()).session(mhs)
                            .param("courseId", courseId).param("chosenIndex", "0"))
                    .andExpect(status().is3xxRedirection());

            List<StudySuggestion> saved = suggestionRepository.findByStudentAndCourse(studentId, course.id());
            assertThat(saved).isNotEmpty();
            mockMvc.perform(post("/saran-belajar/" + saved.get(0).id() + "/hapus").with(csrf()).session(mhs)
                            .param("courseId", courseId))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attributeExists("toastSuccess"));
            mockMvc.perform(post("/saran-belajar/987654/hapus").with(csrf()).session(mhs))
                    .andExpect(status().isNotFound());
        } finally {
            properties.applyDbAiConfig("", "", "", false);
            server.stop(0);
        }
    }

    @Test
    void aiGradingSuccessFailureAndDashboardsFlow() throws Exception {
        AtomicBoolean failGrading = new AtomicBoolean(false);
        HttpServer server = startFakeAi(failGrading);
        try {
            properties.applyDbAiConfig("http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "token-uji-1234", "m", false);
            MockHttpSession dosen = loginDemo("DOSEN");
            MockHttpSession mhs = loginDemo("MAHASISWA");
            MockHttpSession admin = loginDemo("ADMIN");
            Course course = courseRepository.findAllOrdered().get(0);
            String classPath = "/kelas/" + course.id();

            Assignment okAsg = createAssignment(dosen, classPath, course, "Tugas AI Sukses");
            submit(mhs, classPath, okAsg, "jawaban.txt");
            Submission okSub = submissionRepository.findByAssignment(okAsg.id()).get(0);
            awaitTrue(() -> submissionRepository.findById(okSub.id()).orElseThrow().status() == SubmissionStatus.DRAFT_AI);

            String okBase = classPath + "/tugas/" + okAsg.id();
            mockMvc.perform(post(okBase + "/pengumpulan/" + okSub.id() + "/nilai-ai").with(csrf()).session(dosen))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attributeExists("toastSuccess"));
            awaitTrue(() -> submissionRepository.findById(okSub.id()).orElseThrow().status() == SubmissionStatus.DRAFT_AI);

            failGrading.set(true);
            Assignment badAsg = createAssignment(dosen, classPath, course, "Tugas AI Gagal");
            submit(mhs, classPath, badAsg, "jawaban2.txt");
            Submission badSub = submissionRepository.findByAssignment(badAsg.id()).get(0);
            awaitTrue(() -> submissionRepository.findById(badSub.id()).orElseThrow().status() == SubmissionStatus.GAGAL);

            failGrading.set(false);
            mockMvc.perform(post(classPath + "/tugas/" + badAsg.id() + "/nilai-ai-semua").with(csrf()).session(dosen))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attributeExists("toastSuccess"));
            awaitTrue(() -> submissionRepository.findById(badSub.id()).orElseThrow().status() == SubmissionStatus.DRAFT_AI);

            mockMvc.perform(post(okBase + "/pengumpulan/" + okSub.id() + "/setujui").with(csrf()).session(dosen)
                            .param("score", "90"))
                    .andExpect(status().is3xxRedirection());
            mockMvc.perform(get(classPath).param("tab", "tugas").session(mhs)).andExpect(status().isOk());
            mockMvc.perform(get(classPath + "/tugas/" + badAsg.id() + "/pengumpulan").session(dosen))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/").session(dosen)).andExpect(status().isOk());
            mockMvc.perform(get("/").session(admin)).andExpect(status().isOk());
            mockMvc.perform(get("/").session(mhs)).andExpect(status().isOk());
        } finally {
            properties.applyDbAiConfig("", "", "", false);
            server.stop(0);
        }
    }

    private Assignment createAssignment(MockHttpSession dosen, String classPath, Course course, String title) throws Exception {
        mockMvc.perform(multipart(classPath + "/tugas").with(csrf()).session(dosen)
                        .param("title", title)
                        .param("dueDate", LocalDate.now().plusDays(4).toString())
                        .param("rubric", ""))
                .andExpect(status().is3xxRedirection());
        return assignmentRepository.findByCourseOrderByDue(course.id()).stream()
                .filter(a -> title.equals(a.title())).findFirst().orElseThrow();
    }

    private void submit(MockHttpSession mhs, String classPath, Assignment asg, String fileName) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", fileName, "text/plain", "Jawaban saya".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart(classPath + "/tugas/" + asg.id() + "/kumpul").file(file).with(csrf()).session(mhs))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("toastSuccess"));
    }
}
