package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.dto.QuestionPollCreateDto;
import com.buguagaoshu.community.dto.QuestionPollDto;
import com.buguagaoshu.community.dto.QuestionPollOptionDto;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.QuestionPollMapper;
import com.buguagaoshu.community.model.QuestionPoll;
import com.buguagaoshu.community.model.QuestionPollBallot;
import com.buguagaoshu.community.service.QuestionPollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 投票规则：选项校验、结果可见性、一人一票、截止时间。
 */
class QuestionPollServiceImplTest {

    private QuestionPollMapper pollMapper;
    private QuestionPollServiceImpl service;

    @BeforeEach
    void setUp() {
        pollMapper = mock(QuestionPollMapper.class);
        service = new QuestionPollServiceImpl(pollMapper);
    }

    private QuestionPollCreateDto dto(int mode, Integer maxChoices, long endTime, int visibility, String... options) {
        QuestionPollCreateDto createDto = new QuestionPollCreateDto();
        createDto.setSelectionMode(mode);
        createDto.setMaxChoices(maxChoices);
        createDto.setEndTime(endTime);
        createDto.setResultVisibility(visibility);
        createDto.setOptions(List.of(options));
        return createDto;
    }

    private QuestionPoll poll(int mode, int maxChoices, long endTime, int visibility, long voterCount) {
        QuestionPoll poll = new QuestionPoll();
        poll.setPollId(5L);
        poll.setQuestionId(9L);
        poll.setSelectionMode(mode);
        poll.setMaxChoices(maxChoices);
        poll.setEndTime(endTime);
        poll.setResultVisibility(visibility);
        poll.setVoterCount(voterCount);
        poll.setOptionCount(3);
        return poll;
    }

    private QuestionPollOptionDto option(long id, String content, long votes) {
        QuestionPollOptionDto option = new QuestionPollOptionDto();
        option.setOptionId(id);
        option.setContent(content);
        option.setVoteCount(votes);
        return option;
    }

    // ------------------------------------------------------------------
    // 保存
    // ------------------------------------------------------------------

