<template>
<!-- VPP-MODULE: 数字孪生：3D 沙盘 + 最近一次模拟下发结果角标（5 秒轮询，postMessage 联动三维场景） -->
  <div class="vpp-twin-page">
    <iframe
      ref="frameRef"
      class="vpp-twin-frame"
      src="/vpp-twin/index.html"
      title="3D 模拟沙盘"
      @load="onFrameLoad"
    />

    <!-- 场景页顶栏右侧的「户号切换」：入口页已经有 13 张卡片，只有进了场景才需要它。
         清单由 iframe 广播（ACCOUNTS 只在 index.html 维护一份），Vue 不复制 -->
    <div v-if="inScene && accounts.length" class="acc-switch" :style="accStyle">
      <div v-if="accOpen" class="acc-mask" @click="accOpen = false" />
      <button
        type="button"
        class="acc-btn"
        :aria-expanded="accOpen"
        aria-haspopup="listbox"
        @click="accOpen = !accOpen"
      >
        <span class="acc-dot" :style="{ background: accView.color || '#5ec8f0' }" />
        <span class="acc-copy">
          <span class="acc-kicker">切换户号</span>
          <span class="acc-line">
            <span class="acc-no">{{ accNoShort }}</span>
            <span class="acc-name" :title="accTitle">{{ accView.name || '选择户号' }}</span>
          </span>
        </span>
        <span class="acc-caret" :class="{ 'is-open': accOpen }" aria-hidden="true" />
      </button>

      <div v-if="accOpen" class="acc-panel" role="listbox" aria-label="切换户号">
        <div class="acc-panel-head">
          <span>切换户号</span>
          <i>{{ accounts.length }} 个场景</i>
        </div>
        <div class="acc-list">
          <template v-for="group in accountGroups" :key="group.title">
            <div class="acc-group">{{ group.title }}</div>
            <button
              v-for="a in group.items"
              :key="a.id"
              type="button"
              role="option"
              class="acc-item"
              :class="{ 'is-cur': a.id === currentAccount.id }"
              :aria-selected="a.id === currentAccount.id"
              @click="pickAccount(a)"
            >
              <span class="acc-dot" :style="{ background: a.color }" />
              <span class="acc-no">{{ a.no }}</span>
              <span class="acc-item-main">
                <span class="acc-name" :title="a.name">{{ a.name }}</span>
                <span v-if="a.desc" class="acc-desc">{{ a.desc }}</span>
              </span>
              <span v-if="a.id === currentAccount.id" class="acc-check">当前</span>
              <span v-else class="acc-tag">{{ a.tag }}</span>
            </button>
          </template>
        </div>
        <div class="acc-panel-foot">
          {{ accView.meterNo ? '后台户号编码 ' + accView.meterNo : '专题沙盘，无后台户号' }}
        </div>
      </div>
    </div>

    <!-- 只在进入场景后出现：入口页自己有「最近一次模拟下发」面板，
         浮层再压在标题上就是纯遮挡（见 iframe 的 vpp:scene-state 消息） -->
    <div v-show="inScene" class="twin-badge" :class="{ 'is-folded': folded }">
      <div class="badge-head" @click="folded = !folded">
        <span class="badge-dot" :class="{ 'is-live': !!lastDispatch.planNo }" />
        <span class="badge-title">最近一次模拟下发</span>
        <span v-if="folded" class="badge-mini">{{ foldedSummary }}</span>
        <span class="badge-fold">{{ folded ? '展开' : '收起' }}</span>
      </div>

      <div v-show="!folded" class="badge-body">
        <div class="badge-row">
          <span class="k">计划编号</span>
          <span class="v mono">{{ lastDispatch.planNo || '暂无下发记录' }}</span>
        </div>
        <div class="badge-row">
          <span class="k">计划名称</span>
          <span class="v ellipsis" :title="lastDispatch.planName || ''">{{ lastDispatch.planName || '-' }}</span>
        </div>
        <div class="badge-row">
          <span class="k">下发时间</span>
          <span class="v mono">{{ lastDispatch.dispatchTime || '-' }}</span>
        </div>
        <div class="badge-row">
          <span class="k">本次下调</span>
          <span class="v accent">
            <b>{{ downMwText }}</b><i>MW</i>
          </span>
        </div>
        <div class="badge-row">
          <span class="k">参与户号</span>
          <span class="v ellipsis" :title="lastDispatch.meterNames || ''">{{ lastDispatch.meterNames || '-' }}</span>
        </div>

        <div class="badge-devices">
          <div v-for="d in deviceStates" :key="d.deviceId" class="device-chip">
            <span class="dname ellipsis" :title="d.deviceName">{{ d.deviceName }}</span>
            <span class="dvals">
              <em v-if="d.socText !== null" class="dv soc">SOC {{ d.socText }}%</em>
              <em v-if="d.tempText !== null" class="dv temp">{{ d.tempText }}℃</em>
              <em v-if="d.powerText !== null" class="dv power">{{ d.powerText }}MW</em>
            </span>
          </div>
          <div v-if="!deviceStates.length" class="device-empty">暂无参与设备状态</div>
        </div>

        <div class="badge-foot">
          <span>每 5 秒刷新 · {{ lastSyncText }} · 已推送站端沙盘</span>
          <el-button link type="primary" size="small" :loading="loading" @click="loadLastDispatch">立即刷新</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup name="VppTwin">
