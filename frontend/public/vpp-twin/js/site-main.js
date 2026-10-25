import * as THREE from 'three'
import { createSiteModels } from './site-models.js'
import { SiteSimulation } from './site-simulation.js'
import { createSiteInteraction } from './site-interaction.js'

const viewport = document.getElementById('site-viewport')

// 嵌在沙盘外壳里时，顶栏右上角要留给外层「户号切换」；独立打开时不白留那 320px
if (window.parent && window.parent !== window) document.body.classList.add('is-embedded')

const scene = new THREE.Scene(); scene.background = new THREE.Color(0xe5ecea); scene.fog = new THREE.Fog(0xe5ecea, 34, 88)
const camera = new THREE.PerspectiveCamera(45, viewport.clientWidth / viewport.clientHeight, .1, 140); camera.position.set(17, 16, 21)
const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' }); renderer.setPixelRatio(Math.min(devicePixelRatio, 1.65)); renderer.setSize(viewport.clientWidth, viewport.clientHeight); renderer.shadowMap.enabled = true; renderer.shadowMap.type = THREE.PCFSoftShadowMap; renderer.outputColorSpace = THREE.SRGBColorSpace; viewport.appendChild(renderer.domElement)

// 打光总强度原来到 4.1（hemi 2.0 + sun 2.1），再叠 greenLight 就整体过曝：
// 模型本身是 0xb4c9c2 / 0x9fb6af 这类中间调，被推到接近纯白后，屋面、墙板、
// 地面全糊成一片浅灰，反而看不出体块。压到 2.7 左右，亮部还在但层次回来了。
scene.add(new THREE.HemisphereLight(0xf8fffc, 0x718489, 1.15))
const sun = new THREE.DirectionalLight(0xffffff, 1.55); sun.position.set(-12, 22, 10); sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); sun.shadow.camera.left = -25; sun.shadow.camera.right = 25; sun.shadow.camera.top = 22; sun.shadow.camera.bottom = -22; scene.add(sun)
const greenLight = new THREE.DirectionalLight(0x78d8ad, .45); greenLight.position.set(14, 10, -12); scene.add(greenLight)

// 注意：不要再给这个场景塞 scene.environment。
// 试过 PMREM 纯色环境，IBL 的漫反射叠在本来就偏亮的基础色上，整场直接过曝发白、
// 阴影全糊。金属件发闷的问题在 material() 里夹住 metalness 就够了。

const base = new THREE.Group(); scene.add(base)
base.add(new THREE.Mesh(new THREE.BoxGeometry(23, .5, 15), new THREE.MeshStandardMaterial({ color: 0xd7e1df, roughness: .85 })))
base.children[0].position.y = -.28
const grid = new THREE.GridHelper(22, 22, 0x9fc0b5, 0xc8d7d2); grid.position.y = .01; scene.add(grid)
const site = createSiteModels(); base.add(site.root)
const simulation = new SiteSimulation()
const interaction = createSiteInteraction({ renderer, camera, scene, root: site.root, onSelect: selectEntity, onManualControl: () => setRoam(false), onFocus: entity => { setRoam(false); interaction.focus(entity) } })

const overlay = {
  title: document.getElementById('site-title'), subtitle: document.getElementById('site-subtitle'), status: document.getElementById('site-status'), metrics: document.getElementById('site-metrics'), detail: document.getElementById('site-detail'), focus: document.getElementById('site-focus'), alarm: document.getElementById('site-alarm'), pause: document.getElementById('site-pause'), roam: document.getElementById('site-roam'), scene: document.getElementById('site-scene'),
}
let selected = null; let roaming = true; let roamTime = 0

