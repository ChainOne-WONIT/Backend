package wonit.chainone.backend.domain.company.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import wonit.chainone.backend.domain.company.service.CompanyPasswordService;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CompanyPasswordController.class)
@ContextConfiguration(classes = CompanyPasswordControllerTest.TestApplication.class)
@Import({CompanyPasswordController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanyPasswordControllerTest {
    private static final String URL = "/api/v1/companies/password";
    private static final String BODY = "{\"currentPassword\":\"oldPassword1!\",\"newPassword\":\"newPassword1!\"}";
    @Autowired MockMvc mockMvc;
    @MockitoBean CompanyPasswordService service;

    @Test
    void companyChangesPassword() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.result").doesNotExist());
        verify(service).changePassword(1L, "oldPassword1!", "newPassword1!");
    }

    @Test
    void missingFieldsAreBadRequest() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content("{\"currentPassword\":\"a\"}")
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(service);
    }

    @Test
    void newPasswordBreakingSignupRuleIsBadRequest() throws Exception {
        // 너무 짧음, 너무 김, 숫자 없음, 특수문자 없음, 영문 없음, 허용되지 않는 문자(공백)
        for (String weak : new String[]{"Ab1!", "Abcdefg1!Abcdefg1!Abc", "Password!!", "Password12", "12345678!!", "Pass word1!"}) {
            mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"oldPassword1!\",\"newPassword\":\"" + weak + "\"}")
                            .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON4000"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void wrongCurrentPasswordIsBadRequest() throws Exception {
        doThrow(new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "현재 비밀번호가 일치하지 않습니다."))
                .when(service).changePassword(1L, "oldPassword1!", "newPassword1!");

        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .with(jwt().jwt(t -> t.subject("COMPANY:1").claim("accountType", "COMPANY"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void employeeTokenIsRejected() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .with(jwt().jwt(t -> t.subject("EMPLOYEE:3").claim("accountType", "EMPLOYEE"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
