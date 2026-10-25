// ============================================================
// 组件模型库：程序化建模（与后端 SimEngine.CATALOG 对应）
// ============================================================
import * as THREE from 'three'
import { pbr, glow, rimShell, contactShadow, glowPad } from './materials.js'

// surface 指定 PBR 表面预设：金属件有清晰高光，塑料件偏漫反射
function mat(color, opts = {}) {
  const { surface = 'plastic', ...rest } = opts
  if ('emissive' in rest) return glow(color, rest.emissive, rest.emissiveIntensity ?? 1, rest)
  return pbr(color, surface, rest)
}
function box(w, h, d, color, x = 0, y = 0, z = 0, opts = {}) {
  const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat(color, opts))
  m.position.set(x, y, z)
  m.castShadow = true
  return m
}
function cyl(rt, rb, h, color, x = 0, y = 0, z = 0, opts = {}) {
  const m = new THREE.Mesh(new THREE.CylinderGeometry(rt, rb, h, 24), mat(color, opts))
  m.position.set(x, y, z)
  m.castShadow = true
  return m
}

const METAL = { surface: 'brushed' }
const DARK = { surface: 'darkMetal' }
const PCB = { surface: 'pcb' }

// 给主体网格套一层背面菲涅尔壳，勾出边缘高光
function addRim(g, mesh, color = 0x7fd8ff, strength = 0.5) {
  if (!mesh || !mesh.geometry) return mesh
  const shell = rimShell(mesh.geometry, color, 2.6, strength)
  mesh.add(shell)
  return mesh
}

function rod(from, to, radius, color, opts = {}) {
  const start = new THREE.Vector3(...from), end = new THREE.Vector3(...to)
  const delta = end.clone().sub(start)
  const mesh = cyl(radius, radius, delta.length(), color, 0, 0, 0, opts)
  mesh.position.copy(start.add(end).multiplyScalar(0.5))
  mesh.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), delta.normalize())
  return mesh
}

function cable(points, radius = 0.016, color = 0x202b3c) {
  const curve = new THREE.CatmullRomCurve3(points.map(p => new THREE.Vector3(...p)))
  const mesh = new THREE.Mesh(new THREE.TubeGeometry(curve, 20, radius, 6, false), mat(color))
  mesh.castShadow = true
  return mesh
}

function screw(x, y, z, radius = 0.035) {
  const g = new THREE.Group()
  g.add(cyl(radius, radius, 0.018, 0xcbd5e1, x, y, z, METAL))
  g.add(box(radius * 1.4, 0.006, 0.01, 0x334155, x, y + 0.012, z))
  return g
}

// 小型丝印/屏幕纹理均由 Canvas 绘制，离线也可显示完整的设备细节。
function faceLabel(lines, width, height, bg = '#e2e8f0', fg = '#334155') {
  const canvas = document.createElement('canvas')
  canvas.width = 512; canvas.height = 256
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = bg; ctx.fillRect(0, 0, 512, 256)
  ctx.fillStyle = fg; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'
  lines.forEach((line, i) => {
    ctx.font = `${i === 0 ? 'bold ' : ''}${lines.length > 2 ? 40 : 52}px Arial, Microsoft YaHei, sans-serif`
    ctx.fillText(line, 256, (i + 0.5) * 256 / lines.length, 468)
  })
  const texture = new THREE.CanvasTexture(canvas)
  texture.colorSpace = THREE.SRGBColorSpace
  return new THREE.Mesh(new THREE.PlaneGeometry(width, height), new THREE.MeshBasicMaterial({ map: texture }))
}

function topLabel(g, lines, width, height, x, y, z, bg, fg) {
  const label = faceLabel(lines, width, height, bg, fg)
  label.rotation.x = -Math.PI / 2
  label.position.set(x, y, z)
  g.add(label)
}

function bladeMesh(length, width, color) {
  const shape = new THREE.Shape()
  shape.moveTo(-width * 0.18, 0.04)
  shape.bezierCurveTo(-width * 0.6, length * 0.34, -width * 0.2, length * 0.84, width * 0.05, length)
  shape.bezierCurveTo(width * 0.32, length * 0.9, width * 0.63, length * 0.4, width * 0.26, 0.08)
  shape.closePath()
  const mesh = new THREE.Mesh(new THREE.ExtrudeGeometry(shape, { depth: 0.022, bevelEnabled: false, curveSegments: 8 }), mat(color))
  mesh.castShadow = true
  return mesh
}

export const PORT_COLORS = { 'power-out': 0xdc2626, 'power-in': 0xea8600, 'data': 0x2563eb }
function portMesh(type, x, y, z) {
  // 半径从 0.12 缩到 0.062：设备整体放大了 1.45 倍后，0.12 的实心球比器件本身还抢眼，
  // 每个器件上挂两颗大红球，画面像串了糖葫芦。缩小后仍是可点中的目标（raycast 用同一球体）。
  const m = new THREE.Mesh(
    new THREE.SphereGeometry(0.062, 14, 14),
    new THREE.MeshBasicMaterial({ color: PORT_COLORS[type], transparent: true, opacity: 0.9 })
  )
  m.position.set(x, y, z)
  m.userData.portType = type
  m.userData.portHint = type === 'power-out' ? '电力输出' : type === 'power-in' ? '电力输入' : '数据接口'
  return m
}

export function makeLabel(text) {
  const c = document.createElement('canvas')
  c.width = 256; c.height = 64
  const ctx = c.getContext('2d')
  ctx.fillStyle = 'rgba(8,31,51,0.96)'
  ctx.strokeStyle = '#3a8ab5'
  ctx.beginPath()
  ctx.roundRect(8, 8, 240, 48, 12)
  ctx.fill(); ctx.stroke()
  ctx.fillStyle = '#e8f6ff'
  ctx.font = 'bold 26px Microsoft YaHei'
  ctx.textAlign = 'center'; ctx.textBaseline = 'middle'
  ctx.fillText(String(text), 128, 33, 224)
  const tex = new THREE.CanvasTexture(c)
  tex.colorSpace = THREE.SRGBColorSpace
  const sp = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, depthTest: false }))
  sp.scale.set(1.6, 0.4, 1)
  return sp
}

