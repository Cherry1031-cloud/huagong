# 回收站（通用能力）

所有业务服务通过 `services/common` 暴露回收站接口，仅对已注册的实体生效：

```text
/api/v1/{service}/recycle-bin?entity={entity}           GET 列表（软删除记录）
/api/v1/{service}/recycle-bin/{entity}/{id}/restore     POST 恢复
/api/v1/{service}/recycle-bin/{entity}/{id}             DELETE 彻底删除
```

- 列表返回 `id`、`name`、`deletedAt`，支持 `page`、`size`、`keyword`
- 恢复将 `deleted_at` 置空，记录重新出现在业务列表
- 彻底删除先调用实体注册的清理钩子，再物理删除主记录
- 未注册的 `entity` 返回 A0404；表名/列名来自代码注册，不接收外部标识符

## 已注册实体

```text
crm            customers, leads, contacts, follow-ups
sales          quotations, contracts, deliveries, returns, after-sales, price-policies
inventory      products, warehouses, locations, stock-ins, stock-outs, transfers, stocktakes
purchase       suppliers, orders, returns
finance        invoices, expenses, vouchers, prepayments, refunds, estimated-payables
hr             employees, leave-types, leave-requests, payrolls
approval       definitions
quality        inspections, coas, msds, hazard-credentials
manufacturing  boms, work-orders
```

- CRM 客户彻底删除会级联清理联系人和跟进；其他实体只删除主记录，子表数据
  需要服务自行注册清理钩子
- 新增实体需要在该服务的 `*RecycleBinConfiguration` 注册表名、显示列和清理
  钩子；未注册实体返回 A0404

## 尚未实现

- 回收站保留期与定时清理
- 批量恢复/批量删除
- 操作审计（谁恢复/谁彻底删除）
- 除 CRM 客户外，其他实体的子表级联清理
