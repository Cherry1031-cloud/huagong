package com.huagong.erp.platform.route.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.route.dto.UserRouteResponse;
import com.huagong.erp.platform.route.service.RouteService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/route")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;

    @GetMapping("/getConstantRoutes")
    public Result<List<Map<String, Object>>> constantRoutes() {
        return Result.success(routeService.constantRoutes());
    }

    @GetMapping("/getUserRoutes")
    public Result<UserRouteResponse> userRoutes(@AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(routeService.userRoutes(user));
    }

    @GetMapping("/isRouteExist")
    public Result<Boolean> isRouteExist(@RequestParam String routeName,
                                        @AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(routeService.routeExists(user, routeName));
    }
}