// ---------- 建模 ----------
function buildESP32(color = 0x1a5fb4) {
  const g = new THREE.Group()
  g.add(box(1.0, 0.055, 1.4, color, 0, 0.13, 0, { roughness: 0.44 }))
  for (const x of [-0.43, 0.43]) for (const z of [-0.6, 0.6]) {
    g.add(cyl(0.045, 0.055, 0.1, 0x94a3b8, x, 0.05, z, METAL))
    g.add(screw(x, 0.169, z, 0.025))
  }
  g.add(box(0.54, 0.09, 0.61, 0xa8b5c5, 0, 0.205, -0.28, METAL))
  topLabel(g, ['ESP32', 'WROOM-32'], 0.43, 0.36, 0, 0.255, -0.24, '#b8c5d2', '#334155')
  // PCB 天线、铜走线、排针底座与镀金针脚。
  for (let i = 0; i < 5; i++) {
    g.add(box(0.24, 0.008, 0.012, 0xc7a45a, 0, 0.165, -0.53 - i * 0.029, METAL))
    if (i < 4) g.add(box(0.012, 0.008, 0.04, 0xc7a45a, i % 2 ? 0.115 : -0.115, 0.165, -0.545 - i * 0.029, METAL))
  }
  for (const x of [-0.42, 0.42]) {
    g.add(box(0.09, 0.075, 0.98, 0x172133, x, 0.2, 0.04))
    for (let i = 0; i < 10; i++) {
      const z = -0.4 + i * 0.1
      g.add(box(0.028, 0.16, 0.028, 0xd9b967, x, 0.25, z, METAL))
      g.add(box(0.12, 0.004, 0.012, 0x80bfa6, x > 0 ? 0.29 : -0.29, 0.161, z))
    }
  }
  g.add(box(0.3, 0.14, 0.2, 0xcbd5e1, 0, 0.22, 0.63, METAL))
  g.add(box(0.23, 0.072, 0.015, 0x0f172a, 0, 0.22, 0.737))
  g.add(box(0.17, 0.045, 0.21, 0x172133, 0, 0.187, 0.23))
  for (const x of [-0.26, 0.26]) {
    g.add(box(0.11, 0.055, 0.12, 0xcbd5e1, x, 0.19, 0.49, METAL))
    g.add(cyl(0.028, 0.028, 0.023, 0x1f2937, x, 0.23, 0.49))
    g.add(box(0.065, 0.04, 0.12, 0xbba16d, x, 0.18, 0.23))
  }
  const lamp = box(0.035, 0.025, 0.06, 0x34d399, 0.2, 0.184, 0.05, { emissive: 0x10b981, emissiveIntensity: 0.8 })
  g.add(lamp)
  return { group: g, anim: (dt, on) => { lamp.material.emissiveIntensity = on ? 1.2 : 0 } }
}

function buildPV() {
  const g = new THREE.Group()
  const panel = new THREE.Group()
  panel.add(box(1.8, 0.07, 1.2, 0x64748b, 0, 0, 0, METAL))
  panel.add(box(1.72, 0.02, 1.12, 0xe2e8f0, 0, 0.045, 0, { surface: 'glass' }))
  // 电池片：低粗糙度 + 强环境反射，斜视时整块板会泛蓝紫光
  const cell = mat(0x0b2861, { surface: 'solarCell' })
  for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) {
    const x = -0.642 + c * 0.428, z = -0.365 + r * 0.365
    const m = new THREE.Mesh(new THREE.BoxGeometry(0.411, 0.018, 0.35), cell)
    m.position.set(x, 0.064, z)
    panel.add(m)
    for (const offset of [-0.11, 0.11]) panel.add(box(0.008, 0.003, 0.335, 0x8eb8d8, x + offset, 0.075, z, METAL))
    for (let n = 0; n < 4; n++) panel.add(box(0.4, 0.002, 0.003, 0x45698f, x, 0.075, z - 0.12 + n * 0.08))
  }
  for (const x of [-0.88, 0.88]) panel.add(box(0.025, 0.05, 1.2, 0xcbd5e1, x, 0.055, 0, METAL))
  for (const z of [-0.59, 0.59]) panel.add(box(1.8, 0.05, 0.025, 0xcbd5e1, 0, 0.055, z, METAL))
  // 背板：深色阳极氧化铝，与正面电池片形成层次
  panel.add(box(1.76, 0.012, 1.16, 0x1e293b, 0, -0.042, 0, DARK))
  // 倾斜方向的符号原来是反的：-PI/6 让面板法线指向 -Z（后上方），而支腿是
  // "后高前矮"（-Z 侧 0.805、+Z 侧 0.365），于是面板一头扎进后支腿里、
  // 电池片面朝后完全背对镜头，远看只剩三个白色 A 形脚手架。
  // 改成 +PI/6 后：法线朝 +Z 上方正对相机，且 -Z 边缘抬高 0.6+0.3=0.9 正好落在
  // 后支腿顶端 0.805 附近、+Z 边缘 0.3 落在前支腿 0.365 附近，支架与面板自然咬合。
  panel.rotation.x = Math.PI / 6
  panel.position.y = 0.6
  g.add(panel)
  for (const x of [-0.6, 0.6]) {
    g.add(box(0.09, 0.06, 1.04, 0x94a3b8, x, 0.03, 0, METAL))
    g.add(rod([x, 0.07, 0.42], [x, 0.365, 0.42], 0.032, 0x94a3b8, METAL))
    g.add(rod([x, 0.07, -0.42], [x, 0.805, -0.42], 0.032, 0x94a3b8, METAL))
    g.add(rod([x, 0.08, 0.4], [x, 0.805, -0.42], 0.022, 0xcbd5e1, METAL))
    for (const z of [-0.46, 0.46]) g.add(screw(x, 0.071, z))
  }
  g.add(box(1.3, 0.05, 0.05, 0x94a3b8, 0, 0.19, -0.35, METAL))
  g.add(box(0.32, 0.09, 0.18, 0x253247, 0.55, 0.27, 0.1, DARK))
  // 接线盒旁的状态指示灯，夜间可视
  const boxLed = new THREE.Mesh(new THREE.SphereGeometry(0.022, 10, 10), glow(0x0b3a2a, 0x34d399, 1.1))
  boxLed.position.set(0.55, 0.325, 0.1)
  g.add(boxLed)
  g.add(cable([[0.63, 0.28, 0.13], [0.87, 0.12, 0.19], [1, 0.2, 0]], 0.019, 0xb91c1c))
  addRim(panel.children[1], 0x9ad8ff, 0.42)
  return { group: g }
}

function buildWind() {
  const g = new THREE.Group()
  const base = cyl(0.26, 0.31, 0.08, 0x64748b, 0, 0.04, 0, METAL)
  addRim(base, 0x8fd8ff, 0.45)
  g.add(base)
  g.add(cyl(0.08, 0.12, 0.16, 0xcbd5e1, 0, 0.14, 0, METAL))
  const tower = cyl(0.047, 0.07, 1.42, 0xe2e8f0, 0, 0.87, 0, METAL)
  addRim(tower, 0xbfe9ff, 0.5)
  g.add(tower)
  for (let i = 0; i < 4; i++) g.add(screw(Math.cos(i * Math.PI / 2) * 0.21, 0.09, Math.sin(i * Math.PI / 2) * 0.21))
  const nacelle = cyl(0.115, 0.08, 0.46, 0xf1f5f9, 0, 1.62, -0.03, { surface: 'paintedMetal' })
  nacelle.rotation.x = Math.PI / 2; g.add(nacelle)
  addRim(nacelle, 0xa8e4ff, 0.55)
  g.add(box(0.022, 0.24, 0.22, 0x0f766e, 0, 1.7, -0.31))
  const rotor = new THREE.Group()
  for (let i = 0; i < 3; i++) {
    const blade = bladeMesh(0.74, 0.15, 0xf8fafc)
    const holder = new THREE.Group()
    holder.add(blade)
    holder.rotation.z = (i * Math.PI * 2) / 3
    rotor.add(holder)
  }
  const hub = cyl(0, 0.105, 0.2, 0xdce5ef, 0, 0, 0.08, METAL)
  hub.rotation.x = Math.PI / 2; rotor.add(hub)
  rotor.position.set(0, 1.62, 0.22)
  g.add(rotor)
  g.add(box(0.13, 0.16, 0.13, 0x0f766e, 0.1, 0.15, 0.12))
  g.add(cable([[0.1, 0.15, 0.12], [0.22, 0.08, 0.22], [0.3, 0.15, 0.3]], 0.018, 0xb91c1c))
  const anim = (dt, on, level) => { if (on) rotor.rotation.z += dt * (2 + level * 6) }
  return { group: g, anim }
}

