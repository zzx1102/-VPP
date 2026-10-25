// ============================================================
// 户号03 · 商业综合体源荷储沙盘 —— 场景装配
//
// 赛题要的是"调控闭环可视化"，不是建模比赛：
//   点下发 → 空调设定温度 / 储能 SOC / 充电功率在沙盘上变，
//   并标出本次下调 MW。所以这里的重点是"数值一变，模型立刻跟着变"，
//   而不是模型面数。
// ============================================================
import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { createBackdrop } from './backdrop.js'
import { createStudioEnvironment } from './materials.js'
import { createPostFX } from './postfx.js'
import { createParkModels, outlineRect, ACCENT } from './park-models.js'
import { createParkState } from './park-state.js'

const viewport = document.getElementById('park-viewport')

// 是否嵌在沙盘外壳里（Vue → index.html → 本页）：决定顶栏要不要给右上角的
// 「户号切换」让出 274px。独立打开时不该白留那条空带。
const embedded = !!(window.parent && window.parent !== window)
if (embedded) document.querySelector('.pk-app')?.classList.add('is-embedded')

// ---------------- 渲染器 ----------------
const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.8))
renderer.setSize(viewport.clientWidth, viewport.clientHeight)
renderer.shadowMap.enabled = true
renderer.shadowMap.type = THREE.PCFSoftShadowMap
// 场景渲进 HDR 目标，色调映射交给后期链，避免二次映射
renderer.toneMapping = THREE.NoToneMapping
renderer.outputColorSpace = THREE.SRGBColorSpace
viewport.appendChild(renderer.domElement)

// ---------------- 场景 ----------------
const scene = new THREE.Scene()
scene.background = new THREE.Color(0x061826) // 天幕没加载出来时的兜底
scene.fog = new THREE.Fog(0x061826, 46, 110)

const camera = new THREE.PerspectiveCamera(42, viewport.clientWidth / viewport.clientHeight, 0.1, 240)

// 摄影棚环境贴图：金属件的高光与反射全部来自它
scene.environment = createStudioEnvironment(renderer)
scene.environmentIntensity = 0.9

scene.add(createBackdrop().mesh)

// ---------------- 光照 ----------------
scene.add(new THREE.HemisphereLight(0x9fd0ee, 0x0a1420, 0.62))

const sun = new THREE.DirectionalLight(0xfff1de, 2.7)
sun.position.set(9, 17, 7)
sun.castShadow = true
sun.shadow.mapSize.set(2048, 2048)
sun.shadow.camera.left = -18
sun.shadow.camera.right = 18
sun.shadow.camera.top = 18
sun.shadow.camera.bottom = -18
sun.shadow.camera.near = 1
sun.shadow.camera.far = 60
sun.shadow.bias = -0.0006
scene.add(sun)

// 冷蓝补光：让背光面不至于死黑，也把"工业冷色"压住
const fill = new THREE.DirectionalLight(0x6fb8e8, 0.75)
fill.position.set(-13, 9, -8)
scene.add(fill)

// ---------------- 模型 ----------------
const models = createParkModels()
scene.add(models.root)

// 标签 sprite 也要能点：把实体引用补挂上去
for (const ent of models.entities) {
  if (ent.label && ent.label.widget) ent.label.widget.sprite.userData.entity = ent
}

// ---------------- 交互 ----------------
const controls = new OrbitControls(camera, renderer.domElement)
controls.enableDamping = true
controls.dampingFactor = 0.075
controls.minDistance = 9
controls.maxDistance = 62
controls.maxPolarAngle = 1.36
controls.minPolarAngle = 0.18
controls.target.set(0, 1.5, 0.4)

const HOME = {
  pos: new THREE.Vector3(13.6, 17.2, 20.6),
  target: new THREE.Vector3(0.8, 0.7, 0.6),
}
function applyHome() {
  camera.position.copy(HOME.pos)
  controls.target.copy(HOME.target)
  controls.update()
}
applyHome()

