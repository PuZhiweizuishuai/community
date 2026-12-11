package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.annotation.RequirePermission;
import com.buguagaoshu.community.component.UserBatchLoader;
import com.buguagaoshu.community.constant.PermissionCodes;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.dto.TopicModeratorDto;
import com.buguagaoshu.community.mapper.QuestionMapper;
import com.buguagaoshu.community.mapper.TagClassMapper;
import com.buguagaoshu.community.model.TagClass;
import com.buguagaoshu.community.model.TopicModerator;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.schedule.TagClassTasks;
import com.buguagaoshu.community.service.SiteCacheService;
import com.buguagaoshu.community.service.TagClassService;
import com.buguagaoshu.community.service.TopicModerationService;
import com.buguagaoshu.community.util.AuthUtil;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.buguagaoshu.community.model.table.QuestionTableDef.QUESTION;

/**
 * 后台「话题分类」维护接口。
 *
 * <p>可以对 topic 表中的话题进行新增 / 编辑 / 删除 / 停用，并立即刷新
 * {@code TagClassCache}，避免改动要等十分钟定时同步才生效。
 */
@RestController
@RequestMapping("/api/admin/topics")
@RequirePermission(PermissionCodes.ADMIN_TOPIC)
public class TopicAdminApiController {

    /** 只含 id 的强类型请求体，替代 Map 收参 */
    public record IdRequest(
            @NotNull(message = "话题 ID 不能为空")
            @Positive(message = "话题 ID 不合法") Long id) {
    }

    public record ModeratorRequest(
            @NotBlank(message = "用户账号不能为空") String userCode,
            String role) {
    }

    /** 卸任请求：按站点用户 ID 移除 */
    public record ModeratorRemoveRequest(
            @NotNull(message = "用户 ID 不能为空")
            @Positive(message = "用户 ID 不合法") Long userId) {
    }

    private final TagClassMapper tagClassMapper;
    private final TagClassTasks tagClassTasks;
    private final TagClassService tagClassService;
    private final SiteCacheService siteCache;
    private final QuestionMapper questionMapper;
    private final TopicModerationService topicModerationService;
    private final UserBatchLoader userBatchLoader;

    /** 后台列表单次返回上限：页面按分类分组展示，不做分页，但必须防止无限加载 */
    private static final int ADMIN_LIST_LIMIT = 1000;

    public TopicAdminApiController(TagClassMapper tagClassMapper, TagClassTasks tagClassTasks,
                                   TagClassService tagClassService,
                                   SiteCacheService siteCache,
                                   QuestionMapper questionMapper,
                                   TopicModerationService topicModerationService,
                                   UserBatchLoader userBatchLoader) {
        this.tagClassMapper = tagClassMapper;
        this.tagClassTasks = tagClassTasks;
        this.tagClassService = tagClassService;
        this.siteCache = siteCache;
        this.questionMapper = questionMapper;
        this.topicModerationService = topicModerationService;
        this.userBatchLoader = userBatchLoader;
    }

