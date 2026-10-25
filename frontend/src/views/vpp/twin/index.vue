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

    <div class="twin-badge" :class="{ 'is-folded': folded }">
      <div class="badge-head" @click="folded = !folded">
        <span class="badge-dot" :class="{ 'is-live': !!lastDispatch.planNo }" />
        <span class="badge-title">最近一次模拟下发</span>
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
const folded = ref(false)
const loading = ref(false)
const lastDispatch = ref({})
const deviceStates = ref([])
const lastSyncAt = ref(null)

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

/** iframe 加载完成后补推配置和最近一次调控结果 */
function onFrameLoad() {
  syncTwinConfig()
  if (lastSyncAt.value) pushToFrame()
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

onMounted(() => {
  loadLastDispatch()
  timer = window.setInterval(loadLastDispatch, POLL_MS)
})

onBeforeUnmount(() => {
  seq++ // 作废仍在途中的请求回调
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
  top: 12px;
  left: 14px;
  z-index: 10;
  width: 306px;
  border: 1px solid rgba(94, 200, 240, 0.32);
  border-radius: 8px;
  background: rgba(8, 22, 38, 0.9);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.34);
  backdrop-filter: blur(10px);
  color: #dceaf8;
  font-size: 12px;
  user-select: none;
}

.badge-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 12px;
  cursor: pointer;
  border-bottom: 1px solid rgba(94, 200, 240, 0.16);
}

.twin-badge.is-folded .badge-head {
  border-bottom: 0;
}

.badge-dot {
  width: 8px;
  height: 8px;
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
  font-size: 13px;
  font-weight: 600;
  color: #e8f4ff;
}

.badge-fold {
  font-size: 11px;
  color: #7fb2da;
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
</style>
