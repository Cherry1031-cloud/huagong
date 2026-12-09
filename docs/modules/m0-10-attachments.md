# M0-10 业务附件

## 数据

V108 增加 `sys_attachment`：

| 字段 | 说明 |
|---|---|
| `biz_type` | 业务类型：CUSTOMER / SUPPLIER / PRODUCT / CONTRACT / QUOTATION / PURCHASE_ORDER / SALES_RETURN / PURCHASE_RETURN / INVOICE / EXPENSE / QUALITY / PAYMENT / OTHER |
| `biz_id` | 业务单据 id |
| `file_id` | 指向 `sys_file` |
| `created_by` | 上传人，删除时校验本人或超管 |

V110 补齐 `updated_at` / `version`，与 `BaseEntity` 对齐。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/v1/files/attachments` | multipart：`file` + `bizType` + `bizId` |
| GET | `/api/v1/files/attachments?bizType=&bizId=` | 附件列表 |
| DELETE | `/api/v1/files/attachments/{id}` | 删除绑定，不删除物理文件 |
| GET | `/api/v1/files/{id}` | 下载（带 JWT） |

上传复用 `FileService.upload` 的扩展名白名单、魔数校验、ClamAV（已配置时
失败关闭）和大小限制。

## 前端

- 通用组件 `components/custom/attachment-panel.vue`：上传、列表、下载、删除
- 已嵌入：客户详情、销售合同、电子发票、费用报销、采购订单、供应商编辑、
  售后编辑、采购退货详情、质检单编辑
- 下载走 `downloadFile`，带 `Authorization` 头

## 权限与审计（2026-12-09）

- 通用上传需 `system:file:upload`（V130），未绑定业务文件的下载需
  `system:file:download`，或上传人本人/超管
- 业务附件按业务类型校验所属模块权限：
  - CUSTOMER → `crm:customer:*`，SUPPLIER → `pur:supplier:*`
  - PRODUCT → `inv:product:*`，CONTRACT → `sal:contract:*`
  - QUOTATION → `sal:quotation:*`，PURCHASE_ORDER → `pur:order:*`
  - SALES_RETURN → `sal:return:*`，PURCHASE_RETURN → `pur:return:*`
  - INVOICE → `fin:invoice:*`，EXPENSE → `fin:expense:*`，AFTER_SALE → `sal:aftersale:*`
  - 上传接受 create/update，删除接受 delete/update 或上传人/超管
- 上传、删除、下载写审计日志；导出/下载/打印由 `AccessAuditAspect` 统一记录

## 限制

- 删除附件只删绑定，`sys_file` 物理文件保留
- 质检单目前由单体最小模块承载，COA/MSDS 联动仍只在 quality 微服务
