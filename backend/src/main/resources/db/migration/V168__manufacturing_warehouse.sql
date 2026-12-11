-- Work orders need a warehouse so material issues and finished goods move stock.

ALTER TABLE `mfg_work_order`
    ADD COLUMN `warehouse_id` BIGINT NULL AFTER `company_id`,
    ADD KEY `idx_mfg_wo_warehouse` (`tenant_id`, `warehouse_id`);
