package cn.aip.core.chat.service.impl;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.datasource.entity.AigcDatasource;
import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.common.exception.BizException;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import cn.aip.core.chat.model.protocol.OpenAiChatCompletionChunk;
import cn.aip.core.chat.model.request.DataAnalysisRequest;
import cn.aip.core.chat.model.response.DataAnalysisCatalogItem;
import cn.aip.core.chat.service.DataAnalysisService;
import cn.aip.core.chat.support.DataAnalysisChartBuilder;
import cn.aip.datasource.model.DataQueryResult;
import cn.aip.datasource.model.DatabaseStructure;
import cn.aip.datasource.model.TableStructure;
import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.core.support.CoreErrorCode;
import cn.aip.datasource.model.ColumnStructure;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.HashSet;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 智能问数服务（NL2SQL → 只读执行 → 表格/图表事件流）。
 *
 * <p>链路：目录（数据源+表清单）→ 选中表结构作为 Schema 上下文 →
 * LLM 流式生成 SQL（增量转发给前端）→ 只读执行 → analysis.table /
 * analysis.echart 事件。图表配置由 DataAnalysisChartBuilder 生成。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DataAnalysisServiceImpl implements DataAnalysisService {

    private static final String NL2SQL_SYSTEM = """
            你是数据分析 SQL 专家。根据用户问题与给定表结构生成 MySQL 查询语句。
            规则：
            1. 只允许一条 SELECT 语句，禁止任何写操作或破坏性语句；
            2. 只能使用给定表与字段，不要臆造表名/列名；
            3. 聚合、分组、排序、限制行数按问题需要使用（TOP 类问题默认 LIMIT 10）；
            4. 只输出 SQL 本身，可放在 ```sql 代码块中，不要任何解释文字。""";

    private final AigcDatasourceService aigcDatasourceService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;
    private final DataAnalysisChartBuilder chartBuilder;
    private final ObjectMapper objectMapper;

    @Override
    public List<DataAnalysisCatalogItem> listCatalog() {
        List<DataAnalysisCatalogItem> catalog = new ArrayList<>();
        for (AigcDatasource datasource : aigcDatasourceService.lambdaQuery()
                .orderByDesc(AigcDatasource::getCreateTime).list()) {
            List<DataAnalysisCatalogItem.TableItem> tables = new ArrayList<>();
            try {
                DatabaseStructure structure = aigcDatasourceService.introspect(datasource.getId());
                for (TableStructure table : structure.tables()) {
                    tables.add(new DataAnalysisCatalogItem.TableItem(
                            table.tableName(),
                            table.tableName(),
                            table.tableComment() == null ? "" : table.tableComment(),
                            table.columns() == null ? 0 : table.columns().size()));
                }
            } catch (Exception ex) {
                log.warn("数据源表结构内省失败，目录中该库无表，datasourceId={}：{}",
                        datasource.getId(), ex.getMessage());
            }
            catalog.add(new DataAnalysisCatalogItem(
                    datasource.getId(),
                    datasource.getName() == null ? datasource.getId() : datasource.getName(),
                    datasource.getDbType(),
                    tables));
        }
        return catalog;
    }

    @Override
    public Flux<ServerSentEvent<String>> stream(DataAnalysisRequest request) {
        if (request == null
                || request.getDatasourceId() == null || request.getDatasourceId().isBlank()
                || request.getQuestion() == null || request.getQuestion().isBlank()) {
            return Flux.error(new BizException(cn.aip.core.support.CoreErrorCode.INVALID_CHAT_REQUEST));
        }
        // 事件经 Sinks 发布（LLM 流式增量 + 表格/图表），与既有 SSE 信封一致
        Sinks.Many<OpenAiChatCompletionChunk> sink = Sinks.many().unicast().onBackpressureBuffer();
        // 链路在订阅时后台执行，LLM 增量实时经 sink 发射（订阅线程不阻塞容器线程）
        return Flux.<ServerSentEvent<String>>create(sseSink -> {
            java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean(false);
            sink.asFlux()
                    .map(chunk -> ServerSentEvent.<String>builder().data(toJson(chunk)).build())
                    .subscribe(
                            sseSink::next,
                            err -> sseSink.error(err),
                            () -> {
                                if (completed.compareAndSet(false, true)) {
                                    sseSink.complete();
                                }
                            });
            try {
                executionChunks(request, sink);
            } catch (Exception ex) {
                sink.tryEmitNext(errorChunk(ex.getMessage() == null ? "执行失败" : ex.getMessage()));
                sink.tryEmitComplete();
            } finally {
                if (completed.compareAndSet(false, true)) {
                    sseSink.complete();
                }
            }
        }).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic())
                .concatWith(Flux.just(ServerSentEvent.<String>builder().data("[DONE]").build()));
    }

    /** 同步执行链路：SQL 生成（流式增量入 sink）→ 只读执行 → 表格/图表事件。 */
    private void executionChunks(DataAnalysisRequest request,
                                 Sinks.Many<OpenAiChatCompletionChunk> sink) {
        try {
            // 1. 选中表的 Schema 上下文
            DatabaseStructure structure = aigcDatasourceService.introspect(request.getDatasourceId());
            StringBuilder schema = new StringBuilder();
            for (TableStructure table : structure.tables()) {
                if (!new HashSet<>(request.getTableNames()).contains(table.tableName())) {
                    continue;
                }
                schema.append("表 ").append(table.tableName());
                if (table.tableComment() != null && !table.tableComment().isBlank()) {
                    schema.append("（").append(table.tableComment()).append("）");
                }
                schema.append("：\n");
                for (ColumnStructure column : table.columns()) {
                    schema.append("  - ").append(column.name()).append(' ')
                            .append(column.type());
                    if (column.comment() != null && !column.comment().isBlank()) {
                        schema.append("（").append(column.comment()).append('）');
                    }
                    schema.append('\n');
                }
                schema.append('\n');
            }

            // 2. LLM 流式生成 SQL（增量转发）
            AigcModel model = aigcModelService.lambdaQuery()
                    .eq(AigcModel::getType, "TEXT2TEXT")
                    .orderByDesc(AigcModel::getCreateTime)
                    .last("LIMIT 1")
                    .one();
            if (model == null) {
                throw new BizException(cn.aip.core.support.CoreErrorCode.MODEL_NOT_FOUND);
            }
            StreamingChatModel chatModel = springAiModelFactory.getStreamingChatModel(model, agentOf(model), "DATA_ANALYSIS");
            List<Message> messages = List.of(
                    new SystemMessage(NL2SQL_SYSTEM + "\n\n给定表结构：\n" + schema),
                    new UserMessage(request.getQuestion()));
            StringBuilder sqlText = new StringBuilder();
            chatModel.stream(new Prompt(messages))
                    .doOnNext(response -> {
                        if (response.getResult() != null && response.getResult().getOutput() != null) {
                            String text = response.getResult().getOutput().getText();
                            if (text != null && !text.isEmpty()) {
                                sqlText.append(text);
                                sink.tryEmitNext(deltaChunk(text));
                            }
                        }
                    })
                    .blockLast(Duration.ofMinutes(3));

            // 3. 提取并只读执行
            String sql = extractSql(sqlText.toString());
            Set<String> allowedTables = new HashSet<>(request.getTableNames());
            DataQueryResult queryResult =
                    aigcDatasourceService.executeReadOnlyQuery(request.getDatasourceId(), sql, allowedTables);

            // 4. 表格事件
            sink.tryEmitNext(tableEvent(request.getQuestion(), sql, queryResult));

            // 5. 图表事件（无合适图表类型时为空，跳过）
            Map<String, Object> chart = chartBuilder.build("auto", request.getQuestion(), queryResult);
            if (chart != null && !chart.isEmpty()) {
                sink.tryEmitNext(chartEvent(request.getQuestion(), chart));
            }
            sink.tryEmitComplete();
        } catch (Exception ex) {
            log.warn("智能问数执行失败：{}", ex.getMessage());
            sink.tryEmitNext(errorChunk(ex.getMessage() == null ? "执行失败" : ex.getMessage()));
            sink.tryEmitComplete();
        }
    }

    // ---- 事件组装（OpenAI chunk 信封 + delta.event 自定义事件，与前端解析契约一致）----

    private OpenAiChatCompletionChunk deltaChunk(String content) {
        Map<String, Object> delta = new LinkedHashMap<>();
        delta.put("content", content);
        return chunkOf(delta, null);
    }

    private OpenAiChatCompletionChunk tableEvent(String title, String sql, DataQueryResult result) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("name", "analysis.table");
        event.put("title", title);
        event.put("sql", sql);
        event.put("columns", result.columns());
        event.put("row_count", result.rows().size());
        event.put("rows", result.rows());
        return chunkOf(new LinkedHashMap<>(Map.of("event", event)), null);
    }

    private OpenAiChatCompletionChunk chartEvent(String title, Map<String, Object> chart) {
        Map<String, Object> event = new LinkedHashMap<>(chart);
        event.put("name", "analysis.echart");
        event.put("title", title);
        return chunkOf(new LinkedHashMap<>(Map.of("event", event)), null);
    }

    private OpenAiChatCompletionChunk errorChunk(String message) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("name", "error");
        event.put("message", message);
        return chunkOf(new LinkedHashMap<>(Map.of("event", event)), "error");
    }

    private OpenAiChatCompletionChunk chunkOf(Map<String, Object> delta, String finishReason) {
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("index", 0);
        choice.put("delta", delta);
        choice.put("finish_reason", finishReason);
        Map<String, Object> chunk = new LinkedHashMap<>();
        chunk.put("id", "data-analysis-" + java.util.UUID.randomUUID());
        chunk.put("object", "chat.completion.chunk");
        chunk.put("created", System.currentTimeMillis() / 1000);
        chunk.put("model", "data-analysis");
        chunk.put("choices", List.of(choice));
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                    toJson(chunk), OpenAiChatCompletionChunk.class);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    /** 从 LLM 输出提取 SQL：剥代码块围栏，取首条 SELECT。 */
    private String extractSql(String text) {
        if (text == null || text.isBlank()) {
            throw new BizException(cn.aip.core.support.CoreErrorCode.CHAT_RUNTIME_ERROR);
        }
        String normalized = text.trim();
        java.util.regex.Matcher fence = java.util.regex.Pattern
                .compile("```(?:sql)?\\s*([\\s\\S]*?)```", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(normalized);
        String candidate = fence.find() ? fence.group(1).trim() : normalized;
        int selectIndex = candidate.toUpperCase().indexOf("SELECT");
        if (selectIndex < 0) {
            throw new BizException(cn.aip.core.support.CoreErrorCode.CHAT_RUNTIME_ERROR.code(),
                    "模型未生成有效 SQL：" + tail(normalized, 120));
        }
        return candidate.substring(selectIndex).trim();
    }

    private String tail(String text, int max) {
        return text.length() <= max ? text : text.substring(text.length() - max);
    }

    /** 数据分析场景的 agent 占位（模型工厂按模型配置构建，agent 仅承载生成参数）。 */
    private cn.aip.aigc.biz.entity.AigcAgent agentOf(AigcModel model) {
        cn.aip.aigc.biz.entity.AigcAgent agent = new cn.aip.aigc.biz.entity.AigcAgent();
        agent.setId("data-analysis");
        agent.setReasoningModelId(model.getId());
        return agent;
    }
}
