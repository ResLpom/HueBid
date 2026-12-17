package com.huebid.backend.integrated.pay;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wallet")
public class PayController {
    private final PayService service; private final V2Access access;
    public PayController(PayService service,V2Access access){this.service=service;this.access=access;}
    public record Amount(BigDecimal amount) {}
    public record AdminCreditRequest(
            @NotNull @Positive Long targetUserId,
            @NotNull @Positive BigDecimal amount,
            @Size(max=300) String note
    ) {}
    @GetMapping("/capabilities") public ApiResponse<Map<String,Object>> capabilities(
            @AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(service.capabilities(access.user(jwt)));
    }
    @GetMapping public ApiResponse<Map<String,Object>> balance(@AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(service.wallet(access.user(jwt)));
    }
    @GetMapping("/history") public ApiResponse<List<Map<String,Object>>> history(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return ApiResponse.success(service.history(access.user(jwt),page,size));
    }
    @PostMapping("/topups") public ApiResponse<Map<String,Object>> requestTopUp(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idem,@RequestBody Amount request){
        return ApiResponse.success(service.requestTopUp(access.user(jwt),request.amount(),idem));
    }
    @GetMapping("/topups/current") public ApiResponse<Map<String,Object>> currentTopUp(
            @AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(service.currentTopUp(access.user(jwt)));
    }
    @GetMapping("/topups/{id}") public ApiResponse<Map<String,Object>> topUpStatus(
            @AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(service.topUpStatus(access.user(jwt),id));
    }
    @PostMapping("/demo-credit") public ApiResponse<Map<String,Object>> demoCredit(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idem,@RequestBody Amount request){
        return ApiResponse.success(service.demoCredit(access.user(jwt),request.amount(),idem));
    }
    @GetMapping("/admin/credit-targets")
    public ApiResponse<List<Map<String,Object>>> adminCreditTargets(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="") String q){
        return ApiResponse.success(service.adminCreditTargets(access.user(jwt),q));
    }
    @PostMapping("/admin/credit") public ApiResponse<Map<String,Object>> adminCredit(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idem,
            @Valid @RequestBody AdminCreditRequest request){
        return ApiResponse.success(service.adminCredit(access.user(jwt),request.targetUserId(),
                request.amount(),idem,request.note()));
    }
    @PostMapping("/orders/{id}/pay-wallet") public ApiResponse<Map<String,Object>> walletPay(
            @AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestHeader("Idempotency-Key") String idem){
        return ApiResponse.success(service.payWalletOrder(access.user(jwt),id,idem));
    }
    @PostMapping("/orders/{id}/pay-demo") public ApiResponse<Map<String,Object>> demoPay(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,@RequestHeader("Idempotency-Key") String idem){
        return ApiResponse.success(service.payDemoOrder(access.user(jwt),id,idem));
    }
}
