package com.huebid.backend.integrated.sns;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SnsController {
    private final SnsService svc; private final V2Access guard;
    public SnsController(SnsService svc,V2Access guard){this.svc=svc;this.guard=guard;}
    @GetMapping("/search/products")
    public ApiResponse<List<Map<String,Object>>> search(
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) Long category,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return ApiResponse.success(svc.search(q,category,page,size));
    }
    @GetMapping("/search/products/advanced")
    public ApiResponse<List<Map<String,Object>>> advanced(
            @RequestParam(defaultValue="") String q,
            @RequestParam(required=false) Long category,
            @RequestParam(required=false) java.math.BigDecimal minPrice,
            @RequestParam(required=false) java.math.BigDecimal maxPrice,
            @RequestParam(defaultValue="") String location,
            @RequestParam(defaultValue="") String status,
            @RequestParam(required=false) @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate startDate,
            @RequestParam(required=false) @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate endDate,
            @RequestParam(defaultValue="NEWEST") String sort,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(svc.searchAdvanced(q,category,minPrice,maxPrice,
                     location,status,startDate,endDate,sort,page,size));
    }

    @GetMapping("/notifications")
    public ApiResponse<Map<String,Object>> inbox(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="false") boolean unreadOnly){
        return ApiResponse.success(svc.inbox(guard.user(jwt),page,size,unreadOnly));
    }
    @PutMapping("/notifications/{id}/read")
    public ApiResponse<Void> markRead(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.markRead(guard.user(jwt),id); return ApiResponse.success("Đã đọc thông báo");
    }
    @PutMapping("/notifications/read-all")
    public ApiResponse<Map<String,Integer>> markAllRead(@AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(Map.of("updated",svc.markAllRead(guard.user(jwt))));
    }
    @GetMapping("/admin/statistics/overview") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String,Object>> stats(@AuthenticationPrincipal Jwt jwt){
        guard.role(guard.user(jwt),"ADMIN",false);
        return ApiResponse.success(svc.adminStats());
    }
}
