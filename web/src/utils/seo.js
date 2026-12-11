/**
 * 页面级 SEO 元信息（对应改进建议 10.2）。
 *
 * 纯 CSR 站点由前端在路由切换时维护 title / description / Open Graph / canonical，
 * 分享到微信、飞书、Twitter 等平台时才能展示正确的摘要卡片。
 * 只操作 head 中的 meta / link，不引入额外依赖。
 */
const SITE_NAME = '不挂高数'
const DEFAULT_DESCRIPTION = '不挂高数是一个面向开发者的问答社区：提问题、写回答、聊技术，找到一起进步的人。'
const DEFAULT_IMAGE = '/logo.png'

function upsertMeta(attrName, attrValue, content) {
  if (!content) return
  let el = document.head.querySelector(`meta[${attrName}="${attrValue}"]`)
  if (!el) {
    el = document.createElement('meta')
    el.setAttribute(attrName, attrValue)
    document.head.appendChild(el)
  }
  el.setAttribute('content', content)
}

function upsertLink(rel, href) {
  let el = document.head.querySelector(`link[rel="${rel}"]`)
  if (!el) {
    el = document.createElement('link')
    el.setAttribute('rel', rel)
    document.head.appendChild(el)
  }
  el.setAttribute('href', href)
}

/** 摘要：去掉 Markdown 标记与多余空白，截断到搜索引擎友好的长度 */
export function summarize(text, max = 120) {
  const clean = String(text || '')
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' ')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/[#>*`_~-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
  if (!clean) return ''
  return clean.length > max ? `${clean.slice(0, max)}…` : clean
}

/**
 * 写入当前页面的 SEO 信息
 *
 * @param {object} options
 *   - title：页面标题（会自动补站点名）
 *   - description：页面摘要
 *   - image：分享图（相对路径或完整 URL）
 *   - path：canonical 路径，默认当前地址
 *   - type：og:type，默认 website
 */
export function applySeo({ title, description, image, path, type = 'website' } = {}) {
  const fullTitle = title ? `${title} · ${SITE_NAME}` : `${SITE_NAME} · 社区`
  const desc = description || DEFAULT_DESCRIPTION
  const origin = window.location.origin
  const url = `${origin}${path || window.location.pathname}`
  const cover = image ? (image.startsWith('http') ? image : `${origin}${image}`) : `${origin}${DEFAULT_IMAGE}`

  document.title = fullTitle
  upsertMeta('name', 'description', desc)
  upsertMeta('property', 'og:site_name', SITE_NAME)
  upsertMeta('property', 'og:title', fullTitle)
  upsertMeta('property', 'og:description', desc)
  upsertMeta('property', 'og:image', cover)
  upsertMeta('property', 'og:type', type)
  upsertMeta('property', 'og:url', url)
  upsertMeta('name', 'twitter:card', 'summary')
  upsertMeta('name', 'twitter:title', fullTitle)
  upsertMeta('name', 'twitter:description', desc)
  upsertMeta('name', 'twitter:image', cover)
  upsertLink('canonical', url)
}
