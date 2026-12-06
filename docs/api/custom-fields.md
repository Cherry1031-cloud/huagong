# 自定义字段（通用能力）

所有业务服务通过 `services/common` 暴露同一组接口，路径按服务名区分：

```text
/api/v1/{service}/custom-fields                 GET 字段定义（可按 entityType 过滤）
/api/v1/{service}/custom-fields                 POST 新增字段定义
/api/v1/{service}/custom-fields/{id}            PUT 修改标签/选项/必填/状态
/api/v1/{service}/custom-fields/{id}            DELETE 停用字段（status=0）
/api/v1/{service}/custom-fields/values          GET 读取实体字段值
/api/v1/{service}/custom-fields/values          PUT 保存实体字段值（整体替换）
```

`{service}` 取 `service.tenant.service-name`，例如 `crm`、`finance`。

## 字段定义

```json
{
  "entityType": "CUSTOMER",
  "fieldKey": "taxNo",
  "label": "税号",
  "fieldType": "TEXT",
  "options": [],
  "required": true,
  "status": 1
}
```

- `fieldType`：`TEXT` / `NUMBER` / `DATE` / `SELECT` / `BOOLEAN`
- `SELECT` 必须提供 `options`
- 同一租户、同一实体的 `fieldKey` 唯一；重复创建返回 A0409
- 停用字段不出现在定义列表，也不允许继续写值

## 字段值

```json
{
  "entityType": "CUSTOMER",
  "entityId": "123",
  "values": { "taxNo": "91310000TEST", "grade": "A" }
}
```

- 保存为整体替换：请求中未出现的字段会被清空
- `required=true` 的字段缺失或为空返回 A0400
- 按类型校验：`NUMBER` 必须可解析为数字，`DATE` 为 `yyyy-MM-dd`，
  `BOOLEAN` 为 `true/false`，`SELECT` 必须在选项中
- `TEXT` 最长 2000 字符

## 存储与运维

- 表按服务前缀创建：`<service>_custom_field_definition`、
  `<service>_custom_field_value`
- 首次访问时在路由后的数据库（共享库或租户 Schema）内 `CREATE TABLE IF NOT
  EXISTS`，与 outbox 表一致；备份/克隆按 `information_schema` 扫描，会包含
  这两张表
- 实体本身是否存在由调用方校验；本能力只负责字段元数据与值

## 尚未实现

- 前端字段设计器与业务表单动态渲染
- 列表/报表按自定义字段筛选、排序
- 字段变更历史与回填迁移
