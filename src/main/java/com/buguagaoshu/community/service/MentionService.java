package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.MentionUserDto;

import java.util.Collection;
import java.util.List;

/**
 * @提及 的候选联想与昵称解析。
 *
 * <p>渲染侧的逻辑：正文里写的是「@昵称」，读者点击时应跳到对方主页，
 * 而主页地址按 userId（登录 ID）而不是昵称，所以前端需要一次「昵称 → userId」的解析。
 */
public interface MentionService {

    /**
     * 输入框里打 @ 时的联想候选：昵称前缀匹配，按粉丝数排序。
     *
     * @param keyword 已输入的昵称前缀（可为空，为空时给出热门用户）
     * @param selfId  当前用户，候选人里排除自己
     * @param limit   最大条数
     */
    List<MentionUserDto> suggest(String keyword, long selfId, int limit);

    /**
     * 把正文里出现的昵称批量解析成用户信息（用于渲染 @链接）。
     *
     * @return 命中的用户，未注册的昵称不会出现在结果里
     */
    List<MentionUserDto> resolve(Collection<String> names);
}
