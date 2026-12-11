<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Eye,
  Flag,
  Frown,
  Lock,
  MessageCircle,
  SquarePen,
  Star,
  ThumbsUp,
  Trash2,
} from '@lucide/vue'
import { questionApi, interactionApi } from '@/api'
import { useSessionStore } from '@/stores/session'
import { useConfirmStore } from '@/stores/confirm'
import { useToastStore } from '@/stores/toast'
import { useMetaStore } from '@/stores/meta'
import { splitTags, shortNumber, timeAgo } from '@/utils/format'
import { applySeo, summarize } from '@/utils/seo'
import Avatar from '@/components/Avatar.vue'
import MarkdownView from '@/components/MarkdownView.vue'
import QuestionReviewBanner from '@/components/question/QuestionReviewBanner.vue'
import QuestionComments from '@/components/question/QuestionComments.vue'
import QuestionPoll from '@/components/question/QuestionPoll.vue'
import QuestionSidePanel from '@/components/question/QuestionSidePanel.vue'
import QuestionReportDialog from '@/components/question/QuestionReportDialog.vue'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const toast = useToastStore()
const confirm = useConfirmStore()
const meta = useMetaStore()

const question = ref(null)
const contents = ref([])
const bodyEl = ref(null)
const sidePanelRef = ref(null)
const commentsRef = ref(null)
const unlockPasswords = ref({})
const unlocking = ref({})
const relevant = ref([])
const loading = ref(false)
const liked = ref(false)
const followed = ref(false)
const canEdit = ref(false)
const loginRequired = ref(false)
// 投票：随详情一起下发（结果不可见时票数已被服务端清零）
const poll = ref(null)
const reportTarget = ref(null)

const id = computed(() => route.params.id)
const page = computed(() => route.query.page || '1')
const sort = computed(() => route.query.sort || '0')
// 审核状态：0 待审核，1 已通过，2 未通过；存量数据默认 1
const reviewStatus = computed(() => Number(question.value?.reviewStatus ?? 1))
const ads = computed(() => meta.adsFor('question'))
// 详情接口已按审核状态装配标签（作者本人可见自己的待审核标签）
const questionTags = computed(() => {
  const list = question.value?.tags
  if (Array.isArray(list) && list.length) return list
  return splitTags(question.value?.tag).map((name) => ({ name, status: 1 }))
})
const canComment = computed(() => session.canWrite('content:comment:create'))
const canReport = computed(() => session.canWrite('content:report:create'))

meta.loadAds('question')

/** 正文各段落渲染完成后，基于整个正文容器生成右侧目录 */
function onBodyRendered() {
  nextTick(() => sidePanelRef.value?.renderBody(bodyEl.value))
}

async function loadQuestion() {
  loading.value = true
  try {
    const data = await questionApi.detail(id.value)
    question.value = data.question
    contents.value = data.contents || []
    loginRequired.value = !!data.loginRequired
    liked.value = !!data.isQuestionClickLike
    followed.value = !!data.isFollowQuestion
    canEdit.value = !!data.canEdit
    poll.value = data.poll || null
    // 详情页的分享卡片与搜索结果使用问题本身的标题与正文摘要
    applySeo({
      title: data.question?.title,
      description: summarize((data.contents || []).map((item) => item.content).join(' ')) || data.question?.title,
      path: `/question/${id.value}`,
      type: 'article',
    })
  } finally {
    loading.value = false
  }
}

function goSignIn() {
  router.push({ name: 'sign-in', query: { redirect: route.fullPath } })
}

async function unlockSegment(segment) {
  const password = (unlockPasswords.value[segment.contentId] || '').trim()
  if (!password) return toast.warning('请输入阅读密码')
  unlocking.value[segment.contentId] = true
  try {
    const result = await questionApi.unlockContent(id.value, {
      contentId: segment.contentId,
      password,
    })
    segment.content = result.content
    segment.locked = false
  } catch {
    // 密码错误等提示由全局错误处理弹出
  } finally {
    unlocking.value[segment.contentId] = false
  }
}

function goReply() {
  if (!requireLogin()) return
  commentsRef.value?.focusComposer()
}

async function loadRelevant() {
  relevant.value = (await questionApi.relevant(id.value)) || []
}

// 问题正文与相关问题只在切换问题时加载，评论排序/翻页不重复查问题；
// 登录可见的帖子匿名不请求正文、评论与相关问题
watch(
  id,
  async () => {
    await loadQuestion()
    if (loginRequired.value) {
      relevant.value = []
      return
    }
    loadRelevant()
  },
  { immediate: true },
)

function updateQuery(patch) {
  router.push({
    name: 'question',
    params: { id: id.value },
    query: { ...route.query, ...patch },
    hash: '#comments',
  })
}