function buildBattery() {
  const g = new THREE.Group()
  const tray = box(0.94, 0.18, 0.67, 0x26364b, 0, 0.12, 0, { surface: 'paintedMetal' })
  addRim(tray, 0x86dcff, 0.5)
  g.add(tray)
  for (const x of [-0.43, 0.43]) g.add(box(0.06, 0.36, 0.67, 0x334155, x, 0.3, 0, DARK))
  for (const z of [-0.17, 0.17]) {
    // 电芯外皮：金属绿热缩膜，高光沿柱面拉出
    const cell = cyl(0.143, 0.143, 0.77, 0x36a66a, 0, 0.36, z, { surface: 'metal', roughness: 0.34 })
    cell.rotation.z = Math.PI / 2; g.add(cell)
    addRim(cell, 0x7dffc4, 0.35)
    for (const x of [-0.393, 0.393]) {
      const cap = cyl(0.115, 0.115, 0.022, 0xcbd5e1, x, 0.36, z, METAL)
      cap.rotation.z = Math.PI / 2; g.add(cap)
    }
    topLabel(g, ['18650  3.7V'], 0.52, 0.08, 0, 0.505, z, '#36a66a', '#e3f8e9')
  }
  g.add(box(0.44, 0.025, 0.22, 0x15704f, 0, 0.233, 0.38, PCB))
  g.add(box(0.14, 0.048, 0.13, 0x182132, 0.08, 0.268, 0.38))
  g.add(cyl(0.06, 0.06, 0.065, 0x9ca3af, -0.12, 0.277, 0.38, METAL))
  g.add(cable([[0.41, 0.36, -0.17], [0.5, 0.45, 0.12], [0.55, 0.3, 0]], 0.022, 0xc92a38))
  g.add(cable([[-0.4, 0.36, 0.17], [-0.48, 0.45, 0.12], [-0.55, 0.3, 0]], 0.022, 0x1e293b))
  topLabel(g, ['2S / 7.4V'], 0.42, 0.13, 0, 0.217, -0.28, '#26364b', '#dbeafe')
  return { group: g }
}

function buildLED() {
  const g = new THREE.Group()
  const stripMat = glow(0xffe9a6, 0xffca5e, 0, { roughness: 0.28 })
  g.add(box(2, 0.045, 0.21, 0xe2e8f0, 0, 0.09, 0, METAL))
  for (const z of [-0.075, 0.075]) g.add(box(1.94, 0.004, 0.01, 0xc0a05b, 0, 0.116, z, METAL))
  for (let i = 0; i < 8; i++) {
    const x = -0.86 + i * 0.245
    g.add(box(0.13, 0.022, 0.13, 0xffffff, x, 0.128, 0))
    const diode = new THREE.Mesh(new THREE.BoxGeometry(0.072, 0.009, 0.075), stripMat)
    diode.position.set(x, 0.145, 0); g.add(diode)
    if (i < 7) g.add(box(0.032, 0.014, 0.055, 0x3a4250, x + 0.122, 0.127, 0))
  }
  g.add(cable([[-1.1, 0.1, 0], [-1.04, 0.16, 0.015], [-0.97, 0.12, 0.065]], 0.012, 0xb91c1c))
  const anim = (dt, on, level) => { stripMat.emissiveIntensity = on ? 0.2 + level * 1.6 : 0 }
  return { group: g, anim }
}

// 轴流风扇：底座 + 立颈 + 电机 + 笼式网罩 + 5 叶 + 轮毂。
// 旧版有三处"错位"：
//  1) 前后各一个同半径(0.345)的圆环，各自躺在 z=-0.06 / 0.07，
//     投影后是两个错开的同心圈 —— 读起来像重影，不像网罩。
//  2) 8 根辐条从圆心发散到外圈，全部交汇在中心，和轮毂抢同一个点，
//     近看像自行车辐条打了个结。
//  3) 叶片组放在 z=0 平面，而电机圆柱占了 z -0.18~0.02，
//     叶片根部直接插进电机里。
// 现在按真实轴流风扇的层次从后往前排：电机(后) → 后环 → 叶片 → 前环 → 前网 → 轮毂，
// 前后环之间用 6 根轴向杆连成笼体，辐条只做"内圈→外环"的短杆，中心让给轮毂。
function buildFan() {
  const g = new THREE.Group()
  const CY = 0.55      // 风扇轴心高度
  const FR = 0.315     // 笼体外半径
  const Z_REAR = -0.06 // 后环所在 z
  const Z_FRONT = 0.16 // 前环所在 z

  // ---- 底座：压重脚盘 + 锥台 ----
  // 上一版只有一个 0.32→0.37 的矮锥台，正面看像一只浅碗，而风扇头挂在 0.55 高、
  // 唯一的立颈藏在 z=-0.10 被网罩完全挡住 —— 所以"头"看起来是浮在碗上的。
  // 现在底座 = 一圈压重脚盘 + 锥台，再用两根侧腿从底座边沿斜上托住笼体两侧，
  // 正面就能看见"腿把风扇架住"，重心也站得住了。
  g.add(cyl(0.335, 0.335, 0.022, 0x2b3a48, 0, 0.011, 0, METAL))
  g.add(cyl(0.19, 0.305, 0.075, 0x334155, 0, 0.06, 0, METAL))
  g.add(cyl(0.20, 0.20, 0.012, 0x475569, 0, 0.102, 0, METAL))
  // 中央短柱（藏在笼体后面，只负责结构合理，不抢视线）
  g.add(cyl(0.05, 0.05, 0.18, 0x5b6b7d, 0, 0.19, -0.10, METAL))
  // 两根侧腿：底座边沿 → 后环左右两端，正面可见
  for (const sx of [-1, 1]) {
    g.add(rod([sx * 0.275, 0.095, -0.03], [sx * (FR - 0.012), CY - 0.005, Z_REAR], 0.021, 0x64748b, METAL))
  }
  // ---- 电机：圆柱沿 z，尾端再扣一个收口帽 ----
  const motor = cyl(0.115, 0.115, 0.21, 0x475569, 0, CY, -0.155, METAL)
  motor.rotation.x = Math.PI / 2
  g.add(motor)
  const cap = cyl(0.055, 0.115, 0.05, 0x334155, 0, CY, -0.285, METAL)
  cap.rotation.x = Math.PI / 2
  g.add(cap)

  // ---- 笼体：前环 + 后环 + 6 根轴向连接杆 ----
  for (const z of [Z_REAR, Z_FRONT]) {
    const ring = new THREE.Mesh(new THREE.TorusGeometry(FR, 0.017, 8, 44), mat(0x64748b, METAL))
    ring.position.set(0, CY, z)
    ring.castShadow = true
    g.add(ring)
  }
  for (let i = 0; i < 6; i++) {
    const a = (i / 6) * Math.PI * 2 + Math.PI / 6
    const x = Math.cos(a) * FR, y = CY + Math.sin(a) * FR
    g.add(rod([x, y, Z_REAR], [x, y, Z_FRONT], 0.011, 0x5b6b7d, METAL))
  }

  // ---- 叶片：5 片，转轴在轴心，叶尖 0.285 不碰笼壁 ----
  const blades = new THREE.Group()
  for (let i = 0; i < 5; i++) {
    const h = new THREE.Group()
    h.add(bladeMesh(0.285, 0.15, 0x61a9bf))
    h.rotation.z = i * Math.PI * 2 / 5
    blades.add(h)
  }
  blades.position.set(0, CY, 0.03)
  g.add(blades)

  // ---- 前网：只贴在前环前面 ----
  // 两圈同心细环 + 8 根"内圈→外圈"的短辐条；中心留空，轮毂才不会被辐条打成结。
  for (const r of [0.105, 0.205]) {
    const ring = new THREE.Mesh(new THREE.TorusGeometry(r, 0.0065, 6, 40), mat(0x94a3b8, METAL))
    ring.position.set(0, CY, Z_FRONT + 0.012)
    g.add(ring)
  }
  for (let i = 0; i < 8; i++) {
    const a = (i / 8) * Math.PI * 2 + Math.PI / 8
    g.add(rod(
      [Math.cos(a) * 0.10, CY + Math.sin(a) * 0.10, Z_FRONT + 0.012],
      [Math.cos(a) * (FR - 0.02), CY + Math.sin(a) * (FR - 0.02), Z_FRONT + 0.012],
      0.0055, 0x94a3b8, METAL
    ))
  }
  // ---- 轮毂：压在叶片根部，前缘仍在网面之内，不穿出来 ----
  const hub = cyl(0.072, 0.072, 0.055, 0xe2e8f0, 0, CY, 0.065, METAL)
  hub.rotation.x = Math.PI / 2
  g.add(hub)
  const hubCap = cyl(0.028, 0.05, 0.022, 0xb9c6d2, 0, CY, 0.10, METAL)
  hubCap.rotation.x = Math.PI / 2
  g.add(hubCap)

  const anim = (dt, on, level) => { if (on) blades.rotation.z += dt * (2 + level * 14) }
  return { group: g, anim }
}

