package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.dto.QuestionPollCreateDto;
import com.buguagaoshu.community.dto.QuestionPollDto;
import com.buguagaoshu.community.dto.QuestionPollOptionDto;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.QuestionPollMapper;
import com.buguagaoshu.community.model.QuestionPoll;
import com.buguagaoshu.community.model.QuestionPollBallot;
import com.buguagaoshu.community.service.QuestionPollService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 投票实现。
 *
 * <p>两个容易被忽略的点：
 * <ul>
 *     <li>「投票后可见结果」必须由服务端清零票数——只在前端隐藏的话，直接看接口就能读走结果；</li>
 *     <li>并发投票靠选票表 (pollId, userId) 唯一键兜底，先插选票再插选项票；
 *     两个请求同时到达时只有一个能拿到选票，另一个按「已投票」处理。</li>
 * </ul>
 */
@Service
@Slf4j
public class QuestionPollServiceImpl implements QuestionPollService {

    private final QuestionPollMapper pollMapper;

    public QuestionPollServiceImpl(QuestionPollMapper pollMapper) {
        this.pollMapper = pollMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveForQuestion(long questionId, QuestionPollCreateDto dto) {
        if (questionId <= 0 || dto == null || dto.getOptions() == null || dto.getOptions().isEmpty()) {
            return null;
        }
        QuestionPoll existing = pollMapper.selectByQuestionId(questionId);
        if (existing != null) {
            // 已经有人投过票就锁死设置，只允许改无关内容（与主流社区的「投票发布后不可改」一致）
            if (pollMapper.countAllBallots(existing.getPollId()) > 0) {
                return null;
            }
            pollMapper.deleteOptions(existing.getPollId());
            QuestionPoll prepared = prepare(questionId, dto);
            prepared.setPollId(existing.getPollId());
            pollMapper.updateSettings(prepared);
            pollMapper.insertOptions(existing.getPollId(), prepared.getOptionsForInsert());
            return existing.getPollId();
        }
        QuestionPoll poll = prepare(questionId, dto);
        pollMapper.insertPoll(poll);
        pollMapper.insertOptions(poll.getPollId(), poll.getOptionsForInsert());
        return poll.getPollId();
    }

    @Override
    public QuestionPollDto getForQuestion(long questionId, Long viewerId) {
        QuestionPoll poll = pollMapper.selectByQuestionId(questionId);
        if (poll == null) {
            return null;
        }
        List<QuestionPollOptionDto> options = pollMapper.selectOptions(poll.getPollId());
        List<Long> myOptionIds = viewerId == null || viewerId <= 0
                ? List.of()
                : pollMapper.selectMyOptionIds(poll.getPollId(), viewerId);
        boolean voted = !myOptionIds.isEmpty();
        boolean closed = poll.isClosed(System.currentTimeMillis());
        boolean showResults = poll.getResultVisibility() == QuestionPoll.RESULT_ALWAYS || voted || closed;

        QuestionPollDto dto = new QuestionPollDto();
        dto.setPollId(poll.getPollId());
        dto.setQuestionId(poll.getQuestionId());
        dto.setTitle(poll.getTitle() == null ? "" : poll.getTitle());
        dto.setSelectionMode(poll.getSelectionMode());
        dto.setMaxChoices(poll.getMaxChoices());
        dto.setEndTime(poll.getEndTime());
        dto.setResultVisibility(poll.getResultVisibility());
        dto.setOptionCount(poll.getOptionCount());
        dto.setCreateTime(poll.getCreateTime());
        dto.setVoterCount(poll.getVoterCount());
        dto.setMyOptionIds(myOptionIds);
        dto.setVoted(voted);
        dto.setClosed(closed);
        dto.setShowResults(showResults);
        dto.setCanVote(viewerId != null && viewerId > 0 && !voted && !closed);
        dto.setHasVotes(poll.getVoterCount() > 0);
        if (!showResults) {
            // 结果不可见：票数在服务端清零，避免绕过前端直接读接口
            options.forEach(option -> option.setVoteCount(0));
            dto.setVoterCount(0);
        }
        dto.setOptions(options);
        return dto;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuestionPollDto vote(long questionId, List<Long> optionIds, long userId) {
        QuestionPoll poll = pollMapper.selectByQuestionId(questionId);
        if (poll == null) {
            throw new CustomizeException(CustomizeErrorCode.NOT_FOUND.getCode(), "该帖子没有投票");
        }
        long now = System.currentTimeMillis();
        if (poll.isClosed(now)) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "投票已截止");
        }
        List<Long> selected = normalizeSelection(poll, optionIds);
        Set<Long> allOptionIds = new LinkedHashSet<>(pollMapper.selectOptionIds(poll.getPollId()));
        for (Long optionId : selected) {
            if (!allOptionIds.contains(optionId)) {
                throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "选项不存在，请刷新后重试");
            }
        }

