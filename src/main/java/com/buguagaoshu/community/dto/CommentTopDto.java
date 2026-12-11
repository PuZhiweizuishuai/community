package com.buguagaoshu.community.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 评论置顶请求体。
 *
 * @param top true 置顶，false 取消置顶
 */
public record CommentTopDto(@NotNull(message = "缺少置顶状态") Boolean top) {
}
