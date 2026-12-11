package cn.aip.common.core.crypto;

/**
 * 响应脱敏与更新保留 — 密钥类字段不回传完整值，更新时掩码/空值保留原值。
 */
public final class SecretMasker {

    /** 响应中的掩码值。 */
    public static final String MASK = "******";

    private SecretMasker() {
    }

    /** 出参脱敏：非空值替换为掩码。 */
    public static String mask(String secret) {
        return secret == null || secret.isBlank() ? secret : MASK;
    }

    /** 入参保留：掩码/空白视为「不修改」，返回库中原值。 */
    public static String resolveIncoming(String incoming, String existing) {
        if (incoming == null || incoming.isBlank() || MASK.equals(incoming)) {
            return existing;
        }
        return incoming;
    }
}
