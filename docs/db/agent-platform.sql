SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `aigc_conversation`;
CREATE TABLE `aigc_conversation` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `agent_id` varchar(50) DEFAULT NULL COMMENT 'AgentID',
  `share_id` varchar(50) DEFAULT NULL COMMENT '分享窗口ID',
  `title` varchar(100) DEFAULT NULL COMMENT '标题',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
  `summary` text COMMENT '会话滚动摘要（L0，轻量模型异步生成）',
  `summary_overview` text COMMENT '会话概览（L1，含意图/要点/未完成任务）',
  `summary_version` int DEFAULT 0 COMMENT '摘要版本号（幂等）',
  `summarized_position` bigint DEFAULT 0 COMMENT '已摘要的消息序号（按会话消息计数）',) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话窗口表';

DROP TABLE IF EXISTS `aigc_docs`;
CREATE TABLE `aigc_docs` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `oss_id` varchar(50) DEFAULT NULL COMMENT '资源文件ID',
  `knowledge_id` varchar(50) NOT NULL COMMENT '知识库ID',
  `parent_id` varchar(50) DEFAULT NULL COMMENT '父节点ID',
  `enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `indexing_status` tinyint(1) DEFAULT NULL COMMENT '训练状态',
  `embed_status` varchar(20) DEFAULT NULL COMMENT '向量化状态',
  `embed_error` text COMMENT '向量化错误信息',
  `embed_start_time` bigint DEFAULT NULL COMMENT '向量化开始时间',
  `embed_end_time` bigint DEFAULT NULL COMMENT '向量化结束时间',
  `ingestion_config` text COMMENT '向量化配置信息',
  `type` varchar(50) DEFAULT NULL COMMENT '文档类型',
  `name` varchar(255) DEFAULT NULL COMMENT '名称',
  `ext` varchar(50) DEFAULT NULL COMMENT '文件后缀名',
  `url` varchar(500) DEFAULT NULL COMMENT '文件URL',
  `pdf_url` varchar(500) DEFAULT NULL COMMENT 'PDF文件URL',
  `content` text COMMENT '内容或链接',
  `size` int DEFAULT NULL COMMENT '文件大小',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档表';

DROP TABLE IF EXISTS `aigc_knowledge`;
CREATE TABLE `aigc_knowledge` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(50) DEFAULT NULL COMMENT '知识库名称',
  `cover_url` varchar(500) DEFAULT NULL COMMENT '封面URL',
  `max_results` int DEFAULT NULL COMMENT '召回数量',
  `min_score` double DEFAULT NULL COMMENT '召回分数',
  `vector_store_id` varchar(50) DEFAULT NULL COMMENT '向量数据库ID',
  `vector_model_id` varchar(50) DEFAULT NULL COMMENT '向量模型ID',
  `description` varchar(255) DEFAULT NULL COMMENT '描述',
  `tags` varchar(500) DEFAULT NULL COMMENT '标签',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库表';

DROP TABLE IF EXISTS `aigc_log`;
CREATE TABLE `aigc_log` (
  `id` varchar(50) NOT NULL COMMENT '编号',
  `type` varchar(50) DEFAULT NULL COMMENT '日志类型',
  `username` varchar(20) DEFAULT NULL COMMENT '操作用户',
  `operation` varchar(20) DEFAULT NULL COMMENT '操作描述',
  `url` varchar(1000) DEFAULT NULL COMMENT '请求URL',
  `time` bigint DEFAULT NULL COMMENT '耗时(毫秒)',
  `method` varchar(100) DEFAULT NULL COMMENT '操作方法',
  `params` varchar(255) DEFAULT NULL COMMENT '操作参数',
  `ip` varchar(255) DEFAULT NULL COMMENT 'IP地址',
  `user_agent` varchar(500) DEFAULT NULL COMMENT '用户代理',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='日志表';

DROP TABLE IF EXISTS `aigc_mcp`;
CREATE TABLE `aigc_mcp` (
  `id` varchar(50) NOT NULL COMMENT '主键ID',
  `uuid` varchar(50) DEFAULT NULL COMMENT 'UUID',
  `name` varchar(255) DEFAULT NULL COMMENT '服务名称',
  `mcp_json` text COMMENT 'MCP链接JSON',
  `cover_url` varchar(255) DEFAULT NULL COMMENT '应用封面',
  `tags` varchar(500) DEFAULT NULL COMMENT '标签',
  `authorized` tinyint(1) DEFAULT NULL COMMENT '是否授权',
  `transport` varchar(50) DEFAULT NULL COMMENT 'MCP协议类型',
  `sse_url` varchar(500) DEFAULT NULL COMMENT 'HTTP协议请求地址',
  `headers` text COMMENT '请求头',
  `docker_image` varchar(100) DEFAULT NULL COMMENT 'Docker镜像名称',
  `docker_host` varchar(100) DEFAULT NULL COMMENT 'Docker Host地址',
  `site_url` varchar(250) DEFAULT NULL COMMENT '网站地址',
  `timeout` int DEFAULT NULL COMMENT '超时时间',
  `description` varchar(500) DEFAULT NULL COMMENT '描述信息',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='消息渠道表';

DROP TABLE IF EXISTS `aigc_menu`;
CREATE TABLE `aigc_menu` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(100) DEFAULT NULL COMMENT '菜单名称',
  `parent_id` varchar(50) DEFAULT NULL COMMENT '父级ID',
  `path` varchar(255) DEFAULT NULL COMMENT '菜单路径',
  `perms` varchar(255) DEFAULT NULL COMMENT '权限标识',
  `type` varchar(20) DEFAULT NULL COMMENT '菜单类型',
  `order_no` int DEFAULT NULL COMMENT '排序',
  `icon` varchar(100) DEFAULT NULL COMMENT '菜单图标',
  `component` varchar(255) DEFAULT NULL COMMENT '组件路径',
  `is_disabled` tinyint(1) DEFAULT NULL COMMENT '是否禁用',
  `is_ext` tinyint(1) DEFAULT NULL COMMENT '是否外链',
  `is_keepalive` tinyint(1) DEFAULT NULL COMMENT '是否缓存',
  `is_show` tinyint(1) DEFAULT NULL COMMENT '是否显示',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单表';

DROP TABLE IF EXISTS `aigc_message`;
CREATE TABLE `aigc_message` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `conversation_id` varchar(50) DEFAULT NULL COMMENT '会话ID',
  `chat_id` varchar(50) DEFAULT NULL COMMENT '消息的ID',
  `agent_id` varchar(50) DEFAULT NULL COMMENT 'AgentID',
  `role` varchar(10) DEFAULT NULL COMMENT '角色',
  `model` varchar(50) DEFAULT NULL COMMENT '模型名称',
  `message` longtext COMMENT '消息内容(JSON格式)',
  `type` varchar(50) DEFAULT NULL COMMENT '消息类型',
  `finish_reason` varchar(50) DEFAULT NULL COMMENT '完成原因',
  `trace_info` text COMMENT '上下文历史',
  `attachments` text COMMENT '附件',
  `input_token` int DEFAULT NULL COMMENT '输入Token',
  `output_token` int DEFAULT NULL COMMENT '输出Token',
  `likes` tinyint(1) DEFAULT NULL COMMENT '是否喜欢',
  `duration` int DEFAULT NULL COMMENT '执行耗时',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_aigc_message_conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话消息表';

DROP TABLE IF EXISTS `aigc_message_event`;
CREATE TABLE `aigc_message_event` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `conversation_id` varchar(50) DEFAULT NULL COMMENT '会话ID',
  `message_id` varchar(50) DEFAULT NULL COMMENT '关联消息ID',
  `chat_id` varchar(50) DEFAULT NULL COMMENT '聊天链路ID',
  `agent_id` varchar(50) DEFAULT NULL COMMENT 'Agent ID',
  `event_index` int DEFAULT NULL COMMENT '事件顺序',
  `event_name` varchar(100) DEFAULT NULL COMMENT '事件名称',
  `event_type` varchar(50) DEFAULT NULL COMMENT '事件类型',
  `event_status` varchar(50) DEFAULT NULL COMMENT '事件状态',
  `payload_json` longtext COMMENT '原始事件JSON',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_aigc_message_event_conversation_id` (`conversation_id`),
  KEY `idx_aigc_message_event_message_id` (`message_id`),
  KEY `idx_aigc_message_event_chat_id` (`chat_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话消息事件表';

DROP TABLE IF EXISTS `aigc_model`;
CREATE TABLE `aigc_model` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `type` varchar(100) DEFAULT NULL COMMENT '类型',
  `model` varchar(100) DEFAULT NULL COMMENT '模型名称',
  `provider` varchar(100) DEFAULT NULL COMMENT '供应商',
  `name` varchar(100) DEFAULT NULL COMMENT '别名',
  `max_token` int DEFAULT NULL COMMENT '最大回复长度',
  `temperature` double DEFAULT NULL COMMENT '温度',
  `top_p` double DEFAULT NULL,
  `api_key` varchar(255) DEFAULT NULL,
  `timeout` int DEFAULT NULL COMMENT '超时时间（分钟）',
  `base_url` varchar(100) DEFAULT NULL,
  `endpoint` varchar(100) DEFAULT NULL,
  `config_json` json DEFAULT NULL COMMENT '模型类型专属配置（JSON）',
  `secret_key` varchar(255) DEFAULT NULL,
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  `billing_type` varchar(20) DEFAULT 'TOKEN' COMMENT '计费类型',
  `input_price` decimal(10,6) DEFAULT '0.000000' COMMENT '输入价格',
  `output_price` decimal(10,6) DEFAULT '0.000000' COMMENT '输出价格',
  `times_price` decimal(10,6) DEFAULT '0.000000' COMMENT '按次计费价格',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='LLM模型配置表';

DROP TABLE IF EXISTS `aigc_model_call_log`;
CREATE TABLE `aigc_model_call_log` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `model_id` varchar(50) DEFAULT NULL COMMENT '模型配置ID',
  `model_name` varchar(100) DEFAULT NULL COMMENT '模型名称',
  `provider` varchar(50) DEFAULT NULL COMMENT '供应商',
  `call_type` varchar(20) DEFAULT NULL COMMENT '调用类型：CHAT/EMBEDDING/IMAGE/OCR',
  `scene` varchar(50) DEFAULT NULL COMMENT '调用场景',
  `status` varchar(20) DEFAULT NULL COMMENT '调用状态：SUCCESS/ERROR',
  `input_token` int DEFAULT NULL COMMENT '输入Token',
  `output_token` int DEFAULT NULL COMMENT '输出Token',
  `total_token` int DEFAULT NULL COMMENT '总Token',
  `duration` bigint DEFAULT NULL COMMENT '耗时(毫秒)',
  `item_count` int DEFAULT NULL COMMENT '处理条目数',
  `error_message` varchar(500) DEFAULT NULL COMMENT '错误信息',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`,
  `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（配额统计）'),
  KEY `idx_aigc_model_call_log_create_time` (`create_time`),
  KEY `idx_aigc_model_call_log_model_id` (`model_id`),
  KEY `idx_aigc_model_call_log_call_type` (`call_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型调用日志表';

DROP TABLE IF EXISTS `aigc_agent`;
CREATE TABLE `aigc_agent` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `agent_name` varchar(255) DEFAULT NULL COMMENT 'Agent名称',
  `description` varchar(500) DEFAULT NULL COMMENT '描述',
  `status` varchar(20) DEFAULT NULL COMMENT '状态',
  `system_prompt` longtext COMMENT '系统提示词',
  `reasoning_model_id` varchar(50) DEFAULT NULL COMMENT '推理模型ID',
  `knowledge_ids` text COMMENT '知识库ID列表(JSON格式)',
  `skill_ids` text COMMENT '技能ID列表(JSON格式)',
  `mcp_ids` text COMMENT 'MCP服务ID列表(JSON格式)',
  `workflow_ids` text COMMENT '工作流ID列表(JSON格式)',
  `model_config_json` text COMMENT '模型配置JSON',
  `avatar` varchar(500) DEFAULT NULL COMMENT '头像',
  `meta_json` text COMMENT '元数据JSON',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent主配置表';

DROP TABLE IF EXISTS `aigc_agent_api_key`;
CREATE TABLE `aigc_agent_api_key` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `agent_id` varchar(50) NOT NULL COMMENT 'AgentID',
  `name` varchar(100) DEFAULT NULL COMMENT '密钥名称',
  `api_key` varchar(100) NOT NULL COMMENT 'API Key',
  `status` varchar(20) DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
  `remark` varchar(500) DEFAULT NULL COMMENT '备注',
  `call_count` int DEFAULT 0 COMMENT '调用次数',
  `input_tokens` bigint DEFAULT 0 COMMENT '累计输入Token',
  `output_tokens` bigint DEFAULT 0 COMMENT '累计输出Token',
  `last_call_time` bigint DEFAULT NULL COMMENT '最后调用时间',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_api_key` (`api_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent API Key表';

-- 批次④：Agent 发布渠道配置（凭证经 AES 加密存储，见 AesSecretTypeHandler）
-- 已有库增量执行本段即可（仅新增表，不影响存量数据）
DROP TABLE IF EXISTS `aigc_agent_channel`;
CREATE TABLE `aigc_agent_channel` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `agent_id` varchar(50) NOT NULL COMMENT 'AgentID',
  `channel_type` varchar(32) NOT NULL COMMENT '渠道类型：FEISHU/WECOM/WECHAT_MP/WECHAT_MINI/WECHAT_KF',
  `enabled` tinyint DEFAULT 1 COMMENT '是否启用：1/0',
  `config_json` longtext COMMENT '渠道凭证配置JSON（AES加密存储）',
  `bind_status` varchar(16) DEFAULT 'PENDING' COMMENT '绑定状态：PENDING/BOUND/ERROR',
  `bind_error` varchar(512) DEFAULT NULL COMMENT '绑定失败原因',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_channel` (`agent_id`,`channel_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent发布渠道表';

-- 会话记忆（参照 OpenViking 记忆类型精简：profile/preferences/entities/events）
-- 正文存 MySQL（审计与降级检索），语义召回可选向量化到向量库（agent-platform.memory.* 配置）
DROP TABLE IF EXISTS `aigc_memory`;
CREATE TABLE `aigc_memory` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `user_id` varchar(50) NOT NULL COMMENT '所属用户（多租户隔离维度）',
  `agent_id` varchar(50) DEFAULT NULL COMMENT '来源 Agent',
  `conversation_id` varchar(50) DEFAULT NULL COMMENT '来源会话',
  `memory_type` varchar(32) NOT NULL COMMENT '记忆类型：profile/preferences/entities/events',
  `content` text COMMENT '记忆正文',
  `abstract_text` varchar(500) DEFAULT NULL COMMENT '记忆摘要（L0，用于快速过滤）',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_aigc_memory_user` (`user_id`,`memory_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent长期记忆表';

-- 租户表（多租户 M2：登录名 username@tenant 格式，@ 后段为租户标识）
DROP TABLE IF EXISTS `aigc_tenant`;
CREATE TABLE `aigc_tenant` (
  `id` varchar(50) NOT NULL COMMENT '租户标识（登录名 @ 后段）',
  `name` varchar(128) NOT NULL COMMENT '租户名称',
  `status` tinyint DEFAULT 1 COMMENT '1 启用 0 停用',
  `remark` varchar(512) DEFAULT NULL,
  `creator` varchar(100) DEFAULT NULL,
  `updater` varchar(100) DEFAULT NULL,
  `create_time` bigint DEFAULT NULL,
  `update_time` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户表';
INSERT INTO `aigc_tenant` (`id`, `name`, `status`, `creator`, `updater`, `create_time`, `update_time`) SELECT 'default', '默认租户', 1, 'system', 'system', 1774310400000, 1774310400000 WHERE NOT EXISTS (SELECT 1 FROM `aigc_tenant` WHERE id = 'default');

-- Agent 变量（用户维度持久 KV：prompt 注入当前值 + set_variable 工具写回）
DROP TABLE IF EXISTS `aigc_variable`;
CREATE TABLE `aigc_variable` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `user_id` varchar(50) NOT NULL COMMENT '所属用户',
  `agent_id` varchar(50) NOT NULL COMMENT 'Agent',
  `variable_key` varchar(128) NOT NULL COMMENT '变量名',
  `variable_value` text COMMENT '当前值',
  `creator` varchar(100) DEFAULT NULL,
  `updater` varchar(100) DEFAULT NULL,
  `create_time` bigint DEFAULT NULL,
  `update_time` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aigc_variable` (`user_id`,`agent_id`,`variable_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent 变量表';

-- 多租户 M1：其余业务表补租户列（与 TenantMybatisConfig 行级隔离配套）
ALTER TABLE `aigc_agent_api_key` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_log` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_mcp` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_message_event` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_skill` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_workflow_node_execute` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_workflow_testset` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';
ALTER TABLE `aigc_workflow_version` ADD COLUMN `tenant_id` varchar(50) NOT NULL DEFAULT 'default' COMMENT '租户（多租户隔离）';

-- 提示词库（各提示词输入点可选用/复用，支持 LLM 优化）
DROP TABLE IF EXISTS `aigc_prompt`;
CREATE TABLE `aigc_prompt` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(128) NOT NULL COMMENT '提示词名称',
  `description` varchar(512) DEFAULT NULL COMMENT '说明（用途/适用场景）',
  `content` longtext COMMENT '提示词内容',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词库';

-- 预置 GLM-OCR / GLM-Image 模型（开源种子不携带任何 API Key，部署后在「模型管理」页填入你的智谱 API Key）
INSERT INTO `aigc_model` (`id`, `type`, `model`, `provider`, `name`, `api_key`, `base_url`, `creator`, `updater`, `create_time`, `update_time`)
SELECT 'model_glm_ocr', 'OCR', 'glm-ocr', 'ZHIPU', 'GLM-OCR', NULL, 'https://open.bigmodel.cn/api/paas/v4', 'system', 'system', 1774310400000, 1774310400000
WHERE NOT EXISTS (SELECT 1 FROM `aigc_model` WHERE id = 'model_glm_ocr');

INSERT INTO `aigc_model` (`id`, `type`, `model`, `provider`, `name`, `api_key`, `base_url`, `creator`, `updater`, `create_time`, `update_time`)
SELECT 'model_glm_image', 'TEXT2IMAGE', 'glm-image', 'ZHIPU', 'GLM-Image', NULL, 'https://open.bigmodel.cn/api/paas/v4', 'system', 'system', 1774310400000, 1774310400000
WHERE NOT EXISTS (SELECT 1 FROM `aigc_model` WHERE id = 'model_glm_image');

-- 预置「图像处理」插件（本地图像处理：缩放/旋转/裁剪，不依赖厂商 CV API）
-- 执行端点 /v1/image/process（与 OpenAI 兼容端点同层，插件执行器免登录调用）
DROP TABLE IF EXISTS `aigc_plugin`;
CREATE TABLE IF NOT EXISTS `aigc_plugin` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(128) NOT NULL COMMENT '插件名称',
  `description` varchar(1024) DEFAULT NULL COMMENT '插件描述',
  `icon_url` varchar(512) DEFAULT NULL COMMENT '插件图标',
  `tools_json` longtext COMMENT '工具列表JSON数组',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='插件';
INSERT INTO `aigc_plugin` (`id`, `name`, `description`, `icon_url`, `tools_json`, `creator`, `updater`, `create_time`, `update_time`) SELECT 'plugin_image_process', '图像处理', '本地图像处理工具集：缩放/旋转/裁剪（不依赖厂商 CV API）。参数 image 支持 dataURI 或图片 URL。', '/flow-static/icons/plugin.png', '[{"toolName":"resize_image","apiName":"resize_image","desc":"将图片缩放到指定宽高","method":"POST","url":"http://localhost:8081/v1/image/process","headers":{},"params":[{"name":"image","in":"body","type":"string","required":true,"description":"图片 dataURI 或 URL"},{"name":"width","in":"body","type":"number","required":true,"description":"目标宽度"},{"name":"height","in":"body","type":"number","required":true,"description":"目标高度"}]},{"toolName":"rotate_image","apiName":"rotate_image","desc":"将图片顺时针旋转指定角度","method":"POST","url":"http://localhost:8081/v1/image/process","headers":{},"params":[{"name":"image","in":"body","type":"string","required":true,"description":"图片 dataURI 或 URL"},{"name":"angle","in":"body","type":"number","required":true,"description":"旋转角度（度）"}]},{"toolName":"crop_image","apiName":"crop_image","desc":"按区域裁剪图片","method":"POST","url":"http://localhost:8081/v1/image/process","headers":{},"params":[{"name":"image","in":"body","type":"string","required":true,"description":"图片 dataURI 或 URL"},{"name":"x","in":"body","type":"number","required":true,"description":"左上角 X"},{"name":"y","in":"body","type":"number","required":true,"description":"左上角 Y"},{"name":"width","in":"body","type":"number","required":true,"description":"裁剪宽度"},{"name":"height","in":"body","type":"number","required":true,"description":"裁剪高度"}]}]', 'system', 'system', 1774310400000, 1774310400000 WHERE NOT EXISTS (SELECT 1 FROM `aigc_plugin` WHERE `id` = 'plugin_image_process');

-- 系统记忆库默认向量库（agent-platform.memory.vector-store-id 默认值指向此记录，维度与默认嵌入模型 1024 一致）
INSERT INTO `aigc_vector_store` (`id`, `name`, `provider`, `host`, `port`, `username`, `password`, `database_name`, `dimension`, `table_name`, `creator`, `updater`, `create_time`, `update_time`) SELECT 'vs_memory_default', '系统记忆库', 'PGVECTOR', 'localhost', 5432, 'postgres', 'postgres', 'agent-platform', 1024, 'agent_memory', 'system', 'system', 1774310400000, 1774310400000 WHERE NOT EXISTS (SELECT 1 FROM `aigc_vector_store` WHERE `id` = 'vs_memory_default');

DROP TABLE IF EXISTS `aigc_skill`;
CREATE TABLE `aigc_skill` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(100) NOT NULL COMMENT '技能标识(SKILL.md frontmatter name)，运行时作为工具名',
  `title` varchar(255) DEFAULT NULL COMMENT '技能标题',
  `description` varchar(1000) DEFAULT NULL COMMENT '技能描述',
  `version` varchar(50) DEFAULT NULL COMMENT '技能版本',
  `entry_file` varchar(255) DEFAULT 'SKILL.md' COMMENT '入口文档相对路径',
  `license` varchar(100) DEFAULT NULL COMMENT '开源协议',
  `tags` varchar(500) DEFAULT NULL COMMENT '标签,逗号分隔',
  `enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `package_size` bigint DEFAULT NULL COMMENT '原始技能包大小(字节)',
  `file_count` int DEFAULT NULL COMMENT '包内文件数量',
  `oss_object_key` varchar(500) DEFAULT NULL COMMENT '原始技能包OSS objectKey',
  `oss_filename` varchar(255) DEFAULT NULL COMMENT '原始技能包文件名',
  `local_path` varchar(500) DEFAULT NULL COMMENT '本地工作区相对路径(相对技能工作区根目录)',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Skill主表';

DROP TABLE IF EXISTS `aigc_role`;
CREATE TABLE `aigc_role` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(50) NOT NULL COMMENT '角色名称',
  `code` varchar(50) DEFAULT NULL COMMENT '角色别名',
  `description` varchar(100) DEFAULT NULL COMMENT '描述',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

DROP TABLE IF EXISTS `aigc_oss`;
CREATE TABLE `aigc_oss` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `filename` varchar(500) DEFAULT NULL COMMENT '文件存储名称',
  `original_filename` varchar(500) DEFAULT NULL COMMENT '原始文件名',
  `url` text COMMENT '文件地址',
  `path` varchar(500) DEFAULT NULL COMMENT '文件的绝对路径',
  `size` int DEFAULT NULL COMMENT '文件大小',
  `ext` varchar(50) DEFAULT NULL COMMENT '文件后缀',
  `content_type` varchar(100) DEFAULT NULL COMMENT '文件头',
  `platform` varchar(50) DEFAULT NULL COMMENT '平台',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资源文件表';

DROP TABLE IF EXISTS `aigc_role_menu`;
CREATE TABLE `aigc_role_menu` (
  `role_id` varchar(50) NOT NULL COMMENT '角色ID',
  `menu_id` varchar(50) NOT NULL COMMENT '菜单/按钮ID',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`role_id`, `menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色资源关联表';

DROP TABLE IF EXISTS `aigc_segment`;
CREATE TABLE `aigc_segment` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `index_hash` varchar(50) DEFAULT NULL COMMENT '索引Hash',
  `docs_id` varchar(50) NOT NULL COMMENT '文档ID',
  `knowledge_id` varchar(50) NOT NULL COMMENT '知识库ID',
  `enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `name` varchar(255) DEFAULT NULL COMMENT '文档名称',
  `position` int DEFAULT '0' COMMENT '索引位置',
  `content` text COMMENT '切片内容',
  `status` tinyint(1) DEFAULT NULL COMMENT '训练状态',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档切片表';

DROP TABLE IF EXISTS `aigc_user`;
CREATE TABLE `aigc_user` (
  `id` varchar(50) NOT NULL COMMENT '用户ID',
  `username` varchar(50) NOT NULL COMMENT '用户名',
  `password` varchar(100) DEFAULT NULL COMMENT '密码',
  `real_name` varchar(255) DEFAULT NULL COMMENT '真实姓名',
  `sex` varchar(10) DEFAULT NULL COMMENT '性别',
  `phone` varchar(20) DEFAULT NULL COMMENT '手机',
  `email` varchar(100) DEFAULT NULL COMMENT '邮箱',
  `avatar` mediumtext COMMENT '头像',
  `status` tinyint(1) DEFAULT '0' COMMENT '状态 0锁定 1有效',
  `dept_id` varchar(50) DEFAULT NULL COMMENT '所属部门ID',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aigc_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

DROP TABLE IF EXISTS `aigc_user_role`;
CREATE TABLE `aigc_user_role` (
  `user_id` varchar(50) NOT NULL COMMENT '用户ID',
  `role_id` varchar(50) NOT NULL COMMENT '角色ID',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`user_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联表';

DROP TABLE IF EXISTS `aigc_vector_store`;
CREATE TABLE `aigc_vector_store` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(100) DEFAULT NULL COMMENT '别名',
  `provider` varchar(100) DEFAULT NULL COMMENT '供应商',
  `host` varchar(100) DEFAULT NULL COMMENT '地址',
  `port` int DEFAULT NULL COMMENT '端口',
  `username` varchar(100) DEFAULT NULL COMMENT '用户名',
  `password` varchar(100) DEFAULT NULL COMMENT '密码',
  `database_name` varchar(100) DEFAULT NULL COMMENT '数据库名称',
  `dimension` int DEFAULT NULL COMMENT '向量维数',
  `table_name` varchar(255) DEFAULT NULL COMMENT '表名或集合名',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Embedding向量数据库配置表';

-- ----------------------------
-- Mock data for local development
-- 执行完成后可直接使用 admin / 123456 登录
-- ----------------------------

INSERT INTO `aigc_role` (`id`, `name`, `code`, `description`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('role_admin', '超级管理员', 'ADMIN', 'Agent Platform 系统内置管理员角色，拥有全部权限（内置角色，不可编辑/删除）', 'system', 'system', 1774310400000, 1774310400000),
('role_user', '普通用户', 'USER', '业务使用者：可使用智能应用、知识库与智能问数', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', '运维管理员', 'OPS', '负责模型、向量存储、技能、MCP 与数据源等基础能力运维', 'system', 'system', 1774310400000, 1774310400000),
('role_analyst', '数据分析师', 'ANALYST', '面向智能问数与数据洞察场景的分析角色', 'system', 'system', 1774310400000, 1774310400000);

-- 角色菜单授权（超级管理员为内置角色，默认拥有全部菜单，无需显式授权）
INSERT INTO `aigc_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `create_time`, `update_time`) VALUES
-- 普通用户：智能应用分组（Agent 管理、知识库、智能问数）
('role_user', 'menu_ai', 'system', 'system', 1774310400000, 1774310400000),
('role_user', 'menu_agents', 'system', 'system', 1774310400000, 1774310400000),
('role_user', 'menu_knowledges', 'system', 'system', 1774310400000, 1774310400000),
('role_user', 'menu_data_analysis', 'system', 'system', 1774310400000, 1774310400000),
-- 运维管理员：模型与能力分组（模型、向量存储、技能、MCP、数据源）
('role_ops', 'menu_model', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_models', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_vector_stores', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_skills', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_mcp', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_datasources', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_datasource_detail', 'system', 'system', 1774310400000, 1774310400000),
('role_ops', 'menu_model_monitor', 'system', 'system', 1774310400000, 1774310400000),
-- 数据分析师：智能问数 + 数据源
('role_analyst', 'menu_ai', 'system', 'system', 1774310400000, 1774310400000),
('role_analyst', 'menu_data_analysis', 'system', 'system', 1774310400000, 1774310400000),
('role_analyst', 'menu_datasources', 'system', 'system', 1774310400000, 1774310400000),
('role_analyst', 'menu_datasource_detail', 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_user` (`id`, `username`, `password`, `real_name`, `sex`, `phone`, `email`, `avatar`, `status`, `dept_id`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('user_admin', 'admin', '123456', 'Agent Platform 管理员', 'UNKNOWN', '13800138000', 'admin@agent-platform.local', 'https://api.dicebear.com/9.x/glass/svg?seed=Agent Platform', 1, NULL, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_user_role` (`user_id`, `role_id`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('user_admin', 'role_admin', 'system', 'system', 1774310400000, 1774310400000);

-- ============================================
-- 菜单数据 - 4 个一级分组，统一 4 字命名
-- ============================================

-- 分组1: 智能应用 (Catalog) - 挂载 Agent 管理、知识库与智能问数
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_ai', '智能应用', NULL, '/ai', 'agent-platform:ai:view', 'CATALOG', 10, 'lucide:layout-grid', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_agents', 'Agent管理', 'menu_ai', '/agents', 'aigc:agent:list', 'MENU', 11, 'lucide:bot-message-square', '/views/agents/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_knowledges', '知识库', 'menu_ai', '/knowledges', 'aigc:knowledge:list', 'MENU', 12, 'lucide:library-big', '/views/knowledges/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_data_analysis', '智能问数', 'menu_ai', '/data-analysis', 'aigc:data-analysis:use', 'MENU', 13, 'lucide:chart-no-axes-combined', '/views/data-analysis/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- 分组2: 图片创作 (Catalog) - 独立一级菜单，挂载图片生成与图片识别
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_studio', '图片创作', NULL, '/studio', 'aigc:studio:view', 'CATALOG', 15, 'lucide:sparkles', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_studio_image', '图片生成', 'menu_studio', '/studio/image-generation', 'aigc:studio:image', 'MENU', 14, 'lucide:image-plus', '/views/studio/image-generation/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_studio_ocr', '图片识别', 'menu_studio', '/studio/ocr', 'aigc:studio:ocr', 'MENU', 15, 'lucide:scan-text', '/views/studio/ocr/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- 分组2.5: 流程编排 (Catalog) - 工作流画布编排
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_workflow', '流程编排', NULL, '/workflow', 'aigc:workflow:view', 'CATALOG', 16, 'lucide:workflow', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_workflow_list', '工作流', 'menu_workflow', '/workflow', 'aigc:workflow:list', 'MENU', 16, 'lucide:workflow', '/views/studio/workflow/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_plugin', '插件', 'menu_workflow', '/workflow/plugins', 'aigc:plugin:list', 'MENU', 17, 'lucide:plug-zap', '/views/plugins/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES


-- 分组3: 模型与能力 (Catalog) - 合并原模型服务与知识中心，技能、MCP 归入此副菜单
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_model', '模型与能力', NULL, '/model', 'agent-platform:model:view', 'CATALOG', 20, 'lucide:cpu', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_models', '模型管理', 'menu_model', '/models', 'aigc:model:list', 'MENU', 21, 'lucide:brain-circuit', '/views/models/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_vector_stores', '向量存储', 'menu_model', '/vector-stores', 'aigc:vector-store:list', 'MENU', 22, 'lucide:database-zap', '/views/vector-stores/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_prompts', '提示词', 'menu_model', '/prompts', 'aigc:prompt:list', 'MENU', 23, 'lucide:message-square-text', '/views/prompts/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_skills', '技能管理', 'menu_model', '/skills', 'aigc:skill:list', 'MENU', 23, 'lucide:wrench', '/views/skills/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_mcp', 'MCP管理', 'menu_model', '/mcp', 'aigc:mcp:list', 'MENU', 24, 'lucide:plug-zap', '/views/mcp/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_datasources', '数据源', 'menu_model', '/datasources', 'aigc:datasource:list', 'MENU', 25, 'lucide:database', '/views/datasource/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_datasource_detail', '数据源详情', 'menu_datasources', '/datasources/:id/detail', 'aigc:datasource:list', 'MENU', 27, 'lucide:database', '/views/datasource/detail.vue', 0, 0, 0, 0, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_model_monitor', '模型监控', 'menu_model', '/model-monitor', 'aigc:monitor:model-call', 'MENU', 28, 'lucide:activity', '/views/monitor/model-call/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- 分组4: 系统管理 (Catalog)
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_permissions', '系统管理', NULL, '/permissions', 'agent-platform:permission:view', 'CATALOG', 30, 'lucide:settings', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_users', '用户管理', 'menu_permissions', '/permissions/users', 'agent-platform:user:list', 'MENU', 31, 'lucide:users', '/views/users/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_roles', '角色管理', 'menu_permissions', '/permissions/roles', 'agent-platform:role:list', 'MENU', 32, 'lucide:shield', '/views/roles/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_permission_menus', '菜单管理', 'menu_permissions', '/permissions/menus', 'agent-platform:menu:list', 'MENU', 33, 'lucide:menu-square', '/views/menus/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- ============================================
-- 初始化业务数据
-- 模型、向量存储、知识库、文档、Agent 等业务数据保持空表，
-- 由使用者在控制台自行配置；仅预置 MCP 默认数据。
-- ============================================

-- 默认 MCP 服务
INSERT INTO `aigc_mcp` (`id`, `uuid`, `name`, `mcp_json`, `cover_url`, `tags`, `authorized`, `transport`, `sse_url`, `headers`, `docker_image`, `docker_host`, `site_url`, `timeout`, `description`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('mcp_browser', 'mcp-browser-001', 'Browser MCP', '{"server":"browser","entry":"sse"}', 'https://images.unsplash.com/photo-1527443154391-507e9dc6c5cc?auto=format&fit=crop&w=600&q=80', '浏览器,搜索,网页', 1, 'SSE', 'http://127.0.0.1:8931/sse', '{"Authorization":"Bearer demo-browser"}', 'agent-platform/browser-mcp:latest', 'unix:///var/run/docker.sock', 'https://browser.agent-platform.local', 30, '提供网页浏览、页面摘要与链接抓取能力。', 'system', 'system', 1774310400000, 1774310400000),
('mcp_devops', 'mcp-devops-001', 'DevOps MCP', '{"server":"devops","entry":"http"}', 'https://images.unsplash.com/photo-1518770660439-4636190af475?auto=format&fit=crop&w=600&q=80', '运维,监控,发布', 0, 'HTTP', 'http://127.0.0.1:8940/api/mcp', '{"X-Env":"test"}', 'agent-platform/devops-mcp:latest', 'tcp://127.0.0.1:2375', 'https://ops.agent-platform.local', 20, '用于测试环境中的部署、监控与告警工具接入。', 'system', 'system', 1774310400000, 1774310400000);

-- ============================================
-- 预置 role_admin 菜单权限
-- ============================================
INSERT INTO `aigc_role_menu` (`role_id`, `menu_id`) VALUES
('role_admin', 'menu_ai'),
('role_admin', 'menu_agents'),
('role_admin', 'menu_data_analysis'),
('role_admin', 'menu_knowledges'),
('role_admin', 'menu_model'),
('role_admin', 'menu_models'),
('role_admin', 'menu_skills'),
('role_admin', 'menu_mcp'),
('role_admin', 'menu_vector_stores'),
('role_admin', 'menu_datasources'),
('role_admin', 'menu_datasource_detail'),
('role_admin', 'menu_model_monitor'),
('role_admin', 'menu_permissions'),
('role_admin', 'menu_users'),
('role_admin', 'menu_roles'),
('role_admin', 'menu_permission_menus'),
('role_admin', 'menu_studio'),
('role_admin', 'menu_studio_image'),
('role_admin', 'menu_studio_ocr'),
('role_admin', 'menu_workflow'),
('role_admin', 'menu_workflow_list');
('role_admin', 'menu_plugin');
('role_admin', 'menu_prompts');
('role_admin', 'menu_tenants');

-- ======================== S3 侧边栏重组（§4.1 按用户任务分组） ========================
UPDATE `aigc_menu` SET `name` = '智能体' WHERE `id` = 'menu_ai';
UPDATE `aigc_menu` SET `name` = '编排' WHERE `id` = 'menu_workflow';

-- 2. 新增「知识」「资源」目录
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_knowledge_group', '知识', NULL, '/knowledge-group', 'aigc:knowledge:list', 'CATALOG', 12, 'lucide:book-open', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_resources', '资源', NULL, '/resources', 'agent-platform:model:view', 'CATALOG', 14, 'lucide:boxes', 'BasicLayout', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- 3. 二级项迁移（parent_id / order_no）
UPDATE `aigc_menu` SET `parent_id` = 'menu_ai', `order_no` = 13 WHERE `id` = 'menu_prompts';            -- 提示词库 → 智能体
UPDATE `aigc_menu` SET `parent_id` = 'menu_knowledge_group', `order_no` = 12 WHERE `id` = 'menu_knowledges'; -- 知识库 → 知识
UPDATE `aigc_menu` SET `parent_id` = 'menu_resources', `order_no` = 19 WHERE `id` = 'menu_models';      -- 模型 → 资源
UPDATE `aigc_menu` SET `parent_id` = 'menu_resources', `order_no` = 20 WHERE `id` = 'menu_plugin';      -- 插件 → 资源
UPDATE `aigc_menu` SET `parent_id` = 'menu_resources', `order_no` = 21 WHERE `id` = 'menu_mcp';         -- MCP → 资源
UPDATE `aigc_menu` SET `parent_id` = 'menu_resources', `order_no` = 22 WHERE `id` = 'menu_skills';      -- 技能 → 资源
UPDATE `aigc_menu` SET `parent_id` = 'menu_resources', `order_no` = 23 WHERE `id` = 'menu_datasources'; -- 数据源 → 资源
UPDATE `aigc_menu` SET `parent_id` = 'menu_permissions', `order_no` = 31 WHERE `id` = 'menu_vector_stores'; -- 向量存储 → 系统
UPDATE `aigc_menu` SET `parent_id` = 'menu_permissions', `order_no` = 32 WHERE `id` = 'menu_model_monitor'; -- 调用监控 → 系统
UPDATE `aigc_menu` SET `parent_id` = 'menu_permissions', `order_no` = 33 WHERE `id` = 'menu_tenants';   -- 租户 → 系统

-- 4. 补齐租户菜单（存量库缺失，仅存 role_admin 孤儿授权）
DELETE FROM `aigc_menu` WHERE `id` = 'menu_tenants';
INSERT INTO `aigc_menu` (`id`, `name`, `parent_id`, `path`, `perms`, `type`, `order_no`, `icon`, `component`, `is_disabled`, `is_ext`, `is_keepalive`, `is_show`, `creator`, `updater`, `create_time`, `update_time`) VALUES
('menu_tenants', '租户管理', 'menu_permissions', '/tenants', 'aigc:tenant:list', 'MENU', 33, 'lucide:building-2', '/views/tenants/index.vue', 0, 0, 1, 1, 'system', 'system', 1774310400000, 1774310400000);

-- 5. 摘除迁空的「模型与能力」目录
DELETE FROM `aigc_role_menu` WHERE `menu_id` = 'menu_model';
DELETE FROM `aigc_menu` WHERE `id` = 'menu_model';


-- 新目录授权（role_admin 全量菜单）
INSERT INTO `aigc_role_menu` (`role_id`, `menu_id`) VALUES
('role_admin', 'menu_knowledge_group'),
('role_admin', 'menu_resources');

DROP TABLE IF EXISTS `aigc_datasource`;
CREATE TABLE `aigc_datasource` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(100) DEFAULT NULL COMMENT '数据源名称',
  `db_type` varchar(50) DEFAULT NULL COMMENT '数据库类型：MYSQL/POSTGRESQL/ORACLE/SQLSERVER',
  `host` varchar(100) DEFAULT NULL COMMENT '主机地址',
  `port` int DEFAULT NULL COMMENT '端口',
  `database_name` varchar(100) DEFAULT NULL COMMENT '数据库名',
  `url` varchar(500) DEFAULT NULL COMMENT '系统根据连接信息自动生成的连接URL',
  `username` varchar(100) DEFAULT NULL COMMENT '用户名',
  `password` varchar(255) DEFAULT NULL COMMENT '密码',
  `schema_name` varchar(100) DEFAULT NULL COMMENT 'Schema名称',
  `structure_json` longtext COMMENT '自定义表结构JSON',
  `remark` varchar(500) DEFAULT NULL COMMENT '备注',
  `enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据源配置表';

DROP TABLE IF EXISTS `aigc_workflow`;
CREATE TABLE `aigc_workflow` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(128) NOT NULL COMMENT '流程名',
  `description` varchar(512) DEFAULT NULL COMMENT '描述',
  `definition_json` longtext COMMENT 'WorkflowDefinition序列化（nodes+edges，草稿）',
  `published_definition_json` longtext COMMENT '发布快照（Agent工具执行此列）',
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/PUBLISHED/DISABLED',
  `flow_mode` tinyint DEFAULT 0 COMMENT '画布类型：0=工作流 1=对话流',
  `version` int NOT NULL DEFAULT '1' COMMENT '版本号（发布时+1）',
  `version_note` varchar(512) DEFAULT NULL COMMENT '最近一次发布的版本描述',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流定义表';

DROP TABLE IF EXISTS `aigc_workflow_run`;
CREATE TABLE `aigc_workflow_run` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `workflow_id` varchar(50) NOT NULL COMMENT '工作流ID',
  `trigger_type` varchar(16) NOT NULL COMMENT '触发来源：TEST/AGENT（预留 ASYNC_TASK/BATCH）',
  `inputs_json` longtext COMMENT '入参JSON',
  `status` varchar(16) NOT NULL COMMENT '状态：RUNNING/SUCCESS/FAILED（预留 QUEUED/CANCELED）',
  `outputs_json` longtext COMMENT '最终输出JSON',
  `node_traces_json` longtext COMMENT '逐节点轨迹数组JSON',
  `duration` bigint DEFAULT NULL COMMENT '总耗时(毫秒)',
  `total_tokens` int DEFAULT NULL COMMENT '总Token',
  `error_message` varchar(1024) DEFAULT NULL COMMENT '错误信息',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_aigc_workflow_run_workflow_id` (`workflow_id`),
  KEY `idx_aigc_workflow_run_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流运行记录表';

SET FOREIGN_KEY_CHECKS = 1;

-- 插件（一组 HTTP API 工具，供画布插件节点执行）
CREATE TABLE IF NOT EXISTS `aigc_plugin` (
  `id` varchar(50) NOT NULL COMMENT '主键',
  `name` varchar(128) NOT NULL COMMENT '插件名称',
  `description` varchar(1024) DEFAULT NULL COMMENT '插件描述',
  `icon_url` varchar(512) DEFAULT NULL COMMENT '插件图标',
  `tools_json` longtext COMMENT '工具列表JSON数组',
  `creator` varchar(100) DEFAULT NULL COMMENT '创建人',
  `updater` varchar(100) DEFAULT NULL COMMENT '更新人',
  `create_time` bigint DEFAULT NULL COMMENT '创建时间',
  `update_time` bigint DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='插件';
