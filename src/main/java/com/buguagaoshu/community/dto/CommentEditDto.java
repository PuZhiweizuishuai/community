package com.buguagaoshu.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 评论限时编辑请求。
 */
@Data
public class CommentEditDto {

    @NotBlank(message = "输入内容不能为空")
    @Size(max = 5000, message = "评论内容过长")
    private String content;
}
