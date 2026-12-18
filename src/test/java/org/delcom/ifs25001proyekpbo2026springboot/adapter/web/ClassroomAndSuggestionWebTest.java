package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ClassroomAndSuggestionWebTest {
    private static final String TOAST_SUCCESS = "toastSuccess";
    private static final String TOAST_ERROR = "toastError";
    private static final String ROLE_MHS = "MAHASISWA";
    private static final String ROLE_DOSEN = "DOSEN";

    @Autowired private MockMvc mockMvc;
    @Autowired private CourseRepository courseRepository;
    @Autowired private AssignmentRepository assignmentRepository;
    @Autowired private SubmissionRepository submissionRepository;

    private MockHttpSession loginDemo(String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/login/demo").with(csrf()).param("role", role))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    void classroomMaterialsAndAssignmentsWebFlow() throws Exception {
        MockHttpSession dosen = loginDemo(ROLE_DOSEN);
        MockHttpSession mhs = loginDemo(ROLE_MHS);
        Course course = courseRepository.findAllOrdered().get(0);

        mockMvc.perform(get("/kelas").session(dosen)).andExpect(status().isOk());
        mockMvc.perform(get("/kelas/" + course.id()).param("tab", "peserta").session(dosen))
                .andExpect(status().isOk());
        mockMvc.perform(get("/kelas/" + course.id()).param("tab", "peserta").session(mhs))
                .andExpect(status().isOk());

        MockMultipartFile matFile = new MockMultipartFile(
                "file", "modul.txt", "text/plain", "Isi modul kuliah".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/kelas/" + course.id() + "/materi").file(matFile).with(csrf()).session(dosen)
                        .param("title", "Modul Web 1")
                        .param("content", "Ringkasan materi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_SUCCESS));

        mockMvc.perform(multipart("/kelas/" + course.id() + "/tugas").with(csrf()).session(dosen)
                        .param("title", "Tugas Bad Date")
                        .param("dueDate", "bukan-tanggal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_ERROR));

        mockMvc.perform(multipart("/kelas/" + course.id() + "/tugas").with(csrf()).session(dosen)
                        .param("title", "Tugas Web 1")
                        .param("description", "Kerjakan soal")
                        .param("dueDate", LocalDate.now().plusDays(7).toString())
                        .param("rubric", "Ketepatan 100"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_SUCCESS));

        assertThat(assignmentRepository.findByCourseOrderByDue(course.id()))
                .anyMatch(a -> "Tugas Web 1".equals(a.title()));
    }

    @Test
    void submissionLifecycleWebFlow() throws Exception {
        MockHttpSession dosen = loginDemo(ROLE_DOSEN);
        MockHttpSession mhs = loginDemo(ROLE_MHS);
        Course course = courseRepository.findAllOrdered().get(0);

        mockMvc.perform(multipart("/kelas/" + course.id() + "/tugas").with(csrf()).session(dosen)
                        .param("title", "Tugas Kumpul Web")
                        .param("dueDate", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().is3xxRedirection());
        List<Assignment> assignments = assignmentRepository.findByCourseOrderByDue(course.id());
        Assignment target = assignments.stream()
                .filter(a -> "Tugas Kumpul Web".equals(a.title()))
                .findFirst().orElseThrow();

        MockMultipartFile subFile = new MockMultipartFile(
                "file", "jawaban.txt", "text/plain", "Jawaban mahasiswa".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/kelas/" + course.id() + "/tugas/" + target.id() + "/kumpul")
                        .file(subFile).with(csrf()).session(mhs))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_SUCCESS));

        String base = "/kelas/" + course.id() + "/tugas/" + target.id();
        mockMvc.perform(get(base + "/pengumpulan").session(dosen)).andExpect(status().isOk());

        Submission sub = submissionRepository.findByAssignment(target.id()).get(0);
        mockMvc.perform(get(base + "/pengumpulan/" + sub.id()).session(dosen)).andExpect(status().isOk());

        mockMvc.perform(post(base + "/pengumpulan/" + sub.id() + "/nilai-ai").with(csrf()).session(dosen))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_ERROR));
        mockMvc.perform(post(base + "/nilai-ai-semua").with(csrf()).session(dosen))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_ERROR));
        mockMvc.perform(post(base + "/pengumpulan/" + sub.id() + "/setujui").with(csrf()).session(dosen)
                        .param("score", "bukan-angka"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_ERROR));
        mockMvc.perform(post(base + "/pengumpulan/" + sub.id() + "/setujui").with(csrf()).session(dosen)
                        .param("score", "87,5")
                        .param("feedback", "Sudah bagus"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_SUCCESS));

        assertThat(submissionRepository.findById(sub.id())).get()
                .extracting(Submission::finalScore).isEqualTo(87.5);
    }

    @Test
    void studySuggestionAndRegisterWebFlow() throws Exception {
        mockMvc.perform(get("/register").param("tab", "dosen")).andExpect(status().isOk());
        mockMvc.perform(post("/register").with(csrf())
                        .param("accountType", ROLE_MHS)
                        .param("studyProgram", "INFORMATIKA")
                        .param("username", "baduser")
                        .param("nim", "11S25999")
                        .param("displayName", "Salah Awalan")
                        .param("entryYear", "2025")
                        .param("password", "sandi-aman-123")
                        .param("confirmPassword", "sandi-aman-123"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/register").with(csrf())
                        .param("accountType", ROLE_DOSEN)
                        .param("nidn", "0409998811")
                        .param("displayName", "Dosen Web Test")
                        .param("expertise", "Jaringan")
                        .param("password", "sandi-aman-123")
                        .param("confirmPassword", "sandi-aman-123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=1"));

        MockHttpSession mhs = loginDemo(ROLE_MHS);
        Course course = courseRepository.findAllOrdered().get(0);
        mockMvc.perform(get("/saran-belajar").session(mhs)).andExpect(status().isOk());
        mockMvc.perform(get("/saran-belajar/status").param("token", "none").session(mhs))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-job-done=\"true\"")));
        mockMvc.perform(post("/saran-belajar/minta").with(csrf()).session(mhs)
                        .param("courseId", String.valueOf(course.id())))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(TOAST_ERROR));
        MvcResult saveEmpty = mockMvc.perform(post("/saran-belajar/simpan").with(csrf()).session(mhs)
                        .param("courseId", String.valueOf(course.id())))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(saveEmpty.getFlashMap().get(TOAST_ERROR)).isNotNull();
    }
}
