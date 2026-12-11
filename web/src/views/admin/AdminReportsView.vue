<script setup>
import { ref, watch } from 'vue'
import { Eye, Flag, Inbox, RefreshCw, Search, ShieldAlert } from '@lucide/vue'
import { adminApi } from '@/api'
import { useAdminList } from '@/composables/useAdminList'
import Pagination from '@/components/Pagination.vue'
import ReportDetailDialog from '@/components/admin/ReportDetailDialog.vue'

const { data, filters, loading, applyFilters, goPage, reload } = useAdminList(
  (params, options) => adminApi.reports(params, options),
  {
    filters: { status: '0', type: 'all', keyword: '' },
    size: 20,
    routeName: 'admin-reports',
  },
)

const keyword = ref(filters.keyword)
// URL 变化（刷新 / 前进后退）时同步搜索框，保持输入与已生效筛选一致
watch(() => filters.keyword, (value) => {
  keyword.value = value
})

const detail = ref(null)
const detailLoading = ref(false)

const statusTabs = [
  { value: '0', label: '待处理' },
  { value: '1', label: '已受理' },
  { value: '2', label: '已驳回' },
  { value: '-1', label: '全部' },
]
const typeTabs = [
  { value: 'all', label: '全部对象' },
  { value: 'question', label: '问题' },
  { value: 'comment', label: '评论' },
]

function statusMeta(value) {
  if (Number(value) === 0) return { label: '待处理', cls: 'badge-warning' }
  if (Number(value) === 2) return { label: '已驳回', cls: 'badge-error' }
  return { label: '已受理', cls: 'badge-success' }
}

function targetStatusMeta(value) {
  return Number(value) === 1
    ? { label: '正常', cls: 'badge-success' }
    : { label: '已删除', cls: 'badge-error' }
}

function submitSearch() {
  applyFilters({ keyword: keyword.value.trim() || '' })
}

async function openDetail(item) {
  detail.value = { report: item, question: null, commentDetail: null }
  detailLoading.value = true
  try {
    detail.value = await adminApi.reportDetail(item.id)
  } finally {
    detailLoading.value = false
  }
}

/** 弹窗处理完成：关闭并刷新当前页 */
async function onHandled() {
  detail.value = null
  await reload()
}
</script>

