<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft,
  ClipboardList,
  FolderOpen,
  Flag,
  HardDrive,
  Home,
  LayoutDashboard,
  ListTree,
  LogOut,
  Megaphone,
  Menu,
  MessageCircle,
  MessageCircleQuestion,
  PanelLeftClose,
  PanelLeftOpen,
  Settings,
  ShieldAlert,
  ShieldCheck,
  Tags,
  Users,
  X,
  KeyRound,
} from '@lucide/vue'
import { useSessionStore } from '@/stores/session'
import { useToastStore } from '@/stores/toast'
import Avatar from '@/components/Avatar.vue'
import SiteLogo from '@/components/SiteLogo.vue'
import ThemeToggle from '@/components/ThemeToggle.vue'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const toast = useToastStore()
const menuOpen = ref(false)

// 桌面端侧栏收起状态：记住上次选择，移动端抽屉始终展示完整菜单
const SIDEBAR_COLLAPSED_KEY = 'community-admin-sidebar-collapsed'
const collapsed = ref(readCollapsed())
watch(collapsed, (value) => {
  try {
    localStorage.setItem(SIDEBAR_COLLAPSED_KEY, value ? '1' : '0')
  } catch {
    /* 隐私模式 / 存储不可用时忽略 */
  }
})

function readCollapsed() {
  try {
    return localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1'
  } catch {
    return false
  }
}

const menus = [
  { label: '数据概览', to: '/admin/dashboard', icon: LayoutDashboard, permission: 'admin:access' },
  {
    label: '问题管理',
    to: '/admin/questions',
    icon: MessageCircleQuestion,
    permission: 'admin:question',
  },
  { label: '评论管理', to: '/admin/comments', icon: MessageCircle, permission: 'admin:comment' },
  { label: '内容审核', to: '/admin/reviews', icon: ShieldCheck, permission: 'admin:review' },
  { label: '举报管理', to: '/admin/reports', icon: Flag, permission: 'admin:report' },
  { label: '用户管理', to: '/admin/users', icon: Users, permission: 'admin:user' },
  { label: '角色权限', to: '/admin/roles', icon: KeyRound, permission: 'admin:role' },
  { label: '控制面板', to: '/admin/controller', icon: Settings, permission: 'admin:system' },
  { label: '内容安全', to: '/admin/sensitive', icon: ShieldAlert, permission: 'admin:system' },
  { label: '操作审计', to: '/admin/operations', icon: ClipboardList, permission: 'admin:access' },
  { label: '存储配置', to: '/admin/storage', icon: HardDrive, permission: 'admin:storage' },
  { label: '文件管理', to: '/admin/files', icon: FolderOpen, permission: 'admin:file' },
  { label: '话题管理', to: '/admin/topics', icon: Tags, permission: 'admin:topic' },
  { label: '标签审核', to: '/admin/tags', icon: ShieldCheck, permission: 'admin:tag' },
  {
    label: '分类管理',
    to: '/admin/classifications',
    icon: ListTree,
    permission: 'admin:classification',
  },
  {
    label: '广告与新闻',
    to: '/admin/advertisements',
    icon: Megaphone,
    permission: 'admin:advertisement',
  },
]

// 菜单按当前用户权限过滤：角色权限变更后刷新会话即可看到对应入口
const visibleMenus = computed(() => menus.filter((item) => session.can(item.permission)))

watch(
  () => route.fullPath,
  () => (menuOpen.value = false),
)

async function logout() {
  await session.adminLogout()
  toast.success('已退出登录')
  router.push('/admin/login')
}
</script>

