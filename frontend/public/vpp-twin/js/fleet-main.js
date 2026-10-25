// ============================================================
// 全域站群 · 多户号聚合沙盘 —— 场景装配
//
// 和户号01/02/03 三套单站沙盘的区别只有一个：这里是"十个户号并排摆"。
// 所以装配上多做两件事：
//   1. 相机要能一眼看全 9 × 6.6 的十块台板，总览镜头拉得比单站远得多；
//   2. 点任一站点 → 相机落到该站上方特写，右侧出该户号的台账字段。
// 其余（渲染器 / 摄影棚 IBL / 天幕 / 后期链 / 飞行 / 拾取）直接沿用
// park-main.js 那一套，保证三套沙盘是同一个视觉体系。
// ============================================================
import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { createBackdrop } from './backdrop.js'
import { createStudioEnvironment } from './materials.js'
import { createPostFX } from './postfx.js'
import { createFleetModels, fleetTotals, outlineRect, PAD, KIND } from './fleet-models.js'

const viewport = document.getElementById('fleet-viewport')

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
scene.background = new THREE.Color(0x061826)
scene.fog = new THREE.Fog(0x061826, 68, 150)

const camera = new THREE.PerspectiveCamera(42, viewport.clientWidth / viewport.clientHeight, 0.1, 300)

scene.environment = createStudioEnvironment(renderer)
scene.environmentIntensity = 0.9
scene.add(createBackdrop().mesh)

// ---------------- 光照 ----------------
scene.add(new THREE.HemisphereLight(0x9fd0ee, 0x0a1420, 0.62))

const sun = new THREE.DirectionalLight(0xfff1de, 2.7)
sun.position.set(14, 26, 12)
sun.castShadow = true
sun.shadow.mapSize.set(3072, 3072)
// 十块台板铺开 32 × 34 米，阴影相机必须覆盖整个站群，否则远端站点会"没有影子地飘着"
sun.shadow.camera.left = -22
sun.shadow.camera.right = 22
sun.shadow.camera.top = 22
sun.shadow.camera.bottom = -22
sun.shadow.camera.near = 1
sun.shadow.camera.far = 90
sun.shadow.bias = -0.0007
scene.add(sun)

const fill = new THREE.DirectionalLight(0x6fb8e8, 0.75)
fill.position.set(-16, 12, -12)
scene.add(fill)

// ---------------- 模型 ----------------
const models = createFleetModels()
scene.add(models.root)

const totals = fleetTotals()

// ---------------- 交互 ----------------
const controls = new OrbitControls(camera, renderer.domElement)
controls.enableDamping = true
controls.dampingFactor = 0.075
controls.minDistance = 5
controls.maxDistance = 130
controls.maxPolarAngle = 1.32
controls.minPolarAngle = 0.16
controls.target.set(0, 0.6, 0.8)

// 总览机位：偏航压到 12° 左右，让"四行"在屏幕上是四条横带 ——
// 斜 45° 看的时候十块台板会摊成一个菱形，行关系完全读不出来。
const HOME = {
  pos: new THREE.Vector3(10, 27.5, 39.5),
  target: new THREE.Vector3(2, 0.8, 1.0),
}
function applyHome() {
  camera.position.copy(HOME.pos)
  controls.target.copy(HOME.target)
  controls.update()
}
applyHome()

// ---------------- 调试：定点看站点 ----------------
// ?_at=x,y,z&_to=x,y,z 直接把相机摆到指定位置（不走飞行），?_bare=1 隐藏所有 HUD。
const dbg = new URLSearchParams(location.search)
if (dbg.has('_at')) {
  const at = dbg.get('_at').split(',').map(Number)
  const to = (dbg.get('_to') || '0,1,0').split(',').map(Number)
  camera.position.set(at[0], at[1], at[2])
  controls.target.set(to[0], to[1], to[2])
  controls.minDistance = 0.4
  controls.maxDistance = 260
  controls.update()
}
if (dbg.has('_bare')) document.body.classList.add('pk-bare')
// ?_pick=<户号 id>：加载后直接选中该站（不走飞行），用于逐站核对详情面板
const pickId = dbg.get('_pick')