<template>
  <div class="space-y-5">
    <div class="surface relative overflow-hidden p-5 sm:p-6">
      <div
        class="pointer-events-none absolute -right-20 -top-24 size-56 rounded-full bg-gradient-to-br from-rose-500/15 to-orange-500/10 blur-2xl"
      />
      <div class="relative flex flex-wrap items-start justify-between gap-4">
        <div class="flex items-start gap-3">
          <span
            class="grid size-11 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-rose-500 to-orange-500 text-white shadow-lg shadow-rose-500/25"
          >
            <Flag class="size-5" />
          </span>
          <div>
            <h1 class="text-lg font-bold ui-text-strong">举报管理</h1>
            <p class="mt-0.5 text-sm ui-text-base">
              受理用户对问题与评论的举报，可填写处理说明并在受理时同步删除违规内容
            </p>
          </div>
        </div>
        <button class="btn btn-ghost btn-sm" type="button" :disabled="loading" @click="reload">
          <RefreshCw class="size-4" :class="loading ? 'animate-spin' : ''" />刷新
        </button>
      </div>
    </div>

    <div class="surface p-4">
      <div class="flex flex-wrap items-center gap-3">
        <div class="flex gap-1 rounded-lg ui-bg-soft p-1">
          <button
            v-for="tab in statusTabs"
            :key="tab.value"
            class="rounded-md px-3 py-1.5 text-sm font-medium transition"
            :class="
              filters.status === tab.value
                ? 'ui-bg shadow-sm ui-text-brand'
                : 'ui-text-base hover:ui-text-strong'
            "
            type="button"
            @click="applyFilters({ status: tab.value })"
          >
            {{ tab.label }}
          </button>
        </div>
        <div class="flex flex-wrap gap-1">
          <button
            v-for="tab in typeTabs"
            :key="tab.value"
            class="btn btn-xs"
            :class="filters.type === tab.value ? 'btn-primary' : 'btn-ghost'"
            type="button"
            @click="applyFilters({ type: tab.value })"
          >
            {{ tab.label }}
          </button>
        </div>
        <span class="text-xs ui-text-muted">共 {{ data?.allCount ?? 0 }} 条举报</span>
        <form class="join ml-auto" @submit.prevent="submitSearch">
          <input
            v-model="keyword"
            class="input input-bordered input-sm join-item w-44 sm:w-60"
            placeholder="搜索举报说明或内容"
          />
          <button class="btn btn-sm btn-primary join-item" type="submit">
            <Search class="size-4" />搜索
          </button>
        </form>
      </div>
    </div>

    <section class="surface overflow-hidden">
      <div class="overflow-x-auto">
        <table class="table table-sm">
          <thead>
            <tr>
              <th class="w-16">ID</th>
              <th>举报对象</th>
              <th class="w-52">举报理由</th>
              <th class="w-32">举报人</th>
              <th class="w-24">状态</th>
              <th class="w-40">举报时间</th>
              <th class="w-44">处理信息</th>
              <th class="w-32 text-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in data?.data || []" :key="item.id" class="hover:bg-slate-50">
              <td class="text-xs ui-text-muted">{{ item.id }}</td>
              <td>
                <div class="flex flex-wrap items-center gap-1.5">
                  <span class="badge badge-outline badge-xs">{{ item.targetTypeName }}</span>
                  <span class="badge badge-xs" :class="targetStatusMeta(item.targetStatus).cls">
                    {{ targetStatusMeta(item.targetStatus).label }}
                  </span>
                  <RouterLink
                    :to="`/question/${item.questionId}`"
                    class="text-xs ui-text-brand hover:underline"
                  >
                    问题 #{{ item.questionId }}
                  </RouterLink>
                </div>
                <p class="mt-1 line-clamp-1 text-xs ui-text-muted">{{ item.questionTitle }}</p>
                <p class="mt-1 line-clamp-2 max-w-md text-sm font-medium ui-text-strong">
                  {{ item.targetSnapshot || '（无内容快照）' }}
                </p>
              </td>
              <td>
                <span class="badge badge-sm badge-ghost">{{ item.reasonName }}</span>
                <p v-if="item.description" class="mt-1 line-clamp-2 text-xs ui-text-muted">
                  {{ item.description }}
                </p>
              </td>
              <td>
                <RouterLink
                  v-if="item.reporterUserId"
                  :to="`/user/${item.reporterUserId}`"
                  class="line-clamp-1 text-xs hover:text-indigo-600"
                >
                  {{ item.reporterName }}
                </RouterLink>
                <span v-else class="text-xs ui-text-muted">{{ item.reporterName }}</span>
                <p class="mt-1 text-xs ui-text-muted">作者：{{ item.targetAuthorName }}</p>
              </td>
              <td>
                <span class="badge badge-sm" :class="statusMeta(item.status).cls">
                  {{ statusMeta(item.status).label }}
                </span>
              </td>
              <td class="whitespace-nowrap text-xs ui-text-base">{{ item.createTime }}</td>
              <td class="text-xs">
                <template v-if="Number(item.status) !== 0">
                  <p class="ui-text-base">{{ item.handlerName || '管理员' }}</p>
                  <p class="mt-0.5 ui-text-muted">{{ item.handleTime }}</p>
                  <p v-if="Number(item.contentRemoved) === 1" class="mt-0.5 text-rose-500">
                    已删除被举报内容
                  </p>
                </template>
                <span v-else class="ui-text-muted">—</span>
              </td>
              <td>
                <div class="flex items-center justify-end gap-1">
                  <button
                    class="btn btn-ghost btn-xs ui-text-brand"
                    type="button"
                    @click="openDetail(item)"
                  >
                    <Eye class="size-3.5" />查看
                  </button>
                  <button
                    v-if="Number(item.status) === 0"
                    class="btn btn-ghost btn-xs text-rose-500"
                    type="button"
                    @click="openDetail(item)"
                  >
                    <ShieldAlert class="size-3.5" />处理
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!loading && !(data?.data || []).length">
              <td colspan="8">
                <div class="flex flex-col items-center py-12 text-center text-sm ui-text-muted">
                  <Inbox class="size-9 ui-text-muted" :stroke-width="1.5" />
                  <p class="mt-2">
                    {{ filters.status === '0' ? '当前没有待处理的举报' : '没有符合条件的举报记录' }}
                  </p>
                </div>
              </td>
            </tr>
            <tr v-if="loading">
              <td colspan="8" class="py-10 text-center text-sm ui-text-muted">加载中…</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="px-4 pb-2">
        <Pagination :pagination="data" @change="goPage" />
      </div>
    </section>

    <ReportDetailDialog :detail="detail" :loading="detailLoading" @close="detail = null" @handled="onHandled" />
  </div>
</template>
