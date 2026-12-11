package cn.aip.core.runtime;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Agent metaJson 解析自检：召回开关、上下文变量与 Prompt 渲染。
 */
class AgentMetaSupportTest {

    @Test
    void recallEnabledDefaultsTrueForNullOrMissing() {
        assertThat(AgentMetaSupport.recallEnabled(null)).isTrue();
        assertThat(AgentMetaSupport.recallEnabled("")).isTrue();
        assertThat(AgentMetaSupport.recallEnabled("not-json")).isTrue();
        assertThat(AgentMetaSupport.recallEnabled("{\"welcomeMessage\":\"hi\"}")).isTrue();
    }

    @Test
    void recallEnabledHonorsExplicitFlag() {
        assertThat(AgentMetaSupport.recallEnabled("{\"enableRecall\":false}")).isFalse();
        assertThat(AgentMetaSupport.recallEnabled("{\"enableRecall\":true}")).isTrue();
    }

    @Test
    void contextVariablesParsesListAndFiltersBlankNames() {
        List<AgentMetaSupport.AgentContextVariable> vars = AgentMetaSupport.contextVariables(
                "{\"contextVariables\":["
                        + "{\"name\":\"city\",\"description\":\"用户城市\",\"defaultValue\":\"北京\"},"
                        + "{\"name\":\"  \",\"description\":\"忽略\"},"
                        + "{\"name\":\"lang\"}"
                        + "]}");
        assertThat(vars).hasSize(2);
        assertThat(vars.get(0).name()).isEqualTo("city");
        assertThat(vars.get(0).description()).isEqualTo("用户城市");
        assertThat(vars.get(0).defaultValue()).isEqualTo("北京");
        assertThat(vars.get(1).name()).isEqualTo("lang");
        assertThat(vars.get(1).description()).isEmpty();
    }

    @Test
    void contextVariablesEmptyForNullOrInvalid() {
        assertThat(AgentMetaSupport.contextVariables(null)).isEmpty();
        assertThat(AgentMetaSupport.contextVariables("not-json")).isEmpty();
        assertThat(AgentMetaSupport.contextVariables("{\"contextVariables\":\"oops\"}")).isEmpty();
    }

    @Test
    void renderContextVariablesEmptyWhenNoVariables() {
        assertThat(AgentMetaSupport.renderContextVariables(List.of(), Map.of())).isEmpty();
        assertThat(AgentMetaSupport.renderContextVariables(null, null)).isEmpty();
    }

    @Test
    void renderContextVariablesPrefersRuntimeValueOverDefault() {
        List<AgentMetaSupport.AgentContextVariable> vars = List.of(
                new AgentMetaSupport.AgentContextVariable("city", "用户城市", "北京"));
        String rendered = AgentMetaSupport.renderContextVariables(vars, Map.of("city", "上海"));
        assertThat(rendered)
                .contains("city")
                .contains("用户城市")
                .contains("上海")
                .doesNotContain("北京");
    }

    @Test
    void renderContextVariablesFallsBackToDefaultAndOmitsBlankValue() {
        List<AgentMetaSupport.AgentContextVariable> vars = List.of(
                new AgentMetaSupport.AgentContextVariable("city", "用户城市", "北京"),
                new AgentMetaSupport.AgentContextVariable("lang", "", ""));
        String rendered = AgentMetaSupport.renderContextVariables(vars, null);
        assertThat(rendered).contains("北京").contains("lang").contains("用户城市");
    }
}
