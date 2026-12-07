package wonit.chainone.backend.domain.company.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyDetailResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(CounterpartyController.class)
@ContextConfiguration(classes = {CounterpartyController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=local-test-only-32-byte-or-longer-secret")
class CounterpartyControllerTest {
    private static final String PATH = "/api/v1/companies/counterparties";
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockitoBean CompanyRepository companies;
    @MockitoBean OrderRepository orders;

    private String bearer(String type, long remainingSeconds) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":1").claim("accountType", type)
                .claim("role", type).issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(remainingSeconds)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @Test
    void returnsOnlyDocumentedFields() throws Exception {
        when(companies.findCounterparties(1L, CompanyStatus.APPROVED)).thenReturn(
                List.of(new CounterpartyResponse(2L, "에이스정밀(주)", "124-81-20011")));
        mvc.perform(get(PATH).header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.",
                         "result":[{"companyId":2,"companyName":"에이스정밀(주)","businessNo":"124-81-20011"}],"error":null}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void searchReturnsOnlyPublicFields() throws Exception {
        var company = new PublicCompanyResponse(2L, "에이스정밀", "박에이스", "가공", "124-81-20011",
                java.time.LocalDate.parse("2012-04-02"), "안산시", "031-400-1200", null, null);
        when(companies.searchCompanies(1L, CompanyStatus.APPROVED, "정밀")).thenReturn(List.of(company));
        mvc.perform(get("/api/v1/companies/counterparties/search").param("query", " 정밀 ").header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","result":[{
                        "companyId":2,"companyName":"에이스정밀","ceoName":"박에이스","industry":"가공",
                        "businessNo":"124-81-20011","establishedOn":"2012-04-02","address":"안산시",
                        "phone":"031-400-1200","companyUrl":null,"stockCode":null}],"error":null}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void detailReturnsPublicFieldsAndDirectionalCounts() throws Exception {
        var peer = new PublicCompanyResponse(2L, "정밀", null, null, "124-81-20011",
                null, null, null, null, null);
        when(companies.findPublicDetail(2L, 1L, CompanyStatus.APPROVED))
                .thenReturn(java.util.Optional.of(new PublicCompanyDetailResponse(peer, 0, 3)));
        when(orders.countByBuyerIdAndSupplierId(1L, 2L)).thenReturn(3L);
        mvc.perform(get("/api/v1/companies/counterparties/2").header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                         "result":{"companyId":2,"companyName":"정밀","ceoName":null,"industry":null,
                         "businessNo":"124-81-20011","establishedOn":null,"address":null,"phone":null,
                         "companyUrl":null,"stockCode":null,"myOrders":{"received":0,"sent":3}}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void unavailableDetailReturnsNotFound() throws Exception {
        mvc.perform(get("/api/v1/companies/counterparties/2").header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_4041"));
    }

    @Test
    void detailRepositoryErrorUsesServerCode() throws Exception {
        when(companies.findPublicDetail(2L, 1L, CompanyStatus.APPROVED)).thenThrow(new IllegalStateException());
        mvc.perform(get("/api/v1/companies/counterparties/2").header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"));
    }

    @Test
    void missingQuerySearchesAllEligibleCompanies() throws Exception {
        mvc.perform(get("/api/v1/companies/counterparties/search").header("Authorization", bearer("COMPANY", 300)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").isArray());
        org.mockito.Mockito.verify(companies).searchCompanies(1L, CompanyStatus.APPROVED, "");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"/api/v1/companies/counterparties/search", "/api/v1/companies/counterparties/2"})
    void publicCompanyEndpointsRequireCompanyToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mvc.perform(get(path).header("Authorization", bearer("COMPANY", -300))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mvc.perform(get(path).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mvc.perform(get(path).header("Authorization", bearer("EMPLOYEE", 300))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void emptyListIsSuccessful() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer("COMPANY", 300))).andExpect(status().isOk())
                .andExpect(jsonPath("$.result").isArray()).andExpect(jsonPath("$.result").isEmpty());
    }

    @Test
    void tokenRequired() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
    }

    @Test
    void rejectsInvalidToken() throws Exception {
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer("COMPANY", -300))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void rejectsEmployee() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer("EMPLOYEE", 300))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void handlesRepositoryFailure() throws Exception {
        when(companies.findCounterparties(1L, CompanyStatus.APPROVED)).thenThrow(new IllegalStateException());
        mvc.perform(get(PATH).header("Authorization", bearer("COMPANY", 300))).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("SERVER_5001"));
    }
}
