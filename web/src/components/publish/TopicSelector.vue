<script setup>
import { ref, watch } from 'vue'
import { Check, ChevronDown, ChevronUp, X } from '@lucide/vue'
import { metaApi } from '@/api'

/**
 * 发布页话题选择器（话题单选）。
 *
 * 只负责「搜索 + 选择」交互；当前选中的 topicId 与标题回显由父组件持有，
 * 编辑页按 id 预加载标题的逻辑仍在页面层，避免选择器耦合路由参数。
 */
defineProps({
  topicId: { type: Number, default: 0 },
  selected: { type: Object, default: null },
})

const emit = defineEmits(['select', 'clear'])

const keyword = ref('')
const panelOpen = ref(false)
const options = ref([])
const loading = ref(false)
let loadedOnce = false
let requestSeq = 0
let searchTimer = null

/** 选项按需加载：只取前 20 个，输入关键字后由后端过滤 */
async function loadOptions(search = '') {
  const seq = ++requestSeq
  loading.value = true
  try {
    const list = await metaApi.topicOptions({ keyword: search || undefined, limit: 20 })
    if (seq === requestSeq) {
      options.value = Array.isArray(list) ? list : []
      loadedOnce = true
    }
  } catch {
    if (seq === requestSeq) options.value = []
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function openPanel() {
  panelOpen.value = true
  if (!loadedOnce) loadOptions(keyword.value)
}

function togglePanel() {
  if (panelOpen.value) panelOpen.value = false
  else openPanel()
}

watch(keyword, (value) => {
  if (!panelOpen.value) return
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => loadOptions(value), 300)
})

function choose(topic) {
  emit('select', topic)
  keyword.value = ''
  panelOpen.value = false
}
</script>

<template>
  <div class="relative">
    <div v-if="topicId" class="mb-2 flex items-center gap-2">
      <span class="badge badge-primary badge-sm gap-1">
        {{ selected?.title || '已选择话题' }}
        <button type="button" class="inline-flex" aria-label="清除话题" @click="emit('clear')">
          <X class="size-3" />
        </button>
      </span>
    </div>
    <div class="join w-full">
      <input
        v-model="keyword"
        class="input input-bordered input-sm join-item min-w-0 flex-1 focus:outline-none"
        placeholder="搜索并选择话题"
        @focus="openPanel"
      />
      <button class="btn btn-sm join-item" type="button" @click="togglePanel">
        <component :is="panelOpen ? ChevronUp : ChevronDown" class="size-4" />
      </button>
    </div>
    <div
      v-if="panelOpen"
      class="absolute z-20 mt-1 max-h-64 w-full overflow-y-auto rounded-lg border ui-border ui-bg p-1 shadow-lg"
    >
      <button
        v-for="topic in options"
        :key="topic.id"
        type="button"
        class="flex w-full items-center justify-between rounded-md px-3 py-2 text-left text-sm hover:bg-indigo-50 hover:text-indigo-600"
        @click="choose(topic)"
      >
        <span>{{ topic.title }}</span>
        <Check v-if="Number(topic.id) === Number(topicId)" class="size-3.5" />
      </button>
      <p v-if="loading" class="px-3 py-4 text-center text-xs ui-text-muted">加载中…</p>
      <p v-else-if="!options.length" class="px-3 py-4 text-center text-xs ui-text-muted">
        没有匹配的话题
      </p>
      <p v-else class="px-3 py-2 text-center text-[11px] ui-text-muted">
        仅显示前 20 个话题，输入关键字可继续搜索
      </p>
    </div>
  </div>
</template>
