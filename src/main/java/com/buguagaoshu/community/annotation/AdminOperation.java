package com.buguagaoshu.community.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理员高风险操作审计标记。
 *
 * <p>标注在后台接口方法上，由 {@code AdminOperationAspect} 统一落库：
 * 操作人、操作类型、目标对象、请求参数摘要、IP、结果与时间。
 *
 * <p>只标注「封禁/角色/删帖恢复/系统配置」这类需要事后追责的写操作，
 * 普通查询不记录，避免审计表被无用数据淹没。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminOperation {

    /**
     * 操作类型编码，例如 ban_user / update_user_roles / save_system_config
     */
    String value();

    /**
     * 操作对象类型，例如 user / question / comment / config
     */
    String target() default "";

    /**
     * 目标 ID 所在的方法参数下标；-1 表示不记录具体目标 ID
     */
    int targetIdIndex() default -1;
}
