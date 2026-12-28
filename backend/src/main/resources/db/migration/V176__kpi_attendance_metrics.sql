-- KPI metrics backed by the DingTalk-style attendance settlement engine.
-- New metrics ship disabled (status = 0) so existing weight distribution is unchanged;
-- enable them from 绩效考核 → 指标配置. ABSENT_DAYS (id 8808) is now computed from
-- hr_attendance_day instead of the legacy manual hr_attendance row.

INSERT INTO `hr_performance_metric`
(`id`, `tenant_id`, `code`, `name`, `data_source`, `unit`, `weight`, `default_target`, `direction`, `status`, `remark`) VALUES
(8809, 1, 'ATTENDANCE_DAYS', '出勤天数',   'ATTENDANCE_DAYS', '天',   0.1000, 22,   'HIGHER_BETTER', 0, '当月实际出勤天数（按日结算）'),
(8810, 1, 'LATE_COUNT',      '迟到次数',   'LATE_COUNT',      '次',   0.0500, 0,    'LOWER_BETTER',  0, '当月迟到次数（含弹性与宽限）'),
(8811, 1, 'EARLY_COUNT',     '早退次数',   'EARLY_COUNT',     '次',   0.0500, 0,    'LOWER_BETTER',  0, '当月早退次数'),
(8812, 1, 'MISSING_COUNT',   '缺卡次数',   'MISSING_COUNT',   '次',   0.0500, 0,    'LOWER_BETTER',  0, '当月缺卡次数'),
(8813, 1, 'OVERTIME_HOURS',  '加班时长',   'OVERTIME_HOURS',  '小时', 0.0500, 8,    'HIGHER_BETTER', 0, '当月加班小时数（按加班阈值起算）'),
(8814, 1, 'LEAVE_DAYS',      '请假天数',   'LEAVE_DAYS',      '天',   0.0500, 0,    'LOWER_BETTER',  0, '当月已批准请假天数'),
(8815, 1, 'LATE_MINUTES',    '迟到分钟',   'LATE_MINUTES',    '分钟', 0.0500, 0,    'LOWER_BETTER',  0, '当月累计迟到分钟数');
