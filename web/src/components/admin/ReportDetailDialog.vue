<script setup>
import { reactive, ref, watch } from 'vue'
import { ArrowUpRight, CheckCircle2, Flag, Trash2, X, XCircle } from '@lucide/vue'
import { adminApi } from '@/api'
import { useConfirmStore } from '@/stores/confirm'
import { useToastStore } from '@/stores/toast'
import Avatar from '@/components/Avatar.vue'
import MarkdownView from '@/components/MarkdownView.vue'

/**
 * 举报详情弹窗：展示举报快照、被举报内容与所属问题，并在待处理状态下提供受理/驳回表单。
 *
 * 列表页只负责打开（传入 detail）与关闭，处理成功通过 handled 事件通知列表刷新。
 */
const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['close', 'handled'])

const toast = useToastStore()
const confirm = useConfirmStore()

const handling = ref(false)
const form = reactive({ accepted: true, note: '', deleteContent: true })

// 每次打开新的举报都重置处理表单
watch(
  () => props.detail,
  () => {
    form.accepted = true
    form.note = ''
    form.deleteContent = true
  },
)

function statusMeta(value) {
  if (Number(value) === 0) return { label: '待处理', cls: 'badge-warning' }
  if (Number(value) === 2) return { label: '已驳回', cls: 'badge-error' }
  return { label: '已受理', cls: 'badge-success' }
}

function targetStatusMeta(value) {
  return Number(value) === 1
    ? { label: '正常', cls: 'badge-success' }
    : { label: '已删除', cls: 'badge-error' }
}

function reviewMeta(value) {
  if (Number(value) === 0) return { label: '待审核', cls: 'badge-warning' }
  if (Number(value) === 2) return { label: '未通过', cls: 'badge-error' }
  return { label: '已通过', cls: 'badge-success' }
}

async function submitHandle() {
  const report = props.detail?.report
  if (!report) return
  const note = form.note.trim()
  if (!form.accepted && !note) {
    toast.warning('请填写驳回说明')
    return
  }
  if (form.accepted && form.deleteContent) {
    const ok = await confirm.ask({
      title: '受理并删除内容',
      message: '受理后将同时删除被举报内容，删除操作会同步通知内容作者，确认继续？',
      confirmText: '受理并删除',
      danger: true,
    })
    if (!ok) return
  }
  handling.value = true
  try {
    await adminApi.handleReport(report.id, {
      accepted: form.accepted,
      note: note || null,
      deleteContent: form.accepted && form.deleteContent,
    })
    toast.success(form.accepted ? '举报已受理' : '举报已驳回')
    emit('handled')
  } finally {
    handling.value = false
  }
}
</script>

