package wonit.chainone.backend.domain.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.order.dto.response.OrderChainResponse;
import wonit.chainone.backend.domain.order.service.OrderChainService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/orders")
@RequiredArgsConstructor
@Tag(name = "은행 공통 발주 체인 API")
public class OrderChainController {
    private final OrderChainService orderChainService;

    @GetMapping("/chains")
    @Operation(summary = "발주 체인 조회")
    public ApiResponse<List<OrderChainResponse>> chains(
            @RequestParam(required = false) List<String> companyName,
            @RequestParam(required = false) String tier,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("발주 체인을 조회했습니다.",
                orderChainService.chains(companyName, tier, jwt));
    }
}
