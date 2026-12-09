# M14-03 销售报价与价格策略

## 销售报价

### 数据表

- `sal_quotation`：编号（`BJ` + 6 位）、客户、主题、状态、有效期、负责人/部门、
  币种、税率、价税合计、优惠、运费、总额、成本、毛利、付款条件、交货地址、
  关联合同、转合同时间
- `sal_quotation_item`：产品、名称/规格/单位快照、数量、单价、税率、折扣率、
  含税/不含税金额、税额、成本价、成本额

### 状态流转

```
DRAFT --send--> SENT --accept--> ACCEPTED --convert--> CONVERTED
                    \--reject--> REJECTED
```

- 只有 `DRAFT` 可编辑/删除
- 转合同只允许 `ACCEPTED`，生成一张 `DRAFT` 销售合同并记录 `contract_id`
- 报价金额计算规则与合同一致：行金额 = 数量 × 单价 × (1 - 折扣率)，
  总额 = 行合计 - 优惠 + 运费，再按税率拆分销项税

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/sales/quotations` | `sal:quotation:query` |
| GET | `/api/v1/sales/quotations/{id}` | `sal:quotation:query` |
| POST/PUT/DELETE | `/api/v1/sales/quotations[/{id}]` | `sal:quotation:create/update/delete` |
| POST | `/api/v1/sales/quotations/{id}/send` | `sal:quotation:status` |
| POST | `/api/v1/sales/quotations/{id}/accept` | `sal:quotation:status` |
| POST | `/api/v1/sales/quotations/{id}/reject` | `sal:quotation:status` |
| POST | `/api/v1/sales/quotations/{id}/convert` | `sal:quotation:status` |

## 价格策略

### 数据表

`sal_price_policy`：名称、客户（空=全部）、产品（空=全部）、折扣率、
最小数量、优先级、生效/失效日期、状态、备注。

### 匹配规则

1. 只匹配启用且在有效期内的策略
2. 客户专属策略优先于全局策略
3. 同范围按优先级降序、最小数量降序、ID 降序
4. 取第一条满足 `数量 >= 最小数量` 的策略
5. 成交价 = 产品标准售价 × (1 - 折扣率)

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/sales/price-policies` | `sal:price:query` |
| GET | `/api/v1/sales/price-policies/match?productId=&customerId=&quantity=` | `sal:price:query` |
| POST/PUT/DELETE | `/api/v1/sales/price-policies[/{id}]` | `sal:price:create/update/delete` |

`match` 返回命中的策略、标准价、折扣率、成交价；未命中时 `policyId` 为空、
成交价等于标准价。

## 前端

- 销售管理 → 销售报价：列表、状态筛选、新增/编辑、发送、接受、拒绝、转合同、详情
- 销售管理 → 价格策略：列表、筛选、新增/编辑/删除，折扣率按百分比录入
- 报价单选择产品后自动调用价格策略匹配，按数量带出成交价；
  数量变化会重新匹配；也可手工改价

## 验证

- `QuotationTest`
  - 创建报价 `BJ...`，总额 1000
  - 草稿直接转合同 → `A0409`
  - 发送 → 接受 → 转合同成功，生成 `HT...` 草稿合同，总额 1000、明细产品一致
  - 已发送报价拒绝后不能接受（`A0409`）
- `PricePolicyTest`
  - 无策略 → 100；全局九折 → 90
  - 客户专属八折且最小数量 5：数量 1 → 90，数量 5 → 80
  - 过期高优先级策略不生效
  - 折扣率 > 1 返回 `A0400`
- 浏览器验证
  - 报价列表显示 `已转合同` 与合同号
  - 价格策略列表显示客户/产品范围、折扣率
- 后端全量 **99 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 审批、PDF 与合同变更（2026-12-09）

- `POST /api/v1/sales/quotations/{id}/submit`：草稿提交审批，业务类型 `QUOTATION`
  - 租户未配置 QUOTATION 审批流时直接进入 `SENT`
  - 有流程时进入 `PENDING_APPROVAL`，审批通过回写 `SENT`，驳回回写 `DRAFT`
- 状态新增 `PENDING_APPROVAL`（前端显示“审批中”）
- 打印：`QUOTATION` 默认模板（V131），报价详情“打印 / PDF”
- 转合同：`sal_contract_change` 记录 `FROM_QUOTATION`，含来源报价 id、金额摘要、
  操作人与时间；合同详情抽屉展示“变更记录”
- 接口 `GET /api/v1/sales/contracts/{id}/changes`

## 已知限制

- 销售订单未单列，直接以销售合同承载订单与收款计划
- 合同再修改不影响报价；合同手工修改暂未生成变更记录
- 价格策略只影响报价单取价，合同录入仍可手工定价