function buildRelay() {
  const g = new THREE.Group()
  const base = box(0.9, 0.08, 0.7, 0x1565c0, 0, 0.08, 0, { surface: 'paintedMetal' })
  addRim(base, 0x8fd8ff, 0.45)
  g.add(base)
  g.add(box(0.39, 0.28, 0.4, 0x164f8c, -0.04, 0.265, 0.02))
  topLabel(g, ['RELAY', '5V DC'], 0.32, 0.27, -0.04, 0.407, 0.02, '#164f8c', '#dbeafe')
  for (const x of [-0.36, 0.36]) for (const z of [-0.27, 0.27]) g.add(screw(x, 0.13, z, 0.022))
  for (let i = 0; i < 3; i++) {
    const z = -0.18 + i * 0.18
    g.add(box(0.15, 0.17, 0.16, 0x2d9c79, -0.34, 0.22, z))
    g.add(screw(-0.34, 0.312, z, 0.035))
    g.add(box(0.012, 0.065, 0.09, 0x1e3d35, -0.423, 0.2, z))
  }
  g.add(box(0.13, 0.05, 0.16, 0x172133, 0.27, 0.153, 0.05))
  for (let i = 0; i < 3; i++) g.add(box(0.028, 0.2, 0.028, 0xd4b264, 0.28, 0.22, 0.18 + i * 0.06, METAL))
  const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.06, 10, 10), glow(0x330000, 0xff0000, 0))
  lamp.position.set(0.32, 0.16, -0.25); g.add(lamp)
  const anim = (dt, on) => { lamp.material.emissiveIntensity = on ? 1.5 : 0 }
  return { group: g, anim }
}

function buildHeater() {
  const g = new THREE.Group()
  const plateMat = glow(0xbdbdbd, 0xff5722, 0, { metalness: 0.5, roughness: 0.4 })
  const plate = new THREE.Mesh(new THREE.BoxGeometry(0.9, 0.08, 0.9), plateMat)
  plate.position.y = 0.12; plate.castShadow = true; g.add(plate)
  g.add(box(1.0, 0.04, 1.0, 0xd3be9c, 0, 0.04, 0))
  for (let i = 0; i < 9; i++) {
    const fin = new THREE.Mesh(new THREE.BoxGeometry(0.028, 0.2, 0.8), plateMat)
    fin.position.set(-0.36 + i * 0.09, 0.22, 0); fin.castShadow = true; g.add(fin)
  }
  for (const x of [-0.44, 0.44]) for (const z of [-0.43, 0.43]) g.add(screw(x, 0.084, z, 0.023))
  g.add(cable([[0.4, 0.12, -0.18], [0.53, 0.075, -0.15], [0.6, 0.1, 0]], 0.018, 0xb91c1c))
  const anim = (dt, on, level) => { plateMat.emissiveIntensity = on ? level * 1.2 : 0 }
  return { group: g, anim }
}

function buildPump() {
  const g = new THREE.Group()
  g.add(box(0.59, 0.065, 0.53, 0x334155, 0, 0.035, 0, DARK))
  const body = cyl(0.245, 0.265, 0.37, 0xe2e8f0, 0, 0.265, 0, { surface: 'paintedMetal' })
  addRim(body, 0x8fd8ff, 0.5)
  g.add(body)
  g.add(cyl(0.27, 0.245, 0.09, 0x0e7490, 0, 0.495, 0))
  g.add(cyl(0.065, 0.08, 0.24, 0x0e7490, 0, 0.64, 0))
  g.add(cyl(0.038, 0.038, 0.009, 0x082f49, 0, 0.766, 0))
  const inlet = cyl(0.065, 0.075, 0.23, 0x0e7490, 0, 0.23, 0.285)
  inlet.rotation.x = Math.PI / 2; g.add(inlet)
  const opening = cyl(0.039, 0.039, 0.007, 0x082f49, 0, 0.23, 0.404)
  opening.rotation.x = Math.PI / 2; g.add(opening)
  for (let i = 0; i < 4; i++) {
    const a = i * Math.PI / 2 + Math.PI / 4
    g.add(screw(Math.cos(a) * 0.21, 0.552, Math.sin(a) * 0.21, 0.022))
  }
  g.add(box(0.085, 0.13, 0.14, 0x253247, 0.265, 0.19, 0))
  return { group: g }
}

function buildEV() {
  const g = new THREE.Group()
  g.add(box(0.61, 0.075, 0.47, 0x64748b, 0, 0.04, 0, METAL))
  const shellBody = box(0.5, 1.08, 0.35, 0xf1f5f9, 0, 0.615, 0, { surface: 'paintedMetal', roughness: 0.3 })
  addRim(shellBody, 0xa8e4ff, 0.5)
  g.add(shellBody)
  g.add(box(0.4, 0.84, 0.024, 0x162d40, 0, 0.67, 0.189))
  const screen = faceLabel(['EV CHARGING', '5.0 V  /  READY'], 0.32, 0.22, '#0c2739', '#75e3dd')
  screen.position.set(0, 0.91, 0.207); g.add(screen)
  const badge = faceLabel(['⚡', 'CHARGE'], 0.25, 0.24, '#162d40', '#d7e9f2')
  badge.position.set(0, 0.45, 0.207); g.add(badge)
  g.add(box(0.53, 0.07, 0.37, 0x14b8a6, 0, 1.165, 0, { surface: 'paintedMetal' }))
  const lamp = new THREE.Mesh(new THREE.BoxGeometry(0.36, 0.06, 0.02), glow(0x003300, 0x00e676, 0))
  lamp.position.set(0, 0.7, 0.212); g.add(lamp)
  g.add(cable([[0.24, 0.79, 0.08], [0.45, 0.52, 0.04], [0.45, 0.18, 0.14], [0.31, 0.21, 0.22], [0.29, 0.68, 0.2]], 0.024))
  const gun = new THREE.Group()
  gun.add(box(0.085, 0.17, 0.095, 0x1f2937, 0, 0, 0))
  gun.add(box(0.075, 0.064, 0.12, 0x14b8a6, 0, 0.09, -0.03))
  gun.position.set(0.29, 0.76, 0.2); gun.rotation.z = -0.15; g.add(gun)
  const anim = (dt, on) => { lamp.material.emissiveIntensity = on ? 1.4 : 0 }
  return { group: g, anim }
}

