package wonit.chainone.backend.domain.term.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import wonit.chainone.backend.domain.term.dto.response.TermListResponse;
import wonit.chainone.backend.domain.term.dto.response.TermResponse;
import wonit.chainone.backend.domain.term.service.TermService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = TermController.class)
@ContextConfiguration(classes = TermControllerTest.TestApplication.class)
@Import({TermController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class TermControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean TermService termService;

    private TermListResponse sample() {
        return new TermListResponse(List.of(new TermResponse(1L, "SERVICE", "1.0", "서비스 이용약관",
                "https://chainone.example/terms/service-1.0")));
    }

    @Test
    void anyoneCanListTermsWithoutLogin() throws Exception {
        when(termService.getTerms(null)).thenReturn(sample());

        mockMvc.perform(get("/api/v1/terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("약관 목록 조회에 성공했습니다."))
                .andExpect(jsonPath("$.result.terms[0].id").value(1))
                .andExpect(jsonPath("$.result.terms[0].termType").value("SERVICE"))
                .andExpect(jsonPath("$.result.terms[0].version").value("1.0"))
                .andExpect(jsonPath("$.result.terms[0].termTitle").value("서비스 이용약관"))
                .andExpect(jsonPath("$.result.terms[0].termUrl").value("https://chainone.example/terms/service-1.0"));
    }

    @Test
    void filtersByTermType() throws Exception {
        when(termService.getTerms("SERVICE")).thenReturn(sample());

        mockMvc.perform(get("/api/v1/terms").param("termType", "SERVICE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.terms[0].termType").value("SERVICE"));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
