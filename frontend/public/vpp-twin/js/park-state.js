// ============================================================
// 户号03 · 状态聚合：把后台下发结果折算成"沙盘能直接用的量"
//
// 后台载荷（frontend/src/views/vpp/twin/index.vue 每 5 秒推一次）：
//   { planNo, planName, downMw, meterNames, storageSocPct, syncedAt,
//     devices: [{ deviceName, resourceType, socPct, setpoint, powerMw, runStatus }] }
// resourceType 只有四种：LOAD / PV / STORAGE / CHARGE —— 正好对上沙盘的四类资源。
//
// 两种数据源：
//   live  收到过后台推送（15 秒内有效），沙盘完全跟随台账；
//   demo  没有后台时本地跑一条"商业综合体晚高峰"曲线，答辩现场不开后端也有东西看。
//         演示态每 26 秒做一次模拟下发：空调设定温度上调、充电功率压下来、
//         储能放电补位、顶部"下调 MW"跳出来 —— 就是讲稿里那句
//         "点下发 → 5 秒内三维状态变"。
// ============================================================

const LIVE_TTL_MS = 15000
const DEMO_CYCLE_S = 26
const DEMO_DISPATCH_S = 11

// 台账里储能功率的符号约定：正 = 放电，负 = 充电，0 = 待机。
// 和 js/main.js 里 battPower > 0 记为放电保持一致。
function storageModeOf(powerMw) {
  if (powerMw > 0.005) return '放电'
  if (powerMw < -0.005) return '充电'
  return '待机'
}