    @Test
    void singleChoicePollForcesMaxChoicesToOne() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);
        when(pollMapper.insertPoll(any())).thenAnswer(invocation -> {
            invocation.getArgument(0, QuestionPoll.class).setPollId(7L);
            return 1;
        });

        Long pollId = service.saveForQuestion(9L, dto(0, 5, 0L, 0, "A", "B", "C"));

        assertEquals(7L, pollId);
        ArgumentCaptor<QuestionPoll> captor = ArgumentCaptor.forClass(QuestionPoll.class);
        verify(pollMapper).insertPoll(captor.capture());
        QuestionPoll saved = captor.getValue();
        assertEquals(QuestionPoll.MODE_SINGLE, saved.getSelectionMode());
        // 单选时 maxChoices 固定为 1，客户端传什么都不生效
        assertEquals(1, saved.getMaxChoices());
        assertEquals(3, saved.getOptionCount());
    }

    @Test
    void multipleChoiceClampsMaxChoicesToOptionCount() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);
        when(pollMapper.insertPoll(any())).thenReturn(1);

        service.saveForQuestion(9L, dto(1, 9, 0L, 1, "A", "B", "C"));

        ArgumentCaptor<QuestionPoll> captor = ArgumentCaptor.forClass(QuestionPoll.class);
        verify(pollMapper).insertPoll(captor.capture());
        // 上限不能超过选项数量，否则用户永远选不满
        assertEquals(3, captor.getValue().getMaxChoices());
        assertEquals(QuestionPoll.RESULT_AFTER_VOTE, captor.getValue().getResultVisibility());
    }

    @Test
    void rejectsDuplicateAndTooFewOptions() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);

        assertThrows(CustomizeException.class,
                () -> service.saveForQuestion(9L, dto(0, 1, 0L, 0, "A", "A")));
        assertThrows(CustomizeException.class,
                () -> service.saveForQuestion(9L, dto(0, 1, 0L, 0, "A")));
        verify(pollMapper, never()).insertPoll(any());
    }

    @Test
    void rejectsDeadlineInThePast() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);

        assertThrows(CustomizeException.class,
                () -> service.saveForQuestion(9L, dto(0, 1, System.currentTimeMillis() - 1000L, 0, "A", "B")));
    }

    @Test
    void existingPollWithBallotsIsLocked() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 3L));
        when(pollMapper.countAllBallots(5L)).thenReturn(3);

        // 已经有人投票：设置与选项都不能改，返回 null 让调用方保持原样
        assertNull(service.saveForQuestion(9L, dto(0, 1, 0L, 0, "新A", "新B")));
        verify(pollMapper, never()).deleteOptions(anyLong());
        verify(pollMapper, never()).updateSettings(any());
    }

    @Test
    void existingPollWithoutBallotsIsReplacedInPlace() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 0L));
        when(pollMapper.countAllBallots(5L)).thenReturn(0);

        assertEquals(5L, service.saveForQuestion(9L, dto(1, 2, 0L, 0, "新A", "新B", "新C")));
        verify(pollMapper).deleteOptions(5L);
        verify(pollMapper).updateSettings(any());
        verify(pollMapper).insertOptions(eq(5L), any());
    }

    // ------------------------------------------------------------------
    // 读取
    // ------------------------------------------------------------------

    @Test
    void resultsAreZeroedWhenHidden() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 1, 3L));
        when(pollMapper.selectOptions(5L)).thenReturn(List.of(option(1L, "A", 3L), option(2L, "B", 0L)));
        when(pollMapper.selectMyOptionIds(5L, 100L)).thenReturn(List.of());

        QuestionPollDto dto = service.getForQuestion(9L, 100L);

        // 「投票后可见」且本人未投票：票数必须在服务端清零，不能只靠前端隐藏
        assertFalse(dto.isShowResults());
        // 但本人还可以投（投票未截止）
        assertTrue(dto.isCanVote());
        assertEquals(0L, dto.getVoterCount());
        assertTrue(dto.getOptions().stream().allMatch(option -> option.getVoteCount() == 0));
        // 但「有没有人投过」要如实返回，作者编辑时要靠它判断能否修改
        assertTrue(dto.isHasVotes());
    }

    @Test
    void resultsVisibleAfterVotingOrAlways() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 1, 3L));
        when(pollMapper.selectOptions(5L)).thenReturn(List.of(option(1L, "A", 3L)));
        when(pollMapper.selectMyOptionIds(5L, 100L)).thenReturn(List.of(1L));

        QuestionPollDto voted = service.getForQuestion(9L, 100L);
        assertTrue(voted.isShowResults());
        assertTrue(voted.isVoted());
        assertFalse(voted.isCanVote());
        assertEquals(3L, voted.getVoterCount());

        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 3L));
        when(pollMapper.selectMyOptionIds(5L, 100L)).thenReturn(List.of());
        QuestionPollDto always = service.getForQuestion(9L, 100L);
        assertTrue(always.isShowResults());
        assertTrue(always.isCanVote());
    }

    @Test
    void closedPollIsReadOnly() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, System.currentTimeMillis() - 1000L, 1, 2L));
        when(pollMapper.selectOptions(5L)).thenReturn(List.of(option(1L, "A", 2L)));

        QuestionPollDto dto = service.getForQuestion(9L, null);

        assertTrue(dto.isClosed());
        assertFalse(dto.isCanVote());
        // 截止后结果对所有人可见，包括未登录
        assertTrue(dto.isShowResults());
    }

    // ------------------------------------------------------------------
    // 投票
    // ------------------------------------------------------------------

    @Test
    void singleChoiceRejectsMultipleSelections() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 0L));

        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.vote(9L, List.of(1L, 2L), 100L));
        assertTrue(e.getMessage().contains("单选"));
    }

    @Test
    void multipleChoiceRespectsMaxChoices() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(1, 2, 0L, 0, 0L));

        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.vote(9L, List.of(1L, 2L, 3L), 100L));
        assertTrue(e.getMessage().contains("最多只能选择 2 个选项"));
    }

    @Test
    void rejectsUnknownOption() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 0L));
        when(pollMapper.selectOptionIds(5L)).thenReturn(List.of(1L, 2L));

        assertThrows(CustomizeException.class, () -> service.vote(9L, List.of(99L), 100L));
    }

    @Test
    void closedPollRejectsVote() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, System.currentTimeMillis() - 1L, 0, 0L));

        CustomizeException e = assertThrows(CustomizeException.class, () -> service.vote(9L, List.of(1L), 100L));
        assertTrue(e.getMessage().contains("截止"));
    }

    @Test
    void voteCountsBallotOnceAndOptionsPerSelection() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(1, 2, 0L, 0, 0L));
        when(pollMapper.selectOptionIds(5L)).thenReturn(List.of(1L, 2L, 3L));
        when(pollMapper.insertBallot(any())).thenAnswer(invocation -> {
            invocation.getArgument(0, QuestionPollBallot.class).setBallotId(42L);
            return 1;
        });

        service.vote(9L, List.of(1L, 3L), 100L);

        verify(pollMapper).insertBallot(any());
        verify(pollMapper).insertVotes(eq(42L), eq(5L), eq(List.of(1L, 3L)));
        // 多选：每个选项各记一次，但参与人数只 +1
        verify(pollMapper).increaseOptionVote(5L, 1L);
        verify(pollMapper).increaseOptionVote(5L, 3L);
        verify(pollMapper).increaseVoterCount(5L);
    }

    @Test
    void duplicateBallotIsRejectedAsAlreadyVoted() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(poll(0, 1, 0L, 0, 1L));
        when(pollMapper.selectOptionIds(5L)).thenReturn(List.of(1L, 2L));
        when(pollMapper.insertBallot(any())).thenThrow(new DuplicateKeyException("uk_ballot_poll_user"));

        CustomizeException e = assertThrows(CustomizeException.class, () -> service.vote(9L, List.of(1L), 100L));
        assertTrue(e.getMessage().contains("已经投过票"));
        // 唯一键冲突后不能再写选项票
        verify(pollMapper, never()).insertVotes(anyLong(), anyLong(), any());
    }

    @Test
    void questionWithoutPollReturnsNull() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);

        assertNull(service.getForQuestion(9L, 100L));
        assertFalse(service.hasPoll(9L));
    }

    @Test
    void pollTitleIsTrimmedAndPersisted() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);
        when(pollMapper.insertPoll(any())).thenReturn(1);
        QuestionPollCreateDto createDto = dto(0, 1, 0L, 0, "A", "B");
        createDto.setTitle("  你更想听哪个主题？  ");

        service.saveForQuestion(9L, createDto);

        ArgumentCaptor<QuestionPoll> captor = ArgumentCaptor.forClass(QuestionPoll.class);
        verify(pollMapper).insertPoll(captor.capture());
        assertEquals("你更想听哪个主题？", captor.getValue().getTitle());
    }

    @Test
    void pollTitleWithoutValueFallsBackToEmptyString() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);
        when(pollMapper.insertPoll(any())).thenReturn(1);

        service.saveForQuestion(9L, dto(0, 1, 0L, 0, "A", "B"));

        ArgumentCaptor<QuestionPoll> captor = ArgumentCaptor.forClass(QuestionPoll.class);
        verify(pollMapper).insertPoll(captor.capture());
        assertEquals("", captor.getValue().getTitle());
    }

    @Test
    void overlongPollTitleIsRejected() {
        when(pollMapper.selectByQuestionId(9L)).thenReturn(null);
        QuestionPollCreateDto createDto = dto(0, 1, 0L, 0, "A", "B");
        createDto.setTitle("长".repeat(QuestionPollService.MAX_TITLE_LENGTH + 1));

        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.saveForQuestion(9L, createDto));
        assertTrue(e.getMessage().contains("投票标题"));
        verify(pollMapper, never()).insertPoll(any());
    }
}
