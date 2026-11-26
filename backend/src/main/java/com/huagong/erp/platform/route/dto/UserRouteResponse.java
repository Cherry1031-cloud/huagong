package com.huagong.erp.platform.route.dto;

import java.util.List;
import java.util.Map;

public record UserRouteResponse(List<Map<String, Object>> routes, String home) {
}
