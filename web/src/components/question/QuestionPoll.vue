<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { CalendarClock, Check, Lock, Users } from '@lucide/vue'
import { questionApi } from '@/api'
import { useSessionStore } from '@/stores/session'
import { useToastStore } from '@/stores/toast'
import { formatDateTime } from '@/utils/format'

/**
 * 帖子投票卡片：展示选项、投票、结果。
 *
 * 规则全部由服务端给出（canVote / showResults / closed），这里只负责交互：
 * - 单人一票、投出后不可改（服务端同样会拒），按钮提交后整块换成结果；
 * - 「投票后可见结果」时，未投票前不展示百分比；
 * - 结果里以参与人数为分母：单选合计 100%，多选可超过 100%（业内通行口径）。
 */
const props = defineProps({
  poll: { type: Object, required: true },
})
const emit = defineEmits(['voted'])

const router = useRouter()
const session = useSessionStore()
const toast = useToastStore()

const selected = ref([])
const submitting = ref(false)

/** 投票标题由作者自定义，没填时回退成「投票」 */
const title = computed(() => (props.poll?.title || '').trim() || '投票')

const multiple = computed(() => Number(props.poll?.selectionMode) === 1)
const maxChoices = computed(() => Math.max(1, Number(props.poll?.maxChoices || 1)))
const voters = computed(() => Number(props.poll?.voterCount || 0))
const myChoices = computed(() => new Set((props.poll?.myOptionIds || []).map(Number)))
const showResults = computed(() => !!props.poll?.showResults)
const canVote = computed(() => !!props.poll?.canVote)
const options = computed(() => props.poll?.options || [])
const selectedCount = computed(() => selected.value.length)

// 切换投票（例如从详情刷新）时清空本地选择，避免残留上一题的勾选
watch(
  () => props.poll?.pollId,
  () => {
    selected.value = []
  },
)

const deadlineText = computed(() => {
  const end = Number(props.poll?.endTime || 0)
  if (!end) return '不限时间'
  return `${formatDateTime(end)} 截止`
})

/** 选项百分比：以参与人数为分母，多选时合计会超过 100% */
function percentOf(option) {
  if (!showResults.value || !voters.value) return 0
  return Math.round((Number(option.voteCount || 0) / voters.value) * 100)
}

function isMine(optionId) {
  return myChoices.value.has(Number(optionId))
}

function isSelected(optionId) {
  return selected.value.includes(Number(optionId))
}

function choose(option) {
  if (!canVote.value) return
  const id = Number(option.optionId)
  if (!multiple.value) {
    selected.value = [id]
    return
  }
  if (isSelected(id)) {
    selected.value = selected.value.filter((item) => item !== id)
    return
  }
  if (selected.value.length >= maxChoices.value) {
    toast.warning(`最多只能选择 ${maxChoices.value} 项`)
    return
  }
  selected.value = [...selected.value, id]
}

async function submit() {
  if (!session.loggedIn) {
    toast.warning('请先登录后参与投票')
    router.push({ name: 'sign-in', query: { redirect: router.currentRoute.value.fullPath } })
    return
  }
  if (!selectedCount.value) return toast.warning('请先选择选项')
  submitting.value = true
  try {
    const updated = await questionApi.votePoll(props.poll.questionId, selected.value)
    selected.value = []
    emit('voted', updated)
    toast.success('投票成功')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <!-- 不加 surface：投票卡嵌在问题卡片里，再套一层边框会显得两层框叠在一起 -->
  <section class="mt-5 mb-6">
    <div class="mb-3 flex flex-wrap items-center gap-x-2 gap-y-1">
      <h2 class="section-title">{{ title }}</h2>
      <span class="badge badge-sm badge-outline ui-border">{{ multiple ? '多选' : '单选' }}</span>
      <span v-if="multiple" class="text-xs ui-text-muted">最多选 {{ maxChoices }} 项</span>
      <span class="ml-auto flex items-center gap-1 text-xs ui-text-muted">
        <Users class="size-3.5" />
        <template v-if="showResults">{{ voters }} 人参与</template>
        <template v-else>结果投票后可见</template>
      </span>
    </div>

    <div class="space-y-2">
      <button
        v-for="option in options"
        :key="option.optionId"
        type="button"
        class="poll-option"
        :class="{
          'poll-option--selected': canVote && isSelected(option.optionId),
          'poll-option--mine': !canVote && isMine(option.optionId),
          'poll-option--static': !canVote,
        }"
        :disabled="!canVote"
        @click="choose(option)"
      >
        <!-- 结果条：结果可见时铺在选项文字下面，直观看出占比 -->
        <span v-if="showResults" class="poll-option__bar" :style="{ width: `${percentOf(option)}%` }" />
        <span class="poll-option__body">
          <span v-if="canVote" class="poll-option__control" aria-hidden="true">
            <Check v-if="isSelected(option.optionId)" class="size-3" />
          </span>
          <span v-else-if="isMine(option.optionId)" class="poll-option__control poll-option__control--mine">
            <Check class="size-3" />
          </span>
          <span class="min-w-0 flex-1 break-words text-left text-sm ui-text-strong">{{ option.content }}</span>
          <span v-if="showResults" class="shrink-0 text-xs tabular-nums ui-text-muted">
            {{ option.voteCount }} 票 · {{ percentOf(option) }}%
          </span>
        </span>
      </button>
    </div>

    <div class="mt-3 flex flex-wrap items-center gap-2 text-xs ui-text-muted">
      <span class="flex items-center gap-1">
        <CalendarClock class="size-3.5" />{{ deadlineText }}
      </span>

      <template v-if="canVote">
        <span class="ml-auto">{{ multiple ? `已选 ${selectedCount}/${maxChoices}` : '' }}</span>
        <button
          class="btn btn-primary btn-sm"
          type="button"
          :disabled="submitting || !selectedCount"
          @click="submit"
        >
          {{ submitting ? '提交中…' : '投票' }}
        </button>
      </template>

      <template v-else-if="poll.closed">
        <span class="ml-auto font-medium">投票已结束</span>
      </template>

      <template v-else-if="poll.voted">
        <span class="ml-auto font-medium text-[var(--brand)]">已投票 · 不可修改</span>
      </template>

      <template v-else>
        <span class="ml-auto flex items-center gap-1">
          <Lock class="size-3.5" />
          <button type="button" class="font-medium text-[var(--brand)] hover:underline" @click="router.push({ name: 'sign-in', query: { redirect: router.currentRoute.value.fullPath } })">
            登录后参与投票
          </button>
        </span>
      </template>
    </div>
  </section>
</template>
