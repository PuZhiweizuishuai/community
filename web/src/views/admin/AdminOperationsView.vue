<script setup>
import { ref } from 'vue'
import { ClipboardList, RefreshCw, Search } from '@lucide/vue'
import { adminApi } from '@/api'
import { useAdminList } from '@/composables/useAdminList'
import { formatDateTime } from '@/utils/format'
import Pagination from '@/components/Pagination.vue'

const { data, rows, filters, loading, applyFilters, goPage, reload } = useAdminList(
  (params, options) =>
    adminApi.operations(
      {
        operation: params.operation.trim() || undefined,
        keyword: params.keyword.trim() || undefined,
        page: params.page,
        size: params.size,
      },
      options,
    ),
  { filters: { operation: '', keyword: '' }, size: 20, syncToRoute: false },
)

const operation = ref(filters.operation)
const keyword = ref(filters.keyword)

function submitSearch() {
  applyFilters({ operation: operation.value.trim(), keyword: keyword.value.trim() })
}

/** 操作类型编码 → 中文说明，未登记的类型直接展示原始编码 */
const OPERATION_LABELS = {
  ban_user: '封禁用户',
  unban_user: '解封用户',
  update_user_roles: '调整用户角色',
  save_role_permissions: '调整角色权限',
  delete_question: '删除帖子',
  recover_question: '恢复帖子',
  delete_comment: '删除评论',
  recover_comment: '恢复评论',
  approve_review: '审核通过',
  reject_review: '审核驳回',
  save_system_config: '修改系统配置',
  save_storage_config: '修改存储配置',
  delete_storage_config: '删除存储配置',
  delete_tag: '删除标签',
  add_sensitive_word: '新增敏感词',
  delete_sensitive_word: '删除敏感词',
}
const operationLabel = (code) => OPERATION_LABELS[code] || code
</script>

<template>
  <div class="space-y-4">
    <div class="surface flex flex-wrap items-center gap-2 p-4">
      <div class="mr-auto">
        <h2 class="section-title flex items-center gap-1.5"><ClipboardList class="size-4 ui-text-brand" />操作审计</h2>
        <p class="mt-1 text-xs ui-text-muted">
          封禁、角色变更、删帖恢复、系统配置等高风险操作全部留痕，审计记录只读，不支持修改或删除
        </p>
      </div>
      <button class="btn btn-ghost btn-sm" type="button" @click="reload"><RefreshCw class="size-4" />刷新</button>
    </div>

    <div class="surface p-4">
      <form class="flex flex-wrap items-center gap-2" @submit.prevent="submitSearch">
        <input
          v-model="operation"
          class="input input-bordered input-sm w-52"
          placeholder="操作类型，如 ban_user"
        />
        <input v-model="keyword" class="input input-bordered input-sm w-52" placeholder="操作人昵称" />
        <button class="btn btn-primary btn-sm" type="submit"><Search class="size-4" />查询</button>
      </form>

      <div v-if="loading && !rows.length" class="empty-state">加载中…</div>
      <div v-else-if="!rows.length" class="empty-state">还没有审计记录</div>
      <div v-else class="mt-4 overflow-x-auto">
        <table class="table table-sm">
          <thead>
            <tr>
              <th>时间</th>
              <th>操作人</th>
              <th>操作</th>
              <th>对象</th>
              <th>详情</th>
              <th>IP</th>
              <th>结果</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in rows" :key="item.id">
              <td class="whitespace-nowrap text-xs">{{ formatDateTime(item.createTime) }}</td>
              <td class="text-xs">{{ item.operatorName || `#${item.operatorId}` }}</td>
              <td class="text-xs">
                <span class="font-medium ui-text-strong">{{ operationLabel(item.operation) }}</span>
                <span class="ml-1 ui-text-muted">{{ item.operation }}</span>
              </td>
              <td class="text-xs">{{ item.target }}<span v-if="item.targetId"> #{{ item.targetId }}</span></td>
              <td class="max-w-[320px] truncate text-xs ui-text-muted" :title="item.detail">{{ item.detail }}</td>
              <td class="text-xs">{{ item.ip }}</td>
              <td>
                <span class="badge badge-sm" :class="item.success ? 'badge-success' : 'badge-error'">
                  {{ item.success ? '成功' : '失败' }}
                </span>
                <span v-if="!item.success" class="ml-1 text-xs text-rose-500">{{ item.errorMsg }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <Pagination :pagination="data" class="mt-3" @change="goPage" />
    </div>
  </div>
</template>
