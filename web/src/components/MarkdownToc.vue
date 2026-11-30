<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import Vditor from 'vditor'

/**
 * 正文目录：对齐原 Thymeleaf 页面的 #catalogView。
 * 由 MarkdownView 在渲染完成后把内容元素传进来，用 Vditor.outlineRender 生成目录，
 * 再跟随页面滚动高亮当前章节。
 *
 * 桌面端（>=1024px）在右侧栏整块滚出视口、右边变空白之后，把目录卡片浮动到右列固定显示，
 * 让用户在长文下半段依然能跳转章节；右栏重新露出时立刻回到文档流原位。
 */
const el = ref(null)
const card = ref(null)
const hasToc = ref(false)
const floating = ref(false)
let headings = []
let rafId = 0
/** 进入浮动时右栏底部的文档坐标：用它判断「是否滚回右栏重新出现的区域」 */
let floatDocBottom = 0

/** 吸顶导航占位高度（main.css 的 --app-header-offset）：跳转与高亮都要避开它 */
let cachedOffset = 0
function headerOffset() {
  if (cachedOffset) return cachedOffset
  const root = document.documentElement
  const raw = getComputedStyle(root).getPropertyValue('--app-header-offset').trim()
  const value = parseFloat(raw)
  cachedOffset = Number.isNaN(value)
    ? 88
    : raw.endsWith('rem')
      ? value * (parseFloat(getComputedStyle(root).fontSize) || 16)
      : value
  return cachedOffset
}

function render(source) {
  if (!source || !el.value) return
  // 正文可能由多个段落容器组成，需要递归收集全部标题；
  // Vditor.outlineRender 只识别直接子级标题，因此先放入临时容器再生成目录
  headings = Array.from(source.querySelectorAll('h1, h2, h3, h4, h5, h6')).filter((node) => node.id)
  el.value.innerHTML = ''
  if (headings.length) {
    const headingContainer = document.createElement('div')
    headings.forEach((heading) => headingContainer.appendChild(heading.cloneNode(true)))
    try {
      Vditor.outlineRender(headingContainer, el.value)
    } catch (error) {
      console.warn('[toc] 目录生成失败', error)
    }
  }
  // outlineRender 会加上 .vditor-outline（默认 display:none / width:250px），这里适配侧栏
  el.value.style.display = hasContent() ? 'block' : 'none'
  el.value.style.width = '100%'
  el.value.style.borderRight = 'none'
  el.value.style.background = 'transparent'
  hasToc.value = hasContent()
  highlight()
  syncFloat()
}

function hasContent() {
  return !!el.value && el.value.innerText.trim() !== ''
}

function tocItems() {
  return el.value ? Array.from(el.value.querySelectorAll('[data-target-id]')) : []
}

function markActive(item) {
  el.value
    ?.querySelectorAll('.vditor-outline__item--current')
    .forEach((node) => node.classList.remove('vditor-outline__item--current'))
  item?.classList.add('vditor-outline__item--current')
}

function highlight() {
  if (!el.value || !headings.length) return
  // 标题顶边越过「导航下方一点」的位置，就认为它成了当前章节
  const line = headerOffset() + 56
  let active = headings[0]
  for (const heading of headings) {
    if (heading.getBoundingClientRect().top <= line) active = heading
    else break
  }
  // 目录项与标题按文档顺序一一对应；用下标定位可以避开多段正文可能的重复 id
  markActive(tocItems()[headings.indexOf(active)] || null)
}

/* ---------------- 右栏滚完之后的目录浮动 ---------------- */

function isDesktop() {
  return window.matchMedia('(min-width: 1024px)').matches
}

/**
 * 右侧栏内容的底边。
 * 不能用 column.getBoundingClientRect().bottom —— 右栏是栅格项，默认 stretch，
 * 高度会被拉到和正文一样高，永远“没滚完”；这里取最后一个卡片的底边。
 */
function columnContentBottom(column) {
  const last = column.lastElementChild
  return (last || column).getBoundingClientRect().bottom
}

/** 浮动位置：停在吸顶导航下方一点 */
function floatTop() {
  return headerOffset() + 12
}

/** 左边界与宽度取自目录所在的右侧栏，保证和原位置对齐 */
function startFloat() {
  const node = card.value
  const column = node?.parentElement
  if (!node || !column) return
  const rect = column.getBoundingClientRect()
  floatDocBottom = columnContentBottom(column) + window.scrollY
  node.style.left = `${rect.left}px`
  node.style.width = `${rect.width}px`
  node.style.top = `${floatTop()}px`
  floating.value = true
}

function stopFloat() {
  floating.value = false
  const node = card.value
  if (!node) return
  node.style.left = ''
  node.style.width = ''
  node.style.top = ''
}

function syncFloat() {
  const node = card.value
  const column = node?.parentElement
  if (!node || !column) return
  if (!hasToc.value || !isDesktop()) {
    if (floating.value) stopFloat()
    return
  }
  const top = floatTop()
  if (!floating.value) {
    // 作者 / 相关问题 / 推广还有任何一块露在视口里就保持原排版，避免目录盖住它们
    if (columnContentBottom(column) > top) return
    startFloat()
  }
  const rect = column.getBoundingClientRect()
  node.style.left = `${rect.left}px`
  node.style.width = `${rect.width}px`
  // 到正文末尾时贴着容器底边一起滚走，不压住页脚
  const containerBottom = column.parentElement?.getBoundingClientRect().bottom ?? Infinity
  node.style.top = `${Math.min(top, containerBottom - node.offsetHeight)}px`
  // 往回滚、右栏重新进入视口时立刻回到文档流
  if (floatDocBottom - window.scrollY > top) stopFloat()
}

/* ---------------- 目录项交互 ---------------- */

/** 目录项在渲染时由 Vditor 绑定了自带跳转（不避让吸顶导航），这里在捕获阶段接管 */
function onTocClick(event) {
  // 点击折叠箭头交给 Vditor 自己展开/收起
  if (event.target.closest('.vditor-outline__action')) return
  const item = event.target.closest('[data-target-id]')
  if (!item) return
  event.preventDefault()
  event.stopPropagation()

  const heading = headings[tocItems().indexOf(item)]
  if (!heading) return
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  window.scrollTo({
    top: heading.getBoundingClientRect().top + window.scrollY - headerOffset() + 4,
    behavior: reduceMotion ? 'auto' : 'smooth',
  })
  markActive(item)
}

function onScroll() {
  if (rafId) return
  rafId = requestAnimationFrame(() => {
    rafId = 0
    highlight()
    syncFloat()
  })
}

onMounted(() => {
  el.value?.addEventListener('click', onTocClick, true)
  window.addEventListener('scroll', onScroll, { passive: true })
  window.addEventListener('resize', onScroll)
  syncFloat()
})
onBeforeUnmount(() => {
  el.value?.removeEventListener('click', onTocClick, true)
  window.removeEventListener('scroll', onScroll)
  window.removeEventListener('resize', onScroll)
  if (rafId) cancelAnimationFrame(rafId)
})

defineExpose({ render })
</script>

<template>
  <section v-show="hasToc" ref="card" class="surface p-4" :class="{ 'toc-card--float': floating }">
    <h3 class="mb-2 section-title">目录</h3>
    <!-- 桌面端不再单独限高，浮动时由 .toc-card--float 接管滚动 -->
    <div
      ref="el"
      class="markdown-toc max-h-80 overflow-y-auto text-sm lg:max-h-none lg:overflow-visible"
    />
  </section>
</template>