const flight = {
  active: false, t: 0, dur: 0.95,
  fromPos: new THREE.Vector3(), toPos: new THREE.Vector3(),
  fromTarget: new THREE.Vector3(), toTarget: new THREE.Vector3(),
}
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

// 选中框：台板外沿一圈呼吸的圆角矩形，颜色跟着该站资源类型走
const ringMat = new THREE.MeshBasicMaterial({
  color: 0x7fe3ff, transparent: true, opacity: 0, side: THREE.DoubleSide, depthWrite: false,
})
const selRing = new THREE.Mesh(outlineRect(PAD.w + 0.9, PAD.d + 0.9, 0.22, 0.6), ringMat)
selRing.position.y = 0.03
selRing.visible = false
selRing.raycast = () => {}
scene.add(selRing)

let selected = null
function selectEntity(ent) {
  selected = ent
  if (ent) {
    const p = ent.root.position
    selRing.position.set(p.x, 0.03, p.z)
    selRing.visible = true
    ringMat.color.set(ent.color)
    // 站点越高，镜头退得越远，避免高楼把上沿切掉
    const k = 1 + Math.max(0, (ent.body.topY - 3) * 0.06)
    const f = ent.focus
    flyTo(
      new THREE.Vector3(f.x + 7.2 * k, f.y + 8.4 * k, f.z + 10.6 * k),
      new THREE.Vector3(f.x, f.y * 0.85, f.z)
    )
  } else {
    selRing.visible = false
    flyTo(HOME.pos, HOME.target)
  }
  renderDetail()
}

renderer.domElement.addEventListener('pointermove', event => {
  renderer.domElement.style.cursor = pickTarget(event) ? 'pointer' : 'grab'
})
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
// 双击台板直接进该户号页：比"点选 → 再点右下角按钮"少一步
renderer.domElement.addEventListener('dblclick', event => {
  const ent = pickTarget(event)
  if (ent) location.href = `./meter.html?id=${ent.id}`
})

// ---------------- HUD ----------------
const el = {
  count: document.getElementById('stat-count'),
  total: document.getElementById('stat-total'),
  charge: document.getElementById('stat-charge'),
  storage: document.getElementById('stat-storage'),
  pv: document.getElementById('stat-pv'),
  down: document.getElementById('stat-down'),
  mode: document.getElementById('fleet-mode'),
  detail: document.getElementById('fleet-detail'),
  chips: document.getElementById('fleet-chips'),
  sync: document.getElementById('fleet-sync'),
  home: document.getElementById('btn-home'),
}

