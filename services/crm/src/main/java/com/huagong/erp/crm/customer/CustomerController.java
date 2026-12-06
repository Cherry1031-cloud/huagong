package com.huagong.erp.crm.customer;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/crm/customers")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<CustomerView>> page(
            @Valid CustomerQuery query,
            @RequestHeader(value = "X-Company-Id", required = false) Long companyId) {
        return ApiResult.success(service.page(query, companyId));
    }

    @GetMapping("/{id}")
    public ApiResult<CustomerView> view(@PathVariable long id) {
        return ApiResult.success(service.view(id));
    }

    @GetMapping("/{id}/credit")
    public ApiResult<CreditView> credit(@PathVariable long id) {
        CustomerService.CustomerRecord customer = service.require(id);
        BigDecimal limit = customer.creditLimit() == null ? BigDecimal.ZERO : customer.creditLimit();
        // Cross-service receivables are not wired yet; expose the credit limit.
        return ApiResult.success(new CreditView(String.valueOf(id), customer.name(), limit,
                BigDecimal.ZERO, limit, BigDecimal.ZERO, 0));
    }

    @PostMapping
    public ApiResult<String> create(
            @Valid @RequestBody CustomerRequest request,
            @RequestHeader(value = "X-Company-Id", required = false) Long companyId) {
        return ApiResult.success(String.valueOf(service.create(request, companyId)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody CustomerRequest request) {
        service.update(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResult.success();
    }

    @GetMapping("/{id}/contacts")
    public ApiResult<List<ContactView>> contacts(@PathVariable long id) {
        return ApiResult.success(service.contacts(id));
    }

    @PostMapping("/{id}/contacts")
    public ApiResult<String> addContact(@PathVariable long id,
                                        @Valid @RequestBody ContactRequest request) {
        return ApiResult.success(String.valueOf(service.addContact(id, request)));
    }

    @PutMapping("/{id}/contacts/{contactId}")
    public ApiResult<Void> updateContact(@PathVariable long id, @PathVariable long contactId,
                                         @Valid @RequestBody ContactRequest request) {
        service.updateContact(id, contactId, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}/contacts/{contactId}")
    public ApiResult<Void> deleteContact(@PathVariable long id, @PathVariable long contactId) {
        service.deleteContact(id, contactId);
        return ApiResult.success();
    }
}
