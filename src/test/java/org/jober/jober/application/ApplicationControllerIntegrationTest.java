package org.jober.jober.application;

import org.jober.jober.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.jober.jober.common.enums.ApplicationStatus;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApplicationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Test
    void studentCanListOwnApplicationsWithPagination() throws Exception {
        mockMvc.perform(get("/api/applications/me")
                        .header("X-User-Id", "2")
                        .header("X-User-Role", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void studentCanCreateSavedApplicationAndDuplicateReturnsConflict() throws Exception {
        String body = """
                {
                  "jobOfferId": 3,
                  "notes": "Integration test note"
                }
                """;

        mockMvc.perform(post("/api/applications")
                        .header("X-User-Id", "2")
                        .header("X-User-Role", "STUDENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SAVED"));

        mockMvc.perform(post("/api/applications")
                        .header("X-User-Id", "2")
                        .header("X-User-Role", "STUDENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    void getStaleApplications_adminSeesAll_companySeesOwn_studentForbidden() throws Exception {
        Application targetApp = applicationRepository.findAll().stream()
                .filter(a -> a.getId() != null && a.getId() == 8L)
                .findFirst()
                .orElseGet(() -> applicationRepository.findAll().stream().findFirst().orElseThrow());

        Long appId = targetApp.getId();
        Long ownerCompanyId = targetApp.getJobOffer().getCompany().getId();

        targetApp.setStatus(ApplicationStatus.APPLIED);
        targetApp.setUpdatedAt(LocalDateTime.now().minusDays(20));
        applicationRepository.saveAndFlush(targetApp);

        // ADMIN вижда stale кандидатурите
        mockMvc.perform(get("/api/applications/stale")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[*].id").value(hasItem(appId.intValue())));

        // Собственикът на обявата вижда своята stale кандидатура
        mockMvc.perform(get("/api/applications/stale")
                        .header("X-User-Id", String.valueOf(ownerCompanyId))
                        .header("X-User-Role", "COMPANY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[*].id").value(hasItem(appId.intValue())));

        // Друга компания (id = 999) не вижда stale кандидатурите на ownerCompanyId
        mockMvc.perform(get("/api/applications/stale")
                        .header("X-User-Id", "999")
                        .header("X-User-Role", "COMPANY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(not(hasItem(appId.intValue()))));

        // STUDENT получава 403 Forbidden
        mockMvc.perform(get("/api/applications/stale")
                        .header("X-User-Id", "2")
                        .header("X-User-Role", "STUDENT"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMyApplicationsByCompany_studentGetsCounts_nonStudentForbidden() throws Exception {
        mockMvc.perform(get("/api/applications/me/by-company")
                        .header("X-User-Id", "2")
                        .header("X-User-Role", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].company").exists())
                .andExpect(jsonPath("$[0].total").exists());

        mockMvc.perform(get("/api/applications/me/by-company")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "COMPANY"))
                .andExpect(status().isForbidden());
    }
}