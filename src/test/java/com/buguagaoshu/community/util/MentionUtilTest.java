package com.buguagaoshu.community.util;

import com.buguagaoshu.community.enums.NotificationTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MentionUtilTest {

    @Test
    void extractNamesSupportsChineseAndMixedNames() {
        Set<String> names = MentionUtil.extractNames("@蒲致威 和 @SmokeTest 都提一下，@dev_01 也在");
        assertEquals(List.of("蒲致威", "SmokeTest", "dev_01"), List.copyOf(names));
    }

    @Test
    void extractNamesIgnoresEmailAndSingleCharacter() {
        // 邮箱里的 @ 前面是字母，不是提及；@ 后面只有一个字符也不构成昵称
        assertTrue(MentionUtil.extractNames("mail me at a@b.com and @x here").isEmpty());
        assertEquals(Set.of(), MentionUtil.extractNames(""));
        assertEquals(Set.of(), MentionUtil.extractNames(null));
    }

    @Test
    void extractNamesIsBounded() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            text.append("@user").append(i).append(' ');
        }
        // 一次内容最多解析有限数量的昵称，避免刷屏式 @ 触发大量查询
        assertEquals(MentionUtil.MAX_PARSE, MentionUtil.extractNames(text.toString()).size());
    }

    @Test
    void isMentionableRejectsNamesThatCannotBeSplit() {
        assertTrue(MentionUtil.isMentionable("蒲致威"));
        assertTrue(MentionUtil.isMentionable("dev_01-x"));
        // 含空格/标点、过短或过长的昵称无法从正文中切分出来
        assertFalse(MentionUtil.isMentionable("张 三"));
        assertFalse(MentionUtil.isMentionable("李"));
        assertFalse(MentionUtil.isMentionable("a".repeat(21)));
        assertFalse(MentionUtil.isMentionable(null));
    }

    @Test
    void mentionNotificationBelongsToReplyGroup() {
        // @提及类型码 28 大于系统消息起点，但它是「有人找我」，必须归到回复栏
        assertEquals(NotificationTypeEnum.Group.REPLY,
                NotificationTypeEnum.groupOf(NotificationTypeEnum.MENTION.getType()));
        assertTrue(NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.REPLY)
                .contains(NotificationTypeEnum.MENTION.getType()));
        assertTrue(NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.SYSTEM)
                .contains(NotificationTypeEnum.SYSTEM_DELETE_QUESTION.getType()));
        assertFalse(NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.SYSTEM)
                .contains(NotificationTypeEnum.MENTION.getType()));
        // 未知类型按系统消息处理，不暴露内部处理人
        assertEquals(NotificationTypeEnum.Group.SYSTEM, NotificationTypeEnum.groupOf(999));
    }
}
