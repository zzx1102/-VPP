-- 户号级联删除性能索引（在已有 VPP 表上执行一次）
-- 删除逻辑会按 meter_id 清理以下历史表；索引可避免生产数据量增大后全表扫描。

ALTER TABLE vpp_control_plan_item
  ADD KEY idx_plan_item_meter (meter_id);

ALTER TABLE vpp_control_execution
  ADD KEY idx_execution_meter (meter_id);

ALTER TABLE vpp_settlement_item
  ADD KEY idx_settlement_meter (meter_id);

