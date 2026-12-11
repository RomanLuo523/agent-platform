package cn.aip.common.core.crypto;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 敏感字段 AES 透明加解密 TypeHandler。
 *
 * <p>写入自动加密、读取自动解密（存量明文读路径回退原文）。
 * 使用方需在实体字段上标注 {@code @TableField(typeHandler = AesSecretTypeHandler.class)}
 * 且类上 {@code @TableName(autoResultMap = true)}。
 */
public class AesSecretTypeHandler extends BaseTypeHandler<String> {

    private static SecretCipherService cipher;

    /** 由 SecretCipherService 构造器注入；测试可直接 setter。 */
    public static void setCipher(SecretCipherService service) {
        cipher = service;
    }

    private static SecretCipherService cipherOf() {
        return cipher;
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        SecretCipherService service = cipherOf();
        ps.setString(i, service == null ? parameter : service.encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        SecretCipherService service = cipherOf();
        String value = rs.getString(columnName);
        return value == null || service == null ? value : service.decrypt(value);
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        SecretCipherService service = cipherOf();
        String value = rs.getString(columnIndex);
        return value == null || service == null ? value : service.decrypt(value);
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        SecretCipherService service = cipherOf();
        String value = cs.getString(columnIndex);
        return value == null || service == null ? value : service.decrypt(value);
    }
}
