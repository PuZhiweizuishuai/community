package com.buguagaoshu.community.util;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @提及（@用户）的解析规则，供通知解析、候选搜索与前端渲染共用。
 *
 * <p>统一约定：正文中形如 {@code @昵称} 的片段即为一次提及，昵称由
 * 中英文、数字、下划线、连字符组成，长度 2~20（与 users.userName 的长度上限一致）。
 * 由于昵称本身允许含空格与标点，这类昵称无法被安全地从正文中切分出来，
 * 因此它们不参与 @提及（候选列表也不展示），需要用户自行改名后使用。
 */
public final class MentionUtil {

    /** 正文中的提及片段：@ 后紧跟 2~20 个昵称字符 */
    public static final Pattern PATTERN = Pattern.compile("@([\\p{L}\\p{N}_\\-]{2,20})");

    /** 可被 @ 的昵称形态（候选搜索与渲染都按这个规则过滤） */
    public static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L}\\p{N}_\\-]{2,20}$");

    /** 单条内容最多通知的被提及人数：防止刷屏式 @ 产生通知风暴 */
    public static final int MAX_NOTIFY = 5;

    /** 单次解析最多扫描的候选昵称数量 */
    public static final int MAX_PARSE = MAX_NOTIFY * 4;

    private MentionUtil() {
    }

    /**
     * 从正文中提取被提及的昵称（去重、顺序稳定、数量有上限）。
     *
     * @return 昵称集合，未提及任何人时返回空集合
     */
    public static Set<String> extractNames(String text) {
        Set<String> names = new LinkedHashSet<>();
        if (text == null || text.isEmpty()) {
            return names;
        }
        Matcher matcher = PATTERN.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
            if (names.size() >= MAX_PARSE) {
                break;
            }
        }
        return names;
    }

    /** 昵称是否可以被 @（长度与字符集符合解析规则） */
    public static boolean isMentionable(String name) {
        return name != null && NAME_PATTERN.matcher(name).matches();
    }
}
