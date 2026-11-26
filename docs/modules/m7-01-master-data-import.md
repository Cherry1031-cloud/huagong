# M7-01 主数据 Excel 导入

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/import/templates/customers` | `crm:customer:create` |
| GET | `/api/v1/import/templates/suppliers` | `pur:supplier:create` |
| GET | `/api/v1/import/templates/products` | `inv:product:create` |
| POST | `/api/v1/import/customers` | `crm:customer:create` |
| POST | `/api/v1/import/suppliers` | `pur:supplier:create` |
| POST | `/api/v1/import/products` | `inv:product:create` |

上传使用 `multipart/form-data`，字段名 `file`；仅支持 `.xlsx` / `.xls`，单次最多 5000 行。

返回：

```json
{
  "total": 2,
  "success": 2,
  "errors": [{ "row": 3, "message": "邮箱格式不正确" }]
}
```

## 模板列

### 客户

| 客户名称* | 简称 | 类型 | 电话 | 邮箱 | 地址 | 备注 |
|---|---|---|---|---|---|---|

- 类型支持 单位/企业/公司/COMPANY 或 个人/PERSON，留空默认单位
- 邮箱填写时校验格式

### 供应商

| 供应商名称* | 联系人 | 电话 | 邮箱 | 地址 | 备注 |
|---|---|---|---|---|---|

### 产品

| 产品名称* | 规格 | 分类 | 单位 | 条码 | 采购价 | 销售价 | 安全库存 | 备注 |
|---|---|---|---|---|---|---|---|---|

- 价格/安全库存必须为非负数字，留空按 0
- 产品编号、客户编号、供应商编号由系统自动生成

## 规则

- **先全量校验、后统一入库**：任一行校验失败则整批不导入，避免半成功
- 空行自动跳过，错误行号按 Excel 实际行号返回（表头为第 1 行）
- 必填、长度、邮箱格式、数字格式与负值均在导入时校验
- 导入复用各模块 create 服务，自动生成编号、写审计日志
- 同一次导入在一个事务内完成，失败整体回滚

## 前端

- 客户列表、供应商列表、产品列表工具栏新增“导入”
- 弹窗流程：下载模板 → 选择文件 → 开始导入
- 结果展示总行数/成功数/错误数，错误按行号逐条列出
- 成功后自动刷新列表
- 组件：`components/custom/excel-import.vue`

## 验证

- `DataImportTest`（3 个用例）
  - 导入 2 个客户 → 成功 2，列表可查；含空名称/错误邮箱的文件 → 成功 0、错误 ≥2，列表不新增
  - 产品采购价 `abc` → 返回“采购价格式不正确”且不落库；合法产品导入后编号为 `CP` 前缀、价格正确
  - 客户/产品模板下载返回 xlsx
- 后端全量测试 **73 个通过**
- 前端 `vue-tsc` 通过
- 浏览器实测：客户列表导入 2 行，提示“成功导入 2 条”，列表出现 `导入客户UI_234010_A/B`
- 截图：`shots/import-customers.png`、`shots/import-customers-list.png`

## 已知限制

- 暂不支持“重复时更新/跳过”策略，重复导入会产生重复主数据
- 客户导入仅覆盖基础字段，不含联系人与信用额度
- 供应商/产品导入不含分类字典校验
- 期初库存、未结合同、期初应收应付见 M7-02 / M7-03
