<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ChevronDown, ChevronUp, Flag, Pin, PinOff, Reply, SquarePen, ThumbsUp, Trash2 } from '@lucide/vue'
import { commentApi, interactionApi, questionApi } from '@/api'
import { useSessionStore } from '@/stores/session'
import { useConfirmStore } from '@/stores/confirm'
import { useToastStore } from '@/stores/toast'
import { useMetaStore } from '@/stores/meta'
import { normalizeCommentMarkdown, timeAgo } from '@/utils/format'
import Avatar from '@/components/Avatar.vue'
import CommentComposer from '@/components/CommentComposer.vue'
import MarkdownView from '@/components/MarkdownView.vue'
import VditorEditor from '@/components/VditorEditor.vue'
import Captcha from '@/components/Captcha.vue'
import Pagination from '@/components/Pagination.vue'

/**
 * 问题详情页的评论区：一级评论列表、二级回复展开、评论/回复输入与分页。
 *
 * 与详情主体的边界：本组件只依赖 questionId / 排序 / 页码，通过事件把
 * 「筛选变化」「评论数变化」「去举报」交回父组件，正文与侧栏不随评论刷新重渲染。
 */
const props = defineProps({
  questionId: { type: Number, required: true },
  commentCount: { type: Number, default: 0 },
  sort: { type: String, default: '0' },
  page: { type: String, default: '1' },
  canComment: { type: Boolean, default: false },
  /** 帖子作者的 userId：作者本人可以置顶/取消置顶自己帖子下的评论 */
  authorId: { type: Number, default: 0 },
  reviewStatus: { type: Number, default: 1 },
})

const emit = defineEmits(['change-query', 'comment-count-change', 'report'])

const router = useRouter()
const session = useSessionStore()
const toast = useToastStore()
const confirm = useConfirmStore()
const meta = useMetaStore()

const commentPage = ref(null)
const commentsLoading = ref(false)
const expanded = ref({})
// 当前正在回复的评论：parentCommentId 为根评论，targetCommentId 为被回复评论
const replyComposer = ref(null)
const twoLevel = ref({})
const twoLevelPages = ref({})
const twoLevelLoading = ref({})
const TWO_LEVEL_PAGE_SIZE = 10

const commentText = ref('')
const captcha = ref('')
const captchaRef = ref(null)
const commentEditor = ref(null)
// 移动端评论框工具栏：窄屏每个按钮约 49px 宽，只保留输入最常用的操作
const commentMobileToolbar = ['emoji', 'bold', 'italic', 'list', 'code', 'upload']
const submitting = ref(false)
// 正在提交置顶操作的评论 id，用来禁用按钮防连点
const toppingId = ref(0)

const comments = computed(() => commentPage.value?.data || [])

const sortTabs = [
  { value: '0', label: '最早回复' },
  { value: '1', label: '最新回复' },
  { value: '2', label: '最多点赞' },
  { value: '3', label: '最多讨论' },
]

function requireLogin() {
  if (session.loggedIn) return true
  toast.warning('请先登录后继续操作')
  router.push({ name: 'sign-in', query: { redirect: router.currentRoute.value.fullPath } })
  return false
}

async function loadComments() {
  if (!props.questionId) return
  commentsLoading.value = true
  try {
    commentPage.value = await questionApi.comments(props.questionId, {
      page: props.page,
      size: 15,
      sort: props.sort,
    })
    expanded.value = {}
    twoLevel.value = {}
    twoLevelPages.value = {}
    twoLevelLoading.value = {}
    replyComposer.value = null
  } finally {
    commentsLoading.value = false
  }
}

async function loadTwoLevel(comment, page = 1) {
  const rootId = comment.commentId
  if (twoLevelLoading.value[rootId]) return
  twoLevelLoading.value[rootId] = true
  try {
    const result = await commentApi.twoLevel(rootId, { page, size: TWO_LEVEL_PAGE_SIZE })
    twoLevel.value[rootId] = result?.data || []
    twoLevelPages.value[rootId] = result || null
  } finally {
    twoLevelLoading.value[rootId] = false
  }
}

