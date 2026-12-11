-- S3 信息架构：侧边栏按用户任务重组（docs/specs/2026-12-10-frontend-ux-redesign-v2.md §4.1）
-- 目标分组：工作台(前端 /explore 升级) → 智能体 → 知识 → 资源 → 编排 → 图片创作 → 系统
-- 已装库执行本文件；新装库直接执行 agent-platform.sql（已含同段）。
-- 原则：只动 parent_id / order_no / 名称，不迁移 URL path（收藏夹/外链不受影响）。

-- 1. 一级目录改名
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
