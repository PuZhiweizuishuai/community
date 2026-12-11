<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { commentApi } from '@/api'
import Captcha from '@/components/Captcha.vue'
import MentionSuggest from '@/components/MentionSuggest.vue'
import { useMentionSuggest } from '@/composables/useMentionSuggest'
import { mentionQuery, textareaCaretRect } from '@/utils/mentions'

const props = defineProps({
  questionId: { type: Number, required: true },
  /** 被回复的评论 id；topLevel 为 true 时忽略 */
  targetCommentId: { type: Number, default: 0 },
  targetName: { type: String, default: '' },
  /** 直接评论问题（一级评论），消息中心里对方的那条评论已不存在时使用 */
  topLevel: { type: Boolean, default: false },
})
const emit = defineEmits(['created', 'cancel', 'error'])

const content = ref('')
const captcha = ref('')
// 验证码失效后通过换 key 重新挂载，强制换一张新图
const captchaKey = ref(0)
const submitting = ref(false)
const errorText = ref('')
const textareaRef = ref(null)

const placeholder = computed(() => {
  if (props.topLevel) return '友善地表达你的观点…（输入 @ 可以提及他人）'
  return props.targetName ? `回复 @${props.targetName}…` : '友善地表达你的观点…（输入 @ 可以提及他人）'
})

// @提及：普通 textarea 需要自己算光标坐标与替换已输入的昵称前缀
const mentionSuggest = useMentionSuggest()
const {
  open: mentionOpen,
  items: mentionItems,
  active: mentionActive,
  position: mentionPosition,
  loading: mentionLoading,
} = mentionSuggest

/** 光标前出现 `@前缀` 时展开候选；多选/无 @ 时收起 */
function syncMention() {
  const el = textareaRef.value
  if (!el) return
  if (el.selectionStart !== el.selectionEnd) {
    mentionSuggest.close()
    return
  }
  const trigger = mentionQuery(el.value.slice(0, el.selectionStart))
  if (!trigger) {
    mentionSuggest.close()
    return
  }
  mentionSuggest.request(trigger.query, textareaCaretRect(el))
}

function insertMention(user) {
  const el = textareaRef.value
  if (!el || !user?.userName) return
  const start = el.selectionStart
  const typed = mentionSuggest.query.value || ''
  // 把「@ + 已输入前缀」整段换成完整昵称：前缀大小写不一致时也不会拼错
  const tokenStart = Math.max(0, start - typed.length)
  const next = `${el.value.slice(0, tokenStart)}${user.userName} ${el.value.slice(el.selectionEnd)}`
  content.value = next
  mentionSuggest.close()
  nextTick(() => {
    el.focus()
    const caret = tokenStart + user.userName.length + 1
    el.setSelectionRange(caret, caret)
  })
}

function onKeydown(event) {
  // 发送快捷键优先，避免联想层把 Ctrl+Enter 当成「选中候选」
  if (event.ctrlKey || event.metaKey) {
    mentionSuggest.close()
    return
  }
  if (!mentionOpen.value) return
  const action = mentionSuggest.handleKey(event)
  if (!action) return
  event.preventDefault()
  event.stopPropagation()
  if (action === 'pick') insertMention(mentionItems.value[mentionActive.value])
  if (action === 'close') mentionSuggest.close()
}

onMounted(() => nextTick(() => textareaRef.value?.focus?.()))

async function submit() {
  const text = content.value.trim()
  if (!text || submitting.value) return
  errorText.value = ''
  submitting.value = true
  try {
    const created = await commentApi.create({
      questionId: props.questionId,
      parentId: props.topLevel ? props.questionId : props.targetCommentId,
      content: text,
      type: props.topLevel ? 1 : 2,
      captcha: captcha.value,
    })
    content.value = ''
    mentionSuggest.close()
    emit('created', created)
  } catch (err) {
    errorText.value = err?.message || '发布失败，请稍后重试'
    // 验证码一次性使用，失败后立即换一张，避免用户重试时一直报验证码错误
    captcha.value = ''
    captchaKey.value += 1
    emit('error', err)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="mt-3 rounded-lg border ui-border ui-bg-soft p-3">
    <textarea
      ref="textareaRef"
      v-model="content"
      rows="3"
      maxlength="5000"
      class="textarea textarea-bordered w-full min-h-[6.5rem] resize-y text-sm focus:outline-none sm:min-h-[4.5rem]"
      :placeholder="placeholder"
      @input="syncMention"
      @keydown.exact="onKeydown"
      @keydown.ctrl.enter.exact.prevent="submit"
      @keydown.meta.enter.exact.prevent="submit"
      @click="syncMention"
      @blur="mentionSuggest.close()"
    />
    <MentionSuggest
      :open="mentionOpen"
      :items="mentionItems"
      :active="mentionActive"
      :position="mentionPosition"
      :loading="mentionLoading"
      @select="insertMention(mentionItems[$event])"
      @update:active="mentionSuggest.setActive"
    />
    <p v-if="errorText" class="mt-1.5 text-xs text-error">{{ errorText }}</p>
    <div class="mt-2 flex flex-wrap items-center gap-2">
      <div class="w-full sm:w-56"><Captcha :key="captchaKey" v-model="captcha" /></div>
      <div class="ml-auto flex items-center gap-1.5">
        <button class="btn btn-ghost btn-xs sm:btn-sm" type="button" @click="emit('cancel')">
          取消
        </button>
        <button
          class="btn btn-primary btn-xs sm:btn-sm"
          type="button"
          :disabled="submitting || !content.trim()"
          @click="submit"
        >
          {{ submitting ? '发布中…' : '发布回复' }}
        </button>
      </div>
    </div>
  </div>
</template>