import { listPlan, getPlan, listExecution } from '@/api/vpp/control'
import { listDevice } from '@/api/vpp/device'

const POLL_MS = 5000
const MAX_METERS = 3
const MAX_DEVICES = 6

const frameRef = ref(null)
const folded = ref(true)
const inScene = ref(false)
const loading = ref(false)
const lastDispatch = ref({})
const deviceStates = ref([])
const lastSyncAt = ref(null)

// 户号切换：清单由沙盘 iframe 广播过来（它才是 ACCOUNTS 的唯一来源）
const accounts = ref([])
const currentAccount = ref({})
const accOpen = ref(false)
const accBox = ref(null)

// 轮询 / 请求序号：定时器与组件卸载时必须清理，避免离开页面后继续请求
let timer = null
let seq = 0

const downMwText = computed(() => {
  const v = lastDispatch.value.downMw
  if (v == null || !Number.isFinite(v)) return '--'
  return Number(v).toFixed(3)
})

const lastSyncText = computed(() => {
  if (!lastSyncAt.value) return '尚未刷新'
  const d = new Date(lastSyncAt.value)
  const p = n => String(n).padStart(2, '0')
  return p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds())
})

/** 折叠状态下的一行摘要：不展开也能看到「多少 MW」 */
const foldedSummary = computed(() => {
  const d = lastDispatch.value
  if (!d.planNo) return '暂无记录'
  const mw = downMwText.value === '--' ? '--' : downMwText.value + ' MW'
  return mw + (d.dispatchTime ? ' · ' + String(d.dispatchTime).slice(11, 16) : '')
})

function toNum(v) {
  if (v == null || v === '') return null
  const n = Number(v)
  return Number.isFinite(n) ? n : null
}

function fmtTime(v) {
  if (!v) return '-'
  if (typeof v === 'string') return v.length > 19 ? v.substring(0, 19) : v
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return '-'
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
    + ' ' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds())
}

function timeValue(v) {
  if (!v) return 0
  const t = new Date(typeof v === 'string' ? v.replace(/-/g, '/') : v).getTime()
  return Number.isNaN(t) ? 0 : t
}

function pickLatestPlan(rows) {
  const done = (rows || []).filter(r => r && (r.status === 'DONE' || r.status === 'DISPATCHED'))
  if (!done.length) return null
  done.sort((a, b) => timeValue(b.updateTime) - timeValue(a.updateTime))
  return done[0]
}