function requireLogin() {
  if (session.loggedIn) return true
  toast.warning('请先登录后继续操作')
  router.push({ name: 'sign-in', query: { redirect: route.fullPath } })
  return false
}

async function likeQuestion() {
  if (!requireLogin()) return
  const result = await interactionApi.like({ questionId: Number(id.value), commentId: -1 })
  liked.value = result.liked
  toast.success(result.message)
}

async function followQuestion() {
  if (!requireLogin()) return
  const result = await interactionApi.followQuestion({ followQuestionId: Number(id.value) })
  followed.value = result.following
  toast.success(followed.value ? '关注成功' : '已取消关注')
}

async function removeQuestion() {
  if (
    !(await confirm.ask({
      title: '删除问题',
      message: '确定要删除这个问题吗？',
      confirmText: '删除',
      danger: true,
    }))
  )
    return
  await questionApi.remove(id.value)
  toast.success('问题已删除')
  router.push('/')
}

function canReportItem(ownerId) {
  return canReport.value && Number(ownerId) !== Number(session.user?.id)
}

function openReport(targetType, targetId, snapshot, ownerId) {
  if (!requireLogin()) return
  if (!canReport.value) {
    toast.warning('当前账号没有举报权限')
    return
  }
  if (Number(ownerId) === Number(session.user?.id)) {
    toast.warning('不能举报自己发布的内容')
    return
  }
  reportTarget.value = { targetType, targetId, snapshot }
}

/** 评论区发来的举报事件：沿用详情页统一的权限与「不能举报自己」校验 */
function onCommentReport(payload) {
  openReport(payload.targetType, payload.targetId, payload.snapshot, payload.ownerId)
}

/** 评论增删后同步头部展示的回复数 */
function onCommentCountChange(delta) {
  if (!question.value) return
  question.value.commentCount = Math.max(0, Number(question.value.commentCount || 0) + delta)
}

/** 发布一级评论后，若存在「回复可见」段落则重新拉取详情解锁正文 */
function onCommentCreated() {
  if (contents.value.some((segment) => segment.locked && segment.type === 2)) loadQuestion()
}
</script>

