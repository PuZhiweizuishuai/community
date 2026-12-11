package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.mapper.SensitiveWordMapper;
import com.buguagaoshu.community.model.SensitiveWord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SensitiveWordServiceImplTest {

    private SensitiveWordServiceImpl service;

    @BeforeEach
    void setUp() {
        SensitiveWordMapper mapper = mock(SensitiveWordMapper.class);
        when(mapper.selectAllWords()).thenReturn(List.of(
                word("赌博"), word("spam"), word("代开发票")));
        service = new SensitiveWordServiceImpl(mapper);
    }

    private SensitiveWord word(String text) {
        SensitiveWord item = new SensitiveWord();
        item.setWord(text);
        return item;
    }

    @Test
    void hitsWordInsideSentence() {
        assertTrue(service.contains("这里有没有人玩赌博？"));
        assertEquals("赌博", service.firstHit("这里有没有人玩赌博？"));
    }

    @Test
    void matchesIgnoreCase() {
        assertTrue(service.contains("这是 SPAM 内容"));
    }

    @Test
    void ordinaryTextIsClean() {
        assertFalse(service.contains("如何用 Spring Boot 做分页？"));
        assertNull(service.firstHit("普通的技术讨论"));
        assertNull(service.firstHit(""));
        assertNull(service.firstHit(null));
    }

    @Test
    void overlappingPrefixIsStillMatched() {
        // 前置无关字符不能影响后续匹配
        assertTrue(service.contains("aa赌博"));
        assertTrue(service.contains("需要代开发票请私聊"));
        // 只命中词条的一部分不算命中
        assertFalse(service.contains("代开"));
    }
}