/** 本次下调 MW：取执行明细中单点实际下调的峰值，无执行明细时退回计划单点目标 */
function pickDownMw(execRows, planItems) {
  let peak = null
  for (const r of execRows || []) {
    const v = toNum(r && r.execDownMw)
    if (v != null && (peak == null || v > peak)) peak = v
  }
  if (peak != null) return peak
  for (const it of planItems || []) {
    const v = toNum(it && it.targetDownMw)
    if (v != null && (peak == null || v > peak)) peak = v
  }
  return peak
}

function buildDeviceStates(devices) {
  const list = (devices || [])
    .map(d => {
      const soc = toNum(d.socPct)
      const temp = toNum(d.setpointDefault)
      const power = toNum(d.simPowerMw)
      return {
        deviceId: d.deviceId,
        deviceName: d.deviceName || d.deviceCode || '未命名设备',
        resourceType: d.resourceType || '',
        runStatus: d.runStatus || '',
        socText: soc == null ? null : Number(soc).toFixed(0),
        tempText: temp == null ? null : Number(temp).toFixed(1),
        powerText: power == null ? null : Number(power).toFixed(3)
      }
    })
    // 本次参与调控的设备（runStatus=CTRL）优先展示
    .sort((a, b) => (b.runStatus === 'CTRL' ? 1 : 0) - (a.runStatus === 'CTRL' ? 1 : 0))
  return list.slice(0, MAX_DEVICES)
}

async function loadDevicesOfMeters(meterIds) {
  const tasks = (meterIds || []).slice(0, MAX_METERS).map(id =>
    listDevice({ meterId: id, pageNum: 1, pageSize: 20, status: '0' }).then(res => res.rows || []).catch(() => [])
  )
  const groups = await Promise.all(tasks)
  return groups.reduce((all, g) => all.concat(g), [])
}

async function loadLastDispatch() {
  const my = ++seq
  loading.value = true
  try {
    const planRes = await listPlan({ pageNum: 1, pageSize: 50 }).catch(() => null)
    if (my !== seq) return
    const plan = pickLatestPlan(planRes && planRes.rows)
    if (!plan) {
      lastDispatch.value = {}
      deviceStates.value = []
      lastSyncAt.value = Date.now()
      pushToFrame()
      return
    }

    const [execRes, detailRes] = await Promise.all([
      listExecution({ planId: plan.planId, pageNum: 1, pageSize: 500 }).catch(() => null),
      getPlan(plan.planId).catch(() => null)
    ])
    if (my !== seq) return

    const items = (detailRes && detailRes.data && detailRes.data.items) || []
    const meterNames = [...new Set(items.map(i => i.meterName).filter(Boolean))].join('、')
    const meterIds = [...new Set(items.map(i => i.meterId).filter(v => v != null))]
    const downMw = pickDownMw(execRes && execRes.rows, items)

    lastDispatch.value = {
      planId: plan.planId,
      planNo: plan.planNo || '',
      planName: plan.planName || '',
      dispatchTime: fmtTime(plan.updateTime || plan.createTime),
      meterNames,
      downMw
    }

    const devices = meterIds.length ? await loadDevicesOfMeters(meterIds) : []
    if (my !== seq) return
    deviceStates.value = buildDeviceStates(devices)
    lastSyncAt.value = Date.now()
    pushToFrame()
  } finally {
    if (my === seq) loading.value = false
  }
}

/** 把后端地址转给三维页，供 MQTT / 实况下发使用 */
function syncTwinConfig() {
  const frame = frameRef.value
  if (!frame || !frame.contentWindow) return
  frame.contentWindow.postMessage({
    type: 'vpp-config',
    apiBase: import.meta.env.VITE_APP_BASE_API,
  }, '*')
}

/** 给沙盘 iframe 发消息（iframe 正在换页时会抛，丢掉这一条就行） */
function postToFrame(msg) {
  const frame = frameRef.value
  if (!frame || !frame.contentWindow) return
  try {
    frame.contentWindow.postMessage(msg, window.location.origin)
  } catch (e) {
    // iframe 未就绪 / 正在导航，忽略
  }
}

/** 要一次户号清单：组件和 iframe 谁先加载不一定，两头各问一次最稳 */
function askAccounts() {
  postToFrame({ type: 'vpp:want-accounts' })
}

