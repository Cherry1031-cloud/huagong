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

## 员工与系统用户关联（V155）

- 员工新增/编辑可选择“登录账号”，关联一个 `sys_user`
- 后端校验：用户存在、状态正常、未被其他在职员工关联
- `hr_employee.active_user_id` 生成列 + 唯一索引，保证一个用户最多一个未删除员工
- 员工列表显示登录账号；用户列表显示员工档案名称与编号
- 员工档案与登录账号不再按姓名/手机号自动猜测

## 业务员工快照（V156）

- 客户、线索、跟进、销售合同、销售收款、提成、报价、售后增加 `employee_id / employee_no / employee_name / employee_dept_id`
- 创建/转移/领取/分配时按 `owner_id → hr_employee.user_id` 写入员工快照
- 业务列表优先显示员工姓名，未关联时回退用户姓名
- 客户、合同、提成列表显示员工工号；工作日志活动按账号归集并显示员工工号
- V157 将报价、售后纳入同一快照规则
- V158 采购订单/退货记录创建人和员工快照
- V159 销售退货、销售出库记录创建人和员工快照
- V160 库存入库、出库、调拨、盘点记录创建人和员工快照
- V161 费用申请、审批实例、工资单写入员工快照
- V162 手工登记发票写入经办员工快照
- 员工详情“业务概览”：客户、线索、合同、报价、出库、退货、售后、回款、提成、采购、费用、审批、工资单汇总
- 历史数据已按现有账号-员工关联回填

## 验证

`EmployeeEnhancementTest`：转正留痕、合同到期通知、薪资调整历史、员工附件、
组织架构版本发布与读取。
