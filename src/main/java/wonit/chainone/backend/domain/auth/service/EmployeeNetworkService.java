package wonit.chainone.backend.domain.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;
import wonit.chainone.backend.domain.auth.dto.response.EmployeeNetworkResponse;

@Service
public class EmployeeNetworkService {
    private final List<IpAddressMatcher> allowedNetworks;
    private final List<IpAddressMatcher> trustedProxies;
    private final String networkName;

    public EmployeeNetworkService(
            @Value("${auth.employee-network.allowed-cidrs:}") String allowedCidrs,
            @Value("${auth.employee-network.trusted-proxy-cidrs:}") String trustedProxyCidrs,
            @Value("${auth.employee-network.name:우리은행 내부망}") String networkName) {
        this.allowedNetworks = parseCidrs(allowedCidrs);
        this.trustedProxies = parseCidrs(trustedProxyCidrs);
        this.networkName = networkName;
    }

    public EmployeeNetworkResponse check(HttpServletRequest request) {
        String peerIp = request.getRemoteAddr();
        ResolvedIp client = resolveClientIp(peerIp, request.getHeader("X-Forwarded-For"));
        boolean allowed = client.valid() && matches(allowedNetworks, client.ip());
        return new EmployeeNetworkResponse(allowed, networkName, client.ip());
    }

    private ResolvedIp resolveClientIp(String peerIp, String forwardedFor) {
        if (forwardedFor == null || !matches(trustedProxies, peerIp)) {
            return new ResolvedIp(peerIp, isIpAddress(peerIp));
        }

        // Walk from the server-side proxy to the first untrusted hop. The leftmost
        // X-Forwarded-For value may have been supplied by the client itself.
        String current = peerIp;
        String[] hops = forwardedFor.split(",", -1);
        for (int i = hops.length - 1; i >= 0 && matches(trustedProxies, current); i--) {
            String hop = hops[i].trim();
            if (!isIpAddress(hop)) {
                return new ResolvedIp(peerIp, false);
            }
            current = hop;
        }
        return new ResolvedIp(current, true);
    }

    private static List<IpAddressMatcher> parseCidrs(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",", -1))
                .map(String::trim)
                .map(IpAddressMatcher::new)
                .toList();
    }

    private static boolean matches(List<IpAddressMatcher> networks, String ip) {
        return isIpAddress(ip) && networks.stream().anyMatch(network -> network.matches(ip));
    }

    private static boolean isIpAddress(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        if (ip.contains(":")) {
            if (!ip.matches("[0-9a-fA-F:.]+")) {
                return false;
            }
            try {
                return InetAddress.getByName(ip) instanceof Inet6Address;
            } catch (UnknownHostException e) {
                return false;
            }
        }
        String[] octets = ip.split("\\.", -1);
        if (octets.length != 4) {
            return false;
        }
        for (String octet : octets) {
            if (octet.isEmpty() || octet.length() > 3 || !octet.matches("[0-9]+")
                    || Integer.parseInt(octet) > 255) {
                return false;
            }
        }
        return true;
    }

    private record ResolvedIp(String ip, boolean valid) {
    }
}
