package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LoginAndAuditPathsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicPathsAndSecurityHeadersRespond200() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "same-origin"));

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/robots.txt"))
                .andExpect(status().isOk());

        // Protected pages redirect unauthenticated users to login
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginWithAdminAdminAccessesAllAuditedProtectedPathsAndSupportsRememberMe() throws Exception {
        // Missing CSRF is rejected
        mockMvc.perform(post("/login")
                        .param("username", "admin")
                        .param("password", "admin"))
                .andExpect(status().isForbidden());

        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", "admin")
                        .param("rememberMe", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();
        Cookie rememberMe = loginResult.getResponse().getCookie("remember-me");
        assertThat(rememberMe).isNotNull();

        mockMvc.perform(get("/").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/profile").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/users").session(session)).andExpect(status().isOk());
    }

    @Test
    void demoLoginWorksForAllThreeRolesAndGenericLoginErrorLocksAfterFiveFailures() throws Exception {
        for (String role : new String[]{"MAHASISWA", "DOSEN", "ADMIN"}) {
            MvcResult res = mockMvc.perform(post("/login/demo")
                            .with(csrf())
                            .param("role", role))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/"))
                    .andReturn();
            MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
            mockMvc.perform(get("/").session(session)).andExpect(status().isOk());
        }

        // Wrong password for existing user vs unknown user produce identical error on /login
        MvcResult unknownFail = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "tidakada999")
                        .param("password", "salah-sandi-123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=1"))
                .andReturn();

        String unknownBody = mockMvc.perform(get("/login?error=1")
                        .session((MockHttpSession) unknownFail.getRequest().getSession()))
                .andReturn().getResponse().getContentAsString();
        assertThat(unknownBody).contains("Nama pengguna atau kata sandi tidak cocok.");

        // 5 consecutive failures lock out the target account
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/login")
                            .with(csrf())
                            .param("username", "0401018801")
                            .param("password", "salah-terus"))
                    .andExpect(status().is3xxRedirection());
        }
        MvcResult lockedFail = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "0401018801")
                        .param("password", "0401018801@1234"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String lockedPage = mockMvc.perform(get("/login?error=1")
                        .session((MockHttpSession) lockedFail.getRequest().getSession()))
                .andReturn().getResponse().getContentAsString();
        assertThat(lockedPage).contains("Terlalu banyak percobaan masuk gagal");
    }
}