async function toggleTwoLevel(comment) {
  const rootId = comment.commentId
  if (expanded.value[rootId]) {
    expanded.value[rootId] = false
    return
  }
  if (!twoLevelPages.value[rootId]) {
    await loadTwoLevel(comment, 1)
  }
  expanded.value[rootId] = true
}

/**
 * 谁可以置顶：帖子作者本人，或具备 admin:comment 权限的管理员。
 * 只对一级评论开放——把某条二级回复置顶没有展示意义。
 */
function canTopComment(comment) {
  if (Number(comment?.type) !== 1 || !session.loggedIn) return false
  const isAuthor = props.authorId > 0 && Number(session.user?.id) === props.authorId
  return isAuthor || session.canWrite('admin:comment')
}

async function toggleTop(comment) {
  if (toppingId.value) return
  const top = Number(comment.isTop) !== 1
  toppingId.value = comment.commentId
  try {
    await commentApi.setTop(comment.commentId, top)
    toast.success(top ? '已置顶，将排在最前面' : '已取消置顶')
    // 置顶影响顺序，直接重新拉取当前页，避免本地排序与后端不一致
    await loadComments()
  } finally {
    toppingId.value = 0
  }
}

/** 只有评论作者本人可以删除自己的评论 */
function canDeleteComment(comment) {
  return Number(comment?.user?.id) === Number(session.user?.id)
}

// ---------------------------------------------------------------------------
// 限时编辑：创建后 5 分钟内可修改，与服务端窗口保持一致；
// 编辑后服务端会打上 edited 标记，开启审核时重新进入审核队列
// ---------------------------------------------------------------------------
const EDIT_WINDOW = 5 * 60 * 1000
const editing = ref(null)
const editSaving = ref(false)

function canEditComment(comment) {
  if (!canDeleteComment(comment)) return false
  if (Number(comment?.reviewStatus) !== 1) return false
  return Date.now() - Number(comment.createTime || 0) <= EDIT_WINDOW
}

function startEdit(comment) {
  editing.value = { commentId: comment.commentId, content: comment.content || '' }
}

function cancelEdit() {
  editing.value = null
}

async function saveEdit(comment, rootComment) {
  const content = (editing.value?.content || '').trim()
  if (!content) return toast.warning('评论内容不能为空')
  editSaving.value = true
  try {
    const updated = await commentApi.edit(comment.commentId, content)
    editing.value = null
    if (Number(updated?.reviewStatus) === 0) {
      toast.success('修改已提交审核，通过后将重新公开展示')
      if (rootComment) {
        await loadTwoLevel(rootComment, Number(twoLevelPages.value[rootComment.commentId]?.nowPage || 1))
      } else {
        await loadComments()
      }
      return
    }
    comment.content = updated?.content ?? content
    comment.modifiedTime = updated?.modifiedTime ?? Date.now()
    comment.edited = 1
    toast.success('修改成功')
  } finally {
    editSaving.value = false
  }
}

function canReportItem(ownerId) {
  return (
    session.canWrite('content:report:create') && Number(ownerId) !== Number(session.user?.id)
  )
}

async function likeComment(comment) {
  if (!requireLogin()) return
  const result = await interactionApi.like({
    questionId: props.questionId,
    commentId: comment.commentId,
  })
  comment.likeCount = Math.max(0, Number(comment.likeCount || 0) + (result.liked ? 1 : -1))
  toast.success(result.message)
}

