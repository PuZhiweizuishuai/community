<script setup>
import { computed } from 'vue'
import { ShieldCheck, SquarePen, TriangleAlert } from '@lucide/vue'

/**
 * 问题详情顶部的审核状态横幅：仅作者与管理员能看到未公开的内容。
 * 标题/状态判定集中在这里，避免详情页模板里堆叠三层三元表达式。
 */
const props = defineProps({
  question: { type: Object, required: true },
  canEdit: { type: Boolean, default: false },
})

const reviewStatus = computed(() => Number(props.question?.reviewStatus ?? 1))
const reviewPending = computed(() => reviewStatus.value === 0)
const reviewRejected = computed(() => reviewStatus.value === 2)
</script>

<template>
  <div
    v-if="reviewStatus !== 1"
    class="mb-4 rounded-xl border p-4"
    :class="reviewPending ? 'border-amber-200 bg-amber-50' : 'border-rose-200 bg-rose-50'"
  >
    <div class="flex items-start gap-2.5">
      <component
        :is="reviewPending ? ShieldCheck : TriangleAlert"
        class="mt-0.5 size-5 shrink-0"
        :class="reviewPending ? 'text-amber-500' : 'text-rose-500'"
      />
      <div class="min-w-0 flex-1">
        <p class="text-sm font-semibold" :class="reviewPending ? 'text-amber-700' : 'text-rose-700'">
          {{ reviewPending ? '该内容正在审核中' : '该内容未通过审核' }}
        </p>
        <p
          class="mt-1 text-xs leading-relaxed"
          :class="reviewPending ? 'text-amber-600' : 'text-rose-600'"
        >
          {{
            reviewPending
              ? '当前仅你和管理员可见，审核通过后将自动公开展示。'
              : '其他用户暂时无法查看，请按以下审核意见修改后重新提交。'
          }}
        </p>
        <div
          v-if="reviewRejected && (question.reviewReason || question.reviewSuggestion)"
          class="mt-2 space-y-1 text-xs leading-relaxed text-rose-600"
        >
          <p v-if="question.reviewReason"><b>原因：</b>{{ question.reviewReason }}</p>
          <p v-if="question.reviewSuggestion"><b>修改建议：</b>{{ question.reviewSuggestion }}</p>
        </div>
        <RouterLink
          v-if="canEdit"
          :to="`/publish/${question.questionId}`"
          class="btn btn-xs mt-3"
          :class="reviewPending ? 'btn-warning' : 'btn-error text-white'"
        >
          <SquarePen class="size-3.5" />{{ reviewPending ? '继续修改' : '修改并重新提交' }}
        </RouterLink>
      </div>
    </div>
  </div>
</template>
