package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.entity.AigcWorkflowRun;
import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcAgentService;
import cn.aip.aigc.biz.entity.AigcPlugin;
import cn.aip.aigc.biz.entity.AigcPrompt;
import cn.aip.aigc.biz.service.AigcPromptService;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.AigcPluginService;
import cn.aip.aigc.biz.service.AigcWorkflowRunService;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.runtime.WorkflowPublishService;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import cn.aip.workflow.runtime.WorkflowValidationService;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import cn.aip.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coze 工作流编辑器（flow-ui）的接口适配层 —— 全部真实数据，无 mock。
 *
 * <p>职责：把 Coze 前端的接口契约（/api/workflow_api/** 等）翻译到本平台
 * 已有的服务上（AigcWorkflowService / WorkflowPublishService /
 * WorkflowValidationService / WorkflowRuntimeService）。画布 JSON
 * （node.type 数字 ID 的 Coze 格式）直接落 aigc_workflow.definition_json，
 * 运行时经 CozeCanvasTranslator 翻译执行。
 *
 * <p>响应信封：Coze 契约 { code: 0, data, msg }（code 为数字，0 成功）。
 *
 * <p>空间语义：本平台没有 Coze 的"空间"概念，固定映射为单一默认空间
 * （id=999999，即 @coze-workflow/base 的 PUBLIC_SPACE_ID）。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class WorkflowCozeController {

    /** 公共空间 ID（对齐前端 @coze-workflow/base/constants.PUBLIC_SPACE_ID）。 */
    public static final String PUBLIC_SPACE_ID = "999999";
    /** 空间显示名。 */
    public static final String SPACE_NAME = "默认空间";
    /** 工作流默认图标（壳自托管的 Coze 图标，页头 CozAvatar 读 workflow.url）。 */
    public static final String DEFAULT_ICON = "/flow-static/icons/sub-workflow.png";

    private final AigcWorkflowService workflowService;
    private final AigcWorkflowRunService runService;
    private final AigcAgentService agentService;
    private final AigcModelService modelService;
    private final AigcPluginService pluginService;
    private final AigcPromptService promptService;
    private final WorkflowRuntimeService runtimeService;
    private final WorkflowPublishService publishService;
    private final WorkflowValidationService validationService;

    /** 试运行线程池（真异步执行，execute_id 拉取式协议）。 */
    private final ExecutorService testRunExecutor = Executors.newFixedThreadPool(4);

    /** 进行中的试运行：executeId → 运行记录 ID（本实现二者同值）。 */
    private final Map<String, String> runningRuns = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------
    // 信封
    // ------------------------------------------------------------------

    private static Map<String, Object> ok(Object data) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("code", 0);
        resp.put("data", data);
        resp.put("msg", "success");
        return resp;
    }

    // ------------------------------------------------------------------
    // 空间（平台无空间概念 → 固定默认空间）
    // ------------------------------------------------------------------

    /**
     * DeveloperApi.SpaceList —— 编辑器 boot 的 setSpaceInfo。
     * 注意：这是扁平信封（bot_space_list 在顶层，没有 data 层），与 workflow_api 不同，
     * 前端直接从响应顶层解构 bot_space_list。
     */
    @PostMapping("/space/list")
    public Map<String, Object> spaceList() {
        Map<String, Object> space = new LinkedHashMap<>();
        space.put("id", PUBLIC_SPACE_ID);
        space.put("name", SPACE_NAME);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("code", 0);
        resp.put("msg", "success");
        resp.put("bot_space_list", List.of(space));
        resp.put("has_personal_space", false);
        resp.put("team_space_num", 1);
        resp.put("max_team_space_num", 1);
        return resp;
    }

    /** playground_api 的空间接口（boot 会调，本平台无对应概念，返回空）。 */
    /**
     * GetSpaceListV2 —— 编辑器 space-store（数据库/资源库创建等）从这里拉空间列表。
     * 之前返回空对象导致 space store 为空，数据库节点创建时报 lack space_id。
     */
    @PostMapping("/playground_api/space/list")
    public Map<String, Object> playgroundSpaceList() {
        Map<String, Object> space = new LinkedHashMap<>();
        space.put("id", PUBLIC_SPACE_ID);
        space.put("name", SPACE_NAME);
        space.put("description", "");
        space.put("icon_url", "");
        space.put("space_type", 2);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bot_space_list", List.of(space));
        data.put("has_personal_space", false);
        data.put("team_space_num", 1);
        data.put("max_team_space_num", 1);
        return ok(data);
    }

    @PostMapping("/playground_api/space/save")
    public Map<String, Object> playgroundSpaceSave() {
        return ok(Map.of());
    }

    // ------------------------------------------------------------------
    // 节点注册表（真实来源：WorkflowNodeCatalog + CozeCanvasTranslator.TYPE_MAP）
    // ------------------------------------------------------------------

    /** 平台已启用节点（内部 NodeType 名）→ Coze 类型 Key + 元数据。 */
    private static List<NodeMeta> supportedNodes() {
        List<NodeMeta> nodes = new ArrayList<>();
        nodes.add(new NodeMeta("1", "Start", "开始", "工作流的起始节点，用于设定启动工作流需要的信息", "输入&输出", "#5C62FF", "start"));
        nodes.add(new NodeMeta("2", "End", "结束", "工作流的最终节点，用于返回工作流运行后的结果信息", "输入&输出", "#5C62FF", "end"));
        nodes.add(new NodeMeta("3", "LLM", "大模型", "调用大语言模型，使用变量和提示词生成回复", "", "#5C62FF", "llm"));
        nodes.add(new NodeMeta("5", "CodeRunner", "代码", "编写代码，处理输入变量来生成返回值", "业务逻辑", "#00B2B2", "code"));
        nodes.add(new NodeMeta("6", "KnowledgeRetriever", "知识库检索", "在选定的知识中，根据输入变量召回最匹配的信息，并以列表形式返回", "知识库&数据", "#FF811A", "knowledge-query"));
        nodes.add(new NodeMeta("8", "Selector", "选择器", "连接多个下游分支，按条件仅运行成立的分支，均不成立则运行“否则”分支", "业务逻辑", "#00B2B2", "if"));
        nodes.add(new NodeMeta("9", "SubWorkflow", "工作流", "集成已发布工作流，可以执行嵌套子任务", "", "#00B83E", "sub-workflow"));
        nodes.add(new NodeMeta("15", "TextProcessor", "文本处理", "用于处理多个字符串类型变量的格式", "组件", "#3071F2", "text-process"));
        nodes.add(new NodeMeta("21", "Loop", "循环", "用于通过设定循环次数和逻辑，重复执行一系列任务", "业务逻辑", "#00B2B2", "loop"));
        nodes.add(new NodeMeta("22", "IntentDetector", "意图识别", "用于用户输入的意图识别，并将其与预设意图选项进行匹配", "业务逻辑", "#00B2B2", "intent"));
        nodes.add(new NodeMeta("28", "Batch", "批处理", "通过设定批量运行次数和逻辑，运行批处理体内的任务", "业务逻辑", "#00B2B2", "batch"));
        nodes.add(new NodeMeta("32", "VariableAggregator", "变量聚合", "对多个分支的输出进行聚合处理", "业务逻辑", "#00B2B2", "variable-merge"));
        nodes.add(new NodeMeta("40", "VariableAssigner", "变量赋值", "用于给支持写入的变量赋值，包括应用变量、用户变量", "知识库&数据", "#FF811A", "variable-assign"));
        nodes.add(new NodeMeta("45", "HTTPRequester", "HTTP 请求", "用于发送API请求，从接口返回数据", "组件", "#3071F2", "http"));
        nodes.add(new NodeMeta("58", "JsonSerialization", "JSON 序列化", "用于把变量转化为JSON字符串", "组件", "#F2B600", "json-stringify"));
        nodes.add(new NodeMeta("59", "JsonDeserialization", "JSON 反序列化", "用于将JSON字符串解析为变量", "组件", "#F2B600", "json-parser"));
        nodes.add(new NodeMeta("60", "KnowledgeDeleter", "知识库删除", "用于删除知识库中的文档", "知识库&数据", "#FF811A", "knowledge-delete"));
        // —— Coze 节点全量补齐 ——
        nodes.add(new NodeMeta("31", "Comment", "注释", "用于在画布上添加说明（不参与执行）", "输入&输出", "#94a3b8", "text-process"));
        nodes.add(new NodeMeta("19", "Break", "终止循环", "立即终止当前所在的循环，跳出循环体", "业务逻辑", "#00B2B2", "code"));
        nodes.add(new NodeMeta("29", "Continue", "继续循环", "终止当前循环，执行下次循环", "业务逻辑", "#00B2B2", "code"));
        nodes.add(new NodeMeta("27", "KnowledgeIndexer", "知识库写入", "把文本写入指定知识库并触发索引", "知识库&数据", "#FF811A", "knowledge-write"));
        nodes.add(new NodeMeta("12", "DatabaseCustomSQL", "SQL 自定义", "基于数据源配置执行自定义 SQL", "数据库", "#FF811A", "database"));
        nodes.add(new NodeMeta("46", "DatabaseInsert", "新增数据", "向表添加新数据记录", "数据库", "#F2B600", "database-create"));
        nodes.add(new NodeMeta("43", "DatabaseQuery", "查询数据", "从表获取符合条件的数据", "数据库", "#F2B600", "database-query"));
        nodes.add(new NodeMeta("42", "DatabaseUpdate", "更新数据", "修改表中已存在的数据记录", "数据库", "#F2B600", "database-update"));
        nodes.add(new NodeMeta("44", "DatabaseDelete", "删除数据", "从表删除符合条件的数据记录", "数据库", "#F2B600", "database-delete"));
        nodes.add(new NodeMeta("16", "ImageGenerate", "图像生成", "调用图像生成模型，根据提示词生成图片", "组件", "#5C62FF", "llm"));
        // —— 对话流节点组（对齐 Coze 会话管理/会话历史/消息分类）——
        nodes.add(new NodeMeta("39", "CreateConversation", "创建会话", "对话流中动态创建新会话", "会话管理", "#F2B600", "message"));
        nodes.add(new NodeMeta("53", "QueryConversationList", "查询会话列表", "查询所有会话", "会话管理", "#F2B600", "message"));
        nodes.add(new NodeMeta("52", "DeleteConversation", "删除会话", "删除指定会话", "会话管理", "#F2B600", "message"));
        nodes.add(new NodeMeta("54", "QueryConversationHistory", "查询会话历史", "返回LLM可见的消息记录", "会话历史", "#F2B600", "message"));
        nodes.add(new NodeMeta("55", "CreateMessage", "创建消息", "向会话写入消息", "消息", "#F2B600", "message"));
        return nodes;
    }

    /** Coze 节点元数据（对齐 node_meta.go Categories 与前端 node-meta.ts）。 */
    private record NodeMeta(String id, String cozeKey, String name, String desc,
            String category, String color, String icon) {
    }

    /**
     * QueryWorkflowNodeTypes —— **当前工作流画布中实际包含的节点类型**（去重）。
     *
     * <p>语义注意：不是"平台支持的节点全集"。前端用它做画布依赖分析
     * （get_related-info 的引用查询、试运行的 needBot 判断——含 SubWorkflow 会
     * 要求关联 Bot）。类型必须是数字 ID 字符串（与 StandardNodeType 枚举值比较）。</p>
     */
    @PostMapping("/workflow_api/node_type")
    public Map<String, Object> nodeTypes(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        List<String> types = new ArrayList<>();
        AigcWorkflow wf = workflowService.getById(workflowId);
        if (wf != null && wf.getDefinitionJson() != null) {
            try {
                Map<String, Object> canvas = JSON.readValue(wf.getDefinitionJson(),
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() { });
                collectNodeTypes(canvas.get("nodes"), types);
            } catch (Exception ex) {
                log.warn("画布节点类型收集失败 workflowId={}", workflowId, ex);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("node_types", types);
        data.put("sub_workflow_node_types", List.of());
        data.put("nodes_properties", List.of());
        data.put("sub_workflow_nodes_properties", List.of());
        return ok(data);
    }

    /** 递归收集画布节点（含循环/批处理 blocks）的数字类型 ID，去重保序。 */
    @SuppressWarnings("unchecked")
    private static void collectNodeTypes(Object nodes, List<String> types) {
        if (!(nodes instanceof List<?> list)) {
            return;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> node) {
                Object type = node.get("type");
                if (type != null) {
                    // 画布 JSON 的 type 就是数字 ID 字符串，直接收集
                    String id = String.valueOf(type);
                    if (!types.contains(id)) {
                        types.add(id);
                    }
                }
                collectNodeTypes(node.get("blocks"), types);
            }
        }
    }

    /**
     * NodeTemplateList —— 节点面板数据（图标自托管于 /flow-static/icons/）。
     * node_type / 分类条目必须是数字 ID 字符串：前端以它为键建模板映射，
     * 并与 StandardNodeType 枚举值（'1'/'3'/'5'…）求交集，用 Go 键名会全部失配
     * 导致节点面板分类列表为空（AtomCategoryList 崩溃）。
     */
    @PostMapping("/workflow_api/node_template_list")
    public Map<String, Object> nodeTemplateList() {
        List<Map<String, Object>> templates = new ArrayList<>();
        for (NodeMeta node : supportedNodes()) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("id", node.id());
            t.put("type", Integer.valueOf(node.id()));
            t.put("name", node.name());
            t.put("desc", node.desc());
            t.put("icon_url", "/flow-static/icons/" + node.icon() + ".png");
            t.put("node_type", node.id());
            t.put("color", node.color());
            t.put("commercial_node", false);
            templates.add(t);
        }
        // 分类（对齐 node_meta.go Categories，空名 = 常用节点）
        Map<String, List<String>> categories = new LinkedHashMap<>();
        for (NodeMeta node : supportedNodes()) {
            categories.computeIfAbsent(node.category(), k -> new ArrayList<>())
                    .add(node.id());
        }
        List<Map<String, Object>> cateList = new ArrayList<>();
        categories.forEach((name, types) -> {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("name", name);
            c.put("node_type_list", types);
            cateList.add(c);
        });
        // 插件工具卡片（对齐 Coze PluginAPINode：每个插件工具一个节点卡片）
        List<Map<String, Object>> pluginApiList = new ArrayList<>();
        List<String> pluginApiIds = new ArrayList<>();
        for (AigcPlugin plugin : pluginService.lambdaQuery()
                .orderByDesc(AigcPlugin::getCreateTime).list()) {
            for (Map<String, Object> tool : toolsOf(plugin)) {
                String toolName = String.valueOf(tool.getOrDefault("toolName", ""));
                String apiId = plugin.getId() + ":" + toolName;
                Map<String, Object> card = new LinkedHashMap<>();
                card.put("plugin_id", plugin.getId());
                card.put("api_id", apiId);
                card.put("name", toolName);
                card.put("api_name", toolName);
                card.put("desc", String.valueOf(tool.getOrDefault("desc", "")));
                card.put("icon_url", plugin.getIconUrl() == null || plugin.getIconUrl().isBlank()
                        ? "/flow-static/icons/plugin.png" : plugin.getIconUrl());
                card.put("plugin_name", plugin.getName());
                card.put("node_type", "4");
                pluginApiList.add(card);
                pluginApiIds.add(apiId);
            }
        }

        Map<String, Object> pluginCategory = new LinkedHashMap<>();
        pluginCategory.put("name", "插件");
        pluginCategory.put("node_type_list", List.of());
        pluginCategory.put("plugin_api_id_list", pluginApiIds);
        cateList.add(pluginCategory);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("template_list", templates);
        data.put("cate_list", cateList);
        data.put("plugin_api_list", pluginApiList);
        data.put("plugin_category_list", List.of());
        return ok(data);
    }

    /** 解析插件工具列表 JSON（空/坏数据返回空列表）。 */
    private List<Map<String, Object>> toolsOf(AigcPlugin plugin) {
        if (plugin.getToolsJson() == null || plugin.getToolsJson().isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(plugin.getToolsJson(),
                    new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() { });
        } catch (Exception ex) {
            log.warn("插件工具 JSON 解析失败 pluginId={}", plugin.getId(), ex);
            return List.of();
        }
    }

    /**
     * GetApiDetail —— 按插件工具 ID（pluginId:toolName）返回工具详情与参数 schema。
     * 表单按 inputs 渲染「变量名 + 引用/固定值」行，outputs 渲染输出变量。
     */
    @GetMapping("/workflow_api/apiDetail")
    public Map<String, Object> apiDetail(@RequestParam("api_id") String apiId,
            @RequestParam(value = "plugin_id", required = false) String pluginId) {
        String plugin = apiId.contains(":") ? apiId.substring(0, apiId.indexOf(':')) : apiId;
        String toolName = apiId.contains(":") ? apiId.substring(apiId.indexOf(':') + 1) : "";
        AigcPlugin p = pluginService.getById(plugin);
        if (p == null) {
            throw new BizException("PLUGIN_NOT_FOUND", "插件不存在: " + pluginId);
        }
        Map<String, Object> tool = toolsOf(p).stream()
                .filter(t -> toolName.equals(String.valueOf(t.getOrDefault("toolName", ""))))
                .findFirst().orElseThrow(() -> new BizException("PLUGIN_NOT_FOUND", "插件工具不存在: " + toolName));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("apiName", toolName);
        data.put("name", toolName);
        data.put("desc", String.valueOf(tool.getOrDefault("desc", "")));
        data.put("icon", p.getIconUrl() == null || p.getIconUrl().isBlank()
                ? "/flow-static/icons/plugin.png" : p.getIconUrl());
        data.put("plugin_id", p.getId());
        data.put("api_id", apiId);
        data.put("plugin_name", p.getName());
        data.put("api_name", toolName);
        data.put("version", "0.0.1");
        data.put("updateTime", System.currentTimeMillis());
        // 工具入参 schema：表单按 name/type/required/description 渲染「变量名 + 引用/固定值」行
        data.put("inputs", tool.getOrDefault("params", List.of()));
        data.put("outputs", tool.getOrDefault("outputs", List.of(Map.of(
                "name", "output", "type", "string", "description", "工具返回结果"))));
        return ok(data);
    }

    // ------------------------------------------------------------------
    // 工作流 CRUD（真实数据：aigc_workflow）
    // ------------------------------------------------------------------

    private AigcWorkflow requireWorkflow(String id) {
        AigcWorkflow wf = workflowService.getById(id);
        if (wf == null) {
            throw new IllegalArgumentException("工作流不存在: " + id);
        }
        return wf;
    }

    /** WorkflowDetailData（数组响应）。 */
    private Map<String, Object> detailDataOf(AigcWorkflow wf) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workflow_id", wf.getId());
        data.put("name", wf.getName());
        data.put("desc", wf.getDescription());
        data.put("space_id", PUBLIC_SPACE_ID);
        data.put("url", DEFAULT_ICON);
        data.put("flow_mode", 0);
        data.put("status", "PUBLISHED".equals(wf.getStatus()) ? 2 : 1);
        data.put("schema_json", wf.getDefinitionJson());
        data.put("type", 0);
        Map<String, Object> creator = new LinkedHashMap<>();
        creator.put("self", true);
        creator.put("creator_id", wf.getUpdater() == null ? "admin" : wf.getUpdater());
        data.put("creator", creator);
        return data;
    }

    /** GetWorkflowDetail。 */
    @PostMapping("/workflow_api/workflow_detail")
    public Map<String, Object> workflowDetail(@RequestBody Map<String, Object> body) {
        List<String> ids = castStringList(body.get("workflow_ids"));
        List<Map<String, Object>> list = new ArrayList<>();
        for (String id : ids) {
            AigcWorkflow wf = workflowService.getById(id);
            if (wf != null) {
                list.add(detailDataOf(wf));
            }
        }
        return ok(list);
    }

    /** GetCanvasInfo —— 编辑器首屏画布（CanvasData）。 */
    @PostMapping("/workflow_api/canvas")
    public Map<String, Object> canvas(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        Map<String, Object> workflow = new LinkedHashMap<>();
        workflow.put("workflow_id", wf.getId());
        workflow.put("name", wf.getName());
        workflow.put("desc", wf.getDescription());
        workflow.put("space_id", PUBLIC_SPACE_ID);
        workflow.put("url", DEFAULT_ICON);
        workflow.put("flow_mode", wf.getFlowMode() == null ? 0 : wf.getFlowMode());
        workflow.put("status", "PUBLISHED".equals(wf.getStatus()) ? 2 : 1);
        workflow.put("schema_json", wf.getDefinitionJson());
        Map<String, Object> vcsData = new LinkedHashMap<>();
        vcsData.put("can_edit", true);
        vcsData.put("draft_commit_id", "draft-" + wf.getUpdateTime());
        vcsData.put("submit_commit_id", "submit-" + wf.getUpdateTime());
        vcsData.put("publish_commit_id", wf.getPublishedDefinitionJson() == null
                ? null : "publish-" + wf.getUpdateTime());
        Map<String, Object> dbData = new LinkedHashMap<>();
        dbData.put("status", "PUBLISHED".equals(wf.getStatus()) ? 2 : 1);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workflow", workflow);
        data.put("vcs_data", vcsData);
        data.put("db_data", dbData);
        data.put("is_bind_agent", false);
        data.put("workflow_version", String.valueOf(wf.getVersion() == null ? 0 : wf.getVersion()));
        return ok(data);
    }

    /** SaveWorkflow —— 真实保存草稿（自动保存走这里）。 */
    @PostMapping("/workflow_api/save")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        Object schema = body.get("schema");
        if (schema != null && !String.valueOf(schema).isBlank()) {
            wf.setDefinitionJson(String.valueOf(schema));
        }
        if (body.get("name") != null && !String.valueOf(body.get("name")).isBlank()) {
            wf.setName(String.valueOf(body.get("name")));
        }
        if (body.get("desc") != null) {
            wf.setDescription(String.valueOf(body.get("desc")));
        }
        workflowService.updateById(wf);
        // SaveWorkflowData：前端保存后会读工作流 ID 与状态回填页头
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workflow_id", wf.getId());
        data.put("name", wf.getName());
        data.put("status", "PUBLISHED".equals(wf.getStatus()) ? 2 : 1);
        data.put("schema", wf.getDefinitionJson());
        return ok(data);
    }

    /**
     * UpsertPromptResource —— LLM 节点「保存为提示词资源」落平台提示词库。
     * 有 id 走更新，无 id 新建；返回 aigc_prompt 的 ID 供编辑器回填。
     */
    @PostMapping("/playground_api/upsert_prompt_resource")
    public Map<String, Object> upsertPromptResource(@RequestBody Map<String, Object> body) {
        Map<String, Object> prompt = (Map<String, Object>) body.getOrDefault("prompt", Map.of());
        String name = String.valueOf(prompt.getOrDefault("name", ""));
        String promptText = String.valueOf(prompt.getOrDefault("prompt_text", ""));
        String promptId = String.valueOf(prompt.getOrDefault("id", ""));
        AigcPrompt entity = new AigcPrompt();
        entity.setName(name.isBlank() ? "未命名提示词" : name);
        entity.setContent(promptText);
        if (!promptId.isBlank() && promptService.getById(promptId) != null) {
            entity.setId(promptId);
            promptService.updateById(entity);
        } else {
            promptService.save(entity);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", entity.getId());
        return ok(data);
    }

    /** GetPromptResourceInfo —— 按提示词库 ID 查询（PromptResource 形状）。 */
    @GetMapping("/playground_api/get_prompt_resource_info")
    public Map<String, Object> getPromptResourceInfo(
            @org.springframework.web.bind.annotation.RequestParam("prompt_resource_id") String promptResourceId) {
        AigcPrompt prompt = promptService.getById(promptResourceId);
        Map<String, Object> resource = new LinkedHashMap<>();
        if (prompt != null) {
            resource.put("id", prompt.getId());
            resource.put("name", prompt.getName());
            resource.put("description", prompt.getDescription() == null ? "" : prompt.getDescription());
            resource.put("prompt_text", prompt.getContent() == null ? "" : prompt.getContent());
            resource.put("space_id", PUBLIC_SPACE_ID);
        }
        return ok(resource);
    }

    /** DeletePromptResource —— 删除提示词库对应记录。 */
    @PostMapping("/playground_api/delete_prompt_resource")
    public Map<String, Object> deletePromptResource(@RequestBody Map<String, Object> body) {
        String promptResourceId = String.valueOf(body.getOrDefault("prompt_resource_id", ""));
        if (!promptResourceId.isBlank()) {
            promptService.removeById(promptResourceId);
        }
        return ok(Map.of());
    }

    /**
     * LibraryResourceList —— 资源库列表（LLM 节点插件选择器数据源）。
     * res_type=6 为插件：映射平台 aigc_plugin 为 Coze ResourceInfo 结构。
     */
    @PostMapping("/plugin_api/library_resource_list")
    public Map<String, Object> libraryResourceList(@RequestBody Map<String, Object> body) {
        List<Map<String, Object>> resourceList = new ArrayList<>();
        for (AigcPlugin plugin : pluginService.lambdaQuery().orderByDesc(AigcPlugin::getCreateTime).list()) {
            Map<String, Object> resource = new LinkedHashMap<>();
            resource.put("res_id", plugin.getId());
            resource.put("res_type", 6);
            resource.put("name", plugin.getName());
            resource.put("desc", plugin.getDescription() == null ? "" : plugin.getDescription());
            resource.put("icon", plugin.getIconUrl() == null ? "" : plugin.getIconUrl());
            resource.put("creator_name", plugin.getCreator() == null ? "" : plugin.getCreator());
            resource.put("publish_status", 2);
            resource.put("space_id", PUBLIC_SPACE_ID);
            resource.put("edit_time", plugin.getUpdateTime());
            resourceList.add(resource);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resource_list", resourceList);
        data.put("cursor", "0");
        data.put("has_more", false);
        return ok(data);
    }

    /**
     * GetLLMNodeFCSettingDetail —— LLM 节点函数调用设置详情。
     * 平台暂无插件/工作流/知识库的 FC 配置，返回空映射（编辑器按空集渲染）。
     */
    @PostMapping("/workflow_api/llm_fc_setting_detail")
    public Map<String, Object> llmFcSettingDetail(@RequestBody Map<String, Object> body) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("plugin_detail_map", Map.of());
        data.put("plugin_api_detail_map", Map.of());
        data.put("workflow_detail_map", Map.of());
        data.put("dataset_detail_map", Map.of());
        return ok(data);
    }

    /**
     * GetOfficialPromptResourceList —— Playground 官方提示词资源列表。
     * 平台无官方提示词市场，返回空列表（提示词库能力由平台「提示词」菜单承担）。
     */
    @PostMapping("/playground_api/get_official_prompt_list")
    public Map<String, Object> officialPromptList(@RequestBody Map<String, Object> body) {
        return ok(List.of());
    }

    /** SubmitWorkflow —— 提交草稿版本（快照入 aigc_workflow_version，P2 完善版本 UI）。 */
    @PostMapping("/workflow_api/submit")
    public Map<String, Object> submit(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        // 提交 = 保存当前草稿并返回草稿 commit（版本历史 UI 在 P2 接 aigc_workflow_version）
        workflowService.updateById(wf);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workflow_id", wf.getId());
        data.put("space_id", PUBLIC_SPACE_ID);
        data.put("submit_commit_id", "submit-" + wf.getUpdateTime());
        data.put("need_merge", false);
        return ok(data);
    }

    /** PublishWorkflow —— 真实发布（校验 → 快照冻结 → 版本+1）。 */
    @PostMapping("/workflow_api/publish")
    public Map<String, Object> publish(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        publishService.publish(wf, String.valueOf(body.getOrDefault("desc", "工作流发布")));
        workflowService.updateById(wf);
        // PublishWorkflowData：前端以 success 判断发布结果并刷新画布
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workflow_id", wf.getId());
        data.put("publish_commit_id", "publish-" + wf.getUpdateTime());
        data.put("success", true);
        return ok(data);
    }

    /** ValidateTree —— 真实校验（复用 WorkflowValidationService）。 */
    @PostMapping("/workflow_api/validate_tree")
    public Map<String, Object> validateTree(@RequestBody Map<String, Object> body) {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        List<Map<String, Object>> errors = new ArrayList<>();
        try {
            WorkflowDefinition definition = runtimeService.parseDefinitionAny(wf.getDefinitionJson());
            definition.setId(workflowId);
            WorkflowValidationService.ValidationResult result = validationService.validate(definition);
            for (WorkflowValidationService.ValidationIssue issue : result.errors()) {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("message", issue.message());
                e.put("type", issue.level());
                errors.add(e);
            }
        } catch (Exception ex) {
            log.warn("画布解析失败 workflowId={}", workflowId, ex);
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("message", "画布解析失败，请检查流程定义");
            e.put("type", "ERROR");
            errors.add(e);
        }
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("workflow_id", workflowId);
        info.put("errors", errors);
        return ok(List.of(info));
    }

    // ------------------------------------------------------------------
    // 试运行（execute_id 拉取式协议：test_run 提交 → get_process 拉取 → cancel 取消）
    // ------------------------------------------------------------------

    /** WorkFlowTestRun —— 真实执行（复用引擎 streamRun：逐节点轨迹落库，execute_id 拉取式）。 */
    @PostMapping("/workflow_api/test_run")
    public Map<String, Object> testRun(@RequestBody Map<String, Object> body) throws Exception {
        String workflowId = String.valueOf(body.get("workflow_id"));
        AigcWorkflow wf = requireWorkflow(workflowId);
        @SuppressWarnings("unchecked")
        Map<String, Object> inputs = (Map<String, Object>) body.get("input");

        java.util.concurrent.atomic.AtomicReference<String> runIdRef = new java.util.concurrent.atomic.AtomicReference<>();
        // streamRun 自己落运行记录（含逐节点轨迹），这里只捕获 run_started 里的 runId
        testRunExecutor.submit(() -> runtimeService
                .streamRun(wf, inputs, "coze-editor", null)
                .doOnNext(evt -> {
                    try {
                        if ("run_started".equals(String.valueOf(evt.event()))) {
                            Map<String, Object> data = new com.fasterxml.jackson.databind.ObjectMapper()
                                    .readValue(evt.data(), Map.class);
                            runIdRef.set(String.valueOf(data.get("runId")));
                        }
                    } catch (Exception ignored) {
                        // 事件解析失败不影响执行
                    }
                })
                .blockLast(java.time.Duration.ofMinutes(10)));
        // run_started 在订阅时同步发出，短暂等待拿 execute_id
        for (int i = 0; i < 50 && runIdRef.get() == null; i++) {
            Thread.sleep(200);
        }
        String executeId = runIdRef.get();
        if (executeId == null) {
            throw new IllegalStateException("试运行启动失败");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("execute_id", executeId);
        data.put("workflow_id", workflowId);
        return ok(data);
    }

    /** GetWorkFlowProcess —— 按 execute_id 拉取真实执行过程（NodeResult[]，逐节点状态/耗时/出入参）。 */
    @GetMapping("/workflow_api/get_process")
    public Map<String, Object> getProcess(@RequestParam("execute_id") String executeId,
            @RequestParam(value = "sub_execute_id", required = false) String subExecuteId) {
        AigcWorkflowRun run = runService.getById(executeId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("executeId", executeId);
        if (run == null) {
            data.put("executeStatus", 3);
            data.put("reason", "执行记录不存在");
            return ok(data);
        }
        data.put("workFlowId", run.getWorkflowId());
        data.put("executeStatus", switch (run.getStatus()) {
            case "RUNNING" -> 1;
            case "SUCCESS" -> 2;
            case "FAILED" -> 3;
            case "CANCELED" -> 4;
            default -> 3;
        });
        data.put("reason", run.getErrorMessage());
        data.put("workflowExeCost", run.getDuration() == null ? "0s" : run.getDuration() + "ms");
        data.put("nodeResults", nodeResultsOf(run));
        data.put("exeHistoryStatus", 2);
        return ok(data);
    }

    /** GetNodeExecuteHistory —— 某次执行里单个节点的结果（试运行面板点节点看输入/输出）。 */
    @GetMapping("/workflow_api/get_node_execute_history")
    public Map<String, Object> nodeExecuteHistory(@RequestParam("execute_id") String executeId,
            @RequestParam("node_id") String nodeId) {
        AigcWorkflowRun run = runService.getById(executeId);
        Map<String, Object> hit = null;
        if (run != null) {
            hit = nodeResultsOf(run).stream()
                    .filter(result -> nodeId.equals(result.get("nodeId")))
                    .findFirst().orElse(null);
        }
        // data 为 null 表示该节点这次没有执行
        return ok(hit);
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** 引擎逐节点轨迹 → Coze NodeResult（状态 / 耗时 / 出入参），运行过程与节点历史共用。 */
    private static List<Map<String, Object>> nodeResultsOf(AigcWorkflowRun run) {
        List<Map<String, Object>> nodeResults = new ArrayList<>();
        if (run.getNodeTracesJson() == null) {
            return nodeResults;
        }
        try {
            List<Map<String, Object>> traces = JSON.readValue(run.getNodeTracesJson(),
                    new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() { });
            int index = 0;
            for (Map<String, Object> trace : traces) {
                Map<String, Object> node = new LinkedHashMap<>();
                node.put("nodeId", String.valueOf(trace.getOrDefault("nodeId", "")));
                node.put("NodeType", String.valueOf(trace.getOrDefault("nodeType", "")));
                node.put("NodeName", String.valueOf(trace.getOrDefault("nodeName", "")));
                node.put("nodeStatus", nodeStatusOf(String.valueOf(trace.getOrDefault("status", ""))));
                node.put("errorInfo", trace.get("errorMessage"));
                node.put("input", jsonOf(trace.get("inputs")));
                node.put("output", jsonOf(trace.get("outputs")));
                node.put("raw_output", jsonOf(trace.get("outputs")));
                Object duration = trace.get("duration");
                node.put("nodeExeCost", duration == null ? "" : duration + "ms");
                node.put("index", index++);
                nodeResults.add(node);
            }
        } catch (Exception ex) {
            log.warn("运行轨迹解析失败 runId={}", run.getId(), ex);
        }
        return nodeResults;
    }

    /** 引擎轨迹状态（RUNNING/SUCCESS/FAILED）→ Coze NodeExeStatus（1等待/2运行/3成功/4失败）。 */
    private static int nodeStatusOf(String status) {
        return switch (status) {
            case "RUNNING" -> 2;
            case "SUCCESS" -> 3;
            case "FAILED" -> 4;
            default -> 1;
        };
    }

    private static String jsonOf(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    // ------------------------------------------------------------------
    // 智能体（编辑器内「选择智能体」等场景）
    // ------------------------------------------------------------------

    /** IntelligenceApi.GetDraftIntelligenceList —— 平台真实智能体列表，按名称过滤。 */
    @PostMapping("/intelligence_api/search/get_draft_intelligence_list")
    public Map<String, Object> agentList(@RequestBody(required = false) Map<String, Object> body) {
        Object name = body == null ? null : body.get("name");
        String keyword = name == null ? "" : String.valueOf(name).trim();
        List<Map<String, Object>> list = new ArrayList<>();
        // 与平台智能体列表同一查询（按创建时间倒序）
        for (AigcAgent agent : agentService.lambdaQuery().orderByDesc(AigcAgent::getCreateTime).list()) {
            if (!keyword.isBlank()
                    && (agent.getAgentName() == null || !agent.getAgentName().contains(keyword))) {
                continue;
            }
            Map<String, Object> basicInfo = new LinkedHashMap<>();
            basicInfo.put("id", agent.getId());
            basicInfo.put("name", agent.getAgentName());
            basicInfo.put("icon_url", agent.getAvatar());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", 1); // IntelligenceType.Bot
            item.put("basic_info", basicInfo);
            list.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("intelligences", list);
        data.put("total", list.size());
        data.put("has_more", false);
        return ok(data);
    }

    /**
     * DeveloperApi.GetTypeList —— LLM 节点的模型下拉列表（平台模型管理真实数据）。
     * 只返回对话类模型（CHAT/REASONING，与平台 Agent 侧口径一致）。
     * name 用模型管理里的名称：节点保存 modelName，运行时按名称解析模型。
     */
    @PostMapping("/bot/get_type_list")
    public Map<String, Object> getTypeList(@RequestBody(required = false) Map<String, Object> body) {
        List<Map<String, Object>> modelList = new ArrayList<>();
        for (AigcModel model : modelService.lambdaQuery()
                .orderByDesc(AigcModel::getCreateTime).list()) {
            // 平台规范枚举 TEXT2TEXT 即对话模型（旧枚举 CHAT/REASONING 已归一化到它）
            String type = String.valueOf(model.getType() == null ? "" : model.getType()).toUpperCase();
            if (!"TEXT2TEXT".equals(type) && !"CHAT".equals(type) && !"REASONING".equals(type)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", model.getName());
            item.put("model_type", stableModelType(model.getId()));
            item.put("model_name", model.getModel());
            // 节点卡片/模型下拉的模型图标（平台模型暂无独立图标，统一用 LLM 图标资源）
            item.put("model_icon", "/flow-static/icons/llm.png");
            item.put("model_params", modelParamsOf(model));
            item.put("is_offline", false);
            modelList.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("model_list", modelList);
        return ok(data);
    }

    /** 由模型 ID 派生的稳定正整数（Coze 以数字标识模型，节点数据里存它）。 */
    private static long stableModelType(String id) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(("aip-model:" + id).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return crc.getValue();
    }

    /** 平台模型配置的默认参数 → Coze 模型参数面板（温度 / TopP / 最大 Token）。 */
    private static List<Map<String, Object>> modelParamsOf(AigcModel model) {
        Map<String, Object> temperature = numberParam("temperature", "温度",
                model.getTemperature() == null ? "0.7" : String.valueOf(model.getTemperature()),
                "0", "2", 1);
        Map<String, Object> topP = numberParam("top_p", "TopP",
                model.getTopP() == null ? "0.9" : String.valueOf(model.getTopP()),
                "0", "1", 1);
        Map<String, Object> maxTokens = numberParam("max_tokens", "最大 Token",
                model.getMaxToken() == null ? "4096" : String.valueOf(model.getMaxToken()),
                "1", String.valueOf(model.getMaxToken() == null ? 4096 : model.getMaxToken()), 0);
        return List.of(temperature, topP, maxTokens);
    }

    private static Map<String, Object> numberParam(String name, String label,
            String defaultVal, String min, String max, int precision) {
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("name", name);
        param.put("label", label);
        param.put("type", 1);
        param.put("min", min);
        param.put("max", max);
        param.put("precision", precision);
        param.put("default_val", Map.of("default_val", defaultVal));
        param.put("options", List.of());
        param.put("param_class", Map.of("class_id", 1));
        return param;
    }

    /** CancelWorkFlow —— 取消执行（标记取消；引擎调用本身尽力而为）。 */
    @PostMapping("/workflow_api/cancel")
    public Map<String, Object> cancel(@RequestBody Map<String, Object> body) {
        String executeId = String.valueOf(body.get("execute_id"));
        AigcWorkflowRun run = runService.getById(executeId);
        if (run != null && "RUNNING".equals(run.getStatus())) {
            run.setStatus("CANCELED");
            run.setUpdateTime(System.currentTimeMillis());
            runService.updateById(run);
        }
        runningRuns.remove(executeId);
        return ok(Map.of());
    }

    // ------------------------------------------------------------------
    // 渐进适配清单：编辑器会调用、对本平台非关键的只读接口。
    // 返回成功空数据（编辑器对这些接口失败/空数据静默降级），逐次 log 便于
    // 后续按真实需求替换为真实现。
    // ------------------------------------------------------------------

    private static final List<String> DEFERRED_PATHS = List.of(
            "/api/workflow_api/list_collaborators",
            "/api/workflow_api/close_collaborator",
            "/api/workflow_api/differences",
            "/api/workflow_api/operate_list",
            "/api/workflow_api/conflict_from",
            "/api/workflow_api/example_workflow_list",
            "/api/workflow_api/get_node_field_config",
            "/api/workflow_api/get_p90",
            "/api/workflow_api/biz_list",
            "/api/workflow_api/apiDetail",
            "/api/workflow_api/batch_get_wkprocess_io",
            "/api/workflow_api/dependency_tree",
            "/api/workflow_api/released_workflows",
            "/api/workflow_api/workflow_references",
            "/api/workflow_api/get_async_sub_process",
            "/api/workflow_api/version_list",
            "/api/workflow_api/behavior_auth",
            "/api/workflow_api/sign_url",
            "/api/workflow_api/get_llm_node_fc_setting_merged",
            "/api/workflow_api/llm_fc_setting_detail",
            "/api/playground_api/get_official_prompt_list",
            "/api/workflow_api/copy",
            // boot 期观察到的非关键外闱接口（marketplace/devops/bot 前缀）
            "/api/marketplace/product/favorite/list",
            "/api/devops/debugger/v1/coze/testcase/casedata/mget",
            "/api/bot/get_type_list_v2");

    /** 兜底（仅限上面清单内的路径，均为单段）：返回成功空数据并告警日志。 */
    @RequestMapping("/workflow_api/{unknownPath:[a-z_0-9]+}")
    public Map<String, Object> deferred(@RequestParam(required = false) Map<String, String> params,
            @RequestBody(required = false) Map<String, Object> body,
            jakarta.servlet.http.HttpServletRequest request) {
        String path = request.getRequestURI();
        if (DEFERRED_PATHS.stream().anyMatch(path::startsWith)) {
            log.info("[coze-adapter] 渐进适配：{} 返回空数据（待真实现）", path);
            return ok(Map.of());
        }
        throw new IllegalArgumentException("未知的工作流接口: " + path);
    }

    /** 渐进适配清单里 workflow_api 之外的路径（marketplace/devops/bot/plugin_api 等，GET/POST 均可能）。 */
    @RequestMapping({"/marketplace/product/favorite/list",
            "/devops/debugger/v1/coze/testcase/casedata/mget",
            "/plugin_api/get_plugin_pricing_rules_by_workflow_id"})
    public Map<String, Object> deferredOuter() {
        log.info("[coze-adapter] 渐进适配（外闱）：返回空数据");
        return ok(Map.of());
    }

    private static List<String> castStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
