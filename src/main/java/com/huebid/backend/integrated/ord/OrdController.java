package com.huebid.backend.integrated.ord;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController @RequestMapping("/api/v1/orders")
public class OrdController {
    private final OrdService svc;private final V2Access access;
    public OrdController(OrdService svc,V2Access access){this.svc=svc;this.access=access;}
    public record Resolution(String conclusion){}
    public record Rating(int score,String comment){}
    @GetMapping public ApiResponse<List<Map<String,Object>>> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return ApiResponse.success(svc.mine(access.user(jwt),page,size));
    }
    @GetMapping("/capabilities") public ApiResponse<Map<String,Boolean>> capabilities(@AuthenticationPrincipal Jwt jwt){
        access.user(jwt);
        return ApiResponse.success(Map.of("demoDeliveryEnabled",svc.demoDeliveryEnabled()));
    }
    @GetMapping("/{id}") public ApiResponse<Map<String,Object>> detail(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        return ApiResponse.success(svc.detail(access.user(jwt),id));
    }
    @PostMapping(value="/{id}/ship",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasRole('SELLER')")
    public ApiResponse<Void> ship(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestParam String trackingCode,@RequestParam String carrier,
            @RequestPart("evidence") MultipartFile evidence){
        svc.ship(access.user(jwt),id,trackingCode,carrier,evidence);return ApiResponse.success("Đã gửi hàng");
    }
    @PostMapping("/{id}/delivered") @PreAuthorize("hasRole('SELLER')")
    public ApiResponse<Void> deliveredBySeller(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.markDelivered(access.user(jwt),id);return ApiResponse.success("Đã báo giao hàng");
    }
    @PostMapping("/{id}/received") @PreAuthorize("hasRole('BIDDER')")
    public ApiResponse<Void> received(@AuthenticationPrincipal Jwt jwt,@PathVariable long id){
        svc.delivered(access.user(jwt),id);return ApiResponse.success("Đã nhận hàng");
    }
    @PostMapping(value="/{id}/disputes",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String,Long>> dispute(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestParam String type,@RequestParam String reason,@RequestPart("evidence") MultipartFile evidence){
        return ApiResponse.success(Map.of("maTranhChap",svc.dispute(access.user(jwt),id,type,reason,evidence)));
    }
    @GetMapping("/{id}/evidence/{kind}/{evidenceId}")
    public ResponseEntity<Resource> evidence(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @PathVariable String kind,@PathVariable long evidenceId){
        if(!"shipping".equals(kind)&&!"dispute".equals(kind))
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,"Unknown evidence type");
        var evidence=svc.loadEvidence(access.user(jwt),id,evidenceId,"dispute".equals(kind));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(evidence.mime()))
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=bang-chung-"+evidenceId+
                ("application/pdf".equals(evidence.mime())?".pdf":
                 "image/png".equals(evidence.mime())?".png":".jpg"))
            .body(evidence.resource());
    }
    @GetMapping("/disputes/mine")
    public ApiResponse<List<Map<String,Object>>> myDisputes(@AuthenticationPrincipal Jwt jwt){
        return ApiResponse.success(svc.myDisputes(access.user(jwt)));
    }
    @GetMapping("/admin/disputes") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<Map<String,Object>>> adminDisputes(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="50") int size,
            @RequestParam(defaultValue="") String status){
        return ApiResponse.success(svc.adminDisputes(access.user(jwt),page,size,status));
    }
    @PostMapping("/disputes/{id}/resolve") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> resolve(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody Resolution body){
        svc.resolve(access.user(jwt),id,body.conclusion());return ApiResponse.success("Đã kết luận tranh chấp");
    }
    @PostMapping("/{id}/ratings")
    public ApiResponse<Void> rating(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody Rating body){
        svc.rating(access.user(jwt),id,body.score(),body.comment());return ApiResponse.success("Đã đánh giá");
    }
}
