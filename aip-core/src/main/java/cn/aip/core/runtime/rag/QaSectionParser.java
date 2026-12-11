package cn.aip.core.runtime.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * FAQ 问答对切片解析（纯逻辑，供 DocumentContentParseService 委托）。
 *
 * <p>支持 JSON 数组 / {items|data|list:[...]} 包装 / 行格式（Q: A: 或 问题： 答案：）。
 * 每条 QA 支持多个相似问：标准问片携带全部相似问，每个相似问各自成片（含同一答案）——
 * 检索命中任一相似问都能返回标准答案（对齐 Coze FAQ 多相似问语义）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
public final class QaSectionParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<Map<String, Object>>> QA_LIST_TYPE = new TypeReference<>() {
    };

    /** 问题键名兼容（标准问）。 */
    private static final List<String> QUESTION_KEYS = List.of("question", "q", "title", "ask", "标准问题", "标准问");
    /** 答案键名兼容。 */
    private static final List<String> ANSWER_KEYS = List.of("answer", "a", "content", "reply", "答案");
    /** 相似问键名兼容（数组或分号/换行分隔字符串）。 */
    private static final List<String> SIMILAR_KEYS = List.of("similar_questions", "similar", "相似问", "相似问题");

    private QaSectionParser() {
    }

    public static List<String> parse(String rawContent) {
        if (rawContent == null || rawContent.isBlank()) {
            return List.of();
        }
        List<String> fromJson = parseJson(rawContent);
        if (!fromJson.isEmpty()) {
            return fromJson;
        }
        return parseLines(rawContent);
    }

    private static List<String> parseJson(String rawContent) {
        try {
            return buildQaSections(MAPPER.readValue(rawContent, QA_LIST_TYPE));
        } catch (Exception first) {
            try {
                Map<String, Object> wrapper = MAPPER.readValue(rawContent, new TypeReference<Map<String, Object>>() {
                });
                Object items = wrapper.getOrDefault("items",
                        wrapper.getOrDefault("data", wrapper.get("list")));
                if (items instanceof List<?> rawList) {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    for (Object item : rawList) {
                        if (item instanceof Map<?, ?> itemMap) {
                            Map<String, Object> row = new java.util.LinkedHashMap<>();
                            itemMap.forEach((key, value) -> row.put(String.valueOf(key), value));
                            rows.add(row);
                        }
                    }
                    return buildQaSections(rows);
                }
                return List.of();
            } catch (Exception ex) {
                return List.of();
            }
        }
    }

    /** 每条 QA：标准问片（含相似问列表）+ 每个相似问各自成片，答案一致。 */
    private static List<String> buildQaSections(List<Map<String, Object>> rows) {
        List<String> sections = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String question = firstOf(row, QUESTION_KEYS);
            String answer = firstOf(row, ANSWER_KEYS);
            if (question == null || answer == null) {
                continue;
            }
            List<String> similarQuestions = similarOf(row);
            if (similarQuestions.isEmpty()) {
                sections.add(formatQa(question, answer));
                continue;
            }
            sections.add(formatQaWithSimilar(question, similarQuestions, answer));
            for (String similar : similarQuestions) {
                sections.add(formatQa(similar, answer));
            }
        }
        return sections;
    }

    private static List<String> parseLines(String rawContent) {
        List<String> sections = new ArrayList<>();
        String currentQuestion = null;
        StringBuilder answer = new StringBuilder();
        for (String line : rawContent.split("\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String question = linePrefix(trimmed, List.of("Q:", "Q：", "问：", "问题："));
            if (question != null) {
                if (currentQuestion != null && !answer.isEmpty()) {
                    sections.add(formatQa(currentQuestion, answer.toString().trim()));
                }
                currentQuestion = question;
                answer = new StringBuilder();
                continue;
            }
            String answerText = linePrefix(trimmed, List.of("A:", "A：", "答：", "答案："));
            if (answerText != null && currentQuestion != null) {
                answer.append(answerText);
            } else if (currentQuestion != null && !answer.isEmpty()) {
                answer.append('\n').append(trimmed);
            }
        }
        if (currentQuestion != null && !answer.isEmpty()) {
            sections.add(formatQa(currentQuestion, answer.toString().trim()));
        }
        return sections;
    }

    private static String linePrefix(String line, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (line.startsWith(prefix)) {
                return line.substring(prefix.length()).trim();
            }
        }
        return null;
    }

    private static String firstOf(Map<String, Object> row, List<String> keys) {
        for (String key : keys) {
            String value = text(row.get(key));
            if (!value.isEmpty()) {
                return value;
            }
        }
        return null;
    }

    /** 相似问：数组字段（similar_questions/similar/相似问）或字符串分号/换行分隔。 */
    private static List<String> similarOf(Map<String, Object> row) {
        for (String key : SIMILAR_KEYS) {
            Object value = row.get(key);
            if (value instanceof List<?> list) {
                List<String> items = new ArrayList<>();
                for (Object item : list) {
                    String text = text(item);
                    if (!text.isEmpty()) {
                        items.add(text);
                    }
                }
                if (!items.isEmpty()) {
                    return items;
                }
            }
            String text = text(value);
            if (!text.isEmpty()) {
                List<String> items = new ArrayList<>();
                for (String part : text.split("[;；\\n]")) {
                    if (!part.isBlank()) {
                        items.add(part.trim());
                    }
                }
                if (!items.isEmpty()) {
                    return items;
                }
            }
        }
        return List.of();
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String formatQa(String question, String answer) {
        return "问题：" + normalize(question) + "\n答案：" + normalize(answer);
    }

    private static String formatQaWithSimilar(String question, List<String> similarQuestions, String answer) {
        return "问题：" + normalize(question)
                + "\n相似问：" + String.join("、", similarQuestions.stream().map(QaSectionParser::normalize).toList())
                + "\n答案：" + normalize(answer);
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim();
    }
}
