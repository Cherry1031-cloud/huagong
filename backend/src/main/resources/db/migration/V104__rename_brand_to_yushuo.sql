-- Rename the product brand from 厘果 CRM to 山东宇硕化工有限公司.
-- Only display names change; package names, database names and technical
-- identifiers stay untouched.

UPDATE `sys_config`
SET `config_value` = '山东宇硕化工有限公司'
WHERE `config_key` = 'system.name';

UPDATE `sys_tenant`
SET `name` = '山东宇硕化工有限公司'
WHERE `name` IN ('厘果 CRM', '厘果CRM');
