<script setup>
import { onMounted, reactive, ref } from 'vue'
import { MessageCircle, RefreshCw, Send, Settings, ShieldCheck, Users } from '@lucide/vue'
import { adminApi } from '@/api'
import { useMetaStore } from '@/stores/meta'
import { useToastStore } from '@/stores/toast'

/**
 * 「系统配置」页签：注册 / 聊天室 / 内容审核开关与 SMTP 邮件设置。
 *
 * 配置读取与保存都收敛在组件内，切到该页签时挂载即加载，
 * 控制面板页面不再持有 12 个与开关相关的响应式字段。
 */
const toast = useToastStore()
const meta = useMetaStore()

const configLoading = ref(false)
const savingConfig = ref(false)
const testingMail = ref(false)
const testEmail = ref('')
const config = reactive({
  registerEnabled: true,
  chatEnabled: true,
  reviewEnabled: false,
  mailEnabled: false,
  mailHost: '',
  mailPort: 465,
  mailUsername: '',
  mailPassword: '',
  mailFrom: '',
  mailSsl: true,
  mailPasswordSet: false,
})

async function loadConfig() {
  configLoading.value = true
  try {
    const data = await adminApi.systemConfig()
    Object.assign(config, {
      registerEnabled: data.registerEnabled !== false,
      chatEnabled: data.chatEnabled !== false,
      reviewEnabled: data.reviewEnabled === true,
      mailEnabled: !!data.mailEnabled,
      mailHost: data.mailHost || '',
      mailPort: data.mailPort || 465,
      mailUsername: data.mailUsername || '',
      mailPassword: '',
      mailFrom: data.mailFrom || '',
      mailSsl: data.mailSsl !== false,
      mailPasswordSet: !!data.mailPasswordSet,
    })
  } finally {
    configLoading.value = false
  }
}

async function saveConfig() {
  if (config.mailEnabled && !config.mailHost.trim()) {
    return toast.warning('启用邮件服务前请先填写 SMTP 服务器地址')
  }
  const port = Number(config.mailPort)
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    return toast.warning('SMTP 端口需为 1~65535 的整数')
  }
  savingConfig.value = true
  try {
    await adminApi.saveSystemConfig({
      registerEnabled: config.registerEnabled,
      chatEnabled: config.chatEnabled,
      reviewEnabled: config.reviewEnabled,
      mailEnabled: config.mailEnabled,
      mailHost: config.mailHost.trim(),
      mailPort: port,
      mailUsername: config.mailUsername.trim(),
      mailPassword: config.mailPassword,
      mailFrom: config.mailFrom.trim(),
      mailSsl: config.mailSsl,
    })
    toast.success('系统配置已保存，立即生效')
    meta.setChatEnabled(config.chatEnabled)
    await loadConfig()
  } finally {
    savingConfig.value = false
  }
}

async function sendTestMail() {
  if (!testEmail.value.trim()) return toast.warning('请填写测试收件邮箱')
  testingMail.value = true
  try {
    await adminApi.testMail(testEmail.value.trim())
    toast.success('测试邮件已发送，请查收（含垃圾邮件箱）')
  } finally {
    testingMail.value = false
  }
}

onMounted(loadConfig)
</script>

