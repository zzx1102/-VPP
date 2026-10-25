// ============================================================
// 单户号沙盘（meter.html?id=xxx）
//
// 站群页把 10 座站并排摆在 9 × 6.6 的台板上，凑近看每座只有巴掌大；
// 这一页只装一座，镜头按该站高度单独构图，细部（舱门锁杆 / 组件边框 /
// 桩上屏幕 / 楼层线）才真正读得出来。
//
// 与站群页共用 composeStation()（在 fleet-models.js 里），
// 所以模型、材质、站名牌一致，不存在"两个页面两套模型"的问题。
// ============================================================
import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { createBackdrop } from './backdrop.js'
import { createStudioEnvironment } from './materials.js'
import { createPostFX } from './postfx.js'
import { createStationModel, FLEET, PAD, KIND } from './fleet-models.js'

const viewport = document.getElementById('meter-viewport')

// 是否嵌在沙盘外壳里（Vue → index.html → 本页）：决定顶栏要不要给右上角的
// 「户号切换」让出 274px。独立打开时不该白留那条空带。
const embedded = !!(window.parent && window.parent !== window)
if (embedded) document.querySelector('.pk-app')?.classList.add('is-embedded')
const dbg = new URLSearchParams(location.search)
const curId = dbg.get('id') || FLEET[0].id

// ---------------- 渲染器 ----------------
const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.8))
renderer.setSize(viewport.clientWidth, viewport.clientHeight)
renderer.shadowMap.enabled = true
renderer.shadowMap.type = THREE.PCFSoftShadowMap
renderer.toneMapping = THREE.NoToneMapping
renderer.outputColorSpace = THREE.SRGBColorSpace
viewport.appendChild(renderer.domElement)

// ---------------- 场景 ----------------
const scene = new THREE.Scene()
scene.background = new THREE.Color(0x061826)
// 单站页视野小得多，雾要往前收，否则台板边缘会被雾吃掉
scene.fog = new THREE.Fog(0x061826, 26, 78)

const camera = new THREE.PerspectiveCamera(42, viewport.clientWidth / viewport.clientHeight, 0.1, 220)
scene.environment = createStudioEnvironment(renderer)
scene.environmentIntensity = 0.9
scene.add(createBackdrop().mesh)

// ---------------- 光照 ----------------
scene.add(new THREE.HemisphereLight(0x9fd0ee, 0x0a1420, 0.62))

const sun = new THREE.DirectionalLight(0xfff1de, 2.7)
sun.position.set(9, 17, 8)
sun.castShadow = true
sun.shadow.mapSize.set(2048, 2048)
// 只有一块台板，阴影相机收到 ±8.5 就够：范围越小，同样贴图尺寸下阴影越锐
sun.shadow.camera.left = -8.5
sun.shadow.camera.right = 8.5
sun.shadow.camera.top = 8.5
sun.shadow.camera.bottom = -8.5
sun.shadow.camera.near = 1
sun.shadow.camera.far = 60
sun.shadow.bias = -0.0006
scene.add(sun)

const fill = new THREE.DirectionalLight(0x6fb8e8, 0.75)
fill.position.set(-11, 8, -9)
scene.add(fill)

// ---------------- 模型 ----------------
const { ent, update } = createStationModel(curId)
scene.add(ent.root)

// 机位远近：十块台板都是 9 × 6.6，平面尺寸完全一样，所以基距可以固定，
// 只有"站有多高"需要退让。原来用 13 + 1.35×高 一刀切，结果充电棚（2.8 米）
// 被推到 16.8，台板只占画面 45%，上下留一大片空；改成按高度分段退让。
const topY = ent.body.topY
const homeDist = 12.6 + Math.max(0, topY - 2.6) * 2.0
const HOME = {
  pos: new THREE.Vector3(0.5 * homeDist, 0.46 * homeDist, 0.72 * homeDist),
  target: new THREE.Vector3(0, Math.min(topY * 0.45, 2.4), 0),
}

const controls = new OrbitControls(camera, renderer.domElement)
controls.enableDamping = true
controls.dampingFactor = 0.075
controls.minDistance = 3.2
controls.maxDistance = 48
controls.maxPolarAngle = 1.34
controls.minPolarAngle = 0.12
controls.target.copy(HOME.target)
camera.position.copy(HOME.pos)
controls.update()