/** 场景顶栏的真实位置。侧栏会让窗口宽度和沙盘宽度不一样，不能靠媒体查询去猜。 */
function onBarSlot(e) {
  if (e.origin !== window.location.origin) return
  const d = e.data
  if (!d || d.type !== 'vpp:bar-slot') return
  if (!(d.height > 0)) return
  accBox.value = { top: d.top, height: d.height, left: d.left }
}

const accStyle = computed(() => {
  const b = accBox.value
  if (!b) return undefined
  return {
    top: b.top + 'px',
    height: b.height + 'px',
    left: b.left + 'px',
    right: '12px',
    width: 'auto'
  }
})

/** 沙盘页广播「户号清单 + 当前户号」→ 下拉的选项和选中态都以它为准 */
function onAccountState(e) {
  if (e.origin !== window.location.origin) return
  const d = e.data
  if (!d || d.type !== 'vpp:account-state') return
  if (Array.isArray(d.accounts) && d.accounts.length) accounts.value = d.accounts
  const cur = d.current || {}
  // 以前这里是 `cur.id !== 当前.id` 才整体替换：只要 id 一样，编号/名称就不再更新，
  // 于是出现「户号 03 运城储能站」这种编号与名字各说各话的显示。
  // 现在一律按字段合并，iframe 是唯一可信源
  if (!cur.id) return
  const prev = currentAccount.value || {}
  currentAccount.value = { ...prev, ...cur }
}

/** 显示用的户号：编号和名称必须同源 —— 都从「清单里同 id 的那条」取。
    切换可能来自右侧相邻户号列表、也来自这个下拉，两条路谁都可能先写一半，
    所以显示层统一以清单为准，currentAccount 只负责"当前是哪一条" */
const accView = computed(() => {
  const cur = currentAccount.value || {}
  const hit = cur.id ? accounts.value.find(a => a.id === cur.id) : null
  if (!hit) return cur
  return {
    ...cur,
    no: hit.no || cur.no,
    name: hit.name || cur.name,
    color: hit.color || cur.color,
    tag: hit.tag || cur.tag,
    desc: hit.desc || cur.desc,
    meterNo: hit.meterNo || cur.meterNo
  }
})

const accNoShort = computed(() => {
  const matched = String(accView.value.no || '').match(/\d+/)
  return matched ? matched[0] : (accView.value.no || '户号')
})

const accTitle = computed(() => {
  const view = accView.value
  return [view.no, view.name].filter(Boolean).join(' · ')
})

/** 没挂后台编码的是三套专题沙盘，其余按台账户号分组 */
const accountGroups = computed(() => {
  const scene = accounts.value.filter(a => !a.meterNo)
  const ledger = accounts.value.filter(a => a.meterNo)
  const groups = []
  if (scene.length) groups.push({ title: '专题沙盘', items: scene })
  if (ledger.length) groups.push({ title: '台账户号', items: ledger })
  if (!groups.length && accounts.value.length) groups.push({ title: '全部户号', items: accounts.value })
  return groups
})

/** 选一个户号：切换动作交给 iframe（它持有 ACCOUNTS 和场景地址） */
function pickAccount(a) {
  accOpen.value = false
  if (!a || a.id === currentAccount.value.id) return
  currentAccount.value = a // 先本地回显，别等 iframe 往返，按钮才不会有迟钝感
  postToFrame({ type: 'vpp:select-account', accountId: a.id })
}

/** 下拉开着时按 Esc 关掉（覆盖在 iframe 上面，键盘事件到不了 iframe 里） */
function onKeydown(e) {
  if (e.key === 'Escape' && accOpen.value) accOpen.value = false
}

/** iframe 加载完成后补推配置、最近一次调控结果和户号清单 */
function onFrameLoad() {
  syncTwinConfig()
  if (lastSyncAt.value) pushToFrame()
  askAccounts()
}

