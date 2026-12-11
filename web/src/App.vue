<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute } from 'vue-router'
import { TriangleAlert } from '@lucide/vue'
import { onLoadingChange } from '@/api/request'
import { useSessionStore } from '@/stores/session'
import { useToastStore } from '@/stores/toast'
import { useMetaStore } from '@/stores/meta'
import { useThemeStore } from '@/stores/theme'
import { useNotificationPolling } from '@/composables/useNotificationPolling'
import AppHeader from '@/components/AppHeader.vue'
import AppFooter from '@/components/AppFooter.vue'
import ToastHost from '@/components/ToastHost.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import AdminShell from '@/components/AdminShell.vue'

const route = useRoute()
const toast = useToastStore()
const meta = useMetaStore()
const theme = useThemeStore()
const session = useSessionStore()

theme.init()

const loading = ref(false)
const stopLoading = onLoadingChange((value) => (loading.value = value))
onBeforeUnmount(() => stopLoading())

meta.load()

// 登录后每分钟轮询未读数，刷新顶栏角标
useNotificationPolling()

const bare = computed(() => !!route.meta.bare || route.name === 'admin-login')
const adminArea = computed(() => !!route.meta.adminArea && !bare.value)
</script>

<template>
  <div class="min-h-[100dvh] flex flex-col">
    <div v-if="loading" class="fixed top-0 left-0 right-0 z-[100] h-0.5 ui-bg-soft">
      <div
        class="h-full w-1/3 animate-pulse"
        style="background-image: linear-gradient(90deg, var(--brand-grad-from), var(--brand-grad-to))"
      />
    </div>

    <template v-if="bare">
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in" appear>
          <component :is="Component" :key="route.path" />
        </Transition>
      </RouterView>
    </template>

    <template v-else-if="adminArea">
      <AdminShell>
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in" appear>
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </AdminShell>
    </template>

    <template v-else>
      <AppHeader />
      <div v-if="session.banned" class="page-container mt-3">
        <div class="alert alert-error py-2 text-sm">
          <TriangleAlert class="size-4 shrink-0" />
          <span>{{ session.banMessage || '账号已被封禁，暂时无法发布、评论或上传文件' }}</span>
        </div>
      </div>
      <!-- 底部导航栏在 lg 以下常驻，预留空间避免遮挡内容与页脚 -->
      <main class="flex-1 pt-4 pb-24 sm:pt-6 lg:pb-6">
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in" appear>
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </main>
      <AppFooter />
    </template>

    <ToastHost :items="toast.items" @close="toast.remove" />
    <ConfirmDialog />
  </div>
</template>
