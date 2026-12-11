<script setup>
import { ref } from 'vue'
import { ChevronDown, ChevronUp, Plus, X } from '@lucide/vue'
import { useMetaStore } from '@/stores/meta'
import { useToastStore } from '@/stores/toast'

/**
 * 发布页标签选择器（多选，最多 5 个）。
 *
 * 支持手动输入新标签与从常用标签分组中挑选；是否进入审核由后端决定，
 * 这里只负责把合法的标签数组通过 v-model 交回表单。
 */
const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  max: { type: Number, default: 5 },
})

const emit = defineEmits(['update:modelValue'])

const meta = useMetaStore()
const toast = useToastStore()

const input = ref('')
const panelOpen = ref(false)

function add(tag) {
  const clean = String(tag || '').trim()
  if (!clean || props.modelValue.includes(clean)) return
  if (props.modelValue.length >= props.max) {
    toast.warning(`最多只能添加 ${props.max} 个标签`)
    return
  }
  emit('update:modelValue', [...props.modelValue, clean])
  input.value = ''
}

function remove(tag) {
  emit(
    'update:modelValue',
    props.modelValue.filter((item) => item !== tag),
  )
}
</script>

<template>
  <div>
    <div class="mb-2 flex items-center justify-between">
      <span class="text-xs font-medium ui-text-base">标签 <span class="text-rose-500">*</span></span>
      <span class="text-xs ui-text-muted">{{ modelValue.length }} / {{ max }}</span>
    </div>

    <p class="mb-2 text-xs ui-text-muted">
      输入新标签会先进入待审核状态，管理员通过后才会公开显示。
    </p>

    <div v-if="modelValue.length" class="mb-2 flex flex-wrap gap-1.5">
      <span v-for="tag in modelValue" :key="tag" class="badge badge-primary badge-sm gap-1">
        {{ tag }}
        <button type="button" class="inline-flex" aria-label="移除标签" @click="remove(tag)">
          <X class="size-3" />
        </button>
      </span>
    </div>

    <div class="join w-full">
      <input
        v-model="input"
        class="input input-bordered input-sm join-item min-w-0 flex-1 focus:outline-none"
        placeholder="输入标签后回车"
        @keydown.enter.prevent="add(input)"
      />
      <button class="btn btn-sm join-item" type="button" @click="add(input)">
        <Plus class="size-4" />添加
      </button>
    </div>

    <button
      class="mt-2 flex w-full items-center justify-between rounded-lg border ui-border px-3 py-2 text-xs ui-text-base hover:border-indigo-300 hover:text-indigo-600"
      type="button"
      @click="panelOpen = !panelOpen"
    >
      从常用标签中选择
      <component :is="panelOpen ? ChevronUp : ChevronDown" class="size-4" />
    </button>

    <div v-if="panelOpen" class="mt-2 max-h-56 space-y-2 overflow-y-auto rounded-lg ui-bg-soft p-3">
      <div v-for="group in meta.tagCategories" :key="group.categoryName">
        <p class="mb-1 text-xs font-medium ui-text-base">{{ group.categoryName }}</p>
        <div class="flex flex-wrap gap-1">
          <button
            v-for="tag in group.tags"
            :key="tag"
            class="badge badge-xs cursor-pointer ui-border ui-bg ui-text-base hover:border-indigo-300 hover:text-indigo-600"
            type="button"
            @click="add(tag)"
          >
            {{ tag }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
