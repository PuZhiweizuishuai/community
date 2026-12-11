package com.buguagaoshu.community.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 投票请求体。
 *
 * @param optionIds 选择的选项 id；单选必须且只能一个，多选 1~maxChoices 个
 */
public record QuestionPollVoteDto(
        @NotEmpty(message = "请选择投票选项")
        @Size(max = 20, message = "选择的选项过多")
        List<Long> optionIds) {
}
