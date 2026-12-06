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
crm  customers     crm_customer    恢复/彻底删除；彻底删除级联清理联系人和跟进
crm  leads         crm_lead
crm  contacts      crm_contact
crm  follow-ups    crm_follow_up
```

其他服务需要在自己的 `*RecycleBinConfiguration` 中注册表名、显示列和清理钩子后
才会出现在回收站；未注册不等于数据丢失，只是该服务暂未提供回收站入口。

## 尚未实现

- 回收站保留期与定时清理
- 批量恢复/批量删除
- 操作审计（谁恢复/谁彻底删除）
- 除 CRM 外其他服务的实体注册
