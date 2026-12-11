import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

/**
 * 后台列表页统一骨架。
 *
 * 把「筛选条件 + 分页 + URL 同步 + loading + 错误 + 竞态取消」收敛到一处，
 * 各页面只需要提供 fetcher 与筛选项默认值：
 *
 * ```js
 * const { data, filters, loading, applyFilters, goPage, reload } = useAdminList(
 *   (params) => adminApi.comments(params),
 *   { filters: { status: '-1', keyword: '' }, size: 20, routeName: 'admin-comments' },
 * )
 * ```
 *
 * 行为约定：
 * - `syncToRoute: true`（默认）时 URL query 是唯一事实来源：刷新/前进后退都能还原筛选与页码；
 * - `syncToRoute: false` 时退化为组件内状态，适合不进 URL 的后台列表；
 * - 每次发起新请求会取消同一实例的上一个请求，快速切换筛选不会出现旧响应覆盖新数据；
 * - 请求失败由全局错误提示统一展示，这里只保留 error 供页面决定是否占位。
 *
 * @param {(params: object, options: object) => Promise<any>} fetcher 接收 { ...filters, page, size }
 * @param {object} options
 *   - filters：筛选项默认值，键名与后端参数名、URL query 名保持一致
 *   - size：每页条数（默认 10）
 *   - routeName：写 URL 时使用的路由名，默认当前路由
 *   - syncToRoute：是否与 URL 双向同步（默认 true）
 *   - immediate：是否立即加载（默认 true）
 */
export function useAdminList(fetcher, options = {}) {
  const { filters: defaults = {}, size = 10, routeName = null, syncToRoute = true, immediate = true } = options

  const route = useRoute()
  const router = useRouter()

  const filterKeys = Object.keys(defaults)
  const filters = reactive({ ...defaults })
  const data = ref(null)
  const rows = computed(() => data.value?.data || [])
  const loading = ref(false)
  const error = ref(null)
  const currentPage = ref(1)
  const totalPage = computed(() => Math.max(1, Number(data.value?.totalPage || 1)))
  const allCount = computed(() => Number(data.value?.allCount || 0))

  // 同一实例内固定 key：新请求会取消上一个未完成的请求
  const requestKey = `admin-list:${Math.random().toString(36).slice(2)}`
  // 兜底序号：即使 fetcher 没有透传 key/signal，也能丢弃晚到的旧响应
  let loadSeq = 0

  function readFromRoute() {
    if (!syncToRoute) return
    filterKeys.forEach((key) => {
      const value = route.query[key]
      filters[key] = value === undefined || value === null ? defaults[key] ?? '' : String(value)
    })
    currentPage.value = Number(route.query.page) || 1
  }

  function writeToRoute(page) {
    if (!syncToRoute) return false
    const query = { ...route.query }
    filterKeys.forEach((key) => {
      const value = filters[key]
      if (value === '' || value === undefined || value === null) delete query[key]
      else query[key] = String(value)
    })
    if (page > 1) query.page = String(page)
    else delete query.page
    if (isSameQuery(query, route.query)) return false
    router.push(routeName ? { name: routeName, query } : { query })
    return true
  }

  async function load(page = currentPage.value) {
    const seq = ++loadSeq
    loading.value = true
    error.value = null
    try {
      const result = await fetcher(
        { ...filters, page: String(page), size: String(size) },
        { key: requestKey },
      )
      // 旧请求晚到：直接丢弃，避免覆盖新筛选条件的结果
      if (seq !== loadSeq) return null
      data.value = result
      currentPage.value = Number(result?.nowPage || page)
      return result
    } catch (e) {
      // 被新请求取消的旧请求不当作错误
      if (!e?.canceled && seq === loadSeq) error.value = e
      return null
    } finally {
      if (seq === loadSeq) loading.value = false
    }
  }

  /** 应用筛选：默认回到第 1 页；路由模式由 query 监听触发加载 */
  function applyFilters(patch = {}) {
    Object.assign(filters, patch)
    currentPage.value = 1
    if (!writeToRoute(1)) load(1)
  }

  /** 翻页 */
  function goPage(page) {
    const target = Math.min(Math.max(1, Number(page) || 1), totalPage.value)
    currentPage.value = target
    if (!writeToRoute(target)) load(target)
  }

  /** 保持当前筛选与页码重新拉取（删除/恢复/审核后调用） */
  function reload() {
    return load(currentPage.value)
  }

  /** 重置为默认筛选 */
  function resetFilters() {
    applyFilters({ ...defaults })
  }

  if (syncToRoute) {
    watch(
      () => route.query,
      () => {
        readFromRoute()
        load(currentPage.value)
      },
      { immediate },
    )
  } else if (immediate) {
    load(1)
  }

  return {
    data,
    rows,
    filters,
    loading,
    error,
    currentPage,
    totalPage,
    allCount,
    load,
    reload,
    applyFilters,
    goPage,
    resetFilters,
  }
}

/** 浅比较两个 query 对象（值统一按字符串比较） */
function isSameQuery(a, b) {
  const keys = new Set([...Object.keys(a), ...Object.keys(b)])
  for (const key of keys) {
    if (String(a[key] ?? '') !== String(b[key] ?? '')) return false
  }
  return true
}
