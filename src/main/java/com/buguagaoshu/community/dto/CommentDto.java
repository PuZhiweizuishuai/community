package com.buguagaoshu.community.dto;

import com.buguagaoshu.community.model.User;
import lombok.Data;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-28 22:12
 * 向用户发送评论数据
 */
@Data
public class CommentDto {
    /**
     * 评论 id
     */
    private long commentId;

    /**
     * 评论所存在的问题
     */
    private long questionId;

    /**
     * 父级评论
     * */
    private long parentCommentId;

    /**
     * 评论目标 id
     */
    private long parentId;

    /**
     * 评论类型
     */
    private int type;

    /**
     * 评论人
     */
    private long commentator;

    /**
     * 内容
     */
    private String content;

    /**
     * 点赞数
     */
    private long likeCount;

    /**
     * 评论回复数
     */
    private long commentCount;

    /**
     * 创建时间（毫秒时间戳，展示格式由前端决定）
     */
    private long createTime;

    /**
     * 修改时间（毫秒时间戳，展示格式由前端决定）
     */
    private long modifiedTime;

    /**
     * 是否被作者编辑过：1 是（前端展示「已编辑」标记）
     */
    private int edited;

    /** 是否置顶：1 置顶，0 普通（前端据此展示置顶标记与「取消置顶」入口） */
    private int isTop;

    private User user;

    private String targetName;

    private String targetUrl;

    /**
     * 审核状态：0 待审核，1 已通过，2 未通过
     */
    private int reviewStatus = 1;

    private String reviewReason;
}