function buildOLED() {
  const g = new THREE.Group()
  g.add(box(0.7, 0.06, 0.5, 0x1a5fb4, 0, 0.06, 0, { surface: 'paintedMetal' }))
  g.add(box(0.56, 0.035, 0.34, 0x101b2c, 0, 0.11, 0.02, { surface: 'glass' }))
  topLabel(g, ['VPP ONLINE', '5.0V   2.4W', '||||||||||||'], 0.5, 0.28, 0, 0.132, 0.02, '#071a2c', '#6fd9f3')
  for (const x of [-0.29, 0.29]) for (const z of [-0.19, 0.19]) g.add(screw(x, 0.1, z, 0.023))
  g.add(box(0.36, 0.065, 0.055, 0x172133, 0, 0.12, -0.2))
  for (let i = 0; i < 4; i++) g.add(box(0.028, 0.13, 0.028, 0xd4b264, -0.135 + i * 0.09, 0.17, -0.2, METAL))
  return { group: g }
}

function buildButton() {
  const g = new THREE.Group()
  g.add(box(0.55, 0.05, 0.42, 0x1e3a5f, 0, 0.05, 0))
  for (const x of [-0.2, 0.2]) for (const z of [-0.14, 0.14]) g.add(screw(x, 0.084, z, 0.02))
  g.add(box(0.22, 0.06, 0.22, 0x334155, 0, 0.1, 0))
  const cap = cyl(0.09, 0.1, 0.07, 0xe2e8f0, 0, 0.155, 0)
  g.add(cap)
  g.add(cyl(0.055, 0.055, 0.012, 0x64748b, 0, 0.195, 0))
  topLabel(g, ['KEY'], 0.2, 0.08, 0, 0.085, -0.15, '#1e3a5f', '#93c5fd')
  for (let i = 0; i < 3; i++) g.add(box(0.025, 0.12, 0.025, 0xd4b264, -0.12 + i * 0.12, 0.12, 0.18, METAL))
  const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.035, 10, 10), glow(0x14532d, 0x22c55e, 0))
  lamp.position.set(0.18, 0.12, -0.05); g.add(lamp)
  const anim = (dt, on) => {
    cap.position.y = on ? 0.135 : 0.155
    lamp.material.emissiveIntensity = on ? 1.2 : 0
  }
  return { group: g, anim }
}

function buildBuzzer() {
  const g = new THREE.Group()
  g.add(box(0.55, 0.05, 0.42, 0x1a1a2e, 0, 0.05, 0))
  for (const x of [-0.2, 0.2]) for (const z of [-0.14, 0.14]) g.add(screw(x, 0.084, z, 0.02))
  const shell = cyl(0.16, 0.16, 0.14, 0x111827, 0, 0.15, 0, METAL)
  g.add(shell)
  g.add(cyl(0.13, 0.13, 0.02, 0x374151, 0, 0.23, 0))
  const diaphragm = new THREE.Mesh(new THREE.CylinderGeometry(0.1, 0.1, 0.015, 24),
    glow(0x9ca3af, 0xfbbf24, 0, { metalness: 0.6, roughness: 0.35 }))
  diaphragm.position.set(0, 0.245, 0); g.add(diaphragm)
  for (let i = 0; i < 6; i++) {
    const a = i * Math.PI / 3
    g.add(cyl(0.012, 0.012, 0.008, 0x1f2937, Math.cos(a) * 0.07, 0.255, Math.sin(a) * 0.07))
  }
  topLabel(g, ['BUZZ'], 0.22, 0.08, 0, 0.085, -0.15, '#1a1a2e', '#fcd34d')
  for (let i = 0; i < 3; i++) g.add(box(0.025, 0.12, 0.025, 0xd4b264, -0.12 + i * 0.12, 0.12, 0.18, METAL))
  let t = 0
  const anim = (dt, on) => {
    t += dt
    const pulse = on ? 0.6 + 0.8 * Math.abs(Math.sin(t * 12)) : 0
    diaphragm.material.emissiveIntensity = pulse
    shell.scale.setScalar(on ? 1 + 0.04 * Math.sin(t * 12) : 1)
  }
  return { group: g, anim }
}

function buildRgbLed() {
  const g = new THREE.Group()
  g.add(box(0.7, 0.05, 0.4, 0x0f172a, 0, 0.05, 0))
  for (const x of [-0.28, 0.28]) for (const z of [-0.13, 0.13]) g.add(screw(x, 0.084, z, 0.02))
  topLabel(g, ['RGB'], 0.22, 0.08, 0, 0.085, -0.12, '#0f172a', '#e2e8f0')
  const colors = [
    { x: -0.2, off: 0x3f1a1a, em: 0xef4444 },
    { x: 0,    off: 0x1a3f1a, em: 0x22c55e },
    { x: 0.2,  off: 0x1a1a3f, em: 0x3b82f6 },
  ]
  const lamps = colors.map(({ x, off, em }) => {
    g.add(box(0.12, 0.06, 0.12, 0x1e293b, x, 0.11, 0.02))
    const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.055, 12, 12), glow(off, em, 0))
    lamp.position.set(x, 0.175, 0.02); g.add(lamp)
    return lamp
  })
  for (let i = 0; i < 4; i++) g.add(box(0.025, 0.12, 0.025, 0xd4b264, -0.18 + i * 0.12, 0.12, 0.16, METAL))
  const anim = (dt, on, level = 0.8, liveColor = null) => {
    if (!on || liveColor === 'off') {
      lamps.forEach(l => { l.material.emissiveIntensity = 0 })
      return
    }
    if (liveColor === 'red') {
      lamps[0].material.emissiveIntensity = 1.5
      lamps[1].material.emissiveIntensity = 0.12
      lamps[2].material.emissiveIntensity = 0.08
      return
    }
    if (liveColor === 'yellow') {
      lamps[0].material.emissiveIntensity = 1.2
      lamps[1].material.emissiveIntensity = 1.1
      lamps[2].material.emissiveIntensity = 0.08
      return
    }
    if (liveColor === 'green') {
      lamps[0].material.emissiveIntensity = 0.12
      lamps[1].material.emissiveIntensity = 1.45
      lamps[2].material.emissiveIntensity = 0.08
      return
    }
    // level 低→绿、中→黄(红+绿)、高→红，便于本地仿真演示
    const gI = level < 0.55 ? 1.4 : level < 0.75 ? 0.9 : 0.15
    const rI = level < 0.45 ? 0.15 : level < 0.75 ? 0.9 : 1.5
    const bI = level > 0.35 && level < 0.65 ? 0.35 : 0.1
    lamps[0].material.emissiveIntensity = rI
    lamps[1].material.emissiveIntensity = gI
    lamps[2].material.emissiveIntensity = bI
  }
  return { group: g, anim }
}

