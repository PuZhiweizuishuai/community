<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import Vditor from 'vditor'
import 'vditor/dist/index.css'
import { useThemeStore } from '@/stores/theme'
import { vditorPreviewTheme, vditorThemeOf } from '@/utils/vditorTheme'
import { linkifyMentions, resolveMentionUsers } from '@/utils/mentions'
import {
  bindVditorCopyDelegate,
  hardenVditorInlineHandlers,
  openVditorLinksInNewTab,
} from '@/utils/vditorCsp'

const theme = useThemeStore()
const router = useRouter()

const props = defineProps({
  content: { type: String, default: '' },
  anchor: { type: Number, default: 1 },
})
const emit = defineEmits(['rendered'])

const el = ref(null)
let disposed = false
let unbindCopy = () => {}
// 每次渲染递增，异步补全 @链接 时用它判断结果是否还属于最新一次渲染
let renderSeq = 0

// @提及 的补链需要等正文真正落地：Vditor 的 Lute 是按需异步加载的，
// preview 的 after 回调触发时正文可能还是空的，所以额外监听 DOM 变化补一次。
let mentionObserver = null
let mentionFrame = 0
let applyingMentions = false

/**
 * 正文里的 `@昵称` 需要变成指向对方主页的链接，但昵称 → 用户 id 的映射要问后端。
 * 先就地渲染，再把已缓存的提及连上；没缓存的批量请求一次后重试，
 * 这样首屏不会因为等接口而空白。
 */
async function applyMentions(root, seq) {
  if (!root || applyingMentions) return
  applyingMentions = true
  try {
    const missing = linkifyMentions(root)
    if (!missing.length) return
    await resolveMentionUsers(missing)
    if (disposed || seq !== renderSeq || !el.value) return
    linkifyMentions(el.value)
  } finally {
    applyingMentions = false
  }
}

function scheduleMentions() {
  if (mentionFrame || disposed || !el.value) return
  mentionFrame = requestAnimationFrame(() => {
    mentionFrame = 0
    applyMentions(el.value, renderSeq)
  })
}

async function render() {
  if (!el.value || disposed) return
  await nextTick()
  const seq = ++renderSeq
  el.value.innerHTML = ''
  Vditor.preview(el.value, props.content || '', {
    // 代码高亮主题 / 内容主题必须显式指定，默认永远是亮色 github
    ...vditorPreviewTheme(theme.isDark),
    mode: vditorThemeOf(theme.isDark).previewMode,
    anchor: props.anchor,
    markdown: { toc: true },
    after: () => {
      // 剥掉 Vditor 注入的内联事件处理器（严格 CSP 下会被拦截），改用委托复制
      hardenVditorInlineHandlers(el.value)
      // 正文外链统一新标签页打开，页内锚点保持原样
      openVditorLinksInNewTab(el.value)
      // @提及 链接在站内跳转，避免整页刷新（也避免被上面的新窗口规则接管）
      applyMentions(el.value, seq)
      emit('rendered', el.value)
    },
  })
}

/** 站内 @链接 走前端路由，保留阅读位置 */
function onClickMention(event) {
  const link = event.target?.closest?.('a.mention')
  if (!link) return
  event.preventDefault()
  event.stopPropagation()
  router.push(link.getAttribute('href'))
}

onMounted(() => {
  unbindCopy = bindVditorCopyDelegate(el.value)
  el.value?.addEventListener('click', onClickMention)
  if (el.value) {
    mentionObserver = new MutationObserver(() => {
      // 补链动作本身会改动 DOM，忽略这些自己触发的变更，避免死循环
      if (applyingMentions) return
      scheduleMentions()
    })
    mentionObserver.observe(el.value, { childList: true, subtree: true })
  }
  render()
})
watch(() => props.content, render)
watch(() => theme.isDark, render)
onBeforeUnmount(() => {
  disposed = true
  mentionObserver?.disconnect()
  if (mentionFrame) cancelAnimationFrame(mentionFrame)
  unbindCopy()
  el.value?.removeEventListener('click', onClickMention)
})
</script>

<template>
  <div ref="el" class="markdown-body vditor-reset min-h-[2rem]" />
</template>
