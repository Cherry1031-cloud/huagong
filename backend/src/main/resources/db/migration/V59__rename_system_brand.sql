-- Rename the product brand from 华工 ERP to 厘果 CRM for existing tenants.
UPDATE `sys_config`
SET `config_value` = '厘果 CRM'
WHERE `config_key` = 'system.name';
