package com.huebid.backend.integrated.pay;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/wallet")
public class ExtraGatewayTopupController {
    public record GatewayRequest(String provider, BigDecimal amount) {}
    private final ExtraGatewayTopupService service;
    private final ExtraGatewayConfiguration config;
    private final V2Access access;
    private final ObjectMapper mapper;
    public ExtraGatewayTopupController(ExtraGatewayTopupService service,
            ExtraGatewayConfiguration config,V2Access access,ObjectMapper mapper){
        this.service=service;this.config=config;this.access=access;this.mapper=mapper;
    }

    @GetMapping("/gateway-capabilities")
    public ApiResponse<Map<String,Boolean>> capabilities(@AuthenticationPrincipal Jwt jwt){
        access.user(jwt);return ApiResponse.success(service.capabilities());
    }
    @PostMapping("/gateway-topups")
    public ApiResponse<Map<String,Object>> create(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String key,
            @RequestBody GatewayRequest body, HttpServletRequest request){
        return ApiResponse.success(service.start(access.user(jwt),body.provider(),body.amount(),key,request.getRemoteAddr()));
    }
    @GetMapping("/gateway-topups/current")
    public ApiResponse<Map<String,Object>> current(@AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(service.latest(access.user(jwt)));
    }
    @GetMapping("/gateway-topups/{id}")
    public ApiResponse<Map<String,Object>> status(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(service.status(access.user(jwt),id));
    }

    // No session or JWT: VNPAY authenticates IPN with the merchant's HMAC-SHA512 key.
    // A browser redirect to /payment-return/vnpay NEVER changes the wallet balance.
    @GetMapping("/webhooks/vnpay")
    public Map<String,String> vnpay(@RequestParam Map<String,String> params){
        String outcome=service.vnpayIpn(params);
        return Map.of("RspCode",outcome,"Message",switch(outcome){
            case "00" -> "Confirm Success";
            case "01" -> "Order Not Found";
            case "02" -> "Order Already Confirmed";
            case "04" -> "Invalid Amount";
            case "97" -> "Invalid Signature";
            default -> "Unknown Error";
        });
    }
    @PostMapping("/webhooks/momo")
    public ResponseEntity<Map<String,Object>> momo(@RequestBody byte[] raw){
        if(raw==null||raw.length==0||raw.length>32768)
            return ResponseEntity.badRequest().body(Map.of("success",false));
        try {
            JsonNode payload=mapper.readTree(raw);
            String result=service.momoIpn(payload);
            if("INVALID".equals(result)||"DISABLED".equals(result)||"97".equals(result))
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success",false));
            // Failures 01/04/99 should trigger MoMo IPN retry.
            if(!"00".equals(result)&&!"02".equals(result))
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("success",false));
            return ResponseEntity.ok(Map.of("success",true));
        }catch(Exception ex){
            return ResponseEntity.badRequest().body(Map.of("success",false));
        }
    }
    @GetMapping("/payment-return/{provider}")
    public ResponseEntity<Void> done(@PathVariable String provider){
        if(!provider.equals("vnpay")&&!provider.equals("momo"))return ResponseEntity.notFound().build();
        // UX only; resultCode/query params here are NOT trusted for financial posting.
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(config.publicBase()+"/huebid/index.html#/wallet")).build();
    }
}
