package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TemplateHygieneTest {
    private static final Pattern INLINE_SCRIPT = Pattern.compile("<script(?![^>]*\\bsrc=)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern H1_PATTERN = Pattern.compile("<h1\\b", Pattern.CASE_INSENSITIVE);

    @Autowired
    private MockMvc mockMvc;

    private MockHttpSession demoSession(String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/login/demo").with(csrf()).param("role", role))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    void rawTemplatesContainNoThUtextOrEmDashesOrExternalFonts() throws Exception {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String content = Files.readString(file);
                if (content.contains("th:utext")) {
                    violations.add(file + " contains th:utext");
                }
                if (content.contains("\u2014")) {
                    violations.add(file + " contains em-dash U+2014");
                }
                if (content.contains("fonts.googleapis.com")) {
                    violations.add(file + " references external Google Fonts");
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void allRenderedPagesSatisfyAccessibilityCspAndHygieneRules() throws Exception {
        MockHttpSession admin = demoSession("ADMIN");
        MockHttpSession dosen = demoSession("DOSEN");
        MockHttpSession mhs = demoSession("MAHASISWA");

        assertPageClean("/login", null);
        assertPageClean("/register", null);

        for (String path : List.of("/", "/profile", "/users", "/audit", "/pengaturan-ai",
                "/mahasiswa", "/dosen", "/matkul", "/jadwal", "/nilai", "/transkrip", "/kelas")) {
            assertPageClean(path, admin);
        }
        for (String path : List.of("/", "/profile", "/jadwal", "/nilai", "/kelas")) {
            assertPageClean(path, dosen);
        }
        for (String path : List.of("/", "/profile", "/jadwal", "/krs", "/transkrip", "/kelas", "/saran-belajar")) {
            assertPageClean(path, mhs);
        }
    }

    private void assertPageClean(String path, MockHttpSession session) throws Exception {
        var req = get(path);
        if (session != null) {
            req = req.session(session);
        }
        String html = mockMvc.perform(req)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(html).as("lang on %s", path).contains("<html lang=\"id\"");
        assertThat(html).as("meta description on %s", path).contains("<meta name=\"description\"");
        assertThat(html).as("title on %s", path).contains("<title>");
        assertThat(countMatches(H1_PATTERN, html)).as("single <h1> on %s", path).isEqualTo(1);
        assertThat(html).as("no inline style on %s", path).doesNotContain("style=\"");
        assertThat(INLINE_SCRIPT.matcher(html).find()).as("no inline <script> on %s", path).isFalse();
        assertThat(html).as("no em-dash on %s", path).doesNotContain("\u2014");
        assertThat(html).as("no external fonts on %s", path).doesNotContain("fonts.googleapis.com");
        assertThat(html).as("no leaked demo password on %s", path).doesNotContain("@1234");
    }

    private static int countMatches(Pattern p, String text) {
        Matcher m = p.matcher(text);
        int c = 0;
        while (m.find()) {
            c++;
        }
        return c;
    }
}