/** 按设备类型 / 户号名推断沙盘应聚焦的资源（与 park-state 四类一致） */
function inferFocusType(devices, meterNames) {
  const rank = { CHARGE: 0, STORAGE: 0, LOAD: 0, PV: 0 }
  for (const d of devices || []) {
    const t = String(d.resourceType || '').toUpperCase()
    if (rank[t] == null) continue
    rank[t] += d.runStatus === 'CTRL' ? 3 : 1
  }
  const meters = String(meterNames || '')
  if (/充电/.test(meters)) rank.CHARGE += 2
  if (/储能/.test(meters)) rank.STORAGE += 2
  if (/光伏/.test(meters)) rank.PV += 2
  if (/空调|负荷/.test(meters)) rank.LOAD += 2
  let best = ''
  let score = 0
  for (const k of Object.keys(rank)) {
    if (rank[k] > score) {
      score = rank[k]
      best = k
    }
  }
  return best
}

/** 把调控结果推进 3D 页面（独立 iframe，无法共享 Vue 状态） */
function pushToFrame() {
  const frame = frameRef.value
  if (!frame || !frame.contentWindow) return
  const devices = deviceStates.value || []
  const storage = devices.filter(d => d.resourceType === 'STORAGE' && d.socText !== null)
  const storageSoc = storage.length
    ? Number(storage.reduce((s, d) => s + Number(d.socText), 0) / storage.length)
    : null
  const meterNames = lastDispatch.value.meterNames || ''
  try {
    frame.contentWindow.postMessage({
      type: 'vpp:twin-sync',
      payload: {
        planNo: lastDispatch.value.planNo || '',
        planName: lastDispatch.value.planName || '',
        dispatchTime: lastDispatch.value.dispatchTime || '',
        downMw: lastDispatch.value.downMw != null ? Number(lastDispatch.value.downMw) : null,
        meterNames,
        storageSocPct: storageSoc,
        focusType: inferFocusType(devices, meterNames),
        devices: devices.map(d => ({
          deviceName: d.deviceName,
          resourceType: d.resourceType,
          socPct: d.socText === null ? null : Number(d.socText),
          setpoint: d.tempText === null ? null : Number(d.tempText),
          powerMw: d.powerText === null ? null : Number(d.powerText),
          runStatus: d.runStatus
        })),
        syncedAt: lastSyncAt.value || 0
      }
    }, window.location.origin)
  } catch (e) {
    // iframe 尚未就绪时忽略
  }
}

/** iframe 通知「停在入口页 / 已进场景」，决定下发角标是否出现 */
function onSceneState(e) {
  if (e.origin !== window.location.origin) return
  const d = e.data
  if (!d || d.type !== 'vpp:scene-state') return
  inScene.value = !!d.inScene
}

onMounted(() => {
  loadLastDispatch()
  timer = window.setInterval(loadLastDispatch, POLL_MS)
  window.addEventListener('message', onSceneState)
  window.addEventListener('message', onAccountState)
  window.addEventListener('message', onBarSlot)
  window.addEventListener('keydown', onKeydown)
  askAccounts()
})

onBeforeUnmount(() => {
  seq++ // 作废仍在途中的请求回调
  window.removeEventListener('message', onSceneState)
  window.removeEventListener('message', onAccountState)
  window.removeEventListener('message', onBarSlot)
  window.removeEventListener('keydown', onKeydown)
  if (timer) {
    window.clearInterval(timer)
    timer = null
  }
})
</script>

<style scoped>
.vpp-twin-page {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: #061525;
}

.vpp-twin-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
}

.twin-badge {
  position: absolute;
  /* 场景页自己的顶栏占了左上、右侧面板占了右上，角标放左下不会打架 */
  left: 14px;
  bottom: 44px;
  z-index: 10;
  width: 300px;
  border: 1px solid rgba(94, 200, 240, 0.28);
  border-radius: 10px;
  background: rgba(8, 22, 38, 0.92);
  box-shadow: 0 12px 30px rgba(0, 0, 0, 0.4);
  backdrop-filter: blur(12px);
  color: #dceaf8;
  font-size: 12px;
  user-select: none;
  overflow: hidden;
  transition: width 0.2s ease;
}

