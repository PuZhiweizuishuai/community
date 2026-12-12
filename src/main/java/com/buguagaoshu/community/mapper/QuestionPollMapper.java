package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.dto.QuestionPollOptionDto;
import com.buguagaoshu.community.model.QuestionPoll;
import com.buguagaoshu.community.model.QuestionPollBallot;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 投票读写。
 *
 * <p>没有引入 MyBatis-Flex 实体映射：投票只在这个功能里用，一条条显式 SQL 更直观，
 * 也免得为一个很小的从表生成 4 个实体类。
 */
@Mapper
public interface QuestionPollMapper {

    String POLL_COLUMNS = "pollId, questionId, title, selectionMode, maxChoices, endTime, "
            + "resultVisibility, optionCount, voterCount, createTime";

    // ------------------------------------------------------------------
    // 投票主体
    // ------------------------------------------------------------------

    @Select("select " + POLL_COLUMNS + " from question_polls where questionId=#{questionId}")
    QuestionPoll selectByQuestionId(@Param("questionId") long questionId);

    @Select("select " + POLL_COLUMNS + " from question_polls where pollId=#{pollId}")
    QuestionPoll selectById(@Param("pollId") long pollId);

    @Insert("insert into question_polls(questionId, title, selectionMode, maxChoices, endTime, resultVisibility, "
            + "optionCount, voterCount, createTime) values(#{questionId}, #{title}, #{selectionMode}, #{maxChoices}, "
            + "#{endTime}, #{resultVisibility}, #{optionCount}, #{voterCount}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "pollId", keyColumn = "pollId")
    int insertPoll(QuestionPoll poll);

    /** 编辑时更新设置（仅在还没有人投票时允许） */
    @Update("update question_polls set title=#{title}, selectionMode=#{selectionMode}, maxChoices=#{maxChoices}, "
            + "endTime=#{endTime}, resultVisibility=#{resultVisibility}, optionCount=#{optionCount} "
            + "where pollId=#{pollId}")
    int updateSettings(QuestionPoll poll);

    @Update("update question_polls set voterCount=voterCount+1 where pollId=#{pollId}")
    int increaseVoterCount(@Param("pollId") long pollId);

    // ------------------------------------------------------------------
    // 选项
    // ------------------------------------------------------------------

    @Select("select optionId, content, sort, voteCount from question_poll_options "
            + "where pollId=#{pollId} order by sort asc, optionId asc")
    List<QuestionPollOptionDto> selectOptions(@Param("pollId") long pollId);

    @Select("select optionId from question_poll_options where pollId=#{pollId}")
    List<Long> selectOptionIds(@Param("pollId") long pollId);

    @Insert("<script>insert into question_poll_options(pollId, content, sort, voteCount) values "
            + "<foreach collection='options' item='option' separator=','>"
            + "(#{pollId}, #{option.content}, #{option.sort}, 0)</foreach></script>")
    int insertOptions(@Param("pollId") long pollId, @Param("options") List<QuestionPollOptionDto> options);

    @Delete("delete from question_poll_options where pollId=#{pollId}")
    int deleteOptions(@Param("pollId") long pollId);

    @Update("update question_poll_options set voteCount=voteCount+1 where optionId=#{optionId} and pollId=#{pollId}")
    int increaseOptionVote(@Param("pollId") long pollId, @Param("optionId") long optionId);

    // ------------------------------------------------------------------
    // 选票
    // ------------------------------------------------------------------

    @Insert("insert into question_poll_ballots(pollId, userId, createTime) "
            + "values(#{pollId}, #{userId}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "ballotId", keyColumn = "ballotId")
    int insertBallot(QuestionPollBallot ballot);

    @Select("select count(*) from question_poll_ballots where pollId=#{pollId} and userId=#{userId}")
    int countBallot(@Param("pollId") long pollId, @Param("userId") long userId);

    @Select("select count(*) from question_poll_ballots where pollId=#{pollId}")
    int countAllBallots(@Param("pollId") long pollId);

    @Insert("<script>insert into question_poll_votes(ballotId, pollId, optionId) values "
            + "<foreach collection='optionIds' item='optionId' separator=','>"
            + "(#{ballotId}, #{pollId}, #{optionId})</foreach></script>")
    int insertVotes(@Param("ballotId") long ballotId, @Param("pollId") long pollId,
                    @Param("optionIds") List<Long> optionIds);

    @Select("select v.optionId from question_poll_votes v "
            + "join question_poll_ballots b on b.ballotId = v.ballotId "
            + "where b.pollId=#{pollId} and b.userId=#{userId} order by v.optionId asc")
    List<Long> selectMyOptionIds(@Param("pollId") long pollId, @Param("userId") long userId);
}
