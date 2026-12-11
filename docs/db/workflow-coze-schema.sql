-- Coze 1:1 工作流 P1：存储模型切换（增量脚本，同时更新 docs/db/agent-platform.sql 主文件）
-- aigc_workflow.definition_json 从此存 Coze 画布 JSON（vo/canvas.go 结构）
-- 新增版本表 / 节点执行表 / 测试集表 / 变量表

ALTER TABLE `aigc_workflow` ADD COLUMN `space_id` varchar(50) DEFAULT NULL COMMENT '所属空间' AFTER `id`;
ALTER TABLE `aigc_workflow` ADD COLUMN `icon_url` varchar(500) DEFAULT NULL COMMENT '图标URL' AFTER `name`;

DROP TABLE IF EXISTS `aigc_workflow_version`;
CREATE TABLE `aigc_workflow_version` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `workflow_id` varchar(50) NOT NULL COMMENT '工作流ID',
  `version` varchar(32) NOT NULL COMMENT '版本号（0.0.1 起）',
  `submit_desc` varchar(512) DEFAULT NULL COMMENT '提交描述',
  `publish_desc` varchar(512) DEFAULT NULL COMMENT '发布描述',
  `schema_json` longtext COMMENT '画布JSON快照（Coze结构）',
  `creator` varchar(100) DEFAULT NULL,
  `updater` varchar(100) DEFAULT NULL,
  `create_time` bigint DEFAULT NULL,
  `update_time` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_wfver_wf` (`workflow_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流版本快照';

DROP TABLE IF EXISTS `aigc_workflow_node_execute`;
CREATE TABLE `aigc_workflow_node_execute` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `execute_id` varchar(50) NOT NULL COMMENT '执行ID',
  `node_id` varchar(64) NOT NULL COMMENT '节点ID',
  `node_type` varchar(32) DEFAULT NULL COMMENT '节点类型',
  `status` varchar(20) DEFAULT NULL COMMENT 'Success/Fail/Running',
  `input_json` longtext COMMENT '节点输入',
  `output_json` longtext COMMENT '节点输出',
  `error_message` varchar(1024) DEFAULT NULL,
  `duration` bigint DEFAULT NULL COMMENT '耗时ms',
  `create_time` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_nexe_execute` (`execute_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流节点执行记录';

DROP TABLE IF EXISTS `aigc_workflow_testset`;
CREATE TABLE `aigc_workflow_testset` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `workflow_id` varchar(50) NOT NULL COMMENT '工作流ID',
  `name` varchar(128) DEFAULT NULL COMMENT '测试集名称',
  `input_json` longtext COMMENT '输入参数JSON',
  `creator` varchar(100) DEFAULT NULL,
  `create_time` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_testset_wf` (`workflow_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流试运行测试集';