<template>
  <div class="grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
    <div class="space-y-5">
      <section class="surface p-5">
        <div class="mb-4 flex items-center gap-2.5">
          <span
            class="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-indigo-500 to-violet-500 text-white"
          >
            <Users class="size-4" />
          </span>
          <div>
            <h2 class="section-title">注册设置</h2>
            <p class="text-xs ui-text-muted">关闭后注册页与注册接口都会拒绝新用户注册</p>
          </div>
        </div>
        <label
          class="flex cursor-pointer select-none items-center justify-between gap-3 rounded-xl border ui-border p-4"
        >
          <span>
            <span class="block text-sm font-semibold ui-text-strong">允许新用户注册</span>
            <span class="mt-0.5 block text-xs ui-text-muted">{{
              config.registerEnabled ? '当前开放注册' : '当前已关闭注册，仅已有用户可登录'
            }}</span>
          </span>
          <input v-model="config.registerEnabled" type="checkbox" class="toggle toggle-success" />
        </label>
      </section>

      <section class="surface p-5">
        <div class="mb-4 flex items-center gap-2.5">
          <span
            class="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-emerald-500 to-teal-500 text-white"
          >
            <MessageCircle class="size-4" />
          </span>
          <div>
            <h2 class="section-title">聊天室设置</h2>
            <p class="text-xs ui-text-muted">关闭后前台隐藏聊天室入口，并拒绝所有新的聊天连接</p>
          </div>
        </div>
        <label
          class="flex cursor-pointer select-none items-center justify-between gap-3 rounded-xl border ui-border p-4"
        >
          <span>
            <span class="block text-sm font-semibold ui-text-strong">开启聊天室</span>
            <span class="mt-0.5 block text-xs ui-text-muted">{{
              config.chatEnabled
                ? '聊天室入口可见，登录用户可进入聊天'
                : '聊天室入口已隐藏，所有用户无法加入聊天室'
            }}</span>
          </span>
          <input v-model="config.chatEnabled" type="checkbox" class="toggle toggle-success" />
        </label>
      </section>

      <section class="surface p-5">
        <div class="mb-4 flex items-center gap-2.5">
          <span
            class="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-rose-500 to-orange-500 text-white"
          >
            <ShieldCheck class="size-4" />
          </span>
          <div>
            <h2 class="section-title">内容审核</h2>
            <p class="text-xs ui-text-muted">
              开启后问题与评论先进入审核区，审核通过后才对其他用户可见
            </p>
          </div>
        </div>
        <label
          class="flex cursor-pointer select-none items-center justify-between gap-3 rounded-xl border ui-border p-4"
        >
          <span>
            <span class="block text-sm font-semibold ui-text-strong">开启内容审核</span>
            <span class="mt-0.5 block text-xs ui-text-muted">{{
              config.reviewEnabled
                ? '新发布或修改的问题/评论需管理员审核通过后公开展示，作者会收到审核消息'
                : '当前关闭：新发布内容立即公开；已进入审核区的内容仍需在「内容审核」中处理'
            }}</span>
          </span>
          <input v-model="config.reviewEnabled" type="checkbox" class="toggle toggle-success" />
        </label>
        <RouterLink to="/admin/reviews" class="btn btn-outline btn-sm mt-4"
          ><ShieldCheck class="size-4" />进入内容审核</RouterLink
        >
      </section>

      <section class="surface p-5">
        <div class="mb-4 flex items-center gap-2.5">
          <span
            class="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-cyan-500 to-sky-500 text-white"
          >
            <Send class="size-4" />
          </span>
          <div>
            <h2 class="section-title">邮件服务（SMTP）</h2>
            <p class="text-xs ui-text-muted">用于注册邮箱验证码与找回密码，保存后立即生效</p>
          </div>
        </div>
        <label
          class="mb-4 flex cursor-pointer select-none items-center justify-between gap-3 rounded-xl border ui-border p-4"
        >
          <span>
            <span class="block text-sm font-semibold ui-text-strong">启用邮件服务</span>
            <span class="mt-0.5 block text-xs ui-text-muted">{{
              config.mailEnabled ? '注册需邮箱验证码，支持自助找回密码' : '已关闭：注册不校验邮箱，找回密码不可用'
            }}</span>
          </span>
          <input v-model="config.mailEnabled" type="checkbox" class="toggle toggle-success" />
        </label>
        <div class="grid gap-3 sm:grid-cols-2">
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">SMTP 服务器</span>
            <input v-model="config.mailHost" class="input input-bordered input-sm" placeholder="如 smtp.example.com" />
          </label>
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">端口</span>
            <input
              v-model.number="config.mailPort"
              type="number"
              min="1"
              max="65535"
              class="input input-bordered input-sm"
              placeholder="465"
            />
          </label>
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">SMTP 用户名</span>
            <input
              v-model="config.mailUsername"
              class="input input-bordered input-sm"
              placeholder="通常为完整邮箱地址"
              autocomplete="off"
            />
          </label>
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">SMTP 密码 / 授权码</span>
            <input
              v-model="config.mailPassword"
              type="password"
              class="input input-bordered input-sm"
              :placeholder="config.mailPasswordSet ? '已设置，留空则保持不变' : '尚未设置'"
              autocomplete="new-password"
            />
          </label>
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">发件人地址</span>
            <input v-model="config.mailFrom" class="input input-bordered input-sm" placeholder="留空则使用 SMTP 用户名" />
          </label>
          <label class="form-control">
            <span class="label-text mb-1 text-xs font-medium ui-text-base">加密方式</span>
            <span class="flex h-8 items-center gap-2">
              <input v-model="config.mailSsl" type="checkbox" class="toggle toggle-sm toggle-primary" />
              <span class="text-xs ui-text-base">{{
                config.mailSsl ? 'SSL（常用端口 465）' : 'STARTTLS（常用端口 587）'
              }}</span>
            </span>
          </label>
        </div>
        <div class="mt-5 flex flex-wrap items-center gap-2">
          <button
            class="btn btn-primary btn-sm"
            type="button"
            :disabled="savingConfig || configLoading"
            @click="saveConfig"
          >
            <RefreshCw v-if="savingConfig" class="size-4 animate-spin" />
            <Settings v-else class="size-4" />{{ savingConfig ? '保存中…' : '保存配置' }}
          </button>
          <button class="btn btn-ghost btn-sm" type="button" :disabled="configLoading" @click="loadConfig">
            <RefreshCw class="size-4" :class="configLoading ? 'animate-spin' : ''" />重新加载
          </button>
        </div>
      </section>
    </div>

    <aside class="space-y-4">
      <section class="surface p-5">
        <h3 class="mb-2 section-title">发送测试邮件</h3>
        <p class="mb-3 text-xs ui-text-muted">使用当前已保存的配置发信，验证 SMTP 是否可用</p>
        <input v-model="testEmail" type="email" class="input input-bordered input-sm w-full" placeholder="收件邮箱" />
        <button
          class="btn btn-outline btn-sm mt-3 w-full"
          type="button"
          :disabled="testingMail"
          @click="sendTestMail"
        >
          <RefreshCw v-if="testingMail" class="size-4 animate-spin" />
          <Send v-else class="size-4" />{{ testingMail ? '发送中…' : '发送测试邮件' }}
        </button>
      </section>
      <section class="surface p-5">
        <h3 class="mb-2 section-title">小贴士</h3>
        <ul class="list-inside list-disc space-y-1.5 text-xs leading-relaxed ui-text-base">
          <li>配置保存在数据库中，修改后无需重启服务。</li>
          <li>关闭聊天室后，前台入口隐藏，在线用户会被立即移出。</li>
          <li>开启内容审核后，问题与评论需审核通过才公开展示，作者会收到审核结果消息。</li>
          <li>SMTP 密码只写不读，留空保存表示沿用原密码。</li>
          <li>常见邮箱（QQ / 163 等）需使用授权码而非登录密码。</li>
          <li>关闭注册不影响已有用户登录与找回密码。</li>
        </ul>
      </section>
    </aside>
  </div>
</template>
