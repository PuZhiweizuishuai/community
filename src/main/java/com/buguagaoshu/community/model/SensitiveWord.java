package com.buguagaoshu.community.model;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

/**
 * 内容安全敏感词。
 *
 * <p>词库由后台维护，命中后内容不直接拒绝，而是转入人工审核（机审转人审），
 * 避免误杀正常讨论。
 */
@Data
@Table(value = "sensitive_words", camelToUnderline = false)
public class SensitiveWord {
    @Id(keyType = KeyType.Auto)
    private long id;

    /**
     * 敏感词，统一按小写存储，匹配时忽略大小写
     */
    private String word;

    /**
     * 创建人（管理员）ID
     */
    private long createBy;

    private long createTime;
}
