/**
 * @提及（@用户）的前端规则层。
 *
 * 与后端 `MentionUtil` 保持同一套约定：正文里的 `@昵称` 中，昵称由中英文、
 * 数字、下划线、连字符组成，长度 2~20。昵称含空格或标点的用户无法从正文中
 * 切分出来，因此不参与 @提及（候选列表也不返回）。
 *
 * 渲染分三步：
 *   1. 从正文文本里收集被 @ 的昵称；
 *   2. 批量换一次「昵称 → 用户」（结果按小写昵称缓存，避免每次渲染都请求）；
 *   3. 把命中的 `@昵称` 包成指向 `/user/{id}` 的链接。
 *
 * 只有真正解析到用户的 @ 才会变成链接，所以正文里随手写的 `@` 不会误伤。
 */
import { mentionApi } from '@/api'

const NAME_SOURCE = '[\\p{L}\\p{N}_-]{2,20}'

/** 单个昵称是否可被 @（与后端一致，用于过滤候选） */
export const MENTION_NAME_RE = new RegExp(`^${NAME_SOURCE}$`, 'u')

/** 正文中的提及：`$1` 是前一个字符（用于排除 a@b 这类邮箱片段），`$2` 是昵称 */
const LINK_RE = new RegExp(`(^|[^\\p{L}\\p{N}_@-])@(${NAME_SOURCE})`, 'gu')

/** 光标前的触发片段：@ 后面是 0~20 个昵称字符，且前面不是字母数字（避免邮箱误触发） */
const TRIGGER_RE = new RegExp(`(?:^|[^\\p{L}\\p{N}_@-])@([\\p{L}\\p{N}_-]{0,20})$`, 'u')

/** `@` 是否出现在行尾/光标前；返回已输入的昵称前缀 */
export function mentionQuery(textBeforeCaret) {
  const text = String(textBeforeCaret || '')
  // @ 不跨行：只看光标所在的最后一行
  const line = text.slice(text.lastIndexOf('\n') + 1)
  const match = line.match(TRIGGER_RE)
  return match ? { query: match[1] } : null
}

/** 昵称是否以已输入的前缀开头（区分大小写，保证补写剩余部分不会拼错） */
export function isExactPrefix(name, query) {
  return !query || String(name || '').startsWith(query)
}

/** 昵称去掉已输入前缀后的剩余部分（大小写不一致时返还完整昵称） */
export function mentionRemainder(name, query) {
  if (!query) return name
  const value = String(name || '')
  return value.toLowerCase().startsWith(String(query).toLowerCase())
    ? value.slice(query.length)
    : value
}

// ---------------------------------------------------------------------------
// 昵称 → 用户 解析（带缓存 + 微批合并）
// ---------------------------------------------------------------------------

/** key: 小写昵称；value: 用户对象，null 表示确认不存在 */
const userCache = new Map()

/** 待解析的昵称：多个组件同一帧渲染时合并成一次请求 */
let queue = new Map()
let waiters = []
let timer = 0

const cacheKey = (name) => String(name || '').toLowerCase()

/**
 * 批量解析昵称。
 * @param {string[]} names
 * @returns {Promise<void>} 解析完成后 resolve（失败也会 resolve，渲染层按未知处理）
 */
export function resolveMentionUsers(names) {
  let added = false
  for (const raw of names) {
    const name = String(raw || '')
    const key = cacheKey(name)
    if (!name || userCache.has(key) || queue.has(key)) continue
    queue.set(key, name)
    added = true
  }
  if (!added) return Promise.resolve()
  const promise = new Promise((resolve) => waiters.push(resolve))
  if (!timer) timer = setTimeout(flushMentionQueue, 30)
  return promise
}

async function flushMentionQueue() {
  timer = 0
  const entries = [...queue.entries()]
  queue = new Map()
  const pending = waiters
  waiters = []
  let found = []
  let ok = false
  try {
    found = (await mentionApi.resolve(entries.map(([, name]) => name))) || []
    ok = true
  } catch {
    // 网络失败不写缓存，下一次渲染会重试
  }
  const byName = new Map()
  for (const user of found) byName.set(cacheKey(user.userName), user)
  for (const [key] of entries) {
    const user = byName.get(key)
    if (user) userCache.set(key, user)
    else if (ok) userCache.set(key, null)
  }
  pending.forEach((resolve) => resolve())
}

