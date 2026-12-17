package com.huebid.backend.account.admin;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountController {
    private final AdminAccountService svc;
    private final V2Access access;
    public AdminAccountController(AdminAccountService svc,V2Access access) {
        this.svc=svc;this.access=access;
    }
    public record ActionReason(String lyDo) {}

    @GetMapping
    public ApiResponse<List<Map<String,Object>>> list(@AuthenticationPrincipal Jwt jwt,
         @RequestParam(defaultValue="") String keyword,
         @RequestParam(defaultValue="") String status,
         @RequestParam(defaultValue="") String role,
         @RequestParam(defaultValue="0") int page,
         @RequestParam(defaultValue="50") int size) {
        return ApiResponse.success(svc.search(access.user(jwt),keyword,status,role,page,size));
    }
    @GetMapping("/{id}/history")
    public ApiResponse<List<Map<String,Object>>> history(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return ApiResponse.success(svc.history(access.user(jwt),id));
    }
    @PostMapping("/{id}/lock")
    public ApiResponse<Void> lock(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                 @RequestBody(required=false) ActionReason body) {
        svc.change(access.user(jwt),id,true,body==null?null:body.lyDo());
        return ApiResponse.success("Đã khóa tài khoản và vô hiệu hóa phiên đăng nhập cũ.");
    }
    @PostMapping("/{id}/unlock")
    public ApiResponse<Void> unlock(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                   @RequestBody(required=false) ActionReason body) {
        svc.change(access.user(jwt),id,false,body==null?null:body.lyDo());
        return ApiResponse.success("Đã mở khóa tài khoản theo trạng thái xác minh hiện tại.");
    }
}
