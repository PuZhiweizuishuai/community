package com.buguagaoshu.community.dto;

import lombok.Data;

/**
 * @提及 候选 / 解析结果：只暴露「头像 + 昵称 + 主页地址」所需的最小字段，
 * 不含邮箱等敏感信息。
 */
@Data
public class MentionUserDto {

    /** 用户主键：前端拼 /user/{id}，也是站内唯一的用户标识 */
    private long id;

    /** 登录账号：仅用于候选列表里展示「@账号」，不再出现在链接里 */
    private String userId;

    /** 昵称，即正文中 @ 后面要写的文本 */
    private String userName;

    private String headUrl;

    /** 一句话介绍，用于候选列表辅助识别同类昵称 */
    private String simpleSelfIntroduction;
}
