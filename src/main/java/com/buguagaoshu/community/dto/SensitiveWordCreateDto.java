package com.buguagaoshu.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增敏感词请求。
 */
@Data
public class SensitiveWordCreateDto {

    @NotBlank(message = "敏感词不能为空")
    @Size(max = 100, message = "敏感词不能超过 100 个字符")
    private String word;
}
