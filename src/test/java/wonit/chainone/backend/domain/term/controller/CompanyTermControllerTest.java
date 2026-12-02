package wonit.chainone.backend.domain.term.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.term.dto.response.TermConsentResponse;
import wonit.chainone.backend.domain.term.exception.TermErrorCode;
import wonit.chainone.backend.domain.term.service.CompanyTermService;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CompanyTermController.class)
@ContextConfiguration(classes = CompanyTermControllerTest.TestApplication.class)
@Import({CompanyTermController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanyTermControllerTest {
    private static final String URL = "/api/v1/companies/terms/5";
    @Autowired MockMvc mockMvc;
    @MockitoBean CompanyTermService service;

    @Test
    void companyChangesConsent() throws Exception {
        when(service.changeConsent(1L, 5L, false))
                .thenReturn(new TermConsentResponse(5L, false, LocalDateTime.of(2026, 11, 30, 11, 10)));

        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":false}")
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.termId").value(5))
                .andExpect(jsonPath("$.result.agreed").value(false))
                .andExpect(jsonPath("$.result.updatedAt").value("2026-11-30T11:10:00"));
    }

    @Test
    void missingAgreedIsBadRequest() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(service);
    }

    @Test
    void requiredTermIsBadRequest() throws Exception {
        when(service.changeConsent(1L, 5L, false))
                .thenThrow(new GeneralException(TermErrorCode.REQUIRED_TERM_NOT_CHANGEABLE));

        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":false}")
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void unknownTermIsNotFound() throws Exception {
        when(service.changeConsent(1L, 5L, true)).thenThrow(new GeneralException(TermErrorCode.TERM_NOT_FOUND));

        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":true}")
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void employeeTokenIsRejected() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":true}")
                        .with(jwt().jwt(t -> t.subject("EMPLOYEE:3").claim("accountType", "EMPLOYEE"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":true}"))
                .andExpect(status().isUnauthorized());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
