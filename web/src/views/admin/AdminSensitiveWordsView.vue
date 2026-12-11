<script setup>
import { ref } from 'vue'
import { Plus, RefreshCw, Search, ShieldAlert, Trash2 } from '@lucide/vue'
import { adminApi } from '@/api'
import { useAdminList } from '@/composables/useAdminList'
import { useConfirmStore } from '@/stores/confirm'
import { useToastStore } from '@/stores/toast'
import { formatDateTime } from '@/utils/format'
import Pagination from '@/components/Pagination.vue'

const toast = useToastStore()
const confirm = useConfirmStore()

const { data, rows, filters, loading, applyFilters, goPage, reload } = useAdminList(
  (params, options) =>
    adminApi.sensitiveWords(
      {
        keyword: params.keyword.trim() || undefined,
        page: params.page,
        size: params.size,
      },
      options,
    ),
  { filters: { keyword: '' }, size: 20, syncToRoute: false },
)

const keyword = ref(filters.keyword)
const newWord = ref('')
const saving = ref(false)

function submitSearch() {
  applyFilters({ keyword: keyword.value.trim() })
}

async function addWord() {
  const word = newWord.value.trim()
  if (!word) return toast.warning('请输入敏感词')
  saving.value = true
  try {
    await adminApi.addSensitiveWord(word)
    toast.success(`已添加敏感词「${word}」`)
    newWord.value = ''
    await reload()
  } finally {
    saving.value = false
  }
}

async function remove(item) {
  if (
    !(await confirm.ask({
      title: '删除敏感词',
      message: `确定删除敏感词「${item.word}」？删除后命中该词的内容将不再自动进入审核。`,
      confirmText: '删除',
      danger: true,
    }))
  )
    return
  await adminApi.deleteSensitiveWord(item.id)
  toast.success('已删除')
  await reload()
}
</script>

<template>
  <div class="space-y-4">
    <div class="surface flex flex-wrap items-center gap-2 p-4">
      <div class="mr-auto">
        <h2 class="section-title flex items-center gap-1.5"><ShieldAlert class="size-4 ui-text-brand" />内容安全</h2>
        <p class="mt-1 text-xs ui-text-muted">
          命中敏感词的帖子与评论会自动转入人工审核（机审转人审），不会直接拒绝发布
        </p>
      </div>
      <button class="btn btn-ghost btn-sm" type="button" @click="reload"><RefreshCw class="size-4" />刷新</button>
    </div>

    <div class="surface p-4">
      <form class="flex flex-wrap items-center gap-2" @submit.prevent="addWord">
        <input
          v-model="newWord"
          maxlength="100"
          class="input input-bordered input-sm w-64"
          placeholder="输入要拦截的敏感词"
        />
        <button class="btn btn-primary btn-sm" type="submit" :disabled="saving">
          <Plus class="size-4" />添加
        </button>
        <span class="text-xs ui-text-muted">词库变更后立即生效，多实例部署最长 60 秒内全量生效</span>
      </form>

      <form class="join mt-3" @submit.prevent="submitSearch">
        <input v-model="keyword" class="input input-bordered input-sm join-item w-52" placeholder="搜索敏感词" />
        <button class="btn btn-primary btn-sm join-item" type="submit"><Search class="size-4" />搜索</button>
      </form>

      <div v-if="loading && !rows.length" class="empty-state">加载中…</div>
      <div v-else-if="!rows.length" class="empty-state">词库还是空的，先添加几个敏感词吧</div>
      <div v-else class="mt-4 overflow-x-auto">
        <table class="table table-sm">
          <thead>
            <tr>
              <th>敏感词</th>
              <th>添加人 ID</th>
              <th>添加时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in rows" :key="item.id">
              <td class="font-medium ui-text-strong">{{ item.word }}</td>
              <td class="text-xs">{{ item.createBy || '—' }}</td>
              <td class="text-xs">{{ formatDateTime(item.createTime) }}</td>
              <td>
                <button class="btn btn-ghost btn-xs text-rose-500" type="button" @click="remove(item)">
                  <Trash2 class="size-3.5" />删除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <Pagination :pagination="data" class="mt-3" @change="goPage" />
    </div>
  </div>
</template>
