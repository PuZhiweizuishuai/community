<script setup>
import { ref } from 'vue'
import { ArrowRight } from '@lucide/vue'
import Avatar from '@/components/Avatar.vue'
import AdCarousel from '@/components/AdCarousel.vue'
import MarkdownToc from '@/components/MarkdownToc.vue'

/**
 * 详情页右侧栏：发起人、正文目录、相关问题、社区推广。
 *
 * 目录需要基于正文容器的渲染结果生成，因此通过 expose 的 renderBody 由父组件
 * 在正文渲染完成后调用，避免把 DOM 引用当作 prop 层层传递。
 */
defineProps({
  question: { type: Object, required: true },
  relevant: { type: Array, default: () => [] },
  ads: { type: Array, default: () => [] },
})

const tocRef = ref(null)

function renderBody(el) {
  if (el) tocRef.value?.render(el)
}

defineExpose({ renderBody })
</script>

<template>
  <aside class="side-panel">
    <section v-if="question.user" class="surface p-4">
      <h3 class="mb-3 section-title">发起人</h3>
      <RouterLink :to="`/user/${question.user.userId}`" class="flex items-center gap-3">
        <Avatar :src="question.user.headUrl" :name="question.user.userName" :size="44" />
        <div>
          <p class="font-medium ui-text-strong">{{ question.user.userName }}</p>
          <p class="flex items-center gap-1 text-xs ui-text-muted">
            查看 TA 的主页 <ArrowRight class="size-3" />
          </p>
        </div>
      </RouterLink>
    </section>

    <MarkdownToc ref="tocRef" />

    <section v-if="relevant.length" class="surface p-4">
      <h3 class="mb-3 section-title">相关问题</h3>
      <ul class="space-y-2">
        <li v-for="item in relevant.slice(0, 8)" :key="item.questionId">
          <RouterLink :to="`/question/${item.questionId}`" class="line-clamp-2 text-sm link-muted">{{
            item.title
          }}</RouterLink>
        </li>
      </ul>
    </section>

    <AdCarousel :items="ads" title="社区推广" />
  </aside>
</template>