async function removeComment(comment, parentComment) {
  if (
    !(await confirm.ask({
      title: '删除回复',
      message: '确定删除这条回复吗？删除后无法恢复。',
      confirmText: '删除',
      danger: true,
    }))
  )
    return
  await commentApi.remove(comment.commentId)
  toast.success('回复已删除')
  emit('comment-count-change', -1)
  // 二级回复删除后刷新当前页；一级评论删除后重新拉取评论列表
  if (parentComment) {
    await loadTwoLevel(parentComment, Number(twoLevelPages.value[parentComment.commentId]?.nowPage || 1))
  } else {
    await loadComments()
  }
}

function replyTo(comment, target) {
  if (!requireLogin()) return
  if (!props.canComment) {
    toast.warning('当前账号没有发表评论权限')
    return
  }
  const targetCommentId = target?.commentId ?? comment.commentId
  // 再次点击同一目标的回复按钮时收起输入框
  if (replyComposer.value?.targetCommentId === targetCommentId) {
    replyComposer.value = null
    return
  }
  replyComposer.value = {
    parentCommentId: comment.commentId,
    targetCommentId,
    targetName: target?.user?.userName || comment.user?.userName,
  }
}

function closeReplyComposer() {
  replyComposer.value = null
}

/** 回复成功后就地插入列表，避免整页刷新丢失当前的展开/输入状态 */
async function onReplyCreated(created) {
  const rootId = replyComposer.value?.parentCommentId
  replyComposer.value = null
  // 开启审核时回复先进入审核区，不在评论区展示
  if (Number(created?.reviewStatus) === 0) {
    toast.success('回复已提交审核，通过后将公开展示')
    return
  }
  if (!created || !rootId) return
  const root = comments.value.find((comment) => comment.commentId === rootId)
  if (root) root.commentCount = Number(root.commentCount || 0) + 1
  emit('comment-count-change', 1)
  // 新回复排序在末尾：直接跳到最后一页，保证新回复可见
  const total = Number(root?.commentCount || 1)
  const lastPage = Math.max(1, Math.ceil(total / TWO_LEVEL_PAGE_SIZE))
  await loadTwoLevel({ commentId: rootId }, lastPage)
  expanded.value[rootId] = true
  toast.success('回复发布成功')
}

async function submitComment() {
  if (!requireLogin()) return
  if (!props.canComment) {
    toast.warning('当前账号没有发表评论权限')
    return
  }
  const content = commentEditor.value?.getValue?.() ?? commentText.value
  if (!content.trim()) {
    toast.warning('评论内容不能为空')
    return
  }
  submitting.value = true
  try {
    const created = await commentApi.create({
      questionId: props.questionId,
      // 一级评论：parentId 指向问题本身
      parentId: props.questionId,
      content,
      type: 1,
      captcha: captcha.value,
    })
    commentEditor.value?.clear?.()
    commentText.value = ''
    captcha.value = ''
    captchaRef.value?.refresh?.()
    if (Number(created?.reviewStatus) === 0) {
      toast.success('评论已提交审核，通过后将公开展示')
      return
    }
    toast.success('评论发布成功')
    emit('comment-count-change', 1)
    await loadComments()
    // 回复后解锁「回复可见」段落：通知父组件重新拉取详情
    emit('comment-created')
  } catch {
    captchaRef.value?.refresh?.()
  } finally {
    submitting.value = false
  }
}

/** 正文「去回复」按钮：滚到评论框并聚焦 */
function focusComposer() {
  document.getElementById('reply-box')?.scrollIntoView({ behavior: 'smooth' })
  nextTick(() => commentEditor.value?.focus?.())
}

defineExpose({ focusComposer, loadComments })

watch(() => [props.questionId, props.page, props.sort], loadComments, { immediate: true })
</script>

