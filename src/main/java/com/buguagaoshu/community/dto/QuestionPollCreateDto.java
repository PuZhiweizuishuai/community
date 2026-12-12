package com.buguagaoshu.community.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发布 / 编辑问题时的投票设置（可选，不传或 null 表示普通帖子）。
 */
@Data
public class QuestionPollCreateDto {

    /** 投票标题，不填则展示为「投票」 */
    @Size(max = 100, message = "投票标题不能超过 100 个字符")
    private String title;

    /** 0 单选，1 多选 */
    @Min(value = 0, message = "投票方式不正确")
    @Max(value = 1, message = "投票方式不正确")
    private Integer selectionMode = 0;

    /** 多选时最多可选数量；单选会被服务端强制为 1 */
    @Min(value = 1, message = "最多可选数量至少为 1")
    @Max(value = 20, message = "最多可选数量不能超过 20")
    private Integer maxChoices = 1;

    /** 截止时间（毫秒时间戳），0 或不传表示不限时间 */
    @PositiveOrZero(message = "截止时间不合法")
    private Long endTime = 0L;

    /** 0 直接可见结果，1 投票后可见 */
    @Min(value = 0, message = "结果可见范围不正确")
    @Max(value = 1, message = "结果可见范围不正确")
    private Integer resultVisibility = 0;

    /** 选项文案，2~20 个、互不重复、每个不超过 100 字 */
    @Size(min = 2, max = 20, message = "投票需要 2~20 个选项")
    private List<@NotBlank(message = "选项内容不能为空")
            @Size(max = 100, message = "单个选项不能超过 100 个字符") String> options;
}
