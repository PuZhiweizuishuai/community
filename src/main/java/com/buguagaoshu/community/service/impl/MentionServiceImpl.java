package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.dto.MentionUserDto;
import com.buguagaoshu.community.mapper.UserMapper;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.MentionService;
import com.buguagaoshu.community.util.MentionUtil;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * @提及 候选与解析实现。
 *
 * <p>两处细节：
 * <ul>
 *     <li>候选按昵称前缀匹配，前端选中后只在光标处补写「昵称剩余部分」，
 *     因此不能返回不以关键词开头的候选人；</li>
 *     <li>昵称允许含空格/标点，这类昵称无法从正文中切分出来，
 *     统一按 {@link MentionUtil#isMentionable(String)} 过滤，避免产生「看着像 @但点了没有人」的结果。</li>
 * </ul>
 */
@Service
public class MentionServiceImpl implements MentionService {

    private static final int MAX_KEYWORD_LENGTH = 20;

    private static final int MAX_RESOLVE_NAMES = 30;

    private final UserMapper userMapper;

    public MentionServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public List<MentionUserDto> suggest(String keyword, long selfId, int limit) {
        String clean = normalizeKeyword(keyword);
        List<MentionUserDto> candidates = userMapper.selectMentionCandidates(
                escapeLike(clean), selfId, Math.max(1, Math.min(limit, 10)));
        List<MentionUserDto> result = new ArrayList<>(candidates.size());
        for (MentionUserDto candidate : candidates) {
            // 前缀必须保留：前端靠它拼出完整昵称
            if (MentionUtil.isMentionable(candidate.getUserName())) {
                result.add(candidate);
            }
        }
        return result;
    }

    @Override
    public List<MentionUserDto> resolve(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String name : names) {
            String value = name == null ? "" : name.trim();
            if (MentionUtil.isMentionable(value)) {
                clean.add(value);
            }
            if (clean.size() >= MAX_RESOLVE_NAMES) {
                break;
            }
        }
        if (clean.isEmpty()) {
            return List.of();
        }
        List<User> users = userMapper.selectByUserNames(clean);
        if (users == null || users.isEmpty()) {
            return List.of();
        }
        List<MentionUserDto> result = new ArrayList<>(users.size());
        for (User user : users) {
            result.add(toDto(user));
        }
        return result;
    }

    private MentionUserDto toDto(User user) {
        MentionUserDto dto = new MentionUserDto();
        dto.setId(user.getId());
        dto.setUserId(user.getUserId());
        dto.setUserName(user.getUserName());
        dto.setHeadUrl(user.getHeadUrl());
        dto.setSimpleSelfIntroduction(user.getSimpleSelfIntroduction());
        return dto;
    }

    /** 去掉前导 @、压缩空白、按昵称长度截断 */
    private String normalizeKeyword(String keyword) {
        String clean = keyword == null ? "" : keyword.trim();
        while (clean.startsWith("@")) {
            clean = clean.substring(1);
        }
        if (clean.length() > MAX_KEYWORD_LENGTH) {
            clean = clean.substring(0, MAX_KEYWORD_LENGTH);
        }
        return clean;
    }

    /**
     * LIKE 前缀匹配的转义：昵称本身允许下划线，用户输入的 _ 必须按字面量匹配，
     * 否则会变成「任意单字符」通配。
     */
    private String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
