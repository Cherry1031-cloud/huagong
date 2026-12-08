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
- 已嵌入：客户详情抽屉、销售合同详情抽屉、电子发票详情抽屉
- 下载走 `downloadFile`，带 `Authorization` 头

## 限制

- 接口按登录用户开放，未细分业务权限；业务归属只做租户隔离
- 删除附件只删绑定，`sys_file` 物理文件保留
- 质量、采购、费用等页面尚未嵌入附件面板（接口已支持）
