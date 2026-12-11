<script setup>
import { reactive, ref, watch } from 'vue'
import { Flag, X } from '@lucide/vue'
import { reportApi } from '@/api'
import { useToastStore } from '@/stores/toast'

/**
 * 举报弹窗：问题与评论共用。
 *
 * 由父组件通过 target 传入被举报对象（null 表示关闭），提交成功后 emit close，
 * 表单状态与请求都收敛在这里，详情页只负责「点举报」这一件事。
 */
const props = defineProps({
  target: { type: Object, default: null },
})

const emit = defineEmits(['close'])

const toast = useToastStore()
const submitting = ref(false)
const form = reactive({ reason: 'spam', description: '' })

const reasons = [
  { value: 'spam', label: '垃圾广告' },
  { value: 'abuse', label: '辱骂攻击' },
  { value: 'porn', label: '色情低俗' },
  { value: 'illegal', label: '违法违规' },
  { value: 'other', label: '其他' },
]

// 每次打开重置表单，避免带上一次的输入
watch(
  () => props.target,
  () => {
    form.reason = 'spam'
    form.description = ''
  },
)

async function submit() {
  if (!props.target) return
  const description = form.description.trim()
  if (form.reason === 'other' && !description) {
    toast.warning('请补充举报说明')
    return
  }
  submitting.value = true
  try {
    await reportApi.create({
      targetType: props.target.targetType,
      targetId: props.target.targetId,
      reason: form.reason,
      description,
    })
    toast.success('举报已提交，我们会尽快处理')
    emit('close')
  } finally {
    submitting.value = false
  }
}

function close() {
  emit('close')
}
</script>

<template>
  <dialog v-if="target" class="modal modal-open">
    <div class="modal-box max-w-lg">
      <div class="flex items-start justify-between gap-3">
        <div class="flex items-start gap-3">
          <span
            class="grid size-10 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-rose-500 to-orange-500 text-white"
          >
            <Flag class="size-5" />
          </span>
          <div>
            <h3 class="text-base font-semibold ui-text-strong">
              举报{{ target.targetType === 'question' ? '问题' : '评论' }}
            </h3>
            <p class="mt-0.5 text-xs ui-text-muted">
              请选择举报理由并补充必要说明，管理员会尽快处理
            </p>
          </div>
        </div>
        <button
          class="btn btn-ghost btn-circle btn-sm"
          type="button"
          aria-label="关闭"
          @click="close"
        >
          <X class="size-4" />
        </button>
      </div>

      <div class="mt-4 rounded-xl ui-bg-soft p-3 text-sm ui-text-base">
        <p class="line-clamp-3">{{ target.snapshot || '（无内容）' }}</p>
      </div>

      <label class="form-control mt-4">
        <span class="label-text mb-1 text-xs font-medium ui-text-base"
          >举报理由 <span class="text-rose-500">*</span></span
        >
        <select v-model="form.reason" class="select select-bordered select-sm w-full focus:outline-none">
          <option v-for="item in reasons" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>

      <label class="form-control mt-3">
        <span class="label-text mb-1 text-xs font-medium ui-text-base">
          补充说明{{ form.reason === 'other' ? '（必填）' : '（选填）' }}
        </span>
        <textarea
          v-model="form.description"
          rows="3"
          maxlength="500"
          class="textarea textarea-bordered w-full text-sm focus:outline-none"
          placeholder="请描述违规情况，便于管理员核实处理"
        />
        <span class="mt-1 text-right text-xs ui-text-muted">{{ form.description.length }} / 500</span>
      </label>

      <p class="mt-2 text-xs ui-text-muted">请如实举报，恶意举报可能会影响账号信用。</p>

      <div class="modal-action">
        <button class="btn btn-ghost btn-sm" type="button" @click="close">取消</button>
        <button class="btn btn-primary btn-sm" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : '提交举报' }}
        </button>
      </div>
    </div>
  </dialog>
</template>