// 大棚设备使用统一的工业化外壳，通过 kind 变化面板、探头和指示灯，
// 让大量传感器在沙盘里保持清晰的视觉层级。
function buildGreenhouseDevice(kind = 'sensor') {
  const palette = {
    tempHumidity: [0x1e3a5f, 0x38bdf8, ['T/H', '24.6C  68%']],
    lightSensor: [0x5b3b1f, 0xfbbf24, ['LUX', '680 lx']],
    soilSensor: [0x3f2b1f, 0xa78bfa, ['SOIL', '42%']],
    co2Sensor: [0x164e63, 0x22d3ee, ['CO2', '720 ppm']],
    valve: [0x164e63, 0x22d3ee, ['VALVE', 'ZONE']],
    shade: [0x334155, 0x93c5fd, ['SHADE', 'AUTO']],
    mist: [0x164e63, 0x67e8f9, ['MIST', 'AUTO']],
    camera: [0x1f2937, 0xf59e0b, ['CAM', 'ONLINE']],
    waterTank: [0x0f3b4b, 0x22d3ee, ['TANK', '78%']],
    inverter: [0x172554, 0x60a5fa, ['INV', 'GRID']],
    meter: [0x1f2937, 0x34d399, ['METER', 'LIVE']],
    distribution: [0x312e81, 0xa78bfa, ['DB', 'VPP']],
  }
  const [bodyColor, glowColor, label] = palette[kind] || palette.tempHumidity
  const g = new THREE.Group()
  const shell = box(0.82, 0.56, 0.62, bodyColor, 0, 0.36, 0, { surface: 'paintedMetal' })
  addRim(shell, glowColor, 0.34)
  g.add(shell)
  g.add(box(0.68, 0.34, 0.028, 0x0b1524, 0, 0.38, 0.326))
  topLabel(g, label, 0.54, 0.19, 0, 0.67, 0.0, '#0b1524', '#dbeafe')
  if (kind === 'tempHumidity' || kind === 'lightSensor' || kind === 'soilSensor' || kind === 'co2Sensor') {
    g.add(rod([0, 0.08, 0], [0, -0.05, 0], 0.045, 0xd4dbe5, METAL))
    g.add(cyl(0.11, 0.08, 0.2, glowColor, 0, -0.14, 0, METAL))
  } else if (kind === 'camera') {
    g.add(cyl(0.18, 0.18, 0.12, 0x111827, 0, 0.22, 0, DARK))
    g.add(new THREE.Mesh(new THREE.SphereGeometry(0.07, 16, 12), glow(0x0f172a, glowColor, 0.4)))
  } else if (kind === 'waterTank') {
    g.add(cyl(0.28, 0.33, 0.7, 0x2563eb, 0, 0.72, 0, { surface: 'plastic' }))
    g.add(cyl(0.18, 0.18, 0.012, glowColor, 0, 1.08, 0))
  } else if (kind === 'valve' || kind === 'shade' || kind === 'mist') {
    g.add(cyl(0.14, 0.14, 0.12, 0xd4dbe5, 0, 0.16, 0, METAL))
    g.add(box(0.1, 0.22, 0.1, glowColor, 0, 0.29, 0))
  } else {
    g.add(box(0.18, 0.09, 0.18, glowColor, 0, 0.17, 0, { emissive: glowColor, emissiveIntensity: 0.35 }))
  }
  const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.035, 12, 10), glow(0x14532d, 0x22c55e, 0.6))
  lamp.position.set(0.29, 0.56, 0.28)
  g.add(lamp)
  let phase = 0
  const anim = (dt, on) => {
    phase += dt
    lamp.material.emissiveIntensity = on ? 0.75 + 0.35 * Math.sin(phase * 3) : 0.08
  }
  return { group: g, anim }
}

const buildGreenhouse = kind => () => buildGreenhouseDevice(kind)

function buildCustom(name = '自定义设备') {
  const g = new THREE.Group()
  const shell = box(0.78, 0.72, 0.65, 0xd3dae6, 0, 0.43, 0, { surface: 'paintedMetal' })
  addRim(shell, 0x8fd8ff, 0.5)
  g.add(shell)
  g.add(box(0.66, 0.61, 0.027, 0x627392, 0, 0.43, 0.343))
  g.add(box(0.026, 0.16, 0.035, 0xdbeafe, 0.24, 0.44, 0.376, METAL))
  for (let i = 0; i < 6; i++) g.add(box(0.015, 0.34, 0.025, 0x172133, -0.23 + i * 0.07, 0.39, 0.361))
  for (const x of [-0.27, 0.27]) for (const z of [-0.23, 0.23]) g.add(cyl(0.04, 0.05, 0.07, 0x475569, x, 0.035, z))
  const badge = faceLabel([name], 0.5, 0.12, '#d3dae6', '#334155')
  badge.position.set(-0.03, 0.675, 0.363); g.add(badge)
  return { group: g }
}

// PWM 驱动板：网关给出占空比，板上灯随占空比闪。
function buildPwm() {
  const g = new THREE.Group()
  const pcb = box(0.92, 0.06, 0.62, 0x14532d, 0, 0.06, 0, PCB)
  addRim(null, pcb, 0x86efac, 0.35)
  g.add(pcb)
  g.add(box(0.28, 0.08, 0.28, 0x111827, -0.08, 0.13, 0.02))
  topLabel(g, ['PWM'], 0.24, 0.1, 0.22, 0.1, -0.16, '#14532d', '#bbf7d0')
  for (const x of [-0.38, 0.38]) for (const z of [-0.24, 0.24]) g.add(screw(x, 0.1, z, 0.02))
  for (let i = 0; i < 4; i++) g.add(box(0.03, 0.14, 0.03, 0xd4b264, -0.42, 0.14, -0.12 + i * 0.08, METAL))
  for (let i = 0; i < 3; i++) g.add(box(0.03, 0.14, 0.03, 0xd4b264, 0.42, 0.14, -0.08 + i * 0.08, METAL))
  const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.045, 12, 10), glow(0x14532d, 0x4ade80, 0.4))
  lamp.position.set(0.22, 0.14, 0.12)
  g.add(lamp)
  let t = 0
  const anim = (dt, on, level = 0.8) => {
    t += dt
    const duty = on ? Math.max(0.15, level) : 0
    lamp.material.emissiveIntensity = duty && Math.sin(t * 10) > 1 - duty * 2 ? 1.6 : 0.08
  }
  return { group: g, anim }
}

// MOS 功率开关：一进三出，后面接三色灯、风扇、蜂鸣器。
function buildMos() {
  const g = new THREE.Group()
  const pcb = box(1.05, 0.06, 0.7, 0x1c1917, 0, 0.06, 0, DARK)
  addRim(null, pcb, 0xfbbf24, 0.28)
  g.add(pcb)
  g.add(box(0.22, 0.16, 0.34, 0x334155, -0.12, 0.17, 0, METAL))
  const tab = box(0.16, 0.28, 0.02, 0xcbd5e1, -0.12, 0.36, 0, METAL)
  g.add(tab)
  g.add(box(0.05, 0.12, 0.08, 0x0f172a, -0.12, 0.22, 0.12))
  topLabel(g, ['MOS'], 0.26, 0.1, 0.28, 0.1, -0.2, '#1c1917', '#fde68a')
  for (const x of [-0.44, 0.44]) for (const z of [-0.28, 0.28]) g.add(screw(x, 0.1, z, 0.02))
  for (let i = 0; i < 3; i++) g.add(box(0.08, 0.07, 0.1, 0xd4b264, 0.38, 0.12, -0.18 + i * 0.18, METAL))
  const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.04, 12, 10), glow(0x451a03, 0xf59e0b, 0))
  lamp.position.set(0.08, 0.14, 0.22)
  g.add(lamp)
  const anim = (dt, on) => { lamp.material.emissiveIntensity = on ? 1.3 : 0.05 }
  return { group: g, anim }
}