/** 已解析到的用户（渲染前可用它判断是否还需要请求） */
export function cachedMentionUser(name) {
  return userCache.get(cacheKey(name)) || null
}

/** 与 textarea 计算光标位置时需要一并复制的样式 */
const MIRROR_STYLES = [
  'boxSizing',
  'width',
  'borderTopWidth',
  'borderRightWidth',
  'borderBottomWidth',
  'borderLeftWidth',
  'paddingTop',
  'paddingRight',
  'paddingBottom',
  'paddingLeft',
  'fontStyle',
  'fontWeight',
  'fontSize',
  'fontFamily',
  'lineHeight',
  'letterSpacing',
  'textTransform',
  'textIndent',
  'whiteSpace',
  'wordBreak',
  'overflowWrap',
]

/**
 * 计算 textarea 光标的视口坐标：textarea 没有 caret 坐标 API，
 * 用一份同样式、同宽度的隐藏镜像 + 一个零宽标记元素量出来。
 *
 * @returns {{left: number, top: number, bottom: number}}
 */
export function textareaCaretRect(el) {
  const empty = { left: 0, top: 0, bottom: 0 }
  if (!el) return empty
  const style = window.getComputedStyle(el)
  const mirror = document.createElement('div')
  Object.assign(mirror.style, {
    position: 'absolute',
    top: '0',
    left: '-9999px',
    visibility: 'hidden',
    whiteSpace: 'pre-wrap',
    overflowWrap: 'break-word',
  })
  MIRROR_STYLES.forEach((prop) => {
    mirror.style[prop] = style[prop]
  })
  mirror.textContent = el.value.slice(0, el.selectionStart)
  const marker = document.createElement('span')
  marker.textContent = '\u200b'
  mirror.appendChild(marker)
  document.body.appendChild(mirror)
  const markerRect = marker.getBoundingClientRect()
  const mirrorRect = mirror.getBoundingClientRect()
  document.body.removeChild(mirror)
  if (!mirrorRect.width) return empty
  const base = el.getBoundingClientRect()
  const top = base.top + (markerRect.top - mirrorRect.top) - el.scrollTop
  const left = base.left + (markerRect.left - mirrorRect.left) - el.scrollLeft
  return { left, top, bottom: top + (markerRect.height || parseFloat(style.lineHeight) || 18) }
}

// ---------------------------------------------------------------------------
// 渲染：把 `@昵称` 变成链接
// ---------------------------------------------------------------------------

const SKIP_SELECTOR = 'a, code, pre, .mention'

/**
 * 把容器内所有能解析到的 `@昵称` 包成指向用户主页的链接。
 *
 * @param {Element} root 已渲染的 Markdown 容器
 * @returns {string[]} 本次发现但还没解析过的昵称（调用方解析后再次调用即可补全）
 */
export function linkifyMentions(root) {
  if (!root) return []
  const missing = new Set()
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
    acceptNode(node) {
      if (!node.nodeValue || node.nodeValue.indexOf('@') < 0) return NodeFilter.FILTER_REJECT
      const parent = node.parentElement
      if (!parent || parent.closest(SKIP_SELECTOR)) return NodeFilter.FILTER_REJECT
      return NodeFilter.FILTER_ACCEPT
    },
  })

  const nodes = []
  while (walker.nextNode()) nodes.push(walker.currentNode)

  for (const node of nodes) {
    const text = node.nodeValue
    const regex = new RegExp(LINK_RE.source, 'gu')
    const fragment = document.createDocumentFragment()
    let cursor = 0
    let matched = false
    let match
    while ((match = regex.exec(text))) {
      const name = match[2]
      const user = userCache.get(cacheKey(name))
      // 没解析过的先记下来，留给下一轮请求；确认不存在的保持纯文本
      if (!user) {
        if (!userCache.has(cacheKey(name))) missing.add(name)
        continue
      }
      const start = match.index + match[1].length
      if (start > cursor) fragment.appendChild(document.createTextNode(text.slice(cursor, start)))
      const link = document.createElement('a')
      link.className = 'mention'
      link.href = `/user/${user.id}`
      link.textContent = `@${name}`
      link.title = user.userName
      fragment.appendChild(link)
      cursor = match.index + match[0].length
      matched = true
    }
    if (!matched) continue
    if (cursor < text.length) fragment.appendChild(document.createTextNode(text.slice(cursor)))
    node.parentNode?.replaceChild(fragment, node)
  }
  return [...missing]
}
