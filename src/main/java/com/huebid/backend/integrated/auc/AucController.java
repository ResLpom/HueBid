package com.huebid.backend.integrated.auc;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/v1/auctions")
public class AucController {
    private final AucService svc;private final V2Access access;private final AucEventHub hub;
    public AucController(AucService svc,V2Access access,AucEventHub hub){this.svc=svc;this.access=access;this.hub=hub;}
    public record Create(long maYeuCau,LocalDateTime thoiGianBatDau,LocalDateTime thoiGianKetThuc){}
    public record Bid(BigDecimal giaDat){}
    public record AutoBid(BigDecimal giaToiDa){}
    public record ActionReason(String lyDo){}
    @GetMapping public ApiResponse<List<Map<String,Object>>> list(@RequestParam(defaultValue="0") int page,
                @RequestParam(defaultValue="20") int size){return ApiResponse.success(svc.list(page,size));}
    @GetMapping("/{id}") public ApiResponse<Map<String,Object>> detail(@PathVariable long id){return ApiResponse.success(svc.detail(id));}
    @GetMapping("/{id}/bids") public ApiResponse<List<Map<String,Object>>> bids(@PathVariable long id,
                @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return ApiResponse.success(svc.bids(id,page,size));}
    @GetMapping(value="/{id}/stream",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable long id,HttpServletResponse response){
        // Public event stream: visitors and logged-in bidders must see the same live auction.
        // Disable intermediary buffering/caching so BID/STATE events arrive immediately.
        svc.detail(id);
        response.setHeader("Cache-Control","no-cache, no-transform");
        response.setHeader("Pragma","no-cache");
        response.setHeader("X-Accel-Buffering","no");
        return hub.subscribe(id);
    }
    @GetMapping("/admin/sessions") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<Map<String,Object>>> adminSessions(@AuthenticationPrincipal Jwt jwt,
                @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size){
        return ApiResponse.success(svc.adminSessions(access.user(jwt),page,size));
    }
    @GetMapping("/admin/sessions/{id}/history") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<Map<String,Object>>> adminHistory(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.adminHistory(access.user(jwt),id));
    }
    @GetMapping("/{id}/my-status")
    public ApiResponse<Map<String,Object>> myStatus(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.myBidStatus(access.user(jwt),id));
    }
    @GetMapping("/admin/eligible-requests") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<Map<String,Object>>> eligibleRequests(@AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(svc.eligibleRequests(access.user(jwt)));
    }
    @PostMapping @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String,Object>> create(@AuthenticationPrincipal Jwt jwt,@RequestBody Create body){
        return ApiResponse.success(svc.create(access.user(jwt),body.maYeuCau(),body.thoiGianBatDau(),body.thoiGianKetThuc()));
    }
    @PostMapping("/{id}/open") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> open(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.start(access.user(jwt),id);return ApiResponse.success("Đã mở phiên");
    }
    @PostMapping("/{id}/pause") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> pause(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                    @RequestBody(required=false) ActionReason body){
        svc.pauseResume(access.user(jwt),id,true,body==null?null:body.lyDo());return ApiResponse.success("Đã tạm dừng");
    }
    @PostMapping("/{id}/resume") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> resume(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.pauseResume(access.user(jwt),id,false,null);return ApiResponse.success("Đã tiếp tục");
    }
    @PostMapping("/{id}/cancel") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> cancel(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                     @RequestBody(required=false) ActionReason body){
        svc.cancel(access.user(jwt),id,body==null?null:body.lyDo());return ApiResponse.success("Đã hủy phiên");
    }
    @PostMapping("/{id}/close") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String,Object>> finish(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.finishAdmin(access.user(jwt),id));
    }
    @PostMapping("/{id}/register") @PreAuthorize("hasRole('BIDDER')")
    public ApiResponse<Map<String,Object>> register(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.register(access.user(jwt),id));
    }
    @GetMapping("/{id}/my-registration")
    public ApiResponse<Map<String,Object>> registration(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.myRegistration(access.user(jwt),id));
    }
    @PostMapping("/{id}/bids") @PreAuthorize("hasRole('BIDDER')")
    public ApiResponse<Map<String,Object>> bid(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestHeader("Idempotency-Key") String idem,@RequestBody Bid body){
        return ApiResponse.success(svc.manualBid(access.user(jwt),id,body.giaDat(),idem));
    }
    @GetMapping("/{id}/auto-bid/me")
    public ApiResponse<Map<String,Object>> myAutoBid(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.myAutoBid(access.user(jwt),id));
    }
    @PutMapping("/{id}/auto-bid") @PreAuthorize("hasRole('BIDDER')")
    public ApiResponse<Void> auto(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody AutoBid body){
        svc.configureAuto(access.user(jwt),id,body.giaToiDa());return ApiResponse.success("Đã cấu hình auto-bid");
    }
    @DeleteMapping("/{id}/auto-bid") @PreAuthorize("hasRole('BIDDER')")
    public ApiResponse<Void> cancelAuto(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.cancelAuto(access.user(jwt),id);return ApiResponse.success("Đã hủy auto-bid");
    }
}
