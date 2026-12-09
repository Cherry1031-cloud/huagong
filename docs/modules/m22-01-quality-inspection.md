# 质检单（单体最小模块）

2026-12-09 新增。此前质量能力只在 `services/quality` 微服务中，生产默认单体没有
可操作页面；本模块补齐单体侧的来料/过程/出货检最小闭环。

## 数据

`qc_inspection`（V132）：单号、检验类型、产品/批次、供应商/采购订单、
检验数量、抽样数量、AQL、允收数、状态、检验员、检验时间、结论、备注、公司。

编号规则 `QUALITY`（`QC` + 日期 + 4 位流水）。

## 规则

- 检验类型：`INCOMING` 来料检、`PROCESS` 过程检、`OUTGOING` 出货检
- 状态：`PENDING` 待检验、`PASSED` 合格、`FAILED` 不合格
- 抽样数量未填时采用简化规则：`min(检验数量, max(2, ceil(sqrt(数量))))`
- AQL 默认 1.5，允收数 = `floor(抽样数量 × AQL ÷ 100)`
- 抽样数量必须大于 0 且不超过检验数量
- 更新为合格/不合格时记录检验员与检验时间
- 公司过滤与其他单据一致；附件类型 `QUALITY`，打印模板 `QUALITY`

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/quality/inspections` | `qua:inspection:query` |
| GET | `/api/v1/quality/inspections/{id}` | `qua:inspection:query` |
| POST | `/api/v1/quality/inspections` | `qua:inspection:create` |
| PUT | `/api/v1/quality/inspections/{id}` | `qua:inspection:update` |
| DELETE | `/api/v1/quality/inspections/{id}` | `qua:inspection:delete` |

## 前端

- 菜单：质量管理 → 质检单（`/quality/inspection`）
- 列表筛选、新增/编辑、删除、模板打印/PDF、附件面板

## 限制

- COA/MSDS 模板联动仍由 quality 微服务提供，单体未接入
- 检验项目明细（逐项标准/实测值）未在单体实现
- 尚未与采购入库/生产完工自动触发质检

## 验证

`InspectionControllerTest`：自动编号、抽样建议、AQL 允收数、完成检验、
抽样超量校验、删除。

## COA / MSDS（V146）

- 表 `qc_coa`、`qc_msds`；编号规则 `COA`
- `POST /api/v1/quality/coa` 从质检单生成 COA（未填内容时按产品/批次/抽样/结论生成模板）
- `POST /api/v1/quality/coa/{id}/issue` 签发；`GET /quality/coa` 分页查询
- `GET/POST/PUT/DELETE /api/v1/quality/msds` 维护产品 MSDS 与版本
- 权限 `qua:coa:query/manage`、`qua:msds:query/manage`
- 测试：`InspectionControllerTest` COA 生成/签发、MSDS 新增/更新/查询

## 网页操作（2026-12-09）

- 质检页工具栏新增 COA / MSDS 弹窗
- COA：选择质检单生成、查看列表、签发
- MSDS：录入产品/版本/内容并查看/删除
- 字段权限设置页：系统管理 → 字段权限设置（`system:fieldpermission` 路由）