// ---------------- 调试：定点看设备 ----------------
// ?_at=x,y,z&_to=x,y,z 直接把相机摆到指定位置（不走飞行），?_bare=1 隐藏所有 HUD。
// 只用来逐个检查建模细节，正常访问不带参数就完全无影响。
const dbg = new URLSearchParams(location.search)
if (dbg.has('_at')) {
  const at = dbg.get('_at').split(',').map(Number)
  const to = (dbg.get('_to') || '0,1,0').split(',').map(Number)
  camera.position.set(at[0], at[1], at[2])
  controls.target.set(to[0], to[1], to[2])
  // 特写要能贴到 1 米内，默认 minDistance=9 会把人顶开
  controls.minDistance = 0.4
  controls.maxDistance = 200
  controls.update()
}
if (dbg.has('_bare')) document.body.classList.add('pk-bare')

const flight = { active: false, t: 0, dur: 0.9, fromPos: new THREE.Vector3(), toPos: new THREE.Vector3(), fromTarget: new THREE.Vector3(), toTarget: new THREE.Vector3() }
function flyTo(pos, target) {
  flight.active = true
  flight.t = 0
  flight.fromPos.copy(camera.position)
  flight.fromTarget.copy(controls.target)
  flight.toPos.copy(pos)
  flight.toTarget.copy(target)
}
function updateFlight(dt) {
  if (!flight.active) return
  flight.t = Math.min(1, flight.t + dt / flight.dur)
  const k = flight.t * flight.t * (3 - 2 * flight.t)
  camera.position.lerpVectors(flight.fromPos, flight.toPos, k)
  controls.target.lerpVectors(flight.fromTarget, flight.toTarget, k)
  if (flight.t >= 1) flight.active = false
}

const raycaster = new THREE.Raycaster()
const pointer = new THREE.Vector2()
function pickTarget(event) {
  const rect = renderer.domElement.getBoundingClientRect()
  pointer.x = ((event.clientX - rect.left) / rect.width) * 2 - 1
  pointer.y = -((event.clientY - rect.top) / rect.height) * 2 + 1
  raycaster.setFromCamera(pointer, camera)
  const hits = raycaster.intersectObject(models.root, true)
  for (const hit of hits) {
    const ent = hit.object.userData.entity
    if (ent) return ent
  }
  return null
}

// 选中框：地面上一圈呼吸的圆角矩形描边。
// 和"受控"那圈用同一种形状语言，但更亮更粗——一个是状态，一个是焦点。
const ringMat = new THREE.MeshBasicMaterial({
  color: 0x7fe3ff, transparent: true, opacity: 0, side: THREE.DoubleSide, depthWrite: false,
})
const selRing = new THREE.Mesh(outlineRect(6, 6, 0.18, 0.6), ringMat)
selRing.position.y = 0.03
selRing.visible = false
selRing.raycast = () => {}
scene.add(selRing)

let selected = null
function selectEntity(ent) {
  selected = ent
  if (ent) {
    const size = ent.ringSize || [6, 6]
    selRing.geometry.dispose()
    selRing.geometry = outlineRect(size[0] + 0.6, size[1] + 0.6, 0.18, 0.6)
    const p = ent.root.position
    selRing.position.set(p.x, 0.03, p.z)
    selRing.visible = true
    ringMat.color.set(ACCENT[ent.type] || '#7fe3ff')
    const f = ent.focus
    flyTo(new THREE.Vector3(f.x + 7.6, f.y + 7.2, f.z + 9.4), new THREE.Vector3(f.x, f.y * 0.8, f.z))
  } else {
    selRing.visible = false
  }
  renderDetail()
}

renderer.domElement.addEventListener('pointermove', event => {
  renderer.domElement.style.cursor = pickTarget(event) ? 'pointer' : 'grab'
})
// 拖动旋转时松手也会触发 click，用位移阈值区分"点选"和"拖拽"
let downAt = null
renderer.domElement.addEventListener('pointerdown', event => {
  flight.active = false
  downAt = { x: event.clientX, y: event.clientY }
})
renderer.domElement.addEventListener('click', event => {
  if (downAt) {
    const moved = Math.hypot(event.clientX - downAt.x, event.clientY - downAt.y)
    if (moved > 5) return
  }
  selectEntity(pickTarget(event))
})