function mw(v, digits = 3) {
  const n = Number(v)
  if (!Number.isFinite(n)) return '--'
  return (Math.abs(n) < 0.0005 ? 0 : n).toFixed(digits)
}
function clockText() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return `同步 ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

// ---- 顶部六项：站群规模 + 四类资源 + 可下调 ----
el.count.textContent = `${totals.count} 座`
el.total.textContent = `${mw(totals.total)} MW`
el.charge.textContent = `${mw(totals.charge)} MW`
el.storage.textContent = `${mw(totals.storage)} MW`
el.pv.textContent = `${mw(totals.pv)} MW`
el.down.textContent = `${mw(totals.down)} MW`

// ---- 站群清单：10 个户号小标签，点一下等同在三维里点这座站 ----
el.chips.innerHTML = models.entities
  .map(e => `<button class="ff-chip" data-id="${e.id}" style="--c:${e.color}">
      <i></i><b>${e.name}</b><em>${mw(e.rated, 2)}</em>
    </button>`)
  .join('')
el.chips.querySelectorAll('.ff-chip').forEach(btn => {
  btn.onclick = () => {
    const ent = models.entities.find(e => e.id === btn.dataset.id)
    if (ent) selectEntity(ent)
  }
})

// ---- 右侧详情：台账字段 + 实时值 ----
function renderDetail() {
  if (!selected) {
    el.detail.innerHTML = `<div class="pk-empty">
      十座站分四行摆开：<br>
      第一行充电设施 · 第二行储能站<br>
      第三行光伏站 · 第四行办公楼宇<br>
      点任意一座站（或下方清单）<br>查看该户号的台账字段</div>`
    return
  }
  const e = selected
  const s = e.snapshot()
  const rows = []
  rows.push(['资源类型', `${e.icon} ${e.kindText}`])
  rows.push(['设备类型', `${e.device} · ${e.count} 台`])
  rows.push(['所属用户', e.user])
  rows.push(['额定功率', `${mw(e.rated)} MW`])
  rows.push(['最大可下调', `${mw(e.down, 2)} MW`])

  if (e.kind === 'STORAGE') {
    rows.push(['荷电状态', `SOC ${Number(s.soc).toFixed(0)} %`])
    rows.push(['充放电', s.power >= 0 ? `充电 ${mw(Math.abs(s.power))} MW` : `放电 ${mw(Math.abs(s.power))} MW`])
    rows.push(['可上调', `${mw(e.down, 2)} MW`])
  } else if (e.kind === 'CHARGE') {
    rows.push(['运行功率', `${mw(s.power)} MW`])
    rows.push(['在场车辆', `${e.body.sim.cars} / ${e.body.sim.stalls} 车位`])
    rows.push(['桩均功率', `${mw(Math.abs(s.power) / Math.max(1, e.count), 3)} MW`])
  } else if (e.kind === 'PV' || e.kind === 'PVROOF') {
    rows.push(['当前出力', `${mw(s.power)} MW`])
    rows.push(['辐照系数', `${(s.irr * 100).toFixed(0)} %`])
    rows.push(['消纳方式', '就地消纳 · 余电上网'])
  } else {
    rows.push(['照明功率', `${mw(s.power)} MW`])
    rows.push(['亮灯率', `${(s.lit * 100).toFixed(0)} %`])
    rows.push(['灯具数量', `${e.count} 盏`])
  }
  rows.push(['状态', '✔ 正常'])

  el.detail.innerHTML = `
    <div class="pk-detail-head" style="--pk-accent:${e.color}">
      <span class="pk-detail-icon">${e.icon}</span>
      <div><strong>${e.name}</strong><small>${e.code}</small></div>
    </div>
    <div class="pk-detail-rows">
      ${rows.map(([k, v]) => `<div><span>${k}</span><b>${v}</b></div>`).join('')}
    </div>
    <div class="ff-detail-actions">
      <button class="pk-detail-btn is-primary" id="detail-enter">进入该户号 ›</button>
      <button class="pk-detail-btn" id="detail-home">回到站群总览</button>
    </div>`
  const btn = document.getElementById('detail-home')
  if (btn) btn.onclick = () => selectEntity(null)
  // 站群页只到"选中"，细部要到单户号页看（meter.html?id=xxx）
  const enter = document.getElementById('detail-enter')
  if (enter) enter.onclick = () => { location.href = `./meter.html?id=${e.id}` }
}

// ---------------- 主循环 ----------------
const clock = new THREE.Clock()
const postFX = createPostFX(renderer, scene, camera)
let ringPhase = 0
let hudTick = 0

function animate() {
  requestAnimationFrame(animate)
  const dt = Math.min(clock.getDelta(), 0.05)

  updateFlight(dt)
  controls.update()
  models.update(dt)
  // 标签压不住就自动让位：总览时显示不重叠的那几座，特写时选中的那座必显示
  models.updateLabels(camera, viewport.clientWidth, viewport.clientHeight, selected)

  if (selRing.visible) {
    ringPhase += dt * 2.2
    ringMat.opacity = 0.42 + 0.22 * (0.5 + 0.5 * Math.sin(ringPhase))
  }

  // 实时值每 0.4 秒刷一次：每帧写 DOM 会把主线程拖住
  hudTick += dt
  if (hudTick > 0.4) {
    hudTick = 0
    el.sync.textContent = clockText()
    if (selected) renderDetail()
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
el.sync.textContent = clockText()
if (pickId) {
  const ent = models.entities.find(e => e.id === pickId)
  if (ent) {
    flight.active = false
    selectEntity(ent)
    flight.active = false
  }
}
animate()

el.home.onclick = () => selectEntity(null)

// 图例色块直接用 KIND 里的定义，改配色只改一处
void KIND