        QuestionPollBallot ballot = new QuestionPollBallot();
        ballot.setPollId(poll.getPollId());
        ballot.setUserId(userId);
        ballot.setCreateTime(now);
        try {
            pollMapper.insertBallot(ballot);
        } catch (DuplicateKeyException e) {
            // 唯一键 (pollId, userId) 兜住并发：同一人多选只可能有一张选票
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "你已经投过票了");
        }

        pollMapper.insertVotes(ballot.getBallotId(), poll.getPollId(), selected);
        for (Long optionId : selected) {
            pollMapper.increaseOptionVote(poll.getPollId(), optionId);
        }
        pollMapper.increaseVoterCount(poll.getPollId());
        return getForQuestion(questionId, userId);
    }

    @Override
    public boolean hasPoll(long questionId) {
        return pollMapper.selectByQuestionId(questionId) != null;
    }

    /** 组装并校验投票设置（选项去重、去空白、上限校验） */
    private QuestionPoll prepare(long questionId, QuestionPollCreateDto dto) {
        List<QuestionPollOptionDto> options = buildOptions(dto);
        boolean multiple = dto.getSelectionMode() != null && dto.getSelectionMode() == QuestionPoll.MODE_MULTIPLE;
        int maxChoices = multiple
                ? Math.min(optionCountLimit(dto), options.size())
                : 1;
        long endTime = dto.getEndTime() == null ? 0L : dto.getEndTime();
        if (endTime > 0 && endTime <= System.currentTimeMillis()) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "截止时间必须晚于当前时间");
        }

        QuestionPoll poll = new QuestionPoll();
        poll.setQuestionId(questionId);
        poll.setTitle(normalizeTitle(dto.getTitle()));
        poll.setSelectionMode(multiple ? QuestionPoll.MODE_MULTIPLE : QuestionPoll.MODE_SINGLE);
        poll.setMaxChoices(maxChoices);
        poll.setEndTime(endTime);
        poll.setResultVisibility(dto.getResultVisibility() != null
                && dto.getResultVisibility() == QuestionPoll.RESULT_AFTER_VOTE
                ? QuestionPoll.RESULT_AFTER_VOTE : QuestionPoll.RESULT_ALWAYS);
        poll.setOptionCount(options.size());
        poll.setCreateTime(System.currentTimeMillis());
        poll.setOptionsForInsert(options);
        return poll;
    }

    /** 投票标题：去首尾空白，超长直接拒绝（与 DTO 上的 @Size 双保险） */
    private String normalizeTitle(String raw) {
        String title = raw == null ? "" : raw.trim();
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "投票标题不能超过 " + MAX_TITLE_LENGTH + " 个字符");
        }
        return title;
    }

    /** 多选上限：最少 1、最多选项数；用户填了更大的值就按选项数收敛 */
    private int optionCountLimit(QuestionPollCreateDto dto) {
        Integer max = dto.getMaxChoices();
        if (max == null || max < 1) {
            return 1;
        }
        return Math.min(max, MAX_CHOICES);
    }

    /** 选项清洗：去空白、去重、数量与长度校验，顺序即展示顺序 */
    private List<QuestionPollOptionDto> buildOptions(QuestionPollCreateDto dto) {
        Set<String> seen = new LinkedHashSet<>();
        List<QuestionPollOptionDto> options = new ArrayList<>();
        for (String raw : dto.getOptions()) {
            String content = raw == null ? "" : raw.trim();
            if (content.isEmpty()) {
                throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "选项内容不能为空");
            }
            if (content.length() > 100) {
                throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "单个选项不能超过 100 个字符");
            }
            if (!seen.add(content)) {
                throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "选项内容不能重复");
            }
            QuestionPollOptionDto option = new QuestionPollOptionDto();
            option.setContent(content);
            option.setSort(options.size());
            options.add(option);
        }
        if (options.size() < 2) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "投票至少需要 2 个选项");
        }
        if (options.size() > MAX_OPTIONS) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "投票最多只能有 " + MAX_OPTIONS + " 个选项");
        }
        return options;
    }

    /** 投票选择校验：去重后按单选 / 多选规则判断数量 */
    private List<Long> normalizeSelection(QuestionPoll poll, List<Long> optionIds) {
        Set<Long> unique = new LinkedHashSet<>();
        for (Long optionId : optionIds) {
            if (optionId != null && optionId > 0) {
                unique.add(optionId);
            }
        }
        if (unique.isEmpty()) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "请选择投票选项");
        }
        if (!poll.isMultiple() && unique.size() != 1) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "该投票为单选，只能选择一个选项");
        }
        if (unique.size() > poll.getMaxChoices()) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "最多只能选择 " + poll.getMaxChoices() + " 个选项");
        }
        return new ArrayList<>(unique);
    }
}
