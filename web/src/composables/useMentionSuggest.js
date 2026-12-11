import { ref } from 'vue'
import { mentionApi } from '@/api'

/**
 * @提及 联想的状态机，只负责「候选列表 + 高亮项 + 位置」，不关心
 * 具体是 textarea 还是 Vditor（两种编辑器的取值与插入由调用方处理）。
 *
 * 交互约定：
 * - 打 `@` 立即请求一次候选（关键词为空时后端返回热门用户），之后按输入防抖；
 * - 上下键移动高亮、Enter/Tab 选中、Esc 关闭，其余按键留给编辑器；
 * - 请求带序号，慢响应回来不会覆盖新一轮的结果。
 */
export function useMentionSuggest() {
  const open = ref(false)
  const loading = ref(false)
  const items = ref([])
  const active = ref(0)
  /** 候选依赖的当前已输入前缀，插入时用它算「昵称剩余部分」 */
  const query = ref('')
  const position = ref({ left: 0, top: 0, bottom: 0 })

  let timer = 0
  let requestId = 0

  function close() {
    if (timer) {
      clearTimeout(timer)
      timer = 0
    }
    requestId += 1
    open.value = false
    items.value = []
    active.value = 0
    query.value = ''
  }

  /** 打开候选（anchor 为光标位置，用于定位浮层） */
  function request(keyword, anchor) {
    query.value = keyword || ''
    if (anchor) position.value = anchor
    const current = ++requestId
    if (timer) clearTimeout(timer)
    // 刚打 @ 时立刻给结果，继续输入时防抖，避免每个字符一次请求
    timer = setTimeout(() => {
      timer = 0
      load(query.value, current)
    }, keyword ? 150 : 0)
  }

  async function load(keyword, current) {
    loading.value = true
    try {
      const list = await mentionApi.suggest(keyword)
      if (current !== requestId) return
      items.value = Array.isArray(list) ? list : []
      active.value = 0
      // 即使没有候选也展开，展示「没有找到」的提示，用户才知道 @ 功能在生效
      open.value = true
    } catch {
      if (current !== requestId) return
      items.value = []
      open.value = false
    } finally {
      if (current === requestId) loading.value = false
    }
  }

  function move(step) {
    if (!items.value.length) return
    const total = items.value.length
    active.value = (active.value + step + total) % total
  }

  /** 鼠标悬停/外部指令设置高亮项 */
  function setActive(index) {
    const total = items.value.length
    if (!total) return
    active.value = Math.max(0, Math.min(index, total - 1))
  }

  /** 当前高亮的候选人 */
  function current() {
    return items.value[active.value] || null
  }

  /**
   * 处理一次按键。
   * @returns {'move'|'pick'|'close'|null} null 表示不拦截，交给编辑器
   */
  function handleKey(event) {
    if (!open.value || event.isComposing || event.keyCode === 229) return null
    switch (event.key) {
      case 'ArrowDown':
        move(1)
        return 'move'
      case 'ArrowUp':
        move(-1)
        return 'move'
      case 'Enter':
      case 'Tab':
        return items.value.length ? 'pick' : 'close'
      case 'Escape':
        return 'close'
      default:
        return null
    }
  }

  return {
    open,
    loading,
    items,
    active,
    query,
    position,
    request,
    close,
    current,
    handleKey,
    move,
    setActive,
  }
}