<template>
  <dialog v-if="detail" class="modal modal-open">
    <div class="modal-box max-w-3xl">
      <div class="flex items-start justify-between gap-3">
        <div class="flex items-start gap-3">
          <span
            class="grid size-10 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-rose-500 to-orange-500 text-white"
          >
            <Flag class="size-5" />
          </span>
          <div>
            <h3 class="text-base font-semibold ui-text-strong">
              举报详情 #{{ detail.report?.id }}
            </h3>
            <div class="mt-1 flex flex-wrap items-center gap-1.5">
              <span class="badge badge-sm" :class="statusMeta(detail.report?.status).cls">
                {{ statusMeta(detail.report?.status).label }}
              </span>
              <span class="badge badge-outline badge-sm">{{ detail.report?.targetTypeName }}</span>
              <span class="badge badge-ghost badge-sm">{{ detail.report?.reasonName }}</span>
            </div>
          </div>
        </div>
        <button
          class="btn btn-ghost btn-circle btn-sm"
          type="button"
          aria-label="关闭"
          @click="emit('close')"
        >
          <X class="size-4" />
        </button>
      </div>

      <div v-if="loading" class="py-10 text-center text-sm ui-text-muted">加载中…</div>
      <div v-else class="mt-4 max-h-[58vh] space-y-4 overflow-y-auto pr-1">
        <div class="grid gap-3 sm:grid-cols-2">
          <div class="rounded-xl ui-bg-soft p-3">
            <p class="text-xs ui-text-muted">举报人</p>
            <p class="mt-1 text-sm font-medium ui-text-strong">
              {{ detail.report?.reporterName || '未知用户' }}
              <span v-if="detail.report?.reporterUserId" class="text-xs font-normal ui-text-muted">
                @{{ detail.report.reporterUserId }}
              </span>
            </p>
          </div>
          <div class="rounded-xl ui-bg-soft p-3">
            <p class="text-xs ui-text-muted">举报时间</p>
            <p class="mt-1 text-sm font-medium ui-text-strong">{{ detail.report?.createTime }}</p>
          </div>
          <div class="rounded-xl ui-bg-soft p-3">
            <p class="text-xs ui-text-muted">被举报内容作者</p>
            <p class="mt-1 text-sm font-medium ui-text-strong">
              {{ detail.report?.targetAuthorName || '未知用户' }}
            </p>
          </div>
          <div class="rounded-xl ui-bg-soft p-3">
            <p class="text-xs ui-text-muted">内容当前状态</p>
            <p class="mt-1 flex flex-wrap gap-1.5">
              <span class="badge badge-sm" :class="targetStatusMeta(detail.report?.targetStatus).cls">
                {{ targetStatusMeta(detail.report?.targetStatus).label }}
              </span>
              <span class="badge badge-sm" :class="reviewMeta(detail.report?.targetReviewStatus).cls">
                {{ reviewMeta(detail.report?.targetReviewStatus).label }}
              </span>
            </p>
          </div>
        </div>

        <div v-if="detail.report?.description" class="rounded-xl border ui-border p-4">
          <p class="text-xs ui-text-muted">举报补充说明</p>
          <p class="mt-2 whitespace-pre-wrap break-words text-sm ui-text-base">
            {{ detail.report.description }}
          </p>
        </div>

        <div class="rounded-xl border ui-border p-4">
          <p class="mb-2 text-xs ui-text-muted">举报时内容快照</p>
          <p class="whitespace-pre-wrap break-words text-sm ui-text-base">
            {{ detail.report?.targetSnapshot || '（无内容快照）' }}
          </p>
        </div>

        <div class="rounded-xl border ui-border p-4">
          <p class="mb-2 text-xs ui-text-muted">所属问题</p>
          <template v-if="detail.question">
            <div class="flex items-start justify-between gap-3">
              <div class="min-w-0">
                <p class="text-sm font-semibold ui-text-strong">{{ detail.question.title }}</p>
                <p class="mt-1 text-xs ui-text-muted">
                  {{ detail.question.authorName || '未知用户' }}
                  <span v-if="detail.question.createTime"> · {{ detail.question.createTime }}</span>
                </p>
              </div>
              <RouterLink
                :to="`/question/${detail.question.questionId}`"
                class="btn btn-ghost btn-xs ui-text-brand shrink-0"
              >
                查看问题<ArrowUpRight class="size-3.5" />
              </RouterLink>
            </div>
            <div class="mt-2 flex flex-wrap gap-1.5">
              <span class="badge badge-sm" :class="targetStatusMeta(detail.question.status).cls">
                {{ targetStatusMeta(detail.question.status).label }}
              </span>
              <span class="badge badge-sm" :class="reviewMeta(detail.question.reviewStatus).cls">
                {{ reviewMeta(detail.question.reviewStatus).label }}
              </span>
            </div>
          </template>
          <p v-else class="text-sm ui-text-muted">问题不存在或已被彻底删除</p>
        </div>

        <div v-if="detail.commentDetail" class="space-y-3">
          <div class="rounded-xl border ui-border p-4">
            <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
              <p class="text-xs ui-text-muted">
                被举报评论 #{{ detail.commentDetail.comment?.commentId }}
              </p>
              <div class="flex gap-1.5">
                <span
                  class="badge badge-xs"
                  :class="targetStatusMeta(detail.commentDetail.comment?.status).cls"
                >
                  {{ targetStatusMeta(detail.commentDetail.comment?.status).label }}
                </span>
                <span
                  class="badge badge-xs"
                  :class="reviewMeta(detail.commentDetail.comment?.reviewStatus).cls"
                >
                  {{ reviewMeta(detail.commentDetail.comment?.reviewStatus).label }}
                </span>
              </div>
            </div>
            <div class="flex items-center gap-2">
              <Avatar
                :src="detail.commentDetail.comment?.authorHeadUrl"
                :name="detail.commentDetail.comment?.authorName"
                :size="28"
              />
              <p class="text-xs ui-text-muted">
                {{ detail.commentDetail.comment?.authorName || '未知用户' }} ·
                {{ detail.commentDetail.comment?.createTime }}
              </p>
            </div>
            <div class="mt-2">
              <MarkdownView :content="detail.commentDetail.comment?.content || ''" />
            </div>
          </div>

          <div v-if="detail.commentDetail.parentComment" class="rounded-xl border ui-border p-4">
            <p class="text-xs ui-text-muted">
              被回复的评论 #{{ detail.commentDetail.parentComment.commentId }} ·
              {{ detail.commentDetail.parentComment.authorName || '未知用户' }}
            </p>
            <p class="mt-2 whitespace-pre-wrap break-words text-sm ui-text-base">
              {{ detail.commentDetail.parentComment.content || '（无内容）' }}
            </p>
          </div>
        </div>

        <div v-if="Number(detail.report?.status) !== 0" class="rounded-xl border ui-border p-4">
          <p class="text-sm font-semibold ui-text-strong">处理结果</p>
          <div class="mt-2 flex flex-wrap items-center gap-2 text-xs ui-text-muted">
            <span class="badge badge-sm" :class="statusMeta(detail.report.status).cls">
              {{ statusMeta(detail.report.status).label }}
            </span>
            <span>{{ detail.report.handlerName || '管理员' }}</span>
            <span>· {{ detail.report.handleTime }}</span>
            <span v-if="Number(detail.report.contentRemoved) === 1" class="text-rose-500">
              · 已同步删除被举报内容
            </span>
          </div>
          <p v-if="detail.report.handleNote" class="mt-2 whitespace-pre-wrap text-sm ui-text-base">
            {{ detail.report.handleNote }}
          </p>
        </div>

        <div v-if="Number(detail.report?.status) === 0" class="rounded-xl border ui-border p-4">
          <p class="text-sm font-semibold ui-text-strong">处理举报</p>
          <div class="mt-3 flex flex-wrap gap-2">
            <button
              class="btn btn-sm"
              :class="form.accepted ? 'btn-primary' : 'btn-ghost'"
              type="button"
              @click="form.accepted = true"
            >
              <CheckCircle2 class="size-4" />受理举报
            </button>
            <button
              class="btn btn-sm"
              :class="!form.accepted ? 'btn-error' : 'btn-ghost'"
              type="button"
              @click="form.accepted = false"
            >
              <XCircle class="size-4" />驳回举报
            </button>
          </div>
          <label class="mt-3 block">
            <span class="mb-1 block text-xs font-medium ui-text-base">
              {{ form.accepted ? '处理说明（选填）' : '驳回说明（必填）' }}
            </span>
            <textarea
              v-model="form.note"
              rows="3"
              maxlength="500"
              class="textarea textarea-bordered w-full text-sm focus:outline-none"
              :placeholder="
                form.accepted
                  ? '例如：内容确实违规，已同步删除并通知作者'
                  : '例如：经核查内容未违反社区规范，举报不成立'
              "
            />
            <span class="mt-1 block text-right text-xs ui-text-muted">{{ form.note.length }} / 500</span>
          </label>
          <label
            v-if="form.accepted"
            class="mt-1 flex cursor-pointer select-none items-center gap-2 text-sm ui-text-base"
          >
            <input v-model="form.deleteContent" type="checkbox" class="checkbox checkbox-sm" />
            同时删除被举报内容
          </label>
          <div class="mt-4 flex justify-end">
            <button
              class="btn btn-primary btn-sm"
              type="button"
              :disabled="handling"
              @click="submitHandle"
            >
              <Trash2 v-if="form.accepted && form.deleteContent" class="size-4" />
              <CheckCircle2 v-else class="size-4" />
              {{ handling ? '提交中…' : '提交处理' }}
            </button>
          </div>
        </div>
      </div>

      <div class="modal-action">
        <button class="btn btn-ghost btn-sm" type="button" @click="emit('close')">关闭</button>
      </div>
    </div>
  </dialog>
</template>
