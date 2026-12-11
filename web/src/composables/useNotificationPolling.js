import { onBeforeUnmount, watch } from 'vue'
import { messageApi } from '@/api'
import { useSessionStore } from '@/stores/session'

/**
 * 未读消息轮询（替代 WebSocket 推送）。
 *
 * 通知本身的实时性要求不高，长连接会占用服务器连接资源，
 * 因此改为登录后每 60 秒拉一次未读聚合接口：
 * - 请求轻量：服务端只做一次 GROUP BY，不加载消息内容；
 * - 页面隐藏时暂停，切回前台立即补一次；
 * - 只有未读数变化时才更新状态，避免消息页无意义刷新。
 */
const POLL_INTERVAL = 60_000

export function useNotificationPolling() {
  const session = useSessionStore()
  let timer = null

  async function poll() {
    if (!session.loggedIn || document.visibilityState === 'hidden') return
    try {
      const data = await messageApi.unread({ loading: false, silent: true })
      const total = Number(data?.total ?? 0)
      if (total !== Number(session.notificationCount)) {
        session.notificationCount = total
        // 时间戳驱动消息页做一次增量刷新
        session.notificationPushedAt = Date.now()
      }
    } catch {
      // 轮询失败静默忽略，下一个周期自动重试
    }
  }

  function stop() {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
  }

  function start() {
    stop()
    if (!session.loggedIn) return
    // 登录后立即拉一次，之后按固定间隔轮询
    poll()
    timer = setInterval(poll, POLL_INTERVAL)
  }

  function onVisibilityChange() {
    if (document.visibilityState === 'visible') poll()
  }

  watch(() => session.loggedIn, (loggedIn) => (loggedIn ? start() : stop()), { immediate: true })
  document.addEventListener('visibilitychange', onVisibilityChange)

  onBeforeUnmount(() => {
    stop()
    document.removeEventListener('visibilitychange', onVisibilityChange)
  })
}
