package com.huagong.erp.platform.finance.invoice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoiceReceipt;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FinInvoiceReceiptMapper extends BaseMapper<FinInvoiceReceipt> {

    @Delete("DELETE FROM fin_invoice_receipt WHERE tenant_id = #{tenantId} AND invoice_id = #{invoiceId}")
    int hardDeleteByInvoice(@Param("tenantId") Long tenantId, @Param("invoiceId") Long invoiceId);
}
