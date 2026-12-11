package com.buguagaoshu.community.model;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

/**
 * 管理员操作审计日志。
 *
 * <p>封禁、角色变更、删帖恢复、系统配置等高风险操作统一落库，
 * 支持回答「谁在什么时候对什么做了什么」。
 */
@Data
@Table(value = "admin_operation_log", camelToUnderline = false)
public class AdminOperationLog {
    @Id(keyType = KeyType.Auto)
    private long id;

    private long operatorId;

    /**
     * 操作人昵称快照：用户改名或注销后仍能追溯
     */
    private String operatorName;

    /**
     * 操作类型编码，见 AdminOperationTypeEnum
     */
    private String operation;

    /**
     * 操作对象类型，例如 user / question / comment / config
     */
    private String target;

    private long targetId;

    /**
     * 操作详情（请求参数快照 / 前后值摘要）
     */
    private String detail;

    private String ip;

    /**
     * 1 成功，0 失败
     */
    private int success = 1;

    /**
     * 失败原因
     */
    private String errorMsg;

    private long createTime;
}
