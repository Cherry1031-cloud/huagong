-- Rich default print templates for sales contracts and quotations,
-- modeled on the company's Word documents.

UPDATE `sys_print_template`
SET `name` = '报价单', `status` = 1, `content` = '<style>
body{font-family:"SimSun","宋体",serif;font-size:12px;color:#000;margin:24px;line-height:1.6}
h1{text-align:center;font-size:22px;letter-spacing:4px;margin:0 0 12px}
table{width:100%;border-collapse:collapse}
th,td{border:1px solid #000;padding:4px 6px;vertical-align:middle}
table.plain,table.plain td{border:none}
.terms p{margin:4px 0;line-height:1.8}
.sign td{height:120px;vertical-align:top;border:1px solid #000}
.small{font-size:11px}
</style>
<div style="font-family:SimSun,serif;font-size:12px;line-height:1.6;color:#000">
<h1>报 价 单</h1>
<table class="plain">
<tr>
<td style="width:40%">客户名称：{{customerName}}</td>
<td style="width:22%">报价日期：{{quoteDate}}</td>
<td style="width:18%">联系人：{{contactName}}</td>
<td>联系电话：{{contactPhone}}</td>
</tr>
<tr>
<td colspan="2">地址：{{customerAddress}}</td>
<td colspan="2">报价编号：{{code}}</td>
</tr>
</table>
<table>
<thead><tr>
<th style="width:6%">序号</th><th style="width:30%">品名及规格</th><th style="width:8%">单位</th>
<th style="width:11%">数量</th><th style="width:12%">单价</th><th style="width:15%">金额</th><th>备注</th>
</tr></thead>
<tbody>
{{{itemsHtml}}}
<tr>
<td colspan="4" style="text-align:center">合计小写：{{totalAmount}}</td>
<td colspan="3">合计大写：{{totalUppercase}}</td>
</tr>
<tr>
<td colspan="7" class="small">
报价说明：<br>
1、本报价含{{taxRateText}}税，{{freightText}}，送货到厂；<br>
2、交货时间于合同签订时间3-4天内；<br>
3、报价有效期为：{{validUntil}}；<br>
4、现汇，款到发货；付款条件：{{paymentTerms}}；交货地址：{{deliveryAddress}}；<br>
5、{{remark}}
</td>
</tr>
</tbody>
</table>
<table class="plain" style="margin-top:12px">
<tr>
<td>报价单位：{{companyName}}</td>
<td>报价人：{{ownerName}}</td>
<td>联系电话：{{quotePhone}}</td>
<td>传真：</td>
</tr>
</table>
</div>'
WHERE `biz_type` = 'QUOTATION' AND `code` = 'QUOTATION_DEFAULT';

INSERT INTO `sys_print_template`
(`id`, `tenant_id`, `biz_type`, `code`, `name`, `content`, `status`)
SELECT UUID_SHORT(), t.`id`, 'QUOTATION', 'QUOTATION_DEFAULT', '报价单', '<style>
body{font-family:"SimSun","宋体",serif;font-size:12px;color:#000;margin:24px;line-height:1.6}
h1{text-align:center;font-size:22px;letter-spacing:4px;margin:0 0 12px}
table{width:100%;border-collapse:collapse}
th,td{border:1px solid #000;padding:4px 6px;vertical-align:middle}
table.plain,table.plain td{border:none}
.terms p{margin:4px 0;line-height:1.8}
.sign td{height:120px;vertical-align:top;border:1px solid #000}
.small{font-size:11px}
</style>
<div style="font-family:SimSun,serif;font-size:12px;line-height:1.6;color:#000">
<h1>报 价 单</h1>
<table class="plain">
<tr>
<td style="width:40%">客户名称：{{customerName}}</td>
<td style="width:22%">报价日期：{{quoteDate}}</td>
<td style="width:18%">联系人：{{contactName}}</td>
<td>联系电话：{{contactPhone}}</td>
</tr>
<tr>
<td colspan="2">地址：{{customerAddress}}</td>
<td colspan="2">报价编号：{{code}}</td>
</tr>
</table>
<table>
<thead><tr>
<th style="width:6%">序号</th><th style="width:30%">品名及规格</th><th style="width:8%">单位</th>
<th style="width:11%">数量</th><th style="width:12%">单价</th><th style="width:15%">金额</th><th>备注</th>
</tr></thead>
<tbody>
{{{itemsHtml}}}
<tr>
<td colspan="4" style="text-align:center">合计小写：{{totalAmount}}</td>
<td colspan="3">合计大写：{{totalUppercase}}</td>
</tr>
<tr>
<td colspan="7" class="small">
报价说明：<br>
1、本报价含{{taxRateText}}税，{{freightText}}，送货到厂；<br>
2、交货时间于合同签订时间3-4天内；<br>
3、报价有效期为：{{validUntil}}；<br>
4、现汇，款到发货；付款条件：{{paymentTerms}}；交货地址：{{deliveryAddress}}；<br>
5、{{remark}}
</td>
</tr>
</tbody>
</table>
<table class="plain" style="margin-top:12px">
<tr>
<td>报价单位：{{companyName}}</td>
<td>报价人：{{ownerName}}</td>
<td>联系电话：{{quotePhone}}</td>
<td>传真：</td>
</tr>
</table>
</div>', 1
FROM `sys_tenant` t
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_print_template` p
    WHERE p.`tenant_id` = t.`id` AND p.`biz_type` = 'QUOTATION' AND p.`code` = 'QUOTATION_DEFAULT'
);

INSERT INTO `sys_print_template`
(`id`, `tenant_id`, `biz_type`, `code`, `name`, `content`, `status`)
SELECT UUID_SHORT(), t.`id`, 'CONTRACT', 'CONTRACT_DEFAULT', '工业品购销合同', '<style>
body{font-family:"SimSun","宋体",serif;font-size:12px;color:#000;margin:24px;line-height:1.6}
h1{text-align:center;font-size:22px;letter-spacing:4px;margin:0 0 12px}
table{width:100%;border-collapse:collapse}
th,td{border:1px solid #000;padding:4px 6px;vertical-align:middle}
table.plain,table.plain td{border:none}
.terms p{margin:4px 0;line-height:1.8}
.sign td{height:120px;vertical-align:top;border:1px solid #000}
.small{font-size:11px}
</style>
<div style="font-family:SimSun,serif;font-size:12px;line-height:1.6;color:#000">
<h1>工业品购销合同</h1>
<table class="plain">
<tr><td style="width:62%">需方：{{customerName}}</td><td>合同编码：{{code}}</td></tr>
<tr><td>供方：{{companyName}}</td><td>签订日期：{{signDate}}</td></tr>
</table>
<p>经供需双方充分协商，依照《中华人民共和国民法典》及相关法律，订立本合同，以便共同遵守。一、产品名称、规格、数量、单价、金额。本合同签于济南。</p>
<table>
<thead><tr>
<th style="width:22%">产品名称</th><th style="width:12%">规格</th><th style="width:8%">单位</th>
<th style="width:10%">数量</th><th style="width:14%">单价（元）</th><th style="width:16%">总金额（元）</th><th>备注</th>
</tr></thead>
<tbody>
{{{itemsHtml}}}
<tr><td colspan="4" style="text-align:center">合计大写</td><td colspan="2">{{totalUppercase}}</td><td></td></tr>
<tr><td colspan="4" style="text-align:center">合计小写</td><td colspan="2">{{totalAmount}}</td><td></td></tr>
<tr><td colspan="3">不含税金额（元）</td><td>{{amountExclTax}}</td><td>税率</td><td>{{taxRateText}}</td><td>税额（元）：{{taxAmount}}</td></tr>
</tbody>
</table>
<div class="terms">
<p>二、用途：本产品仅限于工业用途，否则将自行承担可能导致的法律责任。</p>
<p>三、质量标准及验收方法：符合国家标准。如产品质量有异议，需方需在收货三天内向供方书面提出，否则视为认可质量合格。</p>
<p>四、交（提）货时间地点：供方仓库自提。货物出库后出现任何事故和供方无关。合同免仓期为7天，合同签订日为第一天，逾期需要支付仓储费（按照每吨每天3元的标准执行），逾期提货时需先付清仓储费，否则我司有权不发货。</p>
<p>五、结算方式、时间及票据：现汇结算，款到发货。需方应于合同签订日下午17:30前汇全款至供方指定账户，逾期优惠价格取消，本合同作废，需重新与业务联系询价。</p>
<p>六、合理损耗及计算方法：每桶±0.5公斤为合理损耗。</p>
<p>七、如需方销售给云南、广东茂名、缅北方向，需提前通知供方，供方及时向当地公安报备，经公安允许后方可销售。如需方不通知供方，由此引起的法律责任由需方承担。</p>
<p>八、违约责任及解决纠纷方式：若需方逾期付款、未按照合同约定付款或拒绝付款的，供方可任意解除合同，并要求需方承担货款总值20%的违约金及相应经济损失，双方严格执行本合同条约，若违反条约按《民法典》解决。解决合同纠纷：发生纠纷双方协商解决，如果协商未果，应提交济南市天桥区人民法院裁决。</p>
<p>九、本合同一式两份，供需双方各执一份；经供需双方盖章签字后具有法律效力，任何一方不得擅自变更和解除。</p>
<p>备注：{{remark}}</p>
</div>
<table class="sign">
<tr>
<td style="width:50%">
供方：{{companyName}}<br>
单位地址：济南天桥区新材料交易中心办公楼二楼南侧106室<br>
法定代表人：李志强<br>
电话：13553183176<br>
开户行：中国农业银行济南历山北路支行<br>
账号：15121701040012293
</td>
<td>
需方：{{customerName}}<br>
单位地址：{{customerAddress}}<br>
电话：{{customerPhone}}<br>
税号：{{customerTaxNo}}<br>
开户行：<br>
账号：
</td>
</tr>
</table>
<p class="small">备注：今日款到合同生效。免责声明：以上货物仅限用于合法使用、销售，若出现任何问题，跟{{companyName}}无任何关系。</p>
</div>', 1
FROM `sys_tenant` t
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_print_template` p
    WHERE p.`tenant_id` = t.`id` AND p.`biz_type` = 'CONTRACT' AND p.`code` = 'CONTRACT_DEFAULT'
);
