<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import Avatar from '@/components/Avatar.vue'

/**
 * @提及 的候选浮层。只负责展示与定位，键盘/插入由编辑器调用点处理。
 *
 * 用 fixed 定位跟随光标：评论框与编辑器所在的卡片常有 overflow，
 * absolute 会被裁掉；同时层级要高于 daisyUI 的弹窗（.modal 自带 999）。
 */
const props = defineProps({
  open: { type: Boolean, default: false },
  items: { type: Array, default: () => [] },
  active: { type: Number, default: 0 },
  position: { type: Object, default: () => ({ left: 0, top: 0, bottom: 0 }) },
  loading: { type: Boolean, default: false },
})
const emit = defineEmits(['select', 'update:active'])

const PANEL_WIDTH = 268
const PANEL_MAX_HEIGHT = 264
const itemRefs = ref([])

const panelStyle = computed(() => {
  const viewportWidth = typeof window === 'undefined' ? 1024 : window.innerWidth
  const viewportHeight = typeof window === 'undefined' ? 768 : window.innerHeight
  const { left = 0, top = 0, bottom = 0 } = props.position || {}
  const x = Math.max(8, Math.min(left, viewportWidth - PANEL_WIDTH - 12))
  // 光标下方空间不够时翻到上方，避免浮层被视口底部裁掉
  const showBelow = viewportHeight - bottom >= PANEL_MAX_HEIGHT + 16 || bottom <= 0
  return showBelow
    ? { left: `${x}px`, top: `${Math.max(8, bottom + 6)}px` }
    : { left: `${x}px`, bottom: `${viewportHeight - top + 6}px` }
})

function setItemRef(el, index) {
  if (el) itemRefs.value[index] = el
  else delete itemRefs.value[index]
}

watch(
  () => [props.active, props.items],
  () => {
    nextTick(() => itemRefs.value[props.active]?.scrollIntoView?.({ block: 'nearest' }))
  },
)
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="mention-panel"
      :style="panelStyle"
      role="listbox"
      aria-label="提及用户"
      @mousedown.prevent
    >
      <p class="mention-panel__head">
        提及用户
        <span v-if="loading" class="ui-text-muted">搜索中…</span>
      </p>
      <ul class="mention-panel__list">
        <li v-for="(user, index) in items" :key="user.id">
          <button
            :ref="(el) => setItemRef(el, index)"
            type="button"
            role="option"
            :aria-selected="index === active"
            class="mention-panel__item"
            :class="{ 'mention-panel__item--active': index === active }"
            @mouseenter="emit('update:active', index)"
            @click="emit('select', index)"
          >
            <Avatar :src="user.headUrl" :name="user.userName" :size="28" />
            <span class="min-w-0 flex-1 text-left">
              <span class="block truncate text-sm font-medium ui-text-strong">
                {{ user.userName }}
              </span>
              <span class="block truncate text-xs ui-text-muted">
                @{{ user.userId }}
                <template v-if="user.simpleSelfIntroduction">
                  · {{ user.simpleSelfIntroduction }}
                </template>
              </span>
            </span>
          </button>
        </li>
      </ul>
      <p v-if="!items.length && !loading" class="px-3 py-2.5 text-xs ui-text-muted">
        没有找到用户，试试输入昵称的开头几个字
      </p>
    </div>
  </Teleport>
</template>