<template>
  <section id="comments" class="surface mt-5 p-5">
    <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
      <h2 class="text-base font-semibold ui-text-strong">全部回复（{{ commentCount }}）</h2>
      <div class="tabs tabs-xs max-w-full overflow-x-auto">
        <button
          v-for="tab in sortTabs"
          :key="tab.value"
          class="tab"
          :class="sort === tab.value ? 'tab-active ui-text-brand' : ''"
          type="button"
          @click="emit('change-query', { sort: tab.value, page: 1 })"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div v-if="commentsLoading && !commentPage" class="empty-state">正在加载回复…</div>
    <div v-else-if="!comments.length" class="empty-state">还没有人回复，来抢占沙发吧～</div>

    <article
      v-for="comment in comments"
      :key="comment.commentId"
      class="border-t ui-border py-4 first:border-t-0"
    >
      <div class="flex items-start gap-3">
        <RouterLink :to="`/user/${comment.user?.id}`">
          <Avatar :src="comment.user?.headUrl" :name="comment.user?.userName" :size="34" />
        </RouterLink>
        <div class="min-w-0 flex-1">
          <div class="flex flex-wrap items-center gap-2 text-xs">
            <RouterLink
              :to="`/user/${comment.user?.id}`"
              class="font-medium ui-text-strong hover:text-indigo-600"
            >
              {{ comment.user?.userName }}
            </RouterLink>
            <span v-if="Number(comment.isTop) === 1" class="badge badge-primary badge-xs gap-1">
              <Pin class="size-2.5" />置顶
            </span>
            <span v-if="comment.targetName" class="ui-text-muted">回复 @{{ comment.targetName }}</span>
            <span class="ui-text-muted">{{
              timeAgo(comment.modifiedTime || comment.createTime) || '刚刚'
            }}</span>
            <span v-if="comment.edited" class="ui-text-muted">· 已编辑</span>
          </div>
          <div class="mt-1.5">
            <MarkdownView :content="normalizeCommentMarkdown(comment.content)" :anchor="0" />
          </div>

          <!-- 限时编辑：就地展开文本域，避免整页跳转 -->
          <div v-if="editing?.commentId === comment.commentId" class="mt-2 space-y-2">
            <textarea
              v-model="editing.content"
              rows="4"
              maxlength="5000"
              class="textarea textarea-bordered w-full text-sm"
            ></textarea>
            <div class="flex items-center gap-2">
              <button class="btn btn-primary btn-xs" type="button" :disabled="editSaving" @click="saveEdit(comment)">
                {{ editSaving ? '保存中…' : '保存' }}
              </button>
              <button class="btn btn-ghost btn-xs" type="button" @click="cancelEdit">取消</button>
              <span class="text-xs ui-text-muted">评论仅支持发布后 5 分钟内编辑</span>
            </div>
          </div>
          <div class="mt-2 flex flex-wrap items-center gap-3 text-xs ui-text-muted">
            <button
              type="button"
              class="flex items-center gap-1 hover:text-indigo-600"
              @click="likeComment(comment)"
            >
              <ThumbsUp class="size-3.5" />{{ comment.likeCount }}
            </button>
            <button
              v-if="Number(comment.commentCount) > 0"
              type="button"
              class="flex items-center gap-1 hover:text-indigo-600"
              @click="toggleTwoLevel(comment)"
            >
              <component :is="expanded[comment.commentId] ? ChevronUp : ChevronDown" class="size-3.5" />
              {{ expanded[comment.commentId] ? '收起' : `展开 ${comment.commentCount} 条回复` }}
            </button>
            <button
              v-if="canComment"
              type="button"
              class="flex items-center gap-1 transition-colors hover:text-indigo-600"
              @click="replyTo(comment)"
            >
              <Reply class="size-3.5" />回复
            </button>
            <button
              v-if="canReportItem(comment.user?.id)"
              type="button"
              class="flex items-center gap-1 transition-colors hover:text-rose-500"
              @click="emit('report', { targetType: 'comment', targetId: comment.commentId, snapshot: comment.content, ownerId: comment.user?.id })"
            >
              <Flag class="size-3.5" />举报
            </button>
            <button
              v-if="canEditComment(comment)"
              type="button"
              class="flex items-center gap-1 transition-colors hover:text-indigo-600"
              @click="startEdit(comment)"
            >
              <SquarePen class="size-3.5" />编辑
            </button>
            <button
              v-if="canDeleteComment(comment)"
              type="button"
              class="flex items-center gap-1 transition-colors hover:text-rose-500"
              @click="removeComment(comment)"
            >
              <Trash2 class="size-3.5" />删除
            </button>
            <button
              v-if="canTopComment(comment)"
              type="button"
              class="flex items-center gap-1 transition-colors hover:text-indigo-600"
              :disabled="toppingId === comment.commentId"
              @click="toggleTop(comment)"
            >
              <component :is="Number(comment.isTop) === 1 ? PinOff : Pin" class="size-3.5" />
              {{ Number(comment.isTop) === 1 ? '取消置顶' : '置顶' }}
            </button>
          </div>

          <!-- 回复一级评论：输入框就地展开，不再跳转到底部 -->
          <CommentComposer
            v-if="
              replyComposer?.parentCommentId === comment.commentId &&
              replyComposer?.targetCommentId === comment.commentId
            "
            :question-id="questionId"
            :target-comment-id="comment.commentId"
            :target-name="replyComposer.targetName"
            @created="onReplyCreated"
            @cancel="closeReplyComposer"
          />

          <div v-if="expanded[comment.commentId]" class="mt-3 space-y-3 rounded-lg ui-bg-soft p-3">
            <div v-for="child in twoLevel[comment.commentId] || []" :key="child.commentId">
              <div class="flex items-start gap-2">
                <Avatar :src="child.user?.headUrl" :name="child.user?.userName" :size="26" />
                <div class="min-w-0 flex-1">
                  <div class="text-xs ui-text-base">
                    <b class="ui-text-strong">{{ child.user?.userName }}</b>
                    <span v-if="child.targetName"> 回复 @{{ child.targetName }}</span>
                    · {{ timeAgo(child.createTime) || '刚刚' }}
                    <span v-if="child.edited" class="ui-text-muted">· 已编辑</span>
                  </div>
                  <div class="mt-1">
                    <MarkdownView :content="normalizeCommentMarkdown(child.content)" :anchor="0" />
                  </div>
                  <div v-if="editing?.commentId === child.commentId" class="mt-2 space-y-2">
                    <textarea
                      v-model="editing.content"
                      rows="3"
                      maxlength="5000"
                      class="textarea textarea-bordered w-full text-sm"
                    ></textarea>
                    <div class="flex items-center gap-2">
                      <button
                        class="btn btn-primary btn-xs"
                        type="button"
                        :disabled="editSaving"
                        @click="saveEdit(child, comment)"
                      >
                        {{ editSaving ? '保存中…' : '保存' }}
                      </button>
                      <button class="btn btn-ghost btn-xs" type="button" @click="cancelEdit">取消</button>
                    </div>
                  </div>
                </div>
                <div class="flex items-center gap-1">
                  <button
                    v-if="canComment"
                    type="button"
                    class="btn btn-ghost btn-xs"
                    @click="replyTo(comment, child)"
                  >
                    回复
                  </button>
                  <button
                    v-if="canEditComment(child)"
                    type="button"
                    class="btn btn-ghost btn-xs"
                    @click="startEdit(child)"
                  >
                    编辑
                  </button>
                  <button
                    v-if="canReportItem(child.user?.id)"
                    type="button"
                    class="btn btn-ghost btn-xs text-rose-500"
                    @click="emit('report', { targetType: 'comment', targetId: child.commentId, snapshot: child.content, ownerId: child.user?.id })"
                  >
                    举报
                  </button>
                  <button
                    v-if="canDeleteComment(child)"
                    type="button"
                    class="btn btn-ghost btn-xs text-rose-500"
                    @click="removeComment(child, comment)"
                  >
                    删除
                  </button>
                </div>
              </div>
              <!-- 回复二级评论：在对应回复下方就地展开 -->
              <CommentComposer
                v-if="
                  replyComposer?.parentCommentId === comment.commentId &&
                  replyComposer?.targetCommentId === child.commentId
                "
                :question-id="questionId"
                :target-comment-id="child.commentId"
                :target-name="replyComposer.targetName"
                class="ml-8"
                @created="onReplyCreated"
                @cancel="closeReplyComposer"
              />
            </div>

            <div v-if="twoLevelLoading[comment.commentId]" class="text-center text-xs ui-text-muted">
              正在加载回复…
            </div>
            <div
              v-else-if="Number(twoLevelPages[comment.commentId]?.totalPage || 1) > 1"
              class="flex flex-wrap items-center justify-between gap-2 border-t ui-border pt-2 text-xs ui-text-muted"
            >
              <button
                class="btn btn-ghost btn-xs"
                type="button"
                :disabled="Number(twoLevelPages[comment.commentId]?.nowPage || 1) <= 1"
                @click="loadTwoLevel(comment, Number(twoLevelPages[comment.commentId]?.nowPage || 1) - 1)"
              >
                上一页
              </button>
              <span>
                第 {{ twoLevelPages[comment.commentId]?.nowPage || 1 }} /
                {{ twoLevelPages[comment.commentId]?.totalPage || 1 }} 页 · 共
                {{ twoLevelPages[comment.commentId]?.allCount || 0 }} 条回复
              </span>
              <button
                class="btn btn-ghost btn-xs"
                type="button"
                :disabled="
                  Number(twoLevelPages[comment.commentId]?.nowPage || 1) >=
                  Number(twoLevelPages[comment.commentId]?.totalPage || 1)
                "
                @click="loadTwoLevel(comment, Number(twoLevelPages[comment.commentId]?.nowPage || 1) + 1)"
              >
                下一页
              </button>
            </div>
          </div>
        </div>
      </div>
    </article>

    <Pagination :pagination="commentPage" @change="emit('change-query', { page: $event })" />
  </section>

  <!-- 发表评论 -->
  <section id="reply-box" class="surface mt-5 p-4 sm:p-5">
    <h2 class="mb-3 text-base font-semibold ui-text-strong">发表评论</h2>
    <div
      v-if="reviewStatus !== 1"
      class="rounded-xl border border-dashed ui-border ui-bg-soft p-5 text-center text-sm ui-text-base"
    >
      内容审核通过后才能发表评论
    </div>
    <template v-else-if="canComment">
      <VditorEditor
        ref="commentEditor"
        class="comment-editor"
        v-model="commentText"
        :height="220"
        :mobile-height="300"
        :mobile-toolbar="commentMobileToolbar"
        placeholder="友善地表达你的观点…"
      />
      <div class="mt-3 flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-center">
        <div class="w-full sm:w-56"><Captcha ref="captchaRef" v-model="captcha" /></div>
        <button
          class="btn btn-primary btn-sm w-full sm:w-auto"
          :disabled="submitting"
          type="button"
          @click="submitComment"
        >
          {{ submitting ? '提交中…' : meta.reviewEnabled ? '提交评论审核' : '发布评论' }}
        </button>
      </div>
      <p v-if="meta.reviewEnabled" class="mt-2 text-xs ui-text-muted">
        当前社区已开启内容审核，评论需管理员审核通过后才公开展示。
      </p>
    </template>
    <div
      v-else-if="session.loggedIn"
      class="rounded-xl border border-dashed ui-border ui-bg-soft p-5 text-center text-sm ui-text-base"
    >
      当前账号没有发表评论权限，请联系管理员。
    </div>
    <div v-else class="py-6 text-center text-sm ui-text-base">
      <RouterLink
        :to="{ name: 'sign-in', query: { redirect: router.currentRoute.value.fullPath } }"
        class="btn btn-primary btn-sm"
        >登录后参与讨论</RouterLink
      >
    </div>
  </section>
</template>
