package wonit.chainone.backend.domain.company.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.dto.response.CompanyMeResponse;
import wonit.chainone.backend.domain.company.service.CompanyMeService;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CompanyMeController.class)
@ContextConfiguration(classes = CompanyMeControllerTest.TestApplication.class)
@Import({CompanyMeController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanyMeControllerTest {
    private static final String URL = "/api/v1/companies/me";
    @Autowired MockMvc mockMvc;
    @MockitoBean CompanyMeService service;

    @Test
    void companyReadsOwnInfo() throws Exception {
        LocalDateTime at = LocalDateTime.of(2026, 3, 2, 9, 0);
        when(service.getMe(1L)).thenReturn(new CompanyMeResponse(1L, "한성모터스(주)", "1018110001", "이한성",
                "자동차 부품 조립", "경기도 화성시", "buy@hansung.example",
                List.of(new CompanyMeResponse.TermItem(4L, "금융거래정보 제공 (경보 목적)", false, true, at)),
                "hansung", null, null));

        mockMvc.perform(get(URL)
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.companyId").value(1))
                .andExpect(jsonPath("$.result.businessNo").value("1018110001"))
                .andExpect(jsonPath("$.result.terms[0].termId").value(4))
                .andExpect(jsonPath("$.result.terms[0].required").value(false))
                .andExpect(jsonPath("$.result.terms[0].updatedAt").value("2026-03-02T09:00:00"))
                .andExpect(jsonPath("$.result.loginId").value("hansung"));
    }

    @Test
    void unknownCompanyIsNotFound() throws Exception {
        when(service.getMe(1L)).thenThrow(new GeneralException(GeneralErrorCode.USER_NOT_FOUND));

        mockMvc.perform(get(URL)
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_4041"));
    }

    @Test
    void employeeTokenIsRejected() throws Exception {
        mockMvc.perform(get(URL)
                        .with(jwt().jwt(t -> t.subject("EMPLOYEE:3").claim("accountType", "EMPLOYEE"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