if (dbg.has('_at')) {
  const at = dbg.get('_at').split(',').map(Number)
  const to = (dbg.get('_to') || '0,1,0').split(',').map(Number)
  camera.position.set(at[0], at[1], at[2])
  controls.target.set(to[0], to[1], to[2])
  controls.minDistance = 0.4
  controls.maxDistance = 120
  controls.update()
}
if (dbg.has('_bare')) document.body.classList.add('pk-bare')

// ---------------- HUD ----------------
const el = {
  dot: document.getElementById('m-dot'),
  name: document.getElementById('m-name'),
  code: document.getElementById('m-code'),
  kind: document.getElementById('m-kind'),
  device: document.getElementById('m-device'),
  rated: document.getElementById('m-rated'),
  down: document.getElementById('m-down'),
  power: document.getElementById('m-power'),
  detail: document.getElementById('m-detail'),
  chips: document.getElementById('m-chips'),
  sync: document.getElementById('m-sync'),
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

document.title = `${ent.name} · 户号沙盘`
el.dot.style.setProperty('--mt-accent', ent.color)
el.name.textContent = ent.name
el.code.textContent = `${ent.code} · ${ent.user}`
el.kind.textContent = `${ent.icon} ${ent.kindText}`
// 顶部每格只有 130px 左右，"照明负荷 · 20 台" 会被省略号切掉，压成紧凑写法
el.device.textContent = `${ent.device} ${ent.count}台`
el.rated.textContent = `${mw(ent.rated)} MW`
el.down.textContent = `${mw(ent.down, 2)} MW`

// 底部只留一格图例：说明台板发光边/强调色代表哪种资源（四色图例在这里是噪音）
const legend = document.getElementById('m-legend')
if (legend) {
  legend.innerHTML = `<span><i style="--c:${ent.color}"></i>资源类型 · ${ent.kindText}</span>`
}

// 户号清单：点一下直接换站（整页重载，模型全部重建）。
// 颜色挂在 KIND 上，FLEET 里没有 color 字段 —— 直接取 KIND[m.kind].color 即可
el.chips.innerHTML = FLEET.map(m => {
  const color = KIND[m.kind].color
  return `<button class="ff-chip${m.id === curId ? ' is-cur' : ''}" data-id="${m.id}" style="--c:${color}">
    <i style="background:${color};box-shadow:0 0 7px ${color}"></i><b>${m.name}</b><em>${mw(m.rated, 2)}</em>
  </button>`
}).join('')
el.chips.querySelectorAll('.ff-chip').forEach(btn => {
  btn.onclick = () => {
    if (btn.dataset.id !== curId) location.href = `./meter.html?id=${btn.dataset.id}`
  }
})

// 矮视口下 10 个户号装不满，清单自己滚：还有余量时底边渐隐
function syncChipFade() {
  const c = el.chips
  c.classList.toggle('is-more', c.scrollHeight - c.clientHeight - c.scrollTop > 4)
  c.classList.toggle('is-scrolled', c.scrollTop > 4)
}

// 当前户号可能在折起来的下半截里：把它滚进可视区，别让人找不到自己在哪
function revealCurrentChip() {
  const cur = el.chips.querySelector('.ff-chip.is-cur')
  if (!cur) return
  const top = cur.offsetTop - el.chips.offsetTop
  const bottom = top + cur.offsetHeight
  if (top < el.chips.scrollTop) el.chips.scrollTop = Math.max(0, top - 6)
  else if (bottom > el.chips.scrollTop + el.chips.clientHeight) {
    el.chips.scrollTop = bottom - el.chips.clientHeight + 6
  }
}
el.chips.addEventListener('scroll', syncChipFade, { passive: true })
window.addEventListener('resize', syncChipFade)

function renderDetail() {
  const s = ent.snapshot()
  const rows = []
  // 户号编码 / 所属用户不在台账里重复：顶栏户号名下面已经写着「编码 · 用户」，
  // 面板腾出的两行留给真正的运行数据（矮屏幕上 10 个户号清单也才装得下）
  rows.push(['资源类型', `${ent.icon} ${ent.kindText}`])
  rows.push(['设备类型', `${ent.device} · ${ent.count} 台`])
  rows.push(['额定功率', `${mw(ent.rated)} MW`])
  rows.push(['最大可下调', `${mw(ent.down, 2)} MW`])
  // 可调深度：单看 "0.06 MW" 不知道这算多还是算少，占比一眼就有判断
  rows.push(['可调占比', `${Math.round((ent.down / ent.rated) * 100)} %`])

  if (ent.kind === 'STORAGE') {
    rows.push(['荷电状态', `SOC ${Number(s.soc).toFixed(0)} %`])
    rows.push([ent.sim.dir > 0 ? '充电功率' : '放电功率', `${mw(Math.abs(s.power))} MW`])
    rows.push(['可上调', `${mw(ent.rated - Math.abs(s.power), 2)} MW`])
  } else if (ent.kind === 'CHARGE') {
    rows.push(['运行功率', `${mw(s.power)} MW`])
    rows.push(['在场车辆', `${ent.body.sim.cars} / ${ent.body.sim.stalls} 车位`])
    rows.push(['桩均功率', `${mw(Math.abs(s.power) / Math.max(1, ent.count), 3)} MW`])
  } else if (ent.kind === 'PV' || ent.kind === 'PVROOF') {
    rows.push(['当前出力', `${mw(s.power)} MW`])
    rows.push(['辐照系数', `${(s.irr * 100).toFixed(0)} %`])
    rows.push(['消纳方式', '就地消纳 · 余电上网'])
  } else {
    rows.push(['照明功率', `${mw(s.power)} MW`])
    rows.push(['亮灯率', `${(s.lit * 100).toFixed(0)} %`])
    rows.push(['灯具数量', `${ent.count} 盏`])
  }
  rows.push(['状态', '✔ 正常'])

  el.detail.innerHTML = `
    <div class="pk-detail-head" style="--pk-accent:${ent.color}">
      <span class="pk-detail-icon">${ent.icon}</span>
      <div><strong>${ent.name}</strong><small>${ent.code}</small></div>
    </div>
    <div class="pk-detail-rows">
      ${rows.map(([k, v]) => `<div><span>${k}</span><b>${v}</b></div>`).join('')}
    </div>`
  el.power.textContent = `${mw(s.power)} MW`
  el.power.dataset.dir = s.power >= 0 ? 'in' : 'out'
}

// ---------------- 上/下一户号 ----------------
const idx = Math.max(0, FLEET.findIndex(s => s.id === curId))
const prev = FLEET[(idx - 1 + FLEET.length) % FLEET.length]
const next = FLEET[(idx + 1) % FLEET.length]
document.getElementById('btn-prev').onclick = () => { location.href = `./meter.html?id=${prev.id}` }
document.getElementById('btn-next').onclick = () => { location.href = `./meter.html?id=${next.id}` }
document.getElementById('btn-home').onclick = () => {
  camera.position.copy(HOME.pos)
  controls.target.copy(HOME.target)
  controls.update()
}

const back = document.getElementById('btn-back')
if (embedded && back) {
  back.textContent = '返回入口'
  back.href = './index.html'
  back.addEventListener('click', e => {
    e.preventDefault()
    window.parent.postMessage({ type: 'vpp:exit-scene' }, window.location.origin)
  })
}

function leaveMeter() {
  if (embedded) {
    window.parent.postMessage({ type: 'vpp:exit-scene' }, window.location.origin)
    return
  }
  location.href = './fleet.html'
}

window.addEventListener('keydown', e => {
  if (e.key === 'ArrowLeft') location.href = `./meter.html?id=${prev.id}`
  if (e.key === 'ArrowRight') location.href = `./meter.html?id=${next.id}`
  if (e.key === 'Escape') leaveMeter()
})

// ---------------- 主循环 ----------------
const clock = new THREE.Clock()
const postFX = createPostFX(renderer, scene, camera)
let hudTick = 0

function animate() {
  requestAnimationFrame(animate)
  const dt = Math.min(clock.getDelta(), 0.05)
  controls.update()
  update(dt)

  hudTick += dt
  // 实时值每 0.4 秒刷一次：每帧写 DOM 会把主线程拖住
  if (hudTick > 0.4) {
    hudTick = 0
    el.sync.textContent = clockText()
    renderDetail()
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
revealCurrentChip()
syncChipFade()
el.sync.textContent = clockText()
animate()

// 台板尺寸在 HUD 里没直接用，但保留引用避免打包器把 import 判成未使用
void PAD
