package cn.aip.core.runtime.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** FAQ 多相似问解析自检。 */
class QaSectionParserTest {

    @Test
    void parsesSimilarQuestionsFromJsonArray() {
        String json = "[{\"question\":\"怎么退款？\",\"similar_questions\":[\"如何申请退款\",\"退款流程是什么\"],\"answer\":\"在订单页申请\"}]";
        List<String> sections = QaSectionParser.parse(json);
        // 标准问片 + 2 个相似问片 = 3
        assertThat(sections).hasSize(3);
        assertThat(sections.get(0)).startsWith("问题：怎么退款？").contains("相似问：").contains("答案：在订单页申请");
        assertThat(sections.get(1)).startsWith("问题：如何申请退款").contains("答案：在订单页申请");
        assertThat(sections.get(2)).startsWith("问题：退款流程是什么").contains("答案：在订单页申请");
    }

    @Test
    void supportsLegacyKeysAndStringSeparatedSimilar() {
        String json = "[{\"q\":\"怎么退货\",\"similar\":\"退货流程；如何退货\",\"content\":\"7 天无理由\"}]";
        List<String> sections = QaSectionParser.parse(json);
        assertThat(sections).hasSize(3);
        assertThat(sections.get(0)).contains("问题：怎么退货").contains("退货流程、如何退货");
    }

    @Test
    void qaWithoutSimilarYieldsSingleSection() {
        List<String> sections = QaSectionParser.parse("[{\"question\":\"Q1\",\"answer\":\"A1\"}]");
        assertThat(sections).hasSize(1);
        assertThat(sections.get(0)).isEqualTo("问题：Q1\n答案：A1");
    }

    @Test
    void parsesLineFormat() {
        String content = "Q: 怎么改密码\nA: 在设置页修改\nQ: 怎么注销\nA: 联系客服";
        List<String> sections = QaSectionParser.parse(content);
        assertThat(sections).hasSize(2);
        assertThat(sections.get(0)).contains("怎么改密码").contains("在设置页修改");
    }

    @Test
    void wrapperAndGarbageHandled() {
        assertThat(QaSectionParser.parse("{\"items\":[{\"question\":\"Q\",\"answer\":\"A\"}]}"))
                .hasSize(1);
        assertThat(QaSectionParser.parse("not-json")).isEmpty();
        assertThat(QaSectionParser.parse(null)).isEmpty();
    }
}