.badge-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 12px;
  cursor: pointer;
  border-bottom: 1px solid rgba(94, 200, 240, 0.14);
  background: rgba(94, 200, 240, 0.05);
}

.twin-badge.is-folded {
  width: auto;
  min-width: 0;
}

.twin-badge.is-folded .badge-head {
  border-bottom: 0;
}

.badge-mini {
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(78, 207, 154, 0.14);
  color: #4ecf9a;
  font-family: Consolas, "Courier New", monospace;
  font-size: 11px;
  white-space: nowrap;
}

.badge-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #5b6b7d;
  flex-shrink: 0;
}

.badge-dot.is-live {
  background: #4ecf9a;
  box-shadow: 0 0 8px rgba(78, 207, 154, 0.85);
}

.badge-title {
  flex: 1;
  font-size: 12.5px;
  font-weight: 600;
  color: #e8f4ff;
  white-space: nowrap;
}

.twin-badge.is-folded .badge-title {
  flex: 0 0 auto;
}

.badge-fold {
  font-size: 11px;
  color: #6f95b4;
  white-space: nowrap;
}

.badge-body {
  padding: 8px 12px 10px;
}

.badge-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
  line-height: 1.9;
}

.badge-row .k {
  width: 58px;
  flex-shrink: 0;
  color: #8fb7e6;
}

.badge-row .v {
  flex: 1;
  min-width: 0;
  color: #e8f4ff;
}

.badge-row .v.accent b {
  font-size: 16px;
  font-weight: 600;
  color: #4ecf9a;
}

.badge-row .v.accent i {
  margin-left: 3px;
  font-size: 11px;
  font-style: normal;
  color: #8fb7e6;
}

.ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mono {
  font-family: Consolas, "Courier New", monospace;
}

.badge-devices {
  margin-top: 7px;
  padding-top: 7px;
  border-top: 1px solid rgba(94, 200, 240, 0.16);
  max-height: 132px;
  overflow-y: auto;
}

.device-chip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 3px 0;
}

.device-chip .dname {
  flex: 1;
  min-width: 0;
  color: #cfe3f5;
}

.device-chip .dvals {
  flex-shrink: 0;
  display: flex;
  gap: 6px;
}

.dv {
  font-style: normal;
  font-size: 11px;
  padding: 1px 5px;
  border-radius: 4px;
  background: rgba(94, 200, 240, 0.12);
  color: #8fd8f2;
}

.dv.temp {
  background: rgba(212, 168, 75, 0.14);
  color: #e0b968;
}

.dv.power {
  background: rgba(78, 207, 154, 0.14);
  color: #4ecf9a;
}

.device-empty {
  padding: 3px 0;
  color: #7f9bb5;
}

.badge-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
  padding-top: 7px;
  border-top: 1px solid rgba(94, 200, 240, 0.16);
  color: #7f9bb5;
  font-size: 11px;
}

/* ---------------- 户号切换 ---------------- */
/* 场景顶栏给右上角留了 274px。切换器做成同高的一块，贴在那条空位里，
   不要再漂一块 32px 的小胶囊。 */
.acc-switch {
  position: absolute;
  top: 10px;
  right: 12px;
  z-index: 12;
  width: 250px;
  height: 58px;
  max-width: calc(100vw - 24px);
  font-size: 12px;
  container-type: inline-size;
}

/* 下拉开着时铺一层透明遮罩：iframe 里的点击不会冒泡到 Vue，
   没有它的话点场景任何地方都关不掉下拉（只能再点一次按钮） */
.acc-mask {
  position: fixed;
  inset: 0;
  z-index: 0;
}

.acc-btn {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  height: 100%;
  padding: 0 12px;
  border: 1px solid rgba(74, 168, 214, 0.26);
  border-radius: 10px;
  background: rgba(8, 25, 39, 0.82);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.34);
  backdrop-filter: blur(14px);
  color: #dceaf8;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.acc-btn:hover {
  border-color: rgba(94, 200, 240, 0.6);
  background: rgba(14, 34, 54, 0.95);
}

.acc-btn .acc-dot {
  width: 8px;
  height: 8px;
}

