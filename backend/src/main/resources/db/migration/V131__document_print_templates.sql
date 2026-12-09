-- Default print templates for quotation, after-sale, quality inspection and
-- supplier statement. Tenants can edit or replace them in the print designer.

INSERT IGNORE INTO `sys_print_template`
(`id`, `tenant_id`, `biz_type`, `code`, `name`, `content`, `status`)
VALUES
(910001, 1, 'QUOTATION', 'QUOTATION_DEFAULT', '报价单',
 '<h1 style="text-align:center">报 价 单</h1><table><tbody><tr><th>报价编号</th><td>{{code}}</td><th>报价日期</th><td>{{quoteDate}}</td></tr><tr><th>客户</th><td>{{customerName}}</td><th>有效期至</th><td>{{validUntil}}</td></tr><tr><th>主题</th><td colspan="3">{{title}}</td></tr><tr><th>报价总额</th><td>{{totalAmount}}</td><th>状态</th><td>{{status}}</td></tr><tr><th>备注</th><td colspan="3">{{remark}}</td></tr></tbody></table><p style="margin-top:40px">客户确认：________________　　日期：____年__月__日</p>',
 1),
(910002, 1, 'AFTER_SALE', 'AFTER_SALE_DEFAULT', '售后单',
 '<h1 style="text-align:center">售 后 服 务 单</h1><table><tbody><tr><th>售后单号</th><td>{{ticketNo}}</td><th>类型</th><td>{{type}}</td></tr><tr><th>客户</th><td>{{customerName}}</td><th>状态</th><td>{{status}}</td></tr><tr><th>问题描述</th><td colspan="3">{{description}}</td></tr><tr><th>处理结果</th><td colspan="3">{{resolution}}</td></tr><tr><th>创建时间</th><td colspan="3">{{createdAt}}</td></tr></tbody></table><p style="margin-top:40px">客户签字：________________　　处理人：________________</p>',
 1),
(910003, 1, 'QUALITY', 'QUALITY_DEFAULT', '质检单',
 '<h1 style="text-align:center">质 检 报 告</h1><table><tbody><tr><th>质检单号</th><td>{{code}}</td><th>检验类型</th><td>{{inspectionType}}</td></tr><tr><th>产品</th><td>{{productName}}</td><th>批次</th><td>{{batchNo}}</td></tr><tr><th>检验数量</th><td>{{quantity}}</td><th>抽样数量</th><td>{{sampleSize}}</td></tr><tr><th>检验结果</th><td>{{result}}</td><th>检验员</th><td>{{inspector}}</td></tr><tr><th>检验时间</th><td>{{inspectedAt}}</td><th>AQL</th><td>{{aql}}</td></tr><tr><th>备注</th><td colspan="3">{{remark}}</td></tr></tbody></table>',
 1),
(910004, 1, 'SUPPLIER_STATEMENT', 'SUPPLIER_STATEMENT_DEFAULT', '供应商对账单',
 '<h1 style="text-align:center">供 应 商 对 账 单</h1><table><tbody><tr><th>供应商</th><td>{{supplierName}}</td><th>对账期间</th><td>{{period}}</td></tr><tr><th>应付合计</th><td>{{totalAmount}}</td><th>已付合计</th><td>{{paidAmount}}</td></tr><tr><th>未结余额</th><td>{{balance}}</td><th>生成时间</th><td>{{createdAt}}</td></tr></tbody></table><p style="margin-top:40px">供应商确认：________________　　日期：____年__月__日</p>',
 1);