function selectEntity(entity) {
  selected = entity || null
  if (!selected) { overlay.detail.innerHTML = '<div class="site-empty">点击温室、能源设施或运维车辆<br>查看数据并聚焦镜头</div>'; return }
  overlay.detail.innerHTML = `<div class="site-detail-head"><span>${iconFor(selected.type)}</span><div><strong>${selected.name}</strong><small>${selected.category}</small></div></div><div class="site-detail-metrics">${selected.metrics.map(item => `<div><span>${item.split(' ')[0]}</span><b>${item.substring(item.indexOf(' ') + 1)}</b></div>`).join('')}</div><button class="site-focus-button" id="detail-focus">镜头聚焦</button>`
  document.getElementById('detail-focus').onclick = () => { setRoam(false); interaction.focus(selected) }
}
function iconFor(type) { return ({ greenhouse: '🌿', storage: '📦', water: '💧', pv: '☀️', energy: '🔋', robot: '🦾', vehicle: '🚙' })[type] || '●' }
function setRoam(value) { roaming = value; overlay.roam.textContent = roaming ? '自动巡游中' : '手动接管'; overlay.roam.classList.toggle('active', roaming) }
function updatePanels() {
  const snap = simulation.snapshot(); const { environment: e, power: p, transplant: t } = snap
  overlay.status.textContent = snap.running ? (snap.alarm ? '故障告警' : '基地运行中') : '全局已暂停'; overlay.status.className = `site-status ${snap.running ? 'running' : 'paused'} ${snap.alarm ? 'alarm' : ''}`
  overlay.pause.textContent = snap.running ? '暂停仿真' : '继续运行'
  overlay.metrics.innerHTML = `<div><small>光伏发电</small><b>${p.generation.toFixed(1)} kW</b></div><div><small>园区负荷</small><b>${p.load.toFixed(1)} kW</b></div><div><small>储能 SOC</small><b>${p.battery.toFixed(0)}%</b></div><div><small>温室温度</small><b>${e.temperature.toFixed(1)} ℃</b></div><div><small>空气湿度</small><b>${e.humidity.toFixed(0)}%</b></div><div><small>CO₂</small><b>${e.co2} ppm</b></div>`
  overlay.scene.textContent = `移栽机械臂：${t.stageName} · 电池：${p.batteryMode} · 调度：${p.grid >= 0 ? '日内余电上网' : '削峰填谷供电'}`
  overlay.alarm.classList.toggle('visible', snap.alarm); if (snap.alarm) overlay.alarm.textContent = `⚠ ${snap.fault?.type || '设备异常'} · 声光警报联动`
}

overlay.pause.onclick = () => simulation.toggle(); overlay.roam.onclick = () => setRoam(!roaming); overlay.focus.onclick = () => { setRoam(false); interaction.focus({ root: site.focus[0] }) }; overlay.alarm.onclick = () => simulation.clearFault(); document.getElementById('site-fault').onclick = () => { setRoam(false); simulation.triggerFault('大棚环境阈值超限'); interaction.focus({ root: site.focus[0] }) }
simulation.subscribe(updatePanels); updatePanels(); selectEntity(null)

// ---------------- 调试：定点看设备 ----------------
// ?_at=x,y,z&_to=x,y,z 直接把相机摆到指定位置，?_ra=0 关掉自动巡游。
// 只用来逐个检查建模细节，正常访问不带参数就完全无影响。
const dbg = new URLSearchParams(location.search)
const dbgAt = dbg.has('_at')
if (dbgAt) {
  const at = dbg.get('_at').split(',').map(Number)
  const to = (dbg.get('_to') || '0,0.5,0').split(',').map(Number)
  camera.position.set(at[0], at[1], at[2])
  interaction.controls.target.set(to[0], to[1], to[2])
  // 默认 minDistance=8 / maxPolarAngle=1.42，贴不到设备跟前，特写时放开
  interaction.controls.minDistance = 0.4
  interaction.controls.maxDistance = 200
  interaction.controls.maxPolarAngle = Math.PI * 0.52
  interaction.controls.update()
  setRoam(false)
}
if (dbg.get('_ra') === '0') setRoam(false)

const clock = new THREE.Clock(); let last = 0
function animate(now = 0) {
  requestAnimationFrame(animate); const dt = Math.min(clock.getDelta(), .05); simulation.update(dt); site.update(simulation, dt)
  if (roaming && simulation.running) { roamTime += dt * .12; camera.position.x = Math.cos(roamTime) * 24; camera.position.z = Math.sin(roamTime) * 24; camera.position.y = 14.5 + Math.sin(roamTime * .7) * 2; interaction.controls.target.lerp(new THREE.Vector3(0, .5, 0), .035) }
  interaction.update(dt); renderer.render(scene, camera); last = now
}
function resize() { const w = Math.max(1, viewport.clientWidth), h = Math.max(1, viewport.clientHeight); camera.aspect = w / h; camera.updateProjectionMatrix(); renderer.setSize(w, h) }
window.addEventListener('resize', resize); new ResizeObserver(resize).observe(viewport); resize(); animate()
