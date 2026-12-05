package wonit.chainone.backend.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import wonit.chainone.backend.domain.auth.dto.response.EmployeeNetworkResponse;

class EmployeeNetworkServiceTest {
    private static final String NAME = "우리은행 내부망";

    @Test
    void allowsConfiguredInternalAddress() {
        EmployeeNetworkService service = new EmployeeNetworkService("10.12.0.0/16", "", NAME);
        MockHttpServletRequest request = requestFrom("10.12.3.45");

        EmployeeNetworkResponse response = service.check(request);

        assertTrue(response.allowed());
        assertEquals(NAME, response.networkName());
        assertEquals("10.12.3.45", response.ip());
    }

    @Test
    void deniesExternalAddressAndMissingConfiguration() {
        MockHttpServletRequest request = requestFrom("203.0.113.5");
        assertFalse(new EmployeeNetworkService("10.12.0.0/16", "", NAME).check(request).allowed());
        assertFalse(new EmployeeNetworkService("", "", NAME).check(requestFrom("10.12.3.45")).allowed());
    }

    @Test
    void ignoresForwardedHeaderFromUntrustedPeer() {
        EmployeeNetworkService service = new EmployeeNetworkService("10.12.0.0/16", "192.0.2.0/24", NAME);
        MockHttpServletRequest request = requestFrom("203.0.113.5");
        request.addHeader("X-Forwarded-For", "10.12.3.45");

        EmployeeNetworkResponse response = service.check(request);

        assertFalse(response.allowed());
        assertEquals("203.0.113.5", response.ip());
    }

    @Test
    void usesClientAddressBehindTrustedProxy() {
        EmployeeNetworkService service = new EmployeeNetworkService("10.12.0.0/16", "192.0.2.0/24", NAME);
        MockHttpServletRequest request = requestFrom("192.0.2.10");
        request.addHeader("X-Forwarded-For", "203.0.113.5, 10.12.3.45, 192.0.2.11");

        EmployeeNetworkResponse response = service.check(request);

        assertTrue(response.allowed());
        assertEquals("10.12.3.45", response.ip());
    }

    @Test
    void malformedForwardedAddressFailsClosed() {
        EmployeeNetworkService service = new EmployeeNetworkService("10.12.0.0/16", "192.0.2.0/24", NAME);
        MockHttpServletRequest request = requestFrom("192.0.2.10");
        request.addHeader("X-Forwarded-For", "not-an-ip");

        EmployeeNetworkResponse response = service.check(request);
        assertFalse(response.allowed());
        assertEquals("192.0.2.10", response.ip());
    }

    private static MockHttpServletRequest requestFrom(String address) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(address);
        return request;
    }
}
