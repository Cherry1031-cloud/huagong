# 人资：员工档案增强（2026-12-09）

## 入职/转正

- `POST /api/v1/hr/employees/{id}/onboard`：置为 `PROBATION`，可更新入职日期、
  部门、岗位，写 `hr_employee_change`（`ONBOARD`）
- `POST /api/v1/hr/employees/{id}/regularize`：仅试用期可调用，置为 `ACTIVE`，
  写变更记录（`REGULAR`，含生效日期与原因）
- 离职沿用 `RESIGN` 变更；离职员工不能重新入职

## 合同到期提醒

- 通知中心扫描 `hr_employee_contract`：状态 `ACTIVE` 且 30 天内到期
- 类型 `EMPLOYEE_CONTRACT_EXPIRING`，投递给 `R_ADMIN`、`R_SUPER`、`R_GROUP`
- 7 天内为紧急级别

## 员工附件

- 附件业务类型 `EMPLOYEE`，权限映射 `hr:employee:*`
- 员工编辑弹窗内嵌附件面板

## 薪资调整历史（V144）

- 薪资配置变更时比较基本工资/社保/公积金，有变化即写
  `hr_salary_adjustment`（变更前后值、生效日期、原因、操作人）
- `GET /api/v1/performance/salary-configs/{id}/adjustments`
- 前端薪资列表“调整记录”

## 组织架构版本（V144）

- `POST /api/v1/system/org-versions`：把当前部门树快照为 JSON，版本号自增
- `GET /api/v1/system/org-versions`、`GET /{id}` 查看版本与快照
- 权限 `system:org:version`

## 验证

`EmployeeEnhancementTest`：转正留痕、合同到期通知、薪资调整历史、员工附件、
组织架构版本发布与读取。