.acc-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
  box-shadow: 0 0 8px currentColor;
}

.acc-copy {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  flex: 1;
}

.acc-kicker {
  color: #8fb0c8;
  font-size: 10px;
  letter-spacing: 0.08em;
  line-height: 1;
}

.acc-line {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
}

.acc-no {
  flex-shrink: 0;
  color: #9fc0da;
  font-family: Consolas, "Courier New", monospace;
  font-size: 11px;
  letter-spacing: 0.04em;
  white-space: nowrap;
}

.acc-line .acc-no {
  color: #2bd6ff;
  font-size: 13px;
  font-weight: 700;
}

.acc-name {
  min-width: 0;
  overflow: hidden;
  color: #eaf5ff;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.acc-caret {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  border-right: 1.5px solid #8fb0c8;
  border-bottom: 1.5px solid #8fb0c8;
  transform: rotate(45deg) translateY(-2px);
  transition: transform 0.2s ease;
}

.acc-caret.is-open {
  transform: rotate(225deg) translateY(-1px);
}

/* 槽位变窄时先收说明，再收名字。按切换器自己的宽度，不按窗口宽度。 */
@container (max-width: 180px) {
  .acc-kicker { display: none; }
}
@container (max-width: 120px) {
  .acc-name { display: none; }
}

.acc-panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 3;
  width: min(360px, calc(100vw - 24px));
  border: 1px solid rgba(94, 200, 240, 0.26);
  border-radius: 10px;
  background: rgba(8, 22, 38, 0.96);
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.5);
  backdrop-filter: blur(14px);
  overflow: hidden;
}

.acc-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  border-bottom: 1px solid rgba(94, 200, 240, 0.14);
  color: #cfe3f5;
  font-size: 11.5px;
  letter-spacing: 0.04em;
}

.acc-panel-head i {
  color: #6f95b4;
  font-style: normal;
  font-size: 11px;
}

.acc-list {
  max-height: min(520px, calc(100vh - 150px));
  overflow-y: auto;
  padding: 4px;
}

.acc-list::-webkit-scrollbar {
  width: 6px;
}

.acc-list::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(94, 200, 240, 0.28);
}

.acc-group {
  padding: 8px 8px 3px;
  color: #6f95b4;
  font-size: 10px;
  letter-spacing: 0.08em;
}

.acc-group:not(:first-child) {
  margin-top: 4px;
  border-top: 1px solid rgba(94, 200, 240, 0.12);
}

.acc-item {
  display: grid;
  grid-template-columns: 6px 52px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 7px 8px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: #dceaf8;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s ease;
}

.acc-item-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.acc-desc {
  overflow: hidden;
  color: #7f9bb5;
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.acc-check {
  flex-shrink: 0;
  color: #2bd6ff;
  font-size: 10px;
  letter-spacing: 0.04em;
}

.acc-item:hover {
  background: rgba(94, 200, 240, 0.1);
}

.acc-item.is-cur {
  background: rgba(94, 200, 240, 0.16);
  box-shadow: inset 2px 0 0 #5ec8f0;
}

.acc-item.is-cur .acc-name {
  color: #ffffff;
  font-weight: 600;
}

.acc-item .acc-name {
  max-width: none;
  font-size: 12px;
}

/* 面板变窄时先撤掉右侧的资源标签：名字比标签重要 */
@media (max-width: 900px) {
  .acc-item { grid-template-columns: 6px 48px minmax(0, 1fr); }
  .acc-item .acc-tag,
  .acc-desc { display: none; }
}

.acc-tag {
  flex-shrink: 0;
  padding: 1px 6px;
  border: 1px solid rgba(127, 155, 176, 0.24);
  border-radius: 999px;
  color: #8aa6bd;
  font-size: 10px;
  white-space: nowrap;
}

.acc-panel-foot {
  padding: 7px 12px 8px;
  border-top: 1px solid rgba(94, 200, 240, 0.14);
  color: #6f95b4;
  font-size: 10.5px;
  line-height: 1.5;
}
</style>