<template>
  <div class="page-container">
    <div v-if="loading && !question" class="surface p-8 text-center ui-text-muted">
      正在加载问题…
    </div>

    <div
      v-else-if="question"
      class="grid grid-cols-1 gap-5 lg:grid-cols-[minmax(0,3fr)_minmax(260px,1fr)]"
    >
      <div class="min-w-0">
        <article class="surface p-5">
          <QuestionReviewBanner :question="question" :can-edit="canEdit" />

          <div class="flex flex-wrap items-center gap-2">
            <RouterLink
              v-if="question.topicId"
              :to="`/topics/${question.topicId}`"
              class="badge badge-sm badge-primary hover:opacity-80"
            >
              {{ question.topicTitle || '话题' }}
            </RouterLink>
            <span class="badge badge-outline ui-border ui-text-brand">{{
              meta.classificationLabel(question.classification)
            }}</span>
            <h1 class="w-full text-xl font-bold leading-snug ui-text-strong sm:w-auto sm:flex-1">
              {{ question.title }}
            </h1>
          </div>

          <div class="mt-3 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs ui-text-muted">
            <RouterLink
              :to="`/user/${question.user?.id}`"
              class="flex items-center gap-1.5 hover:text-indigo-600"
            >
              <Avatar :src="question.user?.headUrl" :name="question.user?.userName" :size="22" />
              {{ question.user?.userName }}
            </RouterLink>
            <span>发布于 {{ timeAgo(question.createTime) || '未知' }}</span>
            <span class="flex items-center gap-1"
              ><Eye class="size-3.5" />{{ shortNumber(question.viewCount) }} 次浏览</span
            >
            <span class="flex items-center gap-1"
              ><MessageCircle class="size-3.5" />{{ shortNumber(question.commentCount) }}
              条回复</span
            >
            <span class="flex items-center gap-1"
              ><ThumbsUp class="size-3.5" />{{ shortNumber(question.likeCount) }} 个赞</span
            >
          </div>

          <div
            v-if="loginRequired"
            class="my-5 rounded-xl border border-dashed ui-border ui-bg-soft p-8 text-center"
          >
            <Lock class="mx-auto size-7 ui-text-muted" />
            <p class="mt-3 text-base font-semibold ui-text-strong">该帖子设置为登录后可见</p>
            <p class="mt-1 text-xs ui-text-muted">登录后即可查看完整正文、评论与相关讨论</p>
            <button class="btn btn-primary btn-sm mt-4" type="button" @click="goSignIn">
              登录后查看
            </button>
          </div>

          <div v-else ref="bodyEl" class="my-5 space-y-4 border-t ui-border pt-4">
            <div v-for="segment in contents" :key="segment.contentId">
              <MarkdownView
                v-if="!segment.locked"
                :content="segment.content"
                @rendered="onBodyRendered"
              />
              <div
                v-else-if="segment.type === 1"
                class="rounded-xl border border-dashed ui-border ui-bg-soft p-5 text-center"
              >
                <Lock class="mx-auto size-6 ui-text-muted" />
                <p class="mt-2 text-sm font-medium ui-text-strong">本段内容需输入阅读密码后查看</p>
                <div class="mx-auto mt-3 flex max-w-sm items-center gap-2">
                  <input
                    v-model="unlockPasswords[segment.contentId]"
                    type="password"
                    class="input input-bordered input-sm min-w-0 flex-1 focus:outline-none"
                    placeholder="请输入阅读密码"
                    @keydown.enter.prevent="unlockSegment(segment)"
                  />
                  <button
                    class="btn btn-primary btn-sm"
                    type="button"
                    :disabled="unlocking[segment.contentId]"
                    @click="unlockSegment(segment)"
                  >
                    {{ unlocking[segment.contentId] ? '解锁中…' : '解锁' }}
                  </button>
                </div>
              </div>
              <div
                v-else
                class="rounded-xl border border-dashed ui-border ui-bg-soft p-5 text-center"
              >
                <MessageCircle class="mx-auto size-6 ui-text-muted" />
                <p class="mt-2 text-sm font-medium ui-text-strong">本段内容需回复后查看</p>
                <p class="mt-1 text-xs ui-text-muted">发表一条回复，即可解锁本段内容</p>
                <button class="btn btn-primary btn-sm mt-3" type="button" @click="goReply">
                  去回复
                </button>
              </div>
            </div>
          </div>

          <QuestionPoll v-if="poll" :poll="poll" @voted="(updated) => (poll = updated)" />

          <div v-if="questionTags.length" class="mb-4 flex flex-wrap gap-1.5">
            <RouterLink
              v-for="tag in questionTags"
              :key="tag.id || tag.name"
              :to="{ name: 'home', query: { tag: tag.name } }"
              class="badge badge-sm ui-bg-soft ui-text-base hover:bg-indigo-50 hover:text-indigo-600"
            >
              # {{ tag.name }}
              <span v-if="tag.status === 0" class="ml-1 badge badge-xs badge-warning">待审核</span>
            </RouterLink>
          </div>

          <div v-if="!loginRequired" class="flex flex-wrap items-center gap-2 border-t ui-border pt-4">
            <button
              class="btn btn-sm"
              :class="liked ? 'btn-primary' : 'btn-outline'"
              type="button"
              @click="likeQuestion"
            >
              <ThumbsUp class="size-4" />{{ liked ? '已点赞' : '点赞' }}
            </button>
            <button
              class="btn btn-sm"
              :class="followed ? 'btn-primary' : 'btn-outline'"
              type="button"
              @click="followQuestion"
            >
              <Star class="size-4" />{{ followed ? '已关注' : '关注问题' }}
            </button>
            <RouterLink
              v-if="canEdit && session.canWrite('content:question:publish')"
              :to="`/publish/${question.questionId}`"
              class="btn btn-ghost btn-sm"
              ><SquarePen class="size-4" />编辑</RouterLink
            >
            <button
              v-if="canEdit || session.isAdmin"
              class="btn btn-ghost btn-sm text-rose-500"
              type="button"
              @click="removeQuestion"
            >
              <Trash2 class="size-4" />删除
            </button>
            <button
              v-if="reviewStatus === 1 && canReportItem(question.user?.id) && !canEdit"
              class="btn btn-ghost btn-sm ui-text-muted"
              type="button"
              @click="openReport('question', question.questionId, question.title, question.user?.id)"
            >
              <Flag class="size-4" />举报
            </button>
          </div>
        </article>

        <!-- 回复列表 + 发表评论：登录可见的帖子匿名不展示 -->
        <QuestionComments
          v-if="!loginRequired"
          ref="commentsRef"
          :question-id="Number(id)"
          :comment-count="Number(question.commentCount || 0)"
          :sort="sort"
          :page="page"
          :can-comment="canComment"
          :author-id="Number(question.user?.id || 0)"
          :review-status="reviewStatus"
          @change-query="updateQuery"
          @comment-count-change="onCommentCountChange"
          @comment-created="onCommentCreated"
          @report="onCommentReport"
        />
      </div>

      <QuestionSidePanel ref="sidePanelRef" :question="question" :relevant="relevant" :ads="ads" />
    </div>

    <div v-else class="surface flex flex-col items-center p-10 text-center ui-text-muted">
      <Frown class="size-12 ui-text-muted" :stroke-width="1.5" />
      <p class="mt-3 text-lg">这个问题走丢了</p>
      <RouterLink to="/" class="btn btn-primary btn-sm mt-4">回到首页</RouterLink>
    </div>

    <QuestionReportDialog :target="reportTarget" @close="reportTarget = null" />
  </div>
</template>