    /**
     * 话题列表，可按分类 type 与关键字过滤。
     */
    @GetMapping
    public ResultDTO<Map<String, Object>> list(
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "reviewStatus", required = false) String reviewStatus,
            @RequestParam(value = "visibility", required = false) String visibility,
            @RequestParam(value = "keyword", required = false) String keyword,
            HttpServletRequest request) {
        AuthUtil.requireAdmin(request);
        Integer typeCode = parseOptionalInt(type);
        Integer reviewCode = parseOptionalInt(reviewStatus);
        Integer visibilityCode = parseOptionalInt(visibility);
        String kw = StringUtils.trimToNull(keyword);
        // 后台按分类分组展示需要一次拿到全部话题，因此不做分页，但必须有上限兜底
        List<TagClass> result = tagClassMapper.selectAdminList(typeCode, reviewCode, visibilityCode, kw,
                ADMIN_LIST_LIMIT);
        fillCreatorNames(result);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("topics", result);
        data.put("total", tagClassMapper.countAdminList(typeCode, reviewCode, visibilityCode, kw));
        return ResultDTO.okOf(data);
    }

    private Integer parseOptionalInt(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 后台列表补齐创建人昵称，避免前端只看到用户 ID */
    private void fillCreatorNames(List<TagClass> topics) {
        Set<Long> creatorIds = topics.stream()
                .map(TagClass::getCreatedBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (creatorIds.isEmpty()) {
            return;
        }
        Map<Long, User> userMap = userBatchLoader.loadUsers(creatorIds);
        topics.forEach(topic -> {
            User creator = topic.getCreatedBy() == null ? null : userMap.get(topic.getCreatedBy());
            if (creator != null) {
                topic.setCreatorName(creator.getUserName());
            }
        });
    }

    /**
     * 新增或编辑话题。id 为空/<=0 时为新增。
     *
     * <p>判重与写入由 {@link TagClassService#saveByAdmin} 在同一事务内完成；
     * 这里只负责权限校验与缓存刷新（刷新在事务提交之后）。
     */
    @PostMapping("/save")
    public ResultDTO<TagClass> save(@RequestBody TagClass body, HttpServletRequest request) {
        User admin = AuthUtil.requireAdmin(request);
        TagClass saved = tagClassService.saveByAdmin(body, admin.getId());
        invalidateTopicCaches();
        return ResultDTO.okOf(saved);
    }

    /**
     * 删除话题（物理删除）。已有帖子归属该话题时禁止删除，避免外键断开。
     */
    @PostMapping("/delete")
    public ResultDTO<Map<String, Object>> delete(@Valid @RequestBody IdRequest body,
                                                 HttpServletRequest request) {
        AuthUtil.requireAdmin(request);
        long questionCount = questionMapper.selectCountByQuery(
                QueryWrapper.create().where(QUESTION.TOPIC_ID.eq(body.id())));
        if (questionCount > 0) {
            return ResultDTO.errorOf(409, "该话题下还有 " + questionCount + " 个帖子，请先移动或删除后再删除话题");
        }
        int rows = tagClassMapper.deleteById(body.id());
        invalidateTopicCaches();
        return ResultDTO.okOf(Map.of("deleted", rows > 0));
    }

    private void invalidateTopicCaches() {
        tagClassTasks.TagClassCache();
        siteCache.invalidate(SiteCacheService.TOPICS);
        siteCache.invalidate(SiteCacheService.META + "tagClasses");
        siteCache.invalidate(SiteCacheService.TOPICS + "options");
        siteCache.invalidate(SiteCacheService.HOME);
        siteCache.invalidate(SiteCacheService.META + "hots");
        siteCache.invalidate(SiteCacheService.META + "hotQuestions");
    }

    /** 话题吧务团队 */
    @GetMapping("/{id}/moderators")
    public ResultDTO<List<TopicModeratorDto>> moderators(@PathVariable("id") long id,
                                                         HttpServletRequest request) {
        AuthUtil.requireAdmin(request);
        return ResultDTO.okOf(topicModerationService.moderators(id));
    }

    /** 任命/调整吧务角色 */
    @PostMapping("/{id}/moderators")
    public ResultDTO<TopicModerator> assignModerator(@PathVariable("id") long id,
                                                     @Valid @RequestBody ModeratorRequest body,
                                                     HttpServletRequest request) {
        User admin = AuthUtil.requireAdmin(request);
        return ResultDTO.okOf(topicModerationService.assign(id, body.userCode(), body.role(), admin));
    }

    /** 卸任吧务 */
    @PostMapping("/{id}/moderators/remove")
    public ResultDTO<Object> removeModerator(@PathVariable("id") long id,
                                             @Valid @RequestBody ModeratorRemoveRequest body,
                                             HttpServletRequest request) {
        User admin = AuthUtil.requireAdmin(request);
        topicModerationService.remove(id, body.userId(), admin);
        return ResultDTO.okOf();
    }

    /** 立即把数据库里的话题同步到缓存 */
    @PostMapping("/refresh")
    public ResultDTO<Map<String, Object>> refresh(HttpServletRequest request) {
        AuthUtil.requireAdmin(request);
        tagClassTasks.TagClassCache();
        siteCache.invalidate(SiteCacheService.TOPICS);
        siteCache.invalidate(SiteCacheService.META + "tagClasses");
        siteCache.invalidate(SiteCacheService.TOPICS + "options");
        return ResultDTO.okOf(Map.of("refreshed", true));
    }
}
