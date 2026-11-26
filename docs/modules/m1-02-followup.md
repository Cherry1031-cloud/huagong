# M1-02 客户跟进记录

## 数据表

### crm_follow_up

| 字段 | 说明 |
|---|---|
| `customer_id` | 客户 |
| `contact_id` | 联系人（可空） |
| `type` | 跟进方式，字典 `followup_type`：PHONE/VISIT/WECHAT/EMAIL/OTHER |
| `content` | 跟进内容 |
| `next_time` | 下次跟进时间 |
| `owner_id` / `dept_id` | 跟进人 / 部门，创建时取当前用户 |

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/crm/customers/{customerId}/follow-ups` | `crm:followup:query` |
| GET | `/api/v1/crm/follow-ups/reminders?scope=TODAY\|OVERDUE` | `crm:followup:query` |
| POST | `/api/v1/crm/follow-ups` | `crm:followup:create` |
| PUT | `/api/v1/crm/follow-ups/{id}` | `crm:followup:update` |
| DELETE | `/api/v1/crm/follow-ups/{id}` | `crm:followup:delete` |

## 规则

- 创建前校验客户可见（复用客户数据范围）
- 联系人必须属于该客户
- 跟进记录数据范围：`owner_id` / `dept_id`，与客户一致
- 提醒仅返回**当前登录人**的、`next_time` 非空的记录
  - `TODAY`：今天 00:00 ~ 明天 00:00
  - `OVERDUE`：`next_time < now`
- 时间格式：`yyyy-MM-dd HH:mm:ss`
- V8 增加字典 `followup_type` 与菜单“客户管理 → 跟进记录”，权限授予角色 1~4

## 前端

- 客户详情抽屉：跟进时间轴 + “新增跟进”弹窗（方式、内容、下次跟进时间）
- 跟进记录页 `/crm/follow-up`：今日待跟进 / 已逾期两个视图，编辑与删除
- 菜单：客户管理 → 跟进记录

## 验证

- `FollowUpControllerTest`：新增、按客户查询、今日提醒、逾期提醒、修改、删除
- 后端 **45 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：客户详情新增跟进后时间轴即时显示
- 截图：`shots/crm-followup-detail.png`、`shots/crm-followup.png`

## 待办

- 跟进附件
- 跟进提醒推送（站内/钉钉/微信）
- 客户详情内直接编辑/删除跟进