// ============================================================
// 组件定义表
// ============================================================
export const COMPONENT_DEFS = {
  pv:       { name: '光伏板 5W',      icon: '🌞', cat: '源', price: '¥12', desc: '5V 5W 单晶硅太阳能板（阶段二）',        build: buildPV,      ports: [{ type: 'power-out', pos: [1.0, 0.2, 0] }],                                                                                            electric: { kind: 'source', maxPower: 5.0, hasLevel: true, levelName: '光照强度' } },
  wind:     { name: '微型风机',        icon: '🌬', cat: '源', price: '¥22', desc: '5V 微风启动风力发电机（阶段二）',        build: buildWind,    ports: [{ type: 'power-out', pos: [0.3, 0.15, 0.3] }],                                                                                         electric: { kind: 'source', maxPower: 3.0, hasLevel: true, levelName: '风力等级' } },
  battery:  { name: '储能电池组',      icon: '🔋', cat: '储', price: '¥32', desc: '18650 两串 7.4V + 双向DC-DC（阶段二）',  build: buildBattery, ports: [{ type: 'power-out', pos: [0.55, 0.3, 0] }, { type: 'power-in', pos: [-0.55, 0.3, 0] }],                                                 electric: { kind: 'storage', maxPower: 8.0, capacity: 20 } },
  gateway:  { name: '网关',             icon: '📡', cat: '网', price: '¥18', desc: 'ESP32 主控网关，WiFi / MQTT',             build: () => buildESP32(0x6a1b9a), ports: [{ type: 'power-in', pos: [0, 0.15, -0.8] }, { type: 'data', pos: [0.6, 0.15, 0] }, { type: 'data', pos: [-0.6, 0.15, 0] }], electric: { kind: 'ctrl', power: 0.5 } },
  terminal: { name: 'ESP32 用户终端', icon: '🎛', cat: '网', price: '¥18', desc: 'ESP32-WROOM Type-C，控制负荷（阶段一）', build: () => buildESP32(0x1a5fb4), ports: [{ type: 'power-in', pos: [0, 0.15, -0.8] }, { type: 'data', pos: [0.6, 0.15, 0] }, { type: 'power-out', pos: [0, 0.15, 0.8] }], electric: { kind: 'ctrl', power: 0.5 } },
  oled:     { name: 'OLED 显示屏',    icon: '🖥', cat: '网', price: '¥7',  desc: '0.96寸 I2C，显示功率/状态',              build: buildOLED,    ports: [{ type: 'data', pos: [-0.45, 0.1, 0] }],                                                                                             electric: { kind: 'ctrl', power: 0.1 } },
  pwm:      { name: 'PWM 模块',       icon: '〰', cat: '网', price: '¥6',  desc: '占空比驱动，调节风扇转速和三色灯亮度',    build: buildPwm,     ports: [{ type: 'data', pos: [-0.55, 0.12, 0] }, { type: 'power-out', pos: [0.55, 0.12, 0] }],                                                     electric: { kind: 'ctrl', power: 0.15 } },
  mos:      { name: 'MOS 模块',       icon: '▦', cat: '网', price: '¥5',  desc: '功率开关，一进三出接三色灯、风扇、蜂鸣器', build: buildMos,     ports: [{ type: 'power-in', pos: [-0.62, 0.14, 0] }, { type: 'power-out', pos: [0.62, 0.14, -0.22] }, { type: 'power-out', pos: [0.62, 0.14, 0] }, { type: 'power-out', pos: [0.62, 0.14, 0.22] }], electric: { kind: 'ctrl', power: 0.2 } },
  button:   { name: '独立轻触按键',    icon: '🔘', cat: '网', price: '¥1',  desc: 'GPIO 按键，手动投切/需求响应（阶段一）',  build: buildButton,  ports: [{ type: 'data', pos: [0, 0.1, 0.28] }],                                                                                              electric: { kind: 'load', maxPower: 0.1, pwm: false } },
  buzzer:   { name: '蜂鸣器',          icon: '🔔', cat: '荷', price: '¥2',  desc: '有源蜂鸣器，告警与可中断负荷',            build: buildBuzzer,  ports: [{ type: 'power-in', pos: [-0.35, 0.1, 0] }],                                                                                         electric: { kind: 'load', maxPower: 0.5, pwm: false } },
  rgb:      { name: '三色灯',          icon: '🚦', cat: '荷', price: '¥2',  desc: '红黄绿状态灯，PWM 调亮度',               build: buildRgbLed,  ports: [{ type: 'power-in', pos: [-0.42, 0.1, 0] }],                                                                                         electric: { kind: 'load', maxPower: 0.3, pwm: true } },
  led:      { name: 'LED 灯带',       icon: '💡', cat: '荷', price: '¥3',  desc: '5V 柔性照明负荷，MOS PWM 调光（阶段一）', build: buildLED,     ports: [{ type: 'power-in', pos: [-1.1, 0.1, 0] }],                                                                                          electric: { kind: 'load', maxPower: 3.0, pwm: true } },
  fan:      { name: '风扇',            icon: '🌀', cat: '荷', price: '¥3',  desc: 'PWM 可调速风扇',                         build: buildFan,     ports: [{ type: 'power-in', pos: [0.45, 0.05, 0] }],                                                                                          electric: { kind: 'load', maxPower: 2.5, pwm: true } },
  relay:    { name: '继电器负载',      icon: '🔌', cat: '荷', price: '¥4',  desc: '5V 光耦继电器，可中断负荷（阶段一）',    build: buildRelay,   ports: [{ type: 'power-in', pos: [-0.55, 0.1, 0] }],                                                                                         electric: { kind: 'load', maxPower: 5.0, pwm: false } },
  heater:   { name: 'PTC 加热片',     icon: '♨️', cat: '荷', price: '¥5',  desc: '电采暖负荷，PWM 调功（阶段三）',          build: buildHeater,  ports: [{ type: 'power-in', pos: [0.6, 0.1, 0] }],                                                                                           electric: { kind: 'load', maxPower: 5.0, pwm: true } },
  pump:     { name: '微型水泵',        icon: '💧', cat: '荷', price: '¥7',  desc: '5V 无刷水泵，暖通循环负荷（阶段三）',    build: buildPump,    ports: [{ type: 'power-in', pos: [0.4, 0.1, 0] }],                                                                                           electric: { kind: 'load', maxPower: 3.0, pwm: false } },
  ev:       { name: 'EV 充电桩',      icon: '🚗', cat: '荷', price: '¥4',  desc: '电动汽车充电模拟负载（阶段三）',          build: buildEV,      ports: [{ type: 'power-in', pos: [0.35, 0.1, 0] }],                                                                                          electric: { kind: 'load', maxPower: 6.0, pwm: false } },
  ghTemp:   { name: '温湿度传感器',    icon: '🌡️', cat: '感', price: '—', desc: '大棚空气温度与相对湿度监测', build: buildGreenhouse('tempHumidity'), ports: [{ type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'sensor', power: 0.08, reading: '24.6 ℃ / 68%' } },
  ghLight:  { name: '光照传感器',      icon: '☀️', cat: '感', price: '—', desc: '监测种植区光照强度', build: buildGreenhouse('lightSensor'), ports: [{ type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'sensor', power: 0.05, reading: '680 lx' } },
  ghSoil:   { name: '土壤湿度传感器',  icon: '🌱', cat: '感', price: '—', desc: '监测种植基质含水率', build: buildGreenhouse('soilSensor'), ports: [{ type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'sensor', power: 0.05, reading: '42%' } },
  ghCo2:    { name: 'CO₂ 传感器',      icon: '🫧', cat: '感', price: '—', desc: '监测大棚二氧化碳浓度', build: buildGreenhouse('co2Sensor'), ports: [{ type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'sensor', power: 0.12, reading: '720 ppm' } },
  ghFan:    { name: '大棚通风风机',    icon: '🌀', cat: '控', price: '—', desc: '种植区独立通风控制', build: buildFan, ports: [{ type: 'power-in', pos: [0.45, 0.05, 0] }], electric: { kind: 'load', maxPower: 2.5, pwm: true, modes: true } },
  ghValve:  { name: '灌溉电磁阀',      icon: '🚿', cat: '控', price: '—', desc: '种植区滴灌支路电磁阀', build: buildGreenhouse('valve'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'load', maxPower: 0.15, pwm: false, modes: true } },
  ghLightBar:{ name: '植物补光灯',      icon: '💡', cat: '荷', price: '—', desc: '种植区 LED 植物补光', build: buildLED, ports: [{ type: 'power-in', pos: [-1.1, 0.1, 0] }], electric: { kind: 'load', maxPower: 3.0, pwm: true, modes: true } },
  ghHeater: { name: '大棚加热器',      icon: '♨️', cat: '控', price: '—', desc: '种植区低温加热控制', build: buildHeater, ports: [{ type: 'power-in', pos: [0.6, 0.1, 0] }], electric: { kind: 'load', maxPower: 5.0, pwm: true, modes: true } },
  ghShade:  { name: '遮阳卷帘',        icon: '🌤️', cat: '控', price: '—', desc: '种植区遮阳与保温卷帘', build: buildGreenhouse('shade'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'load', maxPower: 0.3, pwm: false, modes: true } },
  ghMist:   { name: '喷雾降温设备',    icon: '💦', cat: '控', price: '—', desc: '种植区喷雾增湿降温', build: buildGreenhouse('mist'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'load', maxPower: 0.35, pwm: false, modes: true } },
  ghCamera: { name: '区域摄像头',      icon: '📷', cat: '感', price: '—', desc: '种植区视频巡检设备', build: buildGreenhouse('camera'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'ctrl', power: 0.6 } },
  ghPump:   { name: '总水泵',          icon: '💧', cat: '控', price: '—', desc: '大棚公共灌溉供水泵', build: buildPump, ports: [{ type: 'power-in', pos: [0.4, 0.1, 0] }], electric: { kind: 'load', maxPower: 3.0, pwm: false, modes: true } },
  ghTank:   { name: '灌溉水箱',        icon: '🛢️', cat: '感', price: '—', desc: '公共水箱，液位 78%', build: buildGreenhouse('waterTank'), ports: [{ type: 'data', pos: [0.45, 0.7, 0] }], electric: { kind: 'sensor', power: 0.04, reading: '液位 78%' } },
  ghPV:     { name: '大棚光伏阵列',    icon: '🌞', cat: '源', price: '—', desc: '大棚屋顶分布式光伏发电', build: buildPV, ports: [{ type: 'power-out', pos: [1.0, 0.2, 0] }], electric: { kind: 'source', maxPower: 48, hasLevel: true, levelName: '光照强度' } },
  ghBattery:{ name: '大棚储能电池',    icon: '🔋', cat: '储', price: '—', desc: '大棚公共储能系统', build: buildBattery, ports: [{ type: 'power-out', pos: [0.55, 0.3, 0] }, { type: 'power-in', pos: [-0.55, 0.3, 0] }], electric: { kind: 'storage', maxPower: 24, capacity: 180 } },
  ghInverter:{ name: '光伏逆变器',     icon: '🔌', cat: '网', price: '—', desc: '并网逆变与功率变换', build: buildGreenhouse('inverter'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'power-out', pos: [0.5, 0.35, 0] }], electric: { kind: 'ctrl', power: 0.8 } },
  ghMeter:  { name: '智能电表',        icon: '📊', cat: '感', price: '—', desc: '大棚并网计量与负荷采集', build: buildGreenhouse('meter'), ports: [{ type: 'data', pos: [0.5, 0.35, 0] }], electric: { kind: 'sensor', power: 0.1, reading: '并网计量在线' } },
  ghPanel:  { name: '智能配电箱',      icon: '⚡', cat: '网', price: '—', desc: '大棚各区域支路配电', build: buildGreenhouse('distribution'), ports: [{ type: 'power-in', pos: [-0.5, 0.35, 0] }, { type: 'power-out', pos: [0.5, 0.35, 0] }], electric: { kind: 'ctrl', power: 0.25 } },
}

export const CATEGORIES = ['源', '网', '荷', '储', '感', '控']
export const CAT_ICONS = { '源': '⚡', '网': '🕸', '荷': '🔌', '储': '🔋', '感': '📡', '控': '🎛' }

// 实例化组件模型
export function createComponentModel(defId, customName) {
  let def = COMPONENT_DEFS[defId]
  if (defId === 'custom' || !def) {
    def = {
      name: customName || 'AI 组件', icon: '🤖', cat: '荷', price: 'AI',
      desc: 'AI 生成的占位组件（预留 Tripo3D/混元3D）',
      build: buildCustom,
      ports: [{ type: 'power-in', pos: [0.55, 0.2, 0] }],
      electric: { kind: 'load', maxPower: 4.0, pwm: false }
    }
  }
  // 每个实例拥有自己的名称，避免重命名设备时修改全局目录。
  def = { ...def, name: customName?.trim() || def.name }
  const built = def.build(def.name)
  const group = built.group
  const bounds = new THREE.Box3().setFromObject(group)
  const size = bounds.getSize(new THREE.Vector3())
  // 半径系数从 0.62 收到 0.5：原来阴影直径比设备本身还宽一圈，
  // 远看不是"影子"而是地上摊了一块青蓝色水渍。
  const radius = Math.max(0.36, Math.max(size.x, size.z) * 0.44)
  // 接触阴影 + 底座光晕：让设备真正“坐”在沙盘上，而不是浮着
  const shade = contactShadow(radius, 0.36, 0.016)
  shade.position.x = (bounds.min.x + bounds.max.x) / 2
  shade.position.z = (bounds.min.z + bounds.max.z) / 2
  group.add(shade)
  const pad = glowPad(radius * 0.5, 0x2f88b4, 0.07, 0.02)
  pad.position.x = shade.position.x
  pad.position.z = shade.position.z
  group.add(pad)
  const ports = def.ports.map(p => portMesh(p.type, ...p.pos))
  ports.forEach(p => group.add(p))
  const label = makeLabel(def.name)
  label.position.set(0, Math.max(bounds.max.y + 0.32, 0.58), 0)
  group.add(label)
  group.userData.defId = defId
  return { group, def, ports, anim: built.anim || null, label }
}
