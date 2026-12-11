package cn.aip.workflow.nodes;

/**
 * 参数定义 — 节点的输入/输出参数。
 *
 * <p>输入参数的取值有两种来源，二者互斥：
 * <ul>
 *   <li>字面量：{@link #defaultValue}，节点自身的配置值</li>
 *   <li>引用：{@link #upstreamRef}，格式 {@code 上游节点ID.输出参数名}</li>
 * </ul>
 */
public class ParamDef {

    private String name;
    private ParamType paramType;
    private String description;
    private boolean required;
    private Object defaultValue;
    private String upstreamRef;

    public enum ParamType { STRING, INTEGER, NUMBER, BOOLEAN, OBJECT, ARRAY, FILE, IMAGE }

    public ParamDef() {
    }

    public ParamDef(String name, ParamType paramType) {
        this.name = name;
        this.paramType = paramType;
    }

    /** 工厂快捷方法。 */
    public static ParamDef of(String name, ParamType paramType, boolean required, String description) {
        return new ParamDef(name, paramType).setRequired(required).setDescription(description);
    }

    public String getName() { return name; }
    public ParamDef setName(String name) { this.name = name; return this; }
    public ParamType getParamType() { return paramType; }
    public ParamDef setParamType(ParamType paramType) { this.paramType = paramType; return this; }
    public String getDescription() { return description; }
    public ParamDef setDescription(String description) { this.description = description; return this; }
    public boolean isRequired() { return required; }
    public ParamDef setRequired(boolean required) { this.required = required; return this; }
    public Object getDefaultValue() { return defaultValue; }
    public ParamDef setDefaultValue(Object defaultValue) { this.defaultValue = defaultValue; return this; }
    public String getUpstreamRef() { return upstreamRef; }
    public ParamDef setUpstreamRef(String upstreamRef) { this.upstreamRef = upstreamRef; return this; }
}