// ---------------- HUD ----------------
const el = {
  gen: document.getElementById('stat-gen'),
  load: document.getElementById('stat-load'),
  storage: document.getElementById('stat-storage'),
  storageV: document.querySelector('#stat-storage .v'),
  storageU: document.querySelector('#stat-storage .u'),
  down: document.getElementById('stat-down'),
  balance: document.getElementById('stat-balance'),
  plan: document.getElementById('park-plan'),
  meter: document.getElementById('park-meter'),
  sync: document.getElementById('park-sync'),
  mode: document.getElementById('park-mode'),
  detail: document.getElementById('park-detail'),
  home: document.getElementById('btn-home'),
}

const TYPE_TEXT = { LOAD: '可调负荷', PV: '分布式电源', STORAGE: '储能', CHARGE: '充电设施', BUS: '配电节点' }
const TYPE_ICON = { LOAD: '❄', PV: '☀', STORAGE: '🔋', CHARGE: '⚡', BUS: '⌁' }

function mw(v, digits = 3) {
  const n = Number(v)
  if (!Number.isFinite(n)) return '--'
  return (Math.abs(n) < 0.0005 ? 0 : n).toFixed(digits)
}
function clockText(ts) {
  const d = new Date(ts || Date.now())
  const p = n => String(n).padStart(2, '0')
  return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

function renderDetail() {
  if (!selected) {
    el.detail.innerHTML = `<div class="pk-empty">点击沙盘中的楼体、储能柜、<br>充电桩或母线，查看该资源的<br>台账字段与本次调控状态</div>`
    return
  }
  const ent = selected
  const snap = latest
  const s = snap.resources[
    ent.type === 'LOAD' ? 'ac'
      : ent.type === 'PV' ? 'pv'
        : ent.type === 'STORAGE' ? 'storage'
          : ent.type === 'CHARGE' ? 'charge' : null
  ]
  const rows = []
  rows.push(['资源类型', `${TYPE_ICON[ent.type] || '●'} ${TYPE_TEXT[ent.type] || ent.type}`])

  if (ent.type === 'LOAD') {
    rows.push(['当前功率', `${mw(s.powerMw)} MW`])
    rows.push(['设定温度', `${Number(s.setpoint).toFixed(1)} ℃`])
    rows.push(['机组状态', s.run ? '运行' : '停机'])
  } else if (ent.type === 'PV') {
    rows.push(['当前出力', `${mw(s.powerMw)} MW`])
    rows.push(['消纳方式', '就地消纳 · 余电上网'])
  } else if (ent.type === 'STORAGE') {
    rows.push(['荷电状态', `${Number(s.socPct).toFixed(0)} %`])
    rows.push(['充放电', `${s.mode}${Math.abs(s.powerMw) > 0.005 ? ' ' + mw(Math.abs(s.powerMw)) + ' MW' : ''}`])
  } else if (ent.type === 'CHARGE') {
    rows.push(['运行功率', `${mw(s.powerMw)} MW`])
    rows.push(['在场车辆', '4 / 5 车位'])
  } else {
    rows.push(['母线平衡', `${snap.balance >= 0 ? '+' : ''}${mw(snap.balance)} MW`])
    rows.push(['潮流方向', snap.balance >= 0 ? '余电外送' : '电网受电'])
  }

  const ctrl = s ? !!s.ctrl : false
  rows.push(['本次调控', ctrl ? '✔ 参与（受控中）' : '未参与'])
  rows.push(['台账户号', snap.meterNames || '--'])

  el.detail.innerHTML = `
    <div class="pk-detail-head" style="--pk-accent:${ACCENT[ent.type] || '#7fe3ff'}">
      <span class="pk-detail-icon">${TYPE_ICON[ent.type] || '●'}</span>
      <div><strong>${ent.name}</strong><small>${TYPE_TEXT[ent.type] || ''}</small></div>
    </div>
    <div class="pk-detail-rows">
      ${rows.map(([k, v]) => `<div><span>${k}</span><b>${v}</b></div>`).join('')}
    </div>
    <button class="pk-detail-btn" id="detail-home">回到总览</button>`
  const btn = document.getElementById('detail-home')
  if (btn) btn.onclick = () => { selectEntity(null); flyTo(HOME.pos, HOME.target) }
}

// park 是聚合器（带 tick/applyPayload），latest 是它最近一次吐出来的快照。
// 这两个东西必须分开：renderDetail 里要看的是快照字段（resources / balance / meterNames），
// 写到聚合器上就是 undefined。
let park = null
let latest = null
park = createParkState({
  onUpdate(s) {
    latest = s
    applyState(s)
  },
})

function applyState(s) {
  models.entities.forEach(ent => {
    if (ent.id === 'ac') ent.apply(s.resources.ac)
    else if (ent.id === 'pv') ent.apply(s.resources.pv)
    else if (ent.id === 'storage') ent.apply(s.resources.storage)
    else if (ent.id === 'charge') ent.apply(s.resources.charge)
    else if (ent.id === 'bus') ent.apply(s)
  })
  s.feederDir.forEach((dir, i) => models.setFeederDir(i, dir))

  el.gen.textContent = `${mw(s.gen)} MW`
  el.load.textContent = `${mw(s.load)} MW`
  // 拆两段写：功率是主值（不能被裁），SOC 是辅助小字（空间不够可以让位）
  el.storageV.textContent = `${s.storage.mode} ${mw(Math.abs(s.storage.powerMw))} MW`
  el.storageU.textContent = `SOC ${Number(s.storage.socPct).toFixed(0)}%`
  el.storage.dataset.mode = s.storage.mode
  el.down.textContent = s.downMw == null ? '-- MW' : `${mw(s.downMw)} MW`
  el.down.classList.toggle('is-live', s.downMw != null)
  el.balance.textContent = `${s.balance >= 0 ? '+' : ''}${mw(s.balance)} MW`
  el.balance.dataset.dir = s.balance >= 0 ? 'out' : 'in'

  // 侧栏这一列只有 ~200px，「计划号 + 计划名」一定放不下。
  // 计划号是评委会核对的字段，优先保完整；计划名塞进 title，鼠标悬停能看到。
  el.plan.textContent = s.planNo || '暂无下发记录'
  el.plan.title = s.planName ? `${s.planNo} · ${s.planName}` : (s.planNo || '')
  el.meter.textContent = s.meterNames || '--'
  el.sync.textContent = `同步 ${clockText(s.syncedAt)}`
  el.mode.textContent = s.mode === 'demo' ? '演示数据' : '后台实时'
  el.mode.dataset.mode = s.mode

  if (selected && latest) renderDetail()
}

// ---------------- 接收外层页面的下发结果 ----------------
// 与 Vue「最近一次模拟下发」角标、外壳「调控站端联动」面板同源；
// 收到后除更新数值外，按 focusType 自动选中对应沙盘资源，完成「角标 ↔ 站端」绑定。
let lastFocusKey = ''
window.addEventListener('message', event => {
  if (event.origin !== window.location.origin) return
  const msg = event.data
  if (!msg || msg.type !== 'vpp:twin-sync') return
  const payload = msg.payload || {}
  park.applyPayload(payload)
  const focusType = (park.state && park.state.focusType) || ''
  const focusKey = `${payload.planNo || ''}|${focusType}`
  if (focusType && focusKey !== lastFocusKey) {
    lastFocusKey = focusKey
    const ent = models.entities.find(e => e.type === focusType)
    if (ent) selectEntity(ent)
  }
})

// ---------------- 主循环 ----------------
const clock = new THREE.Clock()
const postFX = createPostFX(renderer, scene, camera)
let ringPhase = 0

function animate() {
  requestAnimationFrame(animate)
  const dt = Math.min(clock.getDelta(), 0.05)

  updateFlight(dt)
  controls.update()
  park.tick(dt)
  models.update(dt)

  if (selRing.visible) {
    ringPhase += dt * 2.2
    ringMat.opacity = 0.42 + 0.22 * (0.5 + 0.5 * Math.sin(ringPhase))
  }

  postFX.render()
}

function resize() {
  const w = Math.max(1, viewport.clientWidth)
  const h = Math.max(1, viewport.clientHeight)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
  renderer.setSize(w, h)
  postFX.setSize(w, h, Math.min(devicePixelRatio, 1.8))
}

window.addEventListener('resize', resize)
new ResizeObserver(resize).observe(viewport)
resize()
renderDetail()
animate()

el.home.onclick = () => { selectEntity(null); flyTo(HOME.pos, HOME.target) }
