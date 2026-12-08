# 设计器：自定义字段 / 打印模板（Phase 10n-5a/5b）

两个设计器都是**租户级配置**，存储在单体库，由系统管理菜单进入：

```text
/system/custom-fields    自定义字段
/system/print-templates  打印模板
```

权限码：

```text
system:custom-field:manage    字段定义增删改（列表对所有登录用户开放）
system:print-template:manage  模板增删改（列表/渲染对所有登录用户开放）
```

## 自定义字段

表：

```text
sys_custom_field_definition
  id, tenant_id, entity_type, field_key, label, field_type,
  options_json, required_flag, sort, status, created_at, updated_at, version
  UNIQUE (tenant_id, entity_type, field_key)

sys_custom_field_value
  id, tenant_id, entity_type, entity_id, field_key, value_text, updated_at
  UNIQUE (tenant_id, entity_type, entity_id, field_key)
```

支持类型：`TEXT / NUMBER / DATE / SELECT / BOOLEAN`。服务端按类型校验：

- `NUMBER` 必须是合法数字
- `DATE` 必须是 `yyyy-MM-dd`
- `BOOLEAN` 必须是 `true/false`
- `SELECT` 值必须在选项内
- 必填字段为空时拒绝保存

API：

```text
GET    /api/v1/system/custom-fields?entityType=
POST   /api/v1/system/custom-fields
PUT    /api/v1/system/custom-fields/{id}
DELETE /api/v1/system/custom-fields/{id}
GET    /api/v1/system/custom-fields/values?entityType=&entityId=
PUT    /api/v1/system/custom-fields/values
```

删除是硬删除，同时清理该字段的所有值（字段键因此可以重新创建）。

### 表单接入

已接入的表单：

```text
客户       entityType=CUSTOMER
销售合同   entityType=CONTRACT
采购订单   entityType=PURCHASE_ORDER
```

这些页面在新增/编辑弹窗中按定义动态渲染表单项，详情抽屉展示已填值；
保存主单成功后把当前定义对应的值写到 `/custom-fields/values`，值保存失败
会明确提示，不吞错。共用 `composables/use-custom-fields.ts`。

新增其他业务表单时，只需：

1. 定义 `entityType`（如 `EMPLOYEE`）
2. `useCustomFields(entityType)` 或直接调用
   `fetchCustomFieldDefinitions` / `fetchCustomFieldValues`
3. 保存时调用 `saveCustomFieldValues`

## 打印模板

表：

```text
sys_print_template
  id, tenant_id, biz_type, code, name, content, status,
  created_at, updated_at, version
  UNIQUE (tenant_id, biz_type, code)
```

模板内容是 HTML，占位符为 `{{field}}`。渲染时：

- 只替换 `[A-Za-z0-9_.-]` 组成的字段名
- 每个替换值都做 HTML 转义（防注入）
- 缺失字段替换为空，并在响应 `missing` 中返回

API：

```text
GET    /api/v1/system/print-templates?bizType=
GET    /api/v1/system/print-templates/{id}
POST   /api/v1/system/print-templates
PUT    /api/v1/system/print-templates/{id}
DELETE /api/v1/system/print-templates/{id}
POST   /api/v1/system/print-templates/{id}/render   { data: { key: value } }
```

前端设计页左侧编辑 HTML、右侧 iframe 样例预览，占位符标签可点击插入；
“打印样例”会打开新窗口并调用浏览器打印。

已接入模板打印的页面（行操作“模板打印”，内置套打仍保留为“打印”）：

```text
客户      CUSTOMER         code name ... ownerName deptName remark
销售合同  CONTRACT         code customerName title type status signDate startDate
                           endDate ownerName deptName currency amountExclTax
                           taxAmount amountInclTax discountAmount freightAmount
                           totalAmount paymentTerms deliveryAddress deliveryDate
                           remark createdAt
采购订单  PURCHASE_ORDER   code supplierName orderDate expectedDate status
                           totalQuantity totalAmount remark createdAt
入库单    STOCK_IN         code kind warehouseName bizDate status
                           totalQuantity totalAmount remark
出库单    STOCK_OUT        code kind warehouseName bizDate status
                           totalQuantity totalAmount remark
调拨单    TRANSFER         code fromWarehouseName toWarehouseName bizDate status
                           totalQuantity totalAmount remark
盘点单    STOCKTAKE        code warehouseName bizDate status totalQuantity
                           diffQuantity remark
工资条    PAYROLL          period employee baseSalary attendanceDeduction
                           commissionAmount socialInsurance housingFund incomeTax
                           grossAmount bonusAmount deductionAmount netAmount status
```

共用组件 `components/custom/print-template-modal.vue`：选择模板 → 服务端
渲染 → 新窗口打印；缺少的占位符会提示。弹窗同时提供“下载 PDF”，由
`POST /system/print-templates/{id}/pdf` 生成 A4 PDF（中文字体自动探测，
可用 `PRINT_PDF_FONT_PATH` 覆盖）。

客户列表打印同样走模板：行操作“打印”→选择 `CUSTOMER` 模板→服务端渲染
当前客户数据→新窗口打印。可用的客户占位符：

```text
code name shortName level source phone email address
ownerName deptName createdAt remark
```

其他单据接入时按同样方式传入 `bizType` 对应字段即可。

## 与微服务的边界

`services/common` 已有同类的
`/{service}/custom-fields`、`/{service}/print-templates` 端点，供各业务
微服务独立使用（表名带服务前缀）。本次交付的是单体路径
`/api/v1/system/**`，生产默认走单体；微服务切流后需要把前端 API 前缀与
数据迁移一起切换，不能同时在两边写。

## 验证（10n-5a/5b）

```text
backend 全量 187 / 0 fail / 0 skip（含 DesignerTest 3 个用例）
identity 全量 58 / 0 fail / 0 skip
frontend vue-tsc 通过，vite build 通过
E2E document-designer.spec.ts 2/2：合同动态字段 + 模板打印真实数据、
采购订单动态字段
E2E designer.spec.ts 2/2：客户动态字段保存并回显、打印模板保存与预览、
客户列表按真实数据打印（拦截弹窗校验内容）
E2E approval-flow.spec.ts 1/1
E2E permission-templates.spec.ts 5/5
E2E roles-users.spec.ts 5/5
E2E session-admin.spec.ts 8/8
```

客户 E2E 首次执行发现租户 2 缺少 `CUSTOMER` 编号规则，已在
`deploy/session-e2e/seed.sql` 补齐（9710），这是种子数据缺口而不是业务代码
问题。

## 未完成

- 字段类型暂无附件、多选、公式、关联单据
- 打印模板是 HTML 编辑 + 样例预览，不是可视化拖拽排版
- 审批流设计器已支持金额条件与或签/会签，但仍是顺序步骤，未做并行分支/
  “一人驳回后转交”等高级流转
- 合同/采购/入库/出库/调拨/盘点/工资条已接入模板打印；售后单、质检单等
  仍用内置套打
