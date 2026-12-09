package com.huagong.erp.platform.inventory.location.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.inventory.location.entity.InvLocation;
import com.huagong.erp.platform.inventory.location.mapper.InvLocationMapper;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Ensures a product's storage requirements match the target location's
 * temperature zone and isolation type. Products without requirements may go
 * anywhere; hazardous products require a HAZMAT isolation location.
 */
@Service
@RequiredArgsConstructor
public class StorageCompatibilityService {

    private final InvLocationMapper locationMapper;
    private final InvProductMapper productMapper;

    public void assertCompatible(Long productId, Long locationId, Long warehouseId) {
        if (locationId == null) {
            return;
        }
        InvLocation location = locationMapper.selectById(locationId);
        if (location == null) {
            throw BizException.badRequest("库位不存在");
        }
        if (warehouseId != null && !warehouseId.equals(location.getWarehouseId())) {
            throw BizException.badRequest("库位不属于当前仓库");
        }
        InvProduct product = productMapper.selectById(productId);
        if (product == null) {
            throw BizException.badRequest("产品不存在");
        }
        String zone = product.getStorageZone();
        if (StringUtils.hasText(zone) && !zone.equals(location.getTemperatureZone())) {
            throw BizException.badRequest("产品「" + product.getName() + "」要求温区 "
                    + zoneLabel(zone) + "，库位「" + location.getName() + "」为 "
                    + zoneLabel(location.getTemperatureZone()));
        }
        if (Integer.valueOf(1).equals(product.getHazardFlag())
                && !"HAZMAT".equals(location.getIsolationType())) {
            throw BizException.badRequest("危化品「" + product.getName()
                    + "」只能存放在危化隔离库位");
        }
        if ("QUARANTINE".equals(location.getIsolationType())
                && !Integer.valueOf(1).equals(product.getHazardFlag())) {
            throw BizException.badRequest("隔离库位「" + location.getName()
                    + "」只能存放待隔离/危化产品");
        }
    }

    private String zoneLabel(String zone) {
        if (zone == null) {
            return "不限";
        }
        return switch (zone) {
            case "NORMAL" -> "常温";
            case "COLD" -> "冷藏";
            case "FROZEN" -> "冷冻";
            case "CONTROLLED" -> "控温";
            default -> zone;
        };
    }
}