export function createParkState({ onUpdate }) {
  let mode = 'demo'
  let lastPayloadAt = 0
  let clock = 0
  let emitTimer = 0
  let lastEmitKey = ''

  // 演示态的基准值：一个商业综合体的晚高峰
  const demo = {
    pv: 0.185,
    ac: 0.286,
    charge: 0.302,
    soc: 71.5,
    setpoint: 26.0,
    storage: 0.08,
    downMw: null,
  }

  const state = {
    mode: 'demo',
    planNo: '',
    planName: '',
    meterNames: '',
    syncedAt: 0,
    downMw: null,
    focusType: '',
    gen: 0,
    load: 0,
    balance: 0,
    storage: { socPct: 0, powerMw: 0, mode: '待机' },
    resources: {
      ac: { powerMw: 0, setpoint: 26, ctrl: false, run: true },
      pv: { powerMw: 0, ctrl: false },
      storage: { socPct: 0, powerMw: 0, mode: '待机', ctrl: false },
      charge: { powerMw: 0, ctrl: false },
    },
    feederDir: [1, 1, 1, 1, 1],
  }

  function recompute() {
    state.gen = state.resources.pv.powerMw
    state.load = state.resources.ac.powerMw + state.resources.charge.powerMw
    const storagePower = state.resources.storage.powerMw
    // 母线平衡：发电 + 储能（放电为正）+ 储能充电（负） - 负荷
    state.balance = state.gen + storagePower - state.load
    state.storage = {
      socPct: state.resources.storage.socPct,
      powerMw: storagePower,
      mode: state.resources.storage.mode,
    }

    // 馈线潮流方向：+1 = 母线流向设备，-1 = 设备流向母线
    // 顺序与 park-models.js 里 addFeeder 的顺序一致：空调 / 光伏 / 储能 / 充电 / 并网点
    state.feederDir = [
      state.resources.ac.powerMw > 0.005 ? 1 : 0,
      state.resources.pv.powerMw > 0.005 ? -1 : 0,
      storagePower > 0.005 ? -1 : storagePower < -0.005 ? 1 : 0,
      state.resources.charge.powerMw > 0.005 ? 1 : 0,
      Math.abs(state.balance) > 0.005 ? (state.balance > 0 ? 1 : -1) : 0,
    ]
  }

  function emit(force) {
    recompute()
    // 数字变化很碎，按关键量去重，避免每帧都重绘 HUD 和三个 canvas 标签
    const key = [
      state.mode, state.planNo, state.downMw,
      state.gen.toFixed(3), state.load.toFixed(3), state.balance.toFixed(3),
      state.resources.storage.socPct.toFixed(1), state.resources.storage.mode,
      state.resources.ac.setpoint.toFixed(1), state.resources.ac.ctrl ? 1 : 0,
      state.resources.pv.ctrl ? 1 : 0, state.resources.storage.ctrl ? 1 : 0,
      state.resources.charge.ctrl ? 1 : 0,
      state.resources.charge.powerMw.toFixed(3),
    ].join('|')
    if (!force && key === lastEmitKey) return
    lastEmitKey = key
    onUpdate?.(state)
  }

  /** 台账 resourceType 偶发空/中文时，按设备名兜底归类到四类资源 */
  function normalizeType(d) {
    const raw = String(d && d.resourceType || '').trim().toUpperCase()
    if (raw === 'LOAD' || raw === 'PV' || raw === 'STORAGE' || raw === 'CHARGE') return raw
    const n = String(d && d.deviceName || '')
    if (/充电|快充|慢充|桩|EV|CHARGE/i.test(n)) return 'CHARGE'
    if (/储能|电池|PCS|STORAGE|BESS/i.test(n)) return 'STORAGE'
    if (/光伏|屋顶|PV|SOLAR/i.test(n)) return 'PV'
    if (/空调|冷机|负荷|LOAD|HVAC/i.test(n)) return 'LOAD'
    return ''
  }

  // ---------------- 后台推送 ----------------
  function applyPayload(payload) {
    const p = payload || {}
    const devices = Array.isArray(p.devices) ? p.devices : []
    const list = devices.length ? devices : []

    const byType = { LOAD: [], PV: [], STORAGE: [], CHARGE: [] }
    for (const d of list) {
      const t = normalizeType(d)
      if (byType[t]) byType[t].push(d)
    }
    const sumPower = arr => arr.reduce((s, d) => s + (Number.isFinite(Number(d.powerMw)) ? Number(d.powerMw) : 0), 0)
    const ctrlOf = arr => arr.some(d => String(d.runStatus || '').toUpperCase() === 'CTRL')
    const meters = typeof p.meterNames === 'string' ? p.meterNames : ''

    state.mode = 'live'
    state.planNo = typeof p.planNo === 'string' ? p.planNo : ''
    state.planName = typeof p.planName === 'string' ? p.planName : ''
    state.meterNames = meters
    state.syncedAt = Number(p.syncedAt) || Date.now()
    // null / undefined / '' 都表示"本次没有下调量"，不能当成 0
    state.downMw = p.downMw == null || p.downMw === '' || !Number.isFinite(Number(p.downMw))
      ? null
      : Number(p.downMw)

    // 户号名也能提示本次主资源（例如「太原充电站」）
    const meterHint = {
      CHARGE: /充电/.test(meters),
      STORAGE: /储能/.test(meters),
      PV: /光伏/.test(meters),
      LOAD: /空调|负荷|商业|综合体/.test(meters),
    }

    const acDev = byType.LOAD[0]
    state.resources.ac = {
      powerMw: sumPower(byType.LOAD),
      setpoint: acDev && Number.isFinite(Number(acDev.setpoint)) ? Number(acDev.setpoint) : 26,
      ctrl: ctrlOf(byType.LOAD) || (meterHint.LOAD && state.downMw != null && !byType.CHARGE.length && !byType.STORAGE.length),
      run: sumPower(byType.LOAD) > 0.005 || meterHint.LOAD,
    }
    state.resources.pv = { powerMw: sumPower(byType.PV), ctrl: ctrlOf(byType.PV) }

    const stDev = byType.STORAGE[0]
    const socPct = Number.isFinite(Number(p.storageSocPct))
      ? Number(p.storageSocPct)
      : stDev && Number.isFinite(Number(stDev.socPct))
        ? Number(stDev.socPct)
        : 0
    const stPower = sumPower(byType.STORAGE)
    state.resources.storage = {
      socPct: Math.max(0, Math.min(100, socPct)),
      powerMw: stPower,
      mode: storageModeOf(stPower),
      ctrl: ctrlOf(byType.STORAGE) || (meterHint.STORAGE && state.downMw != null),
    }

    let chargePower = sumPower(byType.CHARGE)
    // 角标已列出充电设备功率，但类型字段缺失时仍要落到沙盘充电站上
    if (!chargePower && meterHint.CHARGE) {
      chargePower = list.reduce((s, d) => s + (Number.isFinite(Number(d.powerMw)) ? Number(d.powerMw) : 0), 0)
    }
    state.resources.charge = {
      powerMw: chargePower,
      ctrl: ctrlOf(byType.CHARGE) || (meterHint.CHARGE && state.downMw != null) || chargePower > 0.005,
    }

    // 告诉场景该聚焦哪一类（调度角标 ↔ 站端沙盘绑定）
    const focusType = typeof p.focusType === 'string' ? p.focusType.toUpperCase() : ''
    state.focusType = ['LOAD', 'PV', 'STORAGE', 'CHARGE'].includes(focusType)
      ? focusType
      : (byType.CHARGE.length || meterHint.CHARGE) ? 'CHARGE'
        : (byType.STORAGE.length || meterHint.STORAGE) ? 'STORAGE'
          : (byType.LOAD.length || meterHint.LOAD) ? 'LOAD'
            : (byType.PV.length || meterHint.PV) ? 'PV'
              : ''

    lastPayloadAt = performance.now()
    mode = 'live'
    clock = 0
    emit(true)
  }

  // ---------------- 演示态 ----------------
  function stepDemo(dt) {
    clock += dt
    const cycle = clock % DEMO_CYCLE_S
    const dispatching = cycle > DEMO_CYCLE_S - DEMO_DISPATCH_S
    const ramp = dispatching
      ? Math.min(1, (cycle - (DEMO_CYCLE_S - DEMO_DISPATCH_S)) / 1.6)
      : Math.min(1, cycle / 2.0) // 退回时也走一段过渡，不要硬跳

    // 晚高峰：光伏已经很弱，负荷在爬坡，储能放电顶住
    const wobble = Math.sin(clock * 0.35) * 0.012 + Math.sin(clock * 1.9) * 0.004
    const pvBase = 0.185 - clock * 0.0006
    const acBase = 0.286 + Math.sin(clock * 0.5) * 0.008
    const chargeBase = 0.302 + Math.sin(clock * 0.8 + 1.2) * 0.014

    const k = dispatching ? ramp : 0
    state.mode = 'demo'
    state.planNo = dispatching ? 'DEMO-P' + String(1024 + Math.floor(clock / DEMO_CYCLE_S)) : ''
    state.planName = dispatching ? '晚高峰需求响应（演示）' : ''
    state.meterNames = '户号03 · 商业综合体'
    state.syncedAt = Date.now()

    state.resources.pv = { powerMw: Math.max(0, pvBase + wobble * 0.4), ctrl: false }
    state.resources.ac = {
      powerMw: acBase * (1 - 0.2 * k),
      // 下发后设定温度上调 1℃，这就是"空调受控"的可见证据
      setpoint: 26.0 + k * 1.0,
      ctrl: dispatching,
      run: true,
    }
    state.resources.charge = {
      powerMw: chargeBase * (1 - 0.45 * k),
      ctrl: dispatching,
    }
    // 储能：平时小功率放电，下发后顶上
    const stPower = 0.08 + 0.26 * k
    state.resources.storage = {
      socPct: Math.max(14, demo.soc - 0.35 * k),
      powerMw: stPower,
      mode: storageModeOf(stPower),
      ctrl: dispatching,
    }
    state.downMw = dispatching ? Number((0.35 * ramp).toFixed(3)) : null

    demo.soc = Math.max(14, demo.soc - dt * 0.008)
  }

  function tick(dt) {
    if (mode === 'live' && performance.now() - lastPayloadAt > LIVE_TTL_MS) {
      mode = 'demo'
      clock = 0
    }
    if (mode === 'live') return
    stepDemo(dt)
    // 演示态没必要每帧刷 DOM，5Hz 足够，数字看着还是活的
    emitTimer += dt
    if (emitTimer < 0.2) return
    emitTimer = 0
    emit(false)
  }

  // 第一次进来先把演示态的数据算出来，避免空白面板闪一下
  stepDemo(0.016)
  emit(true)

  return {
    state,
    applyPayload,
    tick,
    get mode() { return mode },
    /** 后台推送来了就切回 live，并把演示时钟归零 */
    noteLive() {
      mode = 'live'
      clock = 0
    },
  }
}
