package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.dto.MentionUserDto;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.MentionService;
import com.buguagaoshu.community.util.AuthUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * @提及（@用户）：输入联想与昵称解析。
 *
 * <p>两个接口的可见性不同：
 * <ul>
 *     <li>{@code /suggest} 只在编辑内容时用，要求登录；</li>
 *     <li>{@code /resolve} 是正文渲染的一部分，匿名读者也要能看到可点击的 @链接，因此公开。</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/mentions")
public class MentionApiController {

    private final MentionService mentionService;

    public MentionApiController(MentionService mentionService) {
        this.mentionService = mentionService;
    }

    /**
     * 输入框里打 @ 后的联想候选。
     */
    @GetMapping("/suggest")
    public ResultDTO<List<MentionUserDto>> suggest(
            @RequestParam(value = "keyword", defaultValue = "") String keyword,
            HttpServletRequest request) {
        User user = AuthUtil.requireUser(request);
        return ResultDTO.okOf(mentionService.suggest(keyword, user.getId(), 8));
    }

    /**
     * 把正文里的 @昵称 批量解析成用户（逗号分隔）。
     */
    @GetMapping("/resolve")
    public ResultDTO<List<MentionUserDto>> resolve(
            @RequestParam(value = "names", defaultValue = "") String names) {
        List<String> list = new ArrayList<>();
        for (String name : names.split(",")) {
            if (!name.isBlank()) {
                list.add(name.trim());
            }
        }
        return ResultDTO.okOf(mentionService.resolve(list));
    }
}
