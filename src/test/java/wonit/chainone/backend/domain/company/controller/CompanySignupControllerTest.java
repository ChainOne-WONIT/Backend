package wonit.chainone.backend.domain.company.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import wonit.chainone.backend.domain.company.dto.request.CompanySignupRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanySignupResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupAvailabilityResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupTermResponse;
import wonit.chainone.backend.domain.company.dto.response.IndustryOptionResponse;
import java.util.List;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.service.CompanySignupService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CompanySignupController.class)
@ContextConfiguration(classes = CompanySignupControllerTest.TestApplication.class)
@Import({CompanySignupController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanySignupControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean CompanySignupService signupService;

    @Test
    void anonymousSignupReturnsCreated() throws Exception {
        when(signupService.signup(any(CompanySignupRequest.class)))
                .thenReturn(new CompanySignupResponse(5L, "company1", "테스트 기업", "1234567890",
                        java.time.LocalDateTime.of(2026, 11, 30, 12, 0), CompanyStatus.PENDING));

        mockMvc.perform(post("/api/v1/companies/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessNumber":"1234567890","loginId":"company1","password":"Abcd123!",
                                 "passwordConfirm":"Abcd123!","companyName":"테스트 기업","ceoName":"대표자",
                                 "industry":"AUTO_PARTS","postalCode":"12345","address":"서울특별시",
                                 "addressDetail":"101호","contactName":"담당자","contactPhone":"01012345678",
                                 "contactEmail":"contact@example.com",
                                 "notificationPreferences":{"orderProgressEmail":true,"orderProgressSms":true,
                                  "supplyChainRiskEmail":true,"supplyChainRiskSms":false},
                                 "consents":[{"termId":1,"agreed":true}],
                                 "payoutAccount":{"bankCode":"020","accountCode":"1005-301-999999"}}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.result.companyId").value(5))
                .andExpect(jsonPath("$.result.loginId").value("company1"))
                .andExpect(jsonPath("$.result.appliedAt").exists())
                .andExpect(jsonPath("$.result.status").value("PENDING"));
        verify(signupService).signup(any(CompanySignupRequest.class));
    }

    @Test
    void missingRequiredFieldsReturnBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessNumber":"","loginId":"company1","password":"secret",
                                 "companyName":"테스트 기업","consents":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void unsupportedIndustryReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessNumber":"1234567890","loginId":"company1","password":"secret",
                                 "passwordConfirm":"secret","companyName":"테스트 기업","ceoName":"대표자",
                                 "industry":"제조업","postalCode":"12345","address":"서울특별시",
                                 "addressDetail":"101호","contactName":"담당자","contactPhone":"01012345678",
                                 "contactEmail":"contact@example.com","consents":[{"termId":1,"agreed":true}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void anonymousSignupLookupsAreAvailable() throws Exception {
        when(signupService.loginIdAvailability("company1"))
                .thenReturn(new SignupAvailabilityResponse(false));
        when(signupService.businessNumberAvailability("123-45-67890"))
                .thenReturn(new SignupAvailabilityResponse(true));
        when(signupService.activeTerms()).thenReturn(List.of(
                new SignupTermResponse(1L, "SERVICE", "서비스 이용약관", "1", "/terms/1", true)));
        when(signupService.industries()).thenReturn(List.of(
                new IndustryOptionResponse("AUTO_PARTS", "자동차 부품 제조")));

        mockMvc.perform(get("/api/v1/companies/signup/login-id-availability")
                        .param("loginId", "company1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.available").value(false));
        mockMvc.perform(get("/api/v1/companies/signup/business-number-availability")
                        .param("businessNumber", "123-45-67890"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.available").value(true));
        mockMvc.perform(get("/api/v1/companies/signup/terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].required").value(true));
        mockMvc.perform(get("/api/v1/companies/signup/industries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].code").value("AUTO_PARTS"));
    }

    @Test
    void invalidLoginIdLookupReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/companies/signup/login-id-availability")
                        .param("loginId", "A"))
                .andExpect(status().isBadRequest());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