<template>
  <div class="flex min-h-screen ui-bg-page">
    <!-- 侧栏：桌面常驻，移动端变为抽屉，同一份 DOM 保证两套布局完全一致 -->
    <div
      v-if="menuOpen"
      class="fixed inset-0 z-50 bg-slate-900/50 md:hidden"
      @click="menuOpen = false"
    />
    <aside
      id="admin-sidebar"
      class="admin-sidebar"
      :class="{ 'is-open': menuOpen, 'is-collapsed': collapsed }"
    >
      <div
        class="admin-sidebar-brand flex h-14 shrink-0 items-center gap-2 border-b border-white/10 px-4 text-sm font-bold text-white sm:h-16 sm:px-5 sm:text-base"
      >
        <RouterLink
          to="/admin"
          class="flex items-center gap-2"
          :title="collapsed ? '社区管理后台' : undefined"
        >
          <SiteLogo :size="32" rounded="0.7rem" />
          <span class="admin-sidebar-title whitespace-nowrap">社区管理后台</span>
        </RouterLink>
        <button
          class="btn btn-ghost btn-circle btn-sm ml-auto text-white md:hidden"
          type="button"
          aria-label="关闭菜单"
          @click="menuOpen = false"
        >
          <X class="size-4" />
        </button>
      </div>
      <nav class="flex-1 space-y-1 overflow-y-auto p-3">
        <RouterLink
          v-for="item in visibleMenus"
          :key="item.to"
          :to="item.to"
          class="admin-nav-link flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm"
          :class="{ 'is-active': route.path === item.to }"
          :title="collapsed ? item.label : undefined"
          :aria-label="item.label"
          @click="menuOpen = false"
        >
          <component :is="item.icon" class="size-4 shrink-0" />
          <span class="admin-nav-label truncate">{{ item.label }}</span>
        </RouterLink>
      </nav>
      <div class="border-t border-white/10 p-4 text-xs text-slate-400">
        <RouterLink
          to="/"
          class="admin-sidebar-footer-link flex items-center gap-1.5 hover:text-white"
          :title="collapsed ? '返回前台' : undefined"
        >
          <ArrowLeft class="size-3.5 shrink-0" />
          <span class="admin-sidebar-footer-label whitespace-nowrap">返回前台</span>
        </RouterLink>
      </div>
    </aside>

    <div class="flex min-w-0 flex-1 flex-col">
      <header
        class="ui-header sticky top-0 z-30 flex h-14 items-center justify-between gap-2 border-b px-3 sm:h-16 sm:px-4 lg:px-6"
      >
        <div class="flex min-w-0 items-center gap-2">
          <button
            class="btn btn-ghost btn-circle btn-sm hidden md:inline-flex"
            type="button"
            :aria-label="collapsed ? '展开侧边栏' : '收起侧边栏'"
            :title="collapsed ? '展开侧边栏' : '收起侧边栏'"
            aria-controls="admin-sidebar"
            :aria-expanded="!collapsed"
            @click="collapsed = !collapsed"
          >
            <PanelLeftOpen v-if="collapsed" class="size-4" />
            <PanelLeftClose v-else class="size-4" />
          </button>
          <button
            class="btn btn-ghost btn-circle btn-sm md:hidden"
            type="button"
            aria-label="打开菜单"
            @click="menuOpen = true"
          >
            <Menu class="size-5" />
          </button>
          <h1 class="truncate text-sm font-semibold ui-text-strong sm:text-base">
            {{ route.meta.title || '管理后台' }}
          </h1>
        </div>
        <div class="flex items-center gap-1 sm:gap-2">
          <ThemeToggle />

          <div class="dropdown dropdown-end">
            <button tabindex="0" class="btn btn-ghost btn-sm gap-2 px-1.5 sm:px-3">
              <Avatar :src="session.admin?.headUrl" :name="session.admin?.userName" :size="26" />
              <span class="hidden sm:inline">{{ session.admin?.userName }}</span>
            </button>
            <ul
              tabindex="0"
              class="menu dropdown-content menu-sm z-50 mt-2 w-40 rounded-box border ui-border p-2"
            >
              <li>
                <RouterLink to="/"><Home class="size-4" />返回前台</RouterLink>
              </li>
              <li>
                <button type="button" @click="logout"><LogOut class="size-4" />退出登录</button>
              </li>
            </ul>
          </div>
        </div>
      </header>

      <main class="min-w-0 flex-1 p-3 sm:p-4 lg:p-6">
        <slot />
      </main>

      <footer class="border-t ui-border ui-bg px-4 py-3 text-center text-xs ui-text-muted">
        不挂高数 · 社区管理后台
      </footer>
    </div>
  </div>
</template>
