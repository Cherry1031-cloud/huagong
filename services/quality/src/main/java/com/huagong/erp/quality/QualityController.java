package com.huagong.erp.quality;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/quality")
public class QualityController {

    private final QualityService service;

    public QualityController(QualityService service) {
        this.service = service;
    }

    @GetMapping("/inspections")
    public ApiResult<PageResult<QualityDtos.InspectionView>> inspections(
            @Valid QualityQuery query) {
        return ApiResult.success(service.inspections(query));
    }

    @GetMapping("/inspections/{id}")
    public ApiResult<QualityDtos.InspectionView> inspection(@PathVariable long id) {
        return ApiResult.success(service.inspection(id));
    }

    @PostMapping("/inspections")
    public ApiResult<String> createInspection(
            @Valid @RequestBody QualityDtos.InspectionRequest request) {
        return ApiResult.success(String.valueOf(service.createInspection(request)));
    }

    @PutMapping("/inspections/{id}/items")
    public ApiResult<Void> saveItems(
            @PathVariable long id,
            @Valid @RequestBody QualityDtos.InspectionItemsRequest request) {
        service.saveInspectionItems(id, request);
        return ApiResult.success();
    }

    @PostMapping("/inspections/{id}/complete")
    public ApiResult<Void> completeInspection(@PathVariable long id) {
        service.completeInspection(id);
        return ApiResult.success();
    }

    @GetMapping("/coas")
    public ApiResult<PageResult<QualityDtos.CoaView>> coas(@Valid QualityQuery query) {
        return ApiResult.success(service.coas(query));
    }

    @GetMapping("/coas/{id}")
    public ApiResult<QualityDtos.CoaView> coa(@PathVariable long id) {
        return ApiResult.success(service.coa(id));
    }

    @PostMapping("/coas")
    public ApiResult<String> createCoa(@Valid @RequestBody QualityDtos.CoaRequest request) {
        return ApiResult.success(String.valueOf(service.createCoa(request)));
    }

    @PostMapping("/coas/{id}/issue")
    public ApiResult<Void> issueCoa(@PathVariable long id) {
        service.issueCoa(id);
        return ApiResult.success();
    }

    @GetMapping("/msds")
    public ApiResult<PageResult<QualityDtos.MsdsView>> msds(@Valid QualityQuery query) {
        return ApiResult.success(service.msdsList(query));
    }

    @PostMapping("/msds")
    public ApiResult<String> createMsds(@Valid @RequestBody QualityDtos.MsdsRequest request) {
        return ApiResult.success(String.valueOf(service.createMsds(request)));
    }

    @PutMapping("/msds/{id}")
    public ApiResult<Void> updateMsds(
            @PathVariable long id,
            @Valid @RequestBody QualityDtos.MsdsRequest request) {
        service.updateMsds(id, request);
        return ApiResult.success();
    }

    @PostMapping("/msds/{id}/publish")
    public ApiResult<Void> publishMsds(@PathVariable long id) {
        service.publishMsds(id);
        return ApiResult.success();
    }

    @GetMapping("/hazard-credentials")
    public ApiResult<PageResult<QualityDtos.HazardCredentialView>> hazardCredentials(
            @Valid QualityQuery query) {
        return ApiResult.success(service.hazardCredentials(query));
    }

    @PostMapping("/hazard-credentials")
    public ApiResult<String> createHazardCredential(
            @Valid @RequestBody QualityDtos.HazardCredentialRequest request) {
        return ApiResult.success(String.valueOf(service.createHazardCredential(request)));
    }

    @PutMapping("/hazard-credentials/{id}")
    public ApiResult<Void> updateHazardCredential(
            @PathVariable long id,
            @Valid @RequestBody QualityDtos.HazardCredentialRequest request) {
        service.updateHazardCredential(id, request);
        return ApiResult.success();
    }
}
