<script setup>
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import {
  ArrowUpRight,
  Flag,
  MessageCircle,
  MessageCircleQuestion,
  ShieldCheck,
  Tags,
} from '@lucide/vue'

/**
 * 数据概览「审核与举报」区块：待审内容四宫格 + 举报处理三联指标。
 *
 * 只接收聚合接口里的 pending / reports 与权限开关，内部按配置生成卡片，
 * 仪表盘页面不再为这一块维护十几行模板与三元表达式。
 */
const props = defineProps({
  pending: { type: Object, default: () => ({ question: 0, comment: 0, topic: 0, total: 0 }) },
  reports: {
    type: Object,
    default: () => ({ pending: 0, accepted: 0, rejected: 0, total: 0 }),
  },
  reviewEnabled: { type: Boolean, default: false },
  canReview: { type: Boolean, default: false },
  canManageReports: { type: Boolean, default: false },
  loaded: { type: Boolean, default: false },
})

function formatNumber(value) {
  if (value === null || value === undefined || value === '') return '—'
  return Number(value).toLocaleString('zh-CN')
}

const pendingTiles = computed(() => [
  {
    key: 'question',
    label: '待审核问题',
    value: props.pending.question,
    icon: MessageCircleQuestion,
    grad: 'from-amber-500 to-orange-500',
    valueClass: Number(props.pending.question) > 0 ? 'text-amber-600' : 'ui-text-strong',
    to: '/admin/reviews?type=question&status=0',
  },
  {
    key: 'comment',
    label: '待审核评论',
    value: props.pending.comment,
    icon: MessageCircle,
    grad: 'from-sky-500 to-cyan-500',
    valueClass: Number(props.pending.comment) > 0 ? 'text-amber-600' : 'ui-text-strong',
    to: '/admin/reviews?type=comment&status=0',
  },
  {
    key: 'topic',
    label: '待审核话题',
    value: props.pending.topic,
    icon: Tags,
    grad: 'from-violet-500 to-fuchsia-500',
    valueClass: Number(props.pending.topic) > 0 ? 'text-amber-600' : 'ui-text-strong',
    to: '/admin/reviews?type=topic&status=0',
  },
  {
    key: 'total',
    label: '待处理合计',
    value: props.pending.total,
    icon: ShieldCheck,
    grad: 'from-indigo-500 to-violet-500',
    valueClass: 'ui-text-brand',
    to: '/admin/reviews',
  },
])

const reportTiles = computed(() => [
  {
    key: 'pending',
    label: '待处理举报',
    value: props.reports.pending,
    valueClass: Number(props.reports.pending) > 0 ? 'text-amber-600' : 'ui-text-strong',
    to: '/admin/reports?status=0',
  },
  {
    key: 'accepted',
    label: '已受理',
    value: props.reports.accepted,
    valueClass: 'text-emerald-600',
    to: '/admin/reports?status=1',
  },
  {
    key: 'rejected',
    label: '已驳回',
    value: props.reports.rejected,
    valueClass: 'ui-text-strong',
    to: '/admin/reports?status=2',
  },
])
</script>

<template>
  <section class="surface relative overflow-hidden p-5 xl:col-span-2">
    <div
      class="pointer-events-none absolute -right-16 -top-20 size-48 rounded-full bg-gradient-to-br from-amber-400/10 to-orange-500/5 blur-2xl"
    />
    <div class="relative flex flex-wrap items-start justify-between gap-3">
      <div>
        <h2 class="section-title">审核与举报</h2>
        <p class="mt-1 text-xs ui-text-muted">审核待办与用户举报的处理状态</p>
      </div>
      <div class="flex items-center gap-2">
        <span v-if="!reviewEnabled" class="badge badge-ghost badge-sm">审核已关闭</span>
        <RouterLink v-if="canReview" to="/admin/reviews" class="btn btn-primary btn-sm">
          <ShieldCheck class="size-4" />前往审核
        </RouterLink>
      </div>
    </div>

    <div class="relative mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      <component
        :is="canReview ? RouterLink : 'div'"
        v-for="tile in pendingTiles"
        :key="tile.key"
        :to="canReview ? tile.to : undefined"
        class="flex items-center justify-between gap-3 rounded-xl border ui-border p-3"
        :class="canReview ? 'transition hover:border-indigo-300 hover:bg-slate-50' : ''"
      >
        <div class="min-w-0">
          <p class="text-xs font-medium ui-text-muted">{{ tile.label }}</p>
          <p class="mt-1 text-2xl font-bold tabular-nums" :class="tile.valueClass">
            {{ formatNumber(tile.value) }}
          </p>
        </div>
        <span
          class="grid size-10 shrink-0 place-items-center rounded-lg bg-gradient-to-br text-white"
          :class="tile.grad"
        >
          <component :is="tile.icon" class="size-5" />
        </span>
      </component>
    </div>

    <div class="relative mt-3 flex flex-wrap items-center justify-between gap-2 text-xs ui-text-muted">
      <p class="flex items-center gap-1.5">
        <span
          class="inline-flex size-1.5 rounded-full"
          :class="
            !loaded ? 'bg-slate-300' : Number(pending.total) > 0 ? 'bg-amber-500' : 'bg-emerald-500'
          "
        />
        {{
          !loaded
            ? '正在加载审核状态…'
            : Number(pending.total) > 0
              ? '存在待处理内容，建议尽快完成审核'
              : '当前没有待审核内容，状态良好'
        }}
      </p>
      <RouterLink
        v-if="canReview && Number(pending.total) > 0"
        to="/admin/reviews"
        class="inline-flex items-center gap-0.5 ui-text-brand"
      >
        立即处理<ArrowUpRight class="size-3" />
      </RouterLink>
    </div>

    <div class="relative mt-4 border-t ui-border pt-4">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 class="flex items-center gap-1.5 text-sm font-semibold ui-text-strong">
            <Flag class="size-4 text-rose-500" />举报处理
          </h3>
          <p class="mt-0.5 text-xs ui-text-muted">
            共 {{ formatNumber(reports.total) }} 条举报，用户可在问题与评论区举报违规内容
          </p>
        </div>
        <RouterLink
          v-if="canManageReports"
          to="/admin/reports"
          class="btn btn-ghost btn-xs ui-text-brand"
        >
          前往举报管理<ArrowUpRight class="size-3.5" />
        </RouterLink>
      </div>
      <div class="mt-3 grid gap-2 sm:grid-cols-3">
        <component
          :is="canManageReports ? RouterLink : 'div'"
          v-for="tile in reportTiles"
          :key="tile.key"
          :to="canManageReports ? tile.to : undefined"
          class="rounded-lg ui-bg-soft p-3"
          :class="canManageReports ? 'transition hover:bg-slate-50' : ''"
        >
          <p class="text-xs ui-text-muted">{{ tile.label }}</p>
          <p class="mt-1 text-xl font-bold tabular-nums" :class="tile.valueClass">
            {{ formatNumber(tile.value) }}
          </p>
        </component>
      </div>
    </div>
  </section>
</template>
