// ============================================================
// 户号03 · 商业综合体源荷储沙盘 —— 示意级工业模型
//
// 定位（和赛题对齐）：
//   · 不做写实 BIM，不做无人机巡检/爆炸图，只做"一眼能看懂"的体块示意；
//   · 固定 4 类资源 + 一条母线/并网点，和台账 resourceType 一一对应：
//       中央空调 LOAD → 楼体 + 机房 + 冷却塔
//       储能    STORAGE → 集装箱 + 电池柜（带 SOC 条）
//       充电站  CHARGE  → 车位 + 充电桩
//       屋顶光伏 PV     → 楼顶光伏阵列
//   · 每个可点选实体都挂 userData.entity，射线拾取后右侧出详情；
//   · 顶部五项指标（总发电/总负荷/储能/下调 MW/母线平衡）在 HTML 里，
//     三维这边只负责"状态一变，模型跟着变"。
// ============================================================
import * as THREE from 'three'
import { pbr, glow, contactShadow, glowPad } from './materials.js'

// 场地尺寸与各资源的锚点，模型和场坪贴图共用同一套坐标，改一处两边一起动
export const LAYOUT = {
  pad: { w: 26, d: 18 },
  tower: { x: -6.0, z: -3.6, w: 7.0, d: 5.6, h: 4.8 },
  annex: { x: -0.9, z: -4.6, w: 3.0, d: 3.2, h: 2.2 },
  storage: { x: 4.6, z: -4.4 },
  charge: { x: 7.6, z: 3.6 },
  bus: { z: 0.4, x0: -9.4, x1: 9.2 },
  pcc: { x: 10.5, z: 0.4 },
}

// 四类资源的主色：标签描边、选中光环、图例都用它
export const ACCENT = {
  LOAD: '#f5a44a',
  STORAGE: '#45d3a0',
  CHARGE: '#5aa9f0',
  PV: '#f2d05a',
}

const FONT = '"Microsoft YaHei", "PingFang SC", sans-serif'
const MONO = 'Consolas, "Courier New", monospace'

// ---------------- canvas 小工具 ----------------
function canvasOf(w, h) {
  const c = document.createElement('canvas')
  c.width = w
  c.height = h
  return { c, ctx: c.getContext('2d') }
}
function texOf(c) {
  const t = new THREE.CanvasTexture(c)
  t.colorSpace = THREE.SRGBColorSpace
  t.anisotropy = 8
  return t
}
function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.arcTo(x + w, y, x + w, y + h, r)
  ctx.arcTo(x + w, y + h, x, y + h, r)
  ctx.arcTo(x, y + h, x, y, r)
  ctx.arcTo(x, y, x + w, y, r)
  ctx.closePath()
}

// ---------------- 场坪贴图：园区平面图 ----------------
// 一张 canvas 画出路面、停车位、装卸区、边界线。
// 用平面图案代替"纯色地板"，俯视时才有"这是一块园区地坪"的信息量。
function sitePlanTexture() {
  const { w, d } = LAYOUT.pad
  const W = 1280
  const H = Math.round((W * d) / w)
  const { c, ctx } = canvasOf(W, H)
  const px = x => (x / w + 0.5) * W
  const py = z => (z / d + 0.5) * H

  ctx.fillStyle = '#0c1f2d'
  ctx.fillRect(0, 0, W, H)

  // 中心稍亮，边缘压暗，俯视时不会是一块死板的纯色
  const g = ctx.createRadialGradient(W * 0.5, H * 0.48, 40, W * 0.5, H * 0.48, W * 0.62)
  g.addColorStop(0, 'rgba(38,92,124,0.45)')
  g.addColorStop(1, 'rgba(6,18,28,0.55)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, W, H)

  // 细颗粒，避免大面积平涂出现色带
  for (let i = 0; i < 9000; i++) {
    ctx.fillStyle = `rgba(${120 + Math.random() * 60},${180 + Math.random() * 50},220,${0.02 + Math.random() * 0.05})`
    ctx.fillRect(Math.random() * W, Math.random() * H, 1.5, 1.5)
  }

  // 1 米网格
  ctx.strokeStyle = 'rgba(88,168,208,0.10)'
  ctx.lineWidth = 1
  for (let x = -Math.floor(w / 2); x <= Math.floor(w / 2); x++) {
    ctx.beginPath()
    ctx.moveTo(px(x), 0)
    ctx.lineTo(px(x), H)
    ctx.stroke()
  }
  for (let z = -Math.floor(d / 2); z <= Math.floor(d / 2); z++) {
    ctx.beginPath()
    ctx.moveTo(0, py(z))
    ctx.lineTo(W, py(z))
    ctx.stroke()
  }

  // 园区主干道：横穿场地的一条深色沥青带
  ctx.fillStyle = 'rgba(9,26,38,0.85)'
  ctx.fillRect(0, py(1.15), W, py(2.35) - py(1.15))
  ctx.strokeStyle = 'rgba(200,225,240,0.16)'
  ctx.lineWidth = 2
  ctx.setLineDash([26, 22])
  ctx.beginPath()
  ctx.moveTo(0, py(1.75))
  ctx.lineTo(W, py(1.75))
  ctx.stroke()
  ctx.setLineDash([])

  // 停车场：5 个车位，画在充电区
  const stallW = 1.22
  const stallD = 2.5
  const sx0 = LAYOUT.charge.x - (stallW * 5) / 2
  const sz0 = 2.5
  ctx.strokeStyle = 'rgba(226,240,248,0.2)'
  ctx.lineWidth = 2
  for (let i = 0; i <= 5; i++) {
    const x = sx0 + i * stallW
    ctx.beginPath()
    ctx.moveTo(px(x), py(sz0))
    ctx.lineTo(px(x), py(sz0 + stallD))
    ctx.stroke()
  }
  ctx.beginPath()
  ctx.moveTo(px(sx0), py(sz0 + stallD))
  ctx.lineTo(px(sx0 + stallW * 5), py(sz0 + stallD))
  ctx.stroke()

  // 储能装卸区：一块带黄黑警示条的场地
  ctx.strokeStyle = 'rgba(240,190,90,0.2)'
  ctx.lineWidth = 2
  ctx.setLineDash([14, 12])
  ctx.strokeRect(px(1.6), py(-5.6), px(6.9) - px(1.6), py(-3.2) - py(-5.6))
  ctx.setLineDash([])

  // 场地边界
  ctx.strokeStyle = 'rgba(96,190,230,0.22)'
  ctx.lineWidth = 3
  roundRect(ctx, 10, 10, W - 20, H - 20, 26)
  ctx.stroke()

  return texOf(c)
}

// ---------------- 建筑立面：窗格 + 亮灯 ----------------
// 原来的问题是格子太密（8×16）又随机混色，远看像一块彩色马赛克，读不出"办公楼"。
// 改成大窗格 + "整层一起亮/一起暗"的规律——真实写字楼就是这么亮灯的。
function windowTexture() {
  const S = 512
  const { c, ctx } = canvasOf(S, S)
  ctx.fillStyle = '#182b3d'
  ctx.fillRect(0, 0, S, S)
  const cols = 9
  const rows = 8
  const cw = S / cols
  const ch = S / rows
  for (let r = 0; r < rows; r++) {
    const floorLit = Math.random() < 0.58 ? 1 : 0.4
    for (let col = 0; col < cols; col++) {
      const lit = Math.random() < 0.66 * floorLit
      const warm = Math.random() < 0.88
      ctx.fillStyle = lit
        ? (warm ? 'rgba(255,206,140,0.95)' : 'rgba(148,214,246,0.72)')
        : 'rgba(26,48,68,0.95)'
      ctx.fillRect(col * cw + 7, r * ch + 9, cw - 14, ch - 20)
    }
  }
  // 楼板横线
  ctx.strokeStyle = 'rgba(120,170,205,0.22)'
  ctx.lineWidth = 3
  for (let r = 0; r <= rows; r++) {
    ctx.beginPath()
    ctx.moveTo(0, r * ch)
    ctx.lineTo(S, r * ch)
    ctx.stroke()
  }
  return texOf(c)
}

// ---------------- 储能柜柜体波纹板 ----------------
// 原来这里用的是海运集装箱那种浅灰（#9dabb7），摆在深蓝场地上就是两个白纸箱，
// 完全读不出"电池集装箱"。储能柜的工业涂装是深色的：深蓝灰柜体 + 一道绿色标识带。
function corrugationTexture() {
  const { c, ctx } = canvasOf(512, 256)
  ctx.fillStyle = '#26404f'
  ctx.fillRect(0, 0, 512, 256)
  for (let x = 0; x < 512; x += 16) {
    const g = ctx.createLinearGradient(x, 0, x + 16, 0)
    g.addColorStop(0, 'rgba(255,255,255,0.13)')
    g.addColorStop(0.45, 'rgba(110,140,160,0.14)')
    g.addColorStop(0.55, 'rgba(4,14,22,0.34)')
    g.addColorStop(1, 'rgba(255,255,255,0.05)')
    ctx.fillStyle = g
    ctx.fillRect(x, 0, 16, 256)
  }
  // 上下包边
  ctx.fillStyle = 'rgba(8,22,32,0.85)'
  ctx.fillRect(0, 0, 512, 16)
  ctx.fillRect(0, 240, 512, 16)
  // 绿色标识带 + 铭牌
  ctx.fillStyle = 'rgba(69,211,160,0.72)'
  ctx.fillRect(0, 104, 512, 18)
  ctx.fillStyle = 'rgba(9,26,34,0.9)'
  ctx.fillRect(28, 134, 148, 46)
  ctx.fillStyle = 'rgba(120,220,190,0.75)'
  ctx.fillRect(38, 146, 78, 7)
  ctx.fillRect(38, 160, 116, 5)
  // 右侧散热格栅块
  ctx.fillStyle = 'rgba(6,18,26,0.72)'
  for (let i = 0; i < 6; i++) ctx.fillRect(376, 132 + i * 12, 104, 7)
  return texOf(c)
}

// ---------------- 百叶（机房外立面）----------------
function louverTexture() {
  const { c, ctx } = canvasOf(256, 256)
  ctx.fillStyle = '#78899a'
  ctx.fillRect(0, 0, 256, 256)
  ctx.strokeStyle = 'rgba(40,56,70,0.65)'
  ctx.lineWidth = 5
  for (let y = 8; y < 256; y += 14) {
    ctx.beginPath()
    ctx.moveTo(0, y)
    ctx.lineTo(256, y)
    ctx.stroke()
  }
  return texOf(c)
}

// ---------------- 光伏电池片 ----------------
// 白边框直接画进贴图里。原来是用一块比板大一圈的 frame mesh 垫在下面，
// 但它和板各自绕自身中心旋转，倾角一给边缘就错开，远看就是一片"鱼鳞"。
function solarTexture() {
  const S = 256
  const { c, ctx } = canvasOf(S, S)
  ctx.fillStyle = '#123a6b'
  ctx.fillRect(0, 0, S, S)
  const n = 6
  const s = S / n
  for (let r = 0; r < n; r++) {
    for (let col = 0; col < n; col++) {
      ctx.fillStyle = (r + col) % 2 === 0 ? '#22599c' : '#1b4b87'
      ctx.fillRect(col * s + 3, r * s + 3, s - 6, s - 6)
      ctx.strokeStyle = 'rgba(170,210,250,0.34)'
      ctx.lineWidth = 1.4
      ctx.strokeRect(col * s + 3, r * s + 3, s - 6, s - 6)
    }
  }
  // 银色边框
  ctx.strokeStyle = 'rgba(198,216,230,0.92)'
  ctx.lineWidth = 9
  ctx.strokeRect(4.5, 4.5, S - 9, S - 9)
  return texOf(c)
}

// ---------------- 悬浮标签（canvas sprite）----------------
// 场景里没有 CSS2DRenderer，标签只能是贴图 sprite。
// 一屏 1600px、相机约 26 米时，1 世界单位≈43px，所以要把字号在 canvas 里
// 占够高度，否则远看就是一团糊。
const LABEL_W = 512
const LABEL_H = 160
function createLabel(accent) {
  const { c, ctx } = canvasOf(LABEL_W, LABEL_H)
  const tex = texOf(c)
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: tex,
    transparent: true,
    depthWrite: false,
    sizeAttenuation: true,
  }))
  sprite.scale.set(4.0, 1.25, 1)
  sprite.renderOrder = 30

  let lastKey = ''
  function draw(title, value, active) {
    const key = `${title}|${value}|${active}`
    if (key === lastKey) return
    lastKey = key
    ctx.clearRect(0, 0, LABEL_W, LABEL_H)

    roundRect(ctx, 6, 10, LABEL_W - 12, LABEL_H - 26, 20)
    ctx.fillStyle = 'rgba(5,18,30,0.90)'
    ctx.fill()
    ctx.lineWidth = active ? 5 : 2
    ctx.strokeStyle = active ? accent : 'rgba(96,158,198,0.42)'
    ctx.stroke()

    // 左侧色条：一眼分清是哪类资源
    ctx.fillStyle = accent
    roundRect(ctx, 22, 34, 9, LABEL_H - 74, 4)
    ctx.fill()

    ctx.textBaseline = 'middle'
    ctx.font = `600 30px ${FONT}`
    ctx.fillStyle = 'rgba(214,236,250,0.90)'
    ctx.fillText(title, 46, 58)

    ctx.font = `700 46px ${MONO}`
    ctx.fillStyle = active ? accent : 'rgba(158,224,255,0.95)'
    ctx.fillText(value, 46, 112)

    tex.needsUpdate = true
  }

  return {
    sprite,
    draw,
    dispose() {
      tex.dispose()
      sprite.material.dispose()
    },
  }
}

// ---------------- 圆弧折线：给馈线做圆角 ----------------
// 母线到设备是"直角走线 + 圆弧倒角"，这是工业线槽的标准做法。
// 直接用 CatmullRom 穿直角点会甩出奇怪的鼓包，所以先按弧线采样成密集点再拟合。
function roundedPath(points, radius = 0.28, seg = 8) {
  const out = [points[0].clone()]
  for (let i = 1; i < points.length - 1; i++) {
    const a = points[i - 1]
    const b = points[i]
    const c = points[i + 1]
    const r = Math.min(radius, a.distanceTo(b) * 0.45, b.distanceTo(c) * 0.45)
    const d1 = new THREE.Vector3().subVectors(a, b).normalize()
    const d2 = new THREE.Vector3().subVectors(c, b).normalize()
    const p1 = b.clone().addScaledVector(d1, r)
    const p2 = b.clone().addScaledVector(d2, r)
    for (let s = 0; s <= seg; s++) {
      const t = s / seg
      const v = new THREE.Vector3()
        .addScaledVector(p1, (1 - t) * (1 - t))
        .addScaledVector(b, 2 * (1 - t) * t)
        .addScaledVector(p2, t * t)
      out.push(v)
    }
  }
  out.push(points[points.length - 1].clone())
  return out
}

// ---------------- 流光点 ----------------
let dotTex = null
function dotTexture() {
  if (dotTex) return dotTex
  const { c, ctx } = canvasOf(64, 64)
  const g = ctx.createRadialGradient(32, 32, 1, 32, 32, 30)
  g.addColorStop(0, 'rgba(255,255,255,1)')
  g.addColorStop(0.35, 'rgba(255,255,255,0.62)')
  g.addColorStop(1, 'rgba(255,255,255,0)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, 64, 64)
  dotTex = texOf(c)
  return dotTex
}
function flowDot(color) {
  const s = new THREE.Sprite(new THREE.SpriteMaterial({
    map: dotTexture(),
    color,
    transparent: true,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  }))
  s.scale.setScalar(0.4)
  return s
}

// 圆角矩形路径（受控光环用）
function roundedRectPath(p, hw, hd, r) {
  p.moveTo(-hw + r, -hd)
  p.lineTo(hw - r, -hd)
  p.quadraticCurveTo(hw, -hd, hw, -hd + r)
  p.lineTo(hw, hd - r)
  p.quadraticCurveTo(hw, hd, hw - r, hd)
  p.lineTo(-hw + r, hd)
  p.quadraticCurveTo(-hw, hd, -hw, hd - r)
  p.lineTo(-hw, -hd + r)
  p.quadraticCurveTo(-hw, -hd, -hw + r, -hd)
  p.closePath()
}
// 贴在台面上的圆角矩形描边。
// 一开始用的是圆环，但储能是 7 米长的条形、充电站是横向停车带，
// 套一个圆环就是三个互不相干的大圈，完全对不上占地。
export function outlineRect(w, d, t = 0.12, r = 0.45) {
  const shape = new THREE.Shape()
  roundedRectPath(shape, w / 2, d / 2, r)
  const hole = new THREE.Path()
  roundedRectPath(hole, w / 2 - t, d / 2 - t, Math.max(0.06, r - t))
  shape.holes.push(hole)
  const geo = new THREE.ShapeGeometry(shape, 10)
  geo.rotateX(-Math.PI / 2)
  return geo
}

// ============================================================
// 主体
// ============================================================
export function createParkModels() {
  const root = new THREE.Group()
  const entities = []
  const feeders = []
  const fans = []
  const pulsers = []

  const { w: PW, d: PD } = LAYOUT.pad

  // ---- 场地底板 ----
  const planTex = sitePlanTexture()
  const slab = new THREE.Mesh(
    new THREE.BoxGeometry(PW, 0.7, PD),
    pbr(0x0a1a26, 'concrete')
  )
  slab.position.y = -0.35
  slab.receiveShadow = true
  root.add(slab)

  // 顶面单独贴一张场坪图：BoxGeometry 六个面共用同一套 UV，
  // 直接给盒子贴图，四个侧面也会长出平面图，一看就穿帮。
  const deck = new THREE.Mesh(
    new THREE.PlaneGeometry(PW, PD),
    pbr(0xffffff, 'concrete', { map: planTex, roughness: 0.72, unique: true })
  )
  deck.rotation.x = -Math.PI / 2
  deck.position.y = 0.001
  deck.receiveShadow = true
  root.add(deck)

  // 底板外沿一圈发光边。用 4 根细条拼边框——实心盒子比底板小会被盖住、
  // 比底板大会把台面糊掉，只有边框才对。
  const edgeMat = glow(0x0b2434, 0x2ea8d8, 1.0)
  ;[[PW + 0.16, 0.1, 0, PD / 2 + 0.03], [PW + 0.16, 0.1, 0, -PD / 2 - 0.03],
    [0.1, PD + 0.16, PW / 2 + 0.03, 0], [0.1, PD + 0.16, -PW / 2 - 0.03, 0]].forEach(([bw, bd, bx, bz]) => {
    const bar = new THREE.Mesh(new THREE.BoxGeometry(bw, 0.09, bd), edgeMat)
    bar.position.set(bx, -0.03, bz)
    root.add(bar)
  })

  // ============================================================
  // 1. 中央空调：楼体 + 机房 + 冷却塔 + 风机
  // ============================================================
  const acRoot = new THREE.Group()
  acRoot.position.set(LAYOUT.tower.x, 0, LAYOUT.tower.z)
  root.add(acRoot)

  const T = LAYOUT.tower
  const winTex = windowTexture()
  const facadeMat = new THREE.MeshStandardMaterial({
    map: winTex,
    emissive: 0xffffff,
    emissiveMap: winTex,
    emissiveIntensity: 0.55,
    metalness: 0.35,
    roughness: 0.42,
    envMapIntensity: 1.0,
  })
  const tower = new THREE.Mesh(new THREE.BoxGeometry(T.w, T.h, T.d), facadeMat)
  tower.position.y = T.h / 2
  tower.castShadow = true
  tower.receiveShadow = true
  acRoot.add(tower)

  // 屋顶盖板：BoxGeometry 六个面共用一套材质，不给顶面单独铺一层的话，
  // 从俯视角看楼顶会继续长窗格，一眼穿帮。
  const roofCap = new THREE.Mesh(new THREE.BoxGeometry(T.w + 0.04, 0.12, T.d + 0.04), pbr(0x2f4a60, 'concrete'))
  roofCap.position.y = T.h - 0.02
  roofCap.receiveShadow = true
  acRoot.add(roofCap)

  // 女儿墙：屋顶四周一圈矮墙，剪影立刻从"一个方盒"变成"一栋楼"
  const parapetMat = pbr(0x2b4257, 'concrete')
  const pw = 0.16
  const ph = 0.34
  // 四条边分开给 [x, z, w, d]。原来是 [x, z, len] 三元组、len 根本没用上，
  // 而且前后两条拿 T.w / 2 去算 z —— 楼体 z 向半宽是 T.d / 2，于是这两条
  // 被推到楼板外 0.62，俯视时像两片悬空的挡板挂在楼沿外面。
  // 现在前后两条按内净宽 (T.w - 2pw) 走、左右两条按内净深 (T.d - 2pw) 走，
  // 四个角刚好对接，不重叠也不开缝。
  ;[
    [0, T.d / 2 - pw / 2, T.w - pw * 2, pw],
    [0, -(T.d / 2 - pw / 2), T.w - pw * 2, pw],
    [T.w / 2 - pw / 2, 0, pw, T.d - pw * 2],
    [-(T.w / 2 - pw / 2), 0, pw, T.d - pw * 2],
  ].forEach(([x, z, w, d]) => {
    const bar = new THREE.Mesh(new THREE.BoxGeometry(w, ph, d), parapetMat)
    bar.position.set(x, T.h + ph / 2, z)
    bar.castShadow = true
    acRoot.add(bar)
  })

  // 楼层灯带：两道横向青色亮线，夜里读得出层数
  for (const y of [T.h * 0.34, T.h * 0.68]) {
    const strip = new THREE.Mesh(
      new THREE.BoxGeometry(T.w + 0.06, 0.055, T.d + 0.06),
      glow(0x0e2a3c, 0x39c8f0, 1.5)
    )
    strip.position.y = y
    acRoot.add(strip)
  }

  // 入口雨棚
  const canopy = new THREE.Mesh(new THREE.BoxGeometry(2.4, 0.16, 1.1), pbr(0x33506a, 'paintedMetal'))
  canopy.position.set(0, 1.5, T.d / 2 + 0.5)
  canopy.castShadow = true
  acRoot.add(canopy)

  // ---- 机房（裙房）----
  const A = LAYOUT.annex
  const annex = new THREE.Mesh(
    new THREE.BoxGeometry(A.w, A.h, A.d),
    pbr(0x6e7f8f, 'paintedMetal', { map: louverTexture(), unique: true })
  )
  annex.position.set(A.x - LAYOUT.tower.x, A.h / 2, A.z - LAYOUT.tower.z)
  annex.castShadow = true
  annex.receiveShadow = true
  acRoot.add(annex)

  // 机房顶盖（百叶贴图同样不该长到屋顶上）
  const annexCap = new THREE.Mesh(new THREE.BoxGeometry(A.w + 0.04, 0.1, A.d + 0.04), pbr(0x415a6d, 'concrete'))
  annexCap.position.set(A.x - LAYOUT.tower.x, A.h - 0.02, A.z - LAYOUT.tower.z)
  acRoot.add(annexCap)

  // ---- 冷却塔 ×2（机房顶）----
  function coolingTower(x, y, z, radius, height) {
    const g = new THREE.Group()
    g.position.set(x, y, z)
    const baseH = 0.09
    const intakeH = height * 0.34
    const bodyH = height * 0.44
    const stackH = height - baseH - intakeH - bodyH
    const y0 = baseH

    // 底座：设备要压在屋顶上，不能直接浮着
    const plinth = new THREE.Mesh(new THREE.CylinderGeometry(radius * 1.06, radius * 1.08, baseH, 24), pbr(0x2c3a44, 'darkMetal'))
    plinth.position.y = baseH / 2
    plinth.castShadow = true
    g.add(plinth)

    // 进风段：深色筒身 + 密百叶。
    // 原来这里是 3 圈粗圆环（tube = 半径的 3.5%），光照下就是三道黑胶圈，
    // 整台设备看着像一只套了皮筋的花盆。改成 8 圈细百叶才像吸风口。
    const intake = new THREE.Mesh(
      new THREE.CylinderGeometry(radius, radius, intakeH, 24, 1, true),
      pbr(0x1e2c36, 'brushed', { side: THREE.DoubleSide })
    )
    intake.position.y = y0 + intakeH / 2
    intake.castShadow = true
    g.add(intake)
    for (let i = 0; i < 8; i++) {
      const slat = new THREE.Mesh(new THREE.TorusGeometry(radius * 1.005, radius * 0.016, 5, 24), pbr(0x556a77, 'metal'))
      slat.rotation.x = Math.PI / 2
      slat.position.y = y0 + intakeH * (0.1 + i * 0.113)
      g.add(slat)
    }

    // 筒身：浅灰、几乎不收口。原来是"下细上粗"，等于把桶倒过来放大了口沿，
    // 才会读成花盆——真实风筒是直的，只在顶部风筒那一小段收窄。
    const body = new THREE.Mesh(new THREE.CylinderGeometry(radius * 0.99, radius, bodyH, 24), pbr(0x8495a3, 'brushed'))
    body.position.y = y0 + intakeH + bodyH / 2
    body.castShadow = true
    g.add(body)
    // 腰部一道检修带
    const belt = new THREE.Mesh(new THREE.CylinderGeometry(radius * 1.015, radius * 1.015, height * 0.05, 24), pbr(0x6c8090, 'paintedMetal'))
    belt.position.y = y0 + intakeH + bodyH * 0.18
    g.add(belt)

    // 风筒：短颈收窄
    const stack = new THREE.Mesh(
      new THREE.CylinderGeometry(radius * 0.86, radius * 0.97, stackH, 24, 1, true),
      pbr(0x768894, 'brushed', { side: THREE.DoubleSide })
    )
    stack.position.y = y0 + intakeH + bodyH + stackH / 2
    stack.castShadow = true
    g.add(stack)
    // 口沿：细一圈就够，原来 7.5% 半径的圆环就是一个缸口
    const rim = new THREE.Mesh(new THREE.TorusGeometry(radius * 0.86, radius * 0.03, 6, 26), pbr(0x53656f, 'metal'))
    rim.rotation.x = Math.PI / 2
    rim.position.y = height - radius * 0.01
    g.add(rim)
    const well = new THREE.Mesh(new THREE.CircleGeometry(radius * 0.84, 24), pbr(0x0a1620, 'darkMetal'))
    well.rotation.x = -Math.PI / 2
    well.position.y = height - 0.1
    g.add(well)

    // 顶部风机：4 片扇叶，运行时转
    const fan = new THREE.Group()
    fan.position.y = height - 0.05
    for (let i = 0; i < 4; i++) {
      const blade = new THREE.Mesh(
        new THREE.BoxGeometry(radius * 0.72, 0.018, radius * 0.22),
        pbr(0xb6c3cd, 'metal')
      )
      blade.position.x = radius * 0.4
      blade.rotation.z = 0.22
      const pivot = new THREE.Group()
      pivot.rotation.y = (i / 4) * Math.PI * 2
      pivot.add(blade)
      fan.add(pivot)
    }
    g.add(fan)
    fans.push({ node: fan, rate: 2.4 })

    // 防护网：两道交叉细杆压在扇叶上方，出风口才不像一个敞开的洞
    for (const rot of [0, Math.PI / 2]) {
      const bar = new THREE.Mesh(new THREE.BoxGeometry(radius * 1.62, 0.012, 0.014), pbr(0x8fa2ae, 'metal'))
      bar.position.y = height + 0.005
      bar.rotation.y = rot
      g.add(bar)
    }
    return g
  }
  acRoot.add(coolingTower(A.x - LAYOUT.tower.x - 0.7, A.h, A.z - LAYOUT.tower.z - 0.55, 0.56, 0.95))
  acRoot.add(coolingTower(A.x - LAYOUT.tower.x + 0.72, A.h, A.z - LAYOUT.tower.z + 0.5, 0.5, 0.85))

  // ---- 屋顶轴流风机（主楼顶，和光伏错开）----
  const roofFan = new THREE.Group()
  roofFan.position.set(-T.w * 0.32, T.h + 0.3, -T.d * 0.3)
  const fanBody = new THREE.Mesh(new THREE.CylinderGeometry(0.34, 0.38, 0.3, 16), pbr(0x61748a, 'paintedMetal'))
  roofFan.add(fanBody)
  const fanRotor = new THREE.Group()
  fanRotor.position.y = 0.18
  for (let i = 0; i < 3; i++) {
    const b = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.012, 0.09), pbr(0xc7d3dc, 'metal'))
    b.position.x = 0.16
    const p = new THREE.Group()
    p.rotation.y = (i / 3) * Math.PI * 2
    p.add(b)
    fanRotor.add(p)
  }
  roofFan.add(fanRotor)
  fans.push({ node: fanRotor, rate: 5.0 })
  acRoot.add(roofFan)

  // 空调外机群（楼侧一串小方盒，暗示"这是空调"）
  for (let i = 0; i < 4; i++) {
    const unit = new THREE.Mesh(new THREE.BoxGeometry(0.62, 0.5, 0.4), pbr(0x9aa8b4, 'paintedMetal'))
    unit.position.set(T.w / 2 + 0.28, 0.25 + (i % 2) * 0.02, -1.3 + i * 0.62)
    unit.castShadow = true
    acRoot.add(unit)
    const grille = new THREE.Mesh(new THREE.CircleGeometry(0.18, 16), pbr(0x2b3a47, 'darkMetal'))
    grille.position.set(T.w / 2 + 0.59, unit.position.y, unit.position.z)
    grille.rotation.y = Math.PI / 2
    acRoot.add(grille)
  }

  acRoot.add(contactShadow(4.6, 0.55, 0.02).translateX(0).translateZ(0))
  acRoot.add(glowPad(5.2, 0xf5a44a, 0.1, 0.016))

  const acLabel = createLabel(ACCENT.LOAD)
  acLabel.sprite.position.set(T.x - 1.9, T.h + 1.75, T.z + 0.3)
  acLabel.draw('中央空调机房', '-- ℃', false)
  root.add(acLabel.sprite)

  // ============================================================
  // 2. 屋顶光伏（挂在楼顶，独立实体）
  // ============================================================
  const pvRoot = new THREE.Group()
  pvRoot.position.set(T.x, T.h + 0.12, T.z)
  root.add(pvRoot)

  const solarTex = solarTexture()
  const panelMat = new THREE.MeshStandardMaterial({
    map: solarTex,
    metalness: 0.42,
    roughness: 0.2,
    envMapIntensity: 0.85,
  })
  const frameMat = pbr(0x9fb0bd, 'brushed')

  const rows = 3
  const colsN = 3
  const panelW = 1.34
  const panelD = 0.95
  const tilt = Math.PI / 10
  const rowGap = 1.62
  const colGap = 1.5
  const arrayW = (colsN - 1) * colGap
  const arrayD = (rows - 1) * rowGap
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < colsN; c++) {
      const px = -arrayW / 2 + c * colGap
      const pz = -arrayD / 2 + r * rowGap
      // 板面整体抬高并用前短后长的支架托住，读起来才是"斜装的光伏板"
      const panel = new THREE.Mesh(new THREE.BoxGeometry(panelW, 0.06, panelD), panelMat)
      panel.position.set(px, 0.48, pz)
      panel.rotation.x = tilt
      panel.castShadow = true
      pvRoot.add(panel)
      // 支架腿：前腿短、后腿长，跟着倾角走
      const legH = [0.34, 0.56]
      const legZ = [panelD / 2 - 0.08, -panelD / 2 + 0.08]
      for (let k = 0; k < 2; k++) {
        const leg = new THREE.Mesh(new THREE.BoxGeometry(0.06, legH[k], 0.06), frameMat)
        leg.position.set(px, legH[k] / 2, pz + legZ[k])
        pvRoot.add(leg)
      }
    }
  }
  // 屋顶汇流箱 + 逆变器
  // 逆变器原来放在 arrayW/2 + 1.0 = 2.50，箱宽 0.86 → 占到 x 2.07，
  // 而最右一列光伏板的右沿在 2.17，两个模型直接咬了 0.10；
  // 散热鳍片又放在 2.14，正好埋在逆变器箱体里，从任何角度都看不见。
  // 现在整体挪到 2.72（箱体 2.29~3.15，离女儿墙内沿 3.34 还有余量），
  // 鳍片挂到箱体朝阵列那一侧的面上。
  const invX = arrayW / 2 + 1.22
  const invZ = arrayD / 2 - 0.1
  const inverter = new THREE.Mesh(new THREE.BoxGeometry(0.86, 1.02, 0.4), pbr(0x6d7f8d, 'paintedMetal'))
  inverter.position.set(invX, 0.51, invZ)
  inverter.castShadow = true
  pvRoot.add(inverter)
  // 散热片：逆变器是个会发热的箱子，背一排鳍片比一个光板白盒可信
  for (let i = 0; i < 5; i++) {
    const fin = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.86, 0.04), pbr(0x4d5d69, 'paintedMetal'))
    fin.position.set(invX - 0.43 - 0.03, 0.5, invZ - 0.16 + i * 0.08)
    pvRoot.add(fin)
  }
  const pvGlow = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.05, 0.03), glow(0x123a2a, 0x4fe0a0, 1.1))
  pvGlow.position.set(invX, 0.92, invZ + 0.215)
  pvRoot.add(pvGlow)
  const pvPlate = new THREE.Mesh(new THREE.PlaneGeometry(0.4, 0.16), pbr(0x2a3b47, 'paintedMetal'))
  pvPlate.position.set(invX, 0.66, invZ + 0.201)
  pvRoot.add(pvPlate)

  const pvLabel = createLabel(ACCENT.PV)
  pvLabel.sprite.position.set(T.x + 2.3, T.h + 1.75, T.z + 0.3)
  pvLabel.draw('屋顶光伏', '-- MW', false)
  root.add(pvLabel.sprite)

  // ============================================================
  // 3. 储能：集装箱 ×2 + 电池柜
  // ============================================================
  const storeRoot = new THREE.Group()
  storeRoot.position.set(LAYOUT.storage.x, 0, LAYOUT.storage.z)
  root.add(storeRoot)

  const ribTex = corrugationTexture()
  const boxMat = pbr(0xffffff, 'paintedMetal', { map: ribTex, metalness: 0.5, roughness: 0.42, unique: true })
  const socBars = []
  const statusLights = []

  function container(x, z) {
    const g = new THREE.Group()
    g.position.set(x, 0, z)
    const body = new THREE.Mesh(new THREE.BoxGeometry(3.0, 1.5, 1.5), boxMat)
    body.position.y = 0.95
    body.castShadow = true
    body.receiveShadow = true
    g.add(body)
    // 柜顶盖板：BoxGeometry 六面共用同一套 UV，不单独盖一层的话，
    // 柜顶会继续长竖向波纹，俯视一眼就穿帮。
    const topCap = new THREE.Mesh(new THREE.BoxGeometry(3.04, 0.07, 1.54), pbr(0x172c3a, 'paintedMetal'))
    topCap.position.y = 1.71
    topCap.receiveShadow = true
    g.add(topCap)
    // 底座
    const base = new THREE.Mesh(new THREE.BoxGeometry(3.08, 0.2, 1.58), pbr(0x17242e, 'darkMetal'))
    base.position.y = 0.1
    g.add(base)
    // 端门
    const door = new THREE.Mesh(new THREE.BoxGeometry(0.06, 1.34, 1.36), pbr(0x2f4a5c, 'paintedMetal'))
    door.position.set(1.51, 0.95, 0)
    g.add(door)
    // 门把手
    const handle = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.34, 0.05), pbr(0x8fa3b2, 'metal'))
    handle.position.set(1.55, 1.0, 0.55)
    g.add(handle)
    // 顶部散热风机：做成下沉式——外圈 + 暗腔 + 十字格栅。
    // 原来只是一块扁圆盘，看着像贴了两个罐盖。
    for (const dz of [-0.42, 0.42]) {
      const ring = new THREE.Mesh(new THREE.CylinderGeometry(0.3, 0.3, 0.1, 20), pbr(0x2c3f4d, 'darkMetal'))
      ring.position.set(-0.6, 1.78, dz)
      g.add(ring)
      const well = new THREE.Mesh(new THREE.CylinderGeometry(0.245, 0.245, 0.07, 18), pbr(0x081420, 'darkMetal'))
      well.position.set(-0.6, 1.82, dz)
      g.add(well)
      const bar1 = new THREE.Mesh(new THREE.BoxGeometry(0.46, 0.018, 0.032), pbr(0x4a6072, 'metal'))
      bar1.position.set(-0.6, 1.85, dz)
      g.add(bar1)
      const bar2 = bar1.clone()
      bar2.rotation.y = Math.PI / 2
      bar2.position.copy(bar1.position)
      g.add(bar2)
    }
    // 侧面 SOC 条：底板 + 填充块（scale.y 随 SOC 变）
    const socBg = new THREE.Mesh(
      new THREE.PlaneGeometry(0.3, 1.06),
      new THREE.MeshBasicMaterial({ color: 0x061019, transparent: true, opacity: 0.95 })
    )
    socBg.position.set(-1.15, 0.92, 0.757)
    g.add(socBg)
    const fillMat = glow(0x45d3a0, 0x45d3a0, 1.35)
    const socFill = new THREE.Mesh(new THREE.PlaneGeometry(0.19, 1.0), fillMat)
    socFill.position.set(-1.15, 0.92, 0.759)
    g.add(socFill)
    // 电量刻度：横向暗格，让这根条读起来像"电量条"而不是一条漏光
    for (let i = 1; i < 5; i++) {
      const tick = new THREE.Mesh(
        new THREE.PlaneGeometry(0.23, 0.022),
        new THREE.MeshBasicMaterial({ color: 0x061019, transparent: true, opacity: 0.9 })
      )
      tick.position.set(-1.15, 0.42 + i * 0.2, 0.761)
      g.add(tick)
    }
    // 顶部状态灯：intensity 压到 0.55。原来 1.6 经 bloom 之后
    // 红灯直接过曝成粉球，看不出是"放电"还是"故障"。
    const lamp = new THREE.Mesh(new THREE.SphereGeometry(0.088, 12, 10), glow(0x2b3a45, 0x45d3a0, 0.55))
    lamp.position.set(1.3, 1.78, 0.62)
    g.add(lamp)
    statusLights.push(lamp)
    socBars.push({ bg: socBg, fill: socFill, mat: fillMat, h: 1.0 })
    g.add(contactShadow(1.9, 0.5, 0.02))
    return g
  }
  storeRoot.add(container(-1.35, 0))
  storeRoot.add(container(1.85, 0))

  // 电池柜
  const cabinet = new THREE.Mesh(new THREE.BoxGeometry(0.72, 1.7, 0.86), pbr(0x33505f, 'paintedMetal'))
  cabinet.position.set(3.95, 0.85, 0.05)
  cabinet.castShadow = true
  storeRoot.add(cabinet)
  // 柜檐 + 踢脚：一条平顶和一条暗底，比一个光板白盒子耐看
  const cabTop = new THREE.Mesh(new THREE.BoxGeometry(0.78, 0.06, 0.92), pbr(0x1b2e3a, 'paintedMetal'))
  cabTop.position.set(3.95, 1.72, 0.05)
  storeRoot.add(cabTop)
  const cabFoot = new THREE.Mesh(new THREE.BoxGeometry(0.76, 0.12, 0.9), pbr(0x14232e, 'darkMetal'))
  cabFoot.position.set(3.95, 0.06, 0.05)
  storeRoot.add(cabFoot)
  // 正面一排 BMS 指示灯：越往下越暗，读作"模组从满到空"
  for (let i = 0; i < 4; i++) {
    const cell = new THREE.Mesh(new THREE.BoxGeometry(0.56, 0.055, 0.02), glow(0x0d2634, 0x39c8f0, 0.55 + (3 - i) * 0.14))
    cell.position.set(3.95, 1.46 - i * 0.19, 0.48)
    storeRoot.add(cell)
  }
  // 正面铭牌
  const cabPlate = new THREE.Mesh(new THREE.PlaneGeometry(0.4, 0.12), pbr(0x1d3543, 'paintedMetal'))
  cabPlate.position.set(3.95, 1.58, 0.481)
  storeRoot.add(cabPlate)
  storeRoot.add(glowPad(3.4, 0x45d3a0, 0.12, 0.016))

  const stLabel = createLabel(ACCENT.STORAGE)
  stLabel.sprite.position.set(LAYOUT.storage.x - 0.4, 3.45, LAYOUT.storage.z + 0.1)
  stLabel.draw('储能集装箱', 'SOC --%', false)
  root.add(stLabel.sprite)

  // ============================================================
  // 4. 充电站：充电桩 ×4 + 车位里的车
  // ============================================================
  const chargeRoot = new THREE.Group()
  chargeRoot.position.set(LAYOUT.charge.x, 0, LAYOUT.charge.z)
  root.add(chargeRoot)

  const pileScreens = []
  const stallCount = 5
  const stallW = 1.22
  for (let i = 0; i < stallCount; i++) {
    const x = (i - (stallCount - 1) / 2) * stallW
    if (i < 4) {
      const g = new THREE.Group()
      // 桩位原来在 z = -1.42（世界 z 2.18）——那是主干道 1.15~2.35 的正中间，
      // 四根桩整整齐齐戳在车道上。挪到车位沿（世界 z 2.58），桩在车位头、车在车位里。
      g.position.set(x, 0, -1.02)
      // 基座：桩子不能直接"插"在地上，得有个矮墩
      const plinth = new THREE.Mesh(new THREE.BoxGeometry(0.36, 0.1, 0.32), pbr(0x22323f, 'darkMetal'))
      plinth.position.y = 0.05
      g.add(plinth)
      // 桩身：原来一根 0.2 宽的白柱子，在深色场地上就是路桩。
      // 加宽、压成中灰，再给一条青色腰线，才读得出是"设备"。
      const post = new THREE.Mesh(new THREE.BoxGeometry(0.26, 1.12, 0.2), pbr(0x76889a, 'paintedMetal'))
      post.position.y = 0.66
      post.castShadow = true
      g.add(post)
      const waist = new THREE.Mesh(new THREE.BoxGeometry(0.27, 0.035, 0.21), glow(0x0d2a3a, 0x5aa9f0, 1.0))
      waist.position.y = 0.5
      g.add(waist)
      // 头：略微前倾，像一块朝下看的屏
      const head = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.36, 0.28), pbr(0x94a3b2, 'paintedMetal'))
      head.position.y = 1.3
      head.rotation.x = -0.1
      head.castShadow = true
      g.add(head)
      const screen = new THREE.Mesh(new THREE.PlaneGeometry(0.3, 0.21), glow(0x0d2436, 0x5aa9f0, 1.2))
      screen.position.set(0, 1.31, 0.146)
      screen.rotation.x = -0.1
      g.add(screen)
      pileScreens.push(screen)
      // 枪座 + 枪头：充电桩最认得出的两个小件，缺了就只剩一根柱子
      const holster = new THREE.Mesh(new THREE.BoxGeometry(0.1, 0.2, 0.1), pbr(0x2b3d4c, 'darkMetal'))
      holster.position.set(0.17, 1.02, 0.02)
      g.add(holster)
      const gun = new THREE.Mesh(new THREE.BoxGeometry(0.09, 0.15, 0.08), pbr(0x3d5468, 'paintedMetal'))
      gun.position.set(0.17, 0.9, 0.05)
      gun.rotation.z = 0.2
      g.add(gun)
      // 枪线：一根垂下来的软管
      const curve = new THREE.CatmullRomCurve3([
        new THREE.Vector3(0.17, 0.86, 0.06),
        new THREE.Vector3(0.36, 0.72, 0.22),
        new THREE.Vector3(0.32, 0.36, 0.28),
        new THREE.Vector3(0.2, 0.1, 0.16),
      ])
      const cable = new THREE.Mesh(new THREE.TubeGeometry(curve, 20, 0.03, 6, false), pbr(0x1c2c3a, 'rubber'))
      g.add(cable)
      g.add(contactShadow(0.62, 0.42, 0.02))
      chargeRoot.add(g)
    }
    // 车位里放车：第 5 个车位空着，暗示"还有余量"
    // 车必须沿着车位方向停（车身长 1.86、车位宽 1.22，横着停两侧各压过车位线 0.32），
    // 而 y 给的是 0 —— 原来那个 0.32 是"整车浮空 0.32"，轮子底下能看见一条缝。
    if (i < 4 && i % 2 === 0) {
      const car = simpleCar(x, 0, 0.28, [0xe4edf4, 0xa8bcca, 0x4a6176][i % 3])
      car.rotation.y = Math.PI / 2 // 车头朝 -z、对着充电桩：倒车入库
      chargeRoot.add(car)
    }
  }

  // 顶面下沉的盒子：沿车身方向线性压顶，前端压得多 → 斜挡风玻璃。
  // 不从零写 BufferGeometry，直接改 BoxGeometry 的顶点——面朝向沿用自带的，不会出现反光面发黑。
  function slopedBox(w, h, d, dropFront, dropBack = 0) {
    const geo = new THREE.BoxGeometry(w, h, d)
    const pos = geo.attributes.position
    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i)
      const y = pos.getY(i)
      if (y <= 0) continue
      const t = (x / (w / 2) + 1) / 2 // 0 尾 → 1 头
      pos.setY(i, y - (dropBack + t * (dropFront - dropBack)))
    }
    pos.needsUpdate = true
    geo.computeVertexNormals()
    return geo
  }

  function simpleCar(x, y, z, color) {
    const g = new THREE.Group()
    g.position.set(x, y, z)
    // 车身压扁拉长。原来 1.62×0.42×0.78 的方盒子加上更高的座舱，
    // 比例接近面包车，读起来就是一块积木。
    // 比例参照真实轿车：长 4.6m / 高 1.45m ≈ 0.32，这里 1.86 长就只给 0.60 高。
    const body = new THREE.Mesh(new THREE.BoxGeometry(1.86, 0.32, 0.82), pbr(color, 'paintedMetal', { metalness: 0.4, roughness: 0.38 }))
    body.position.y = 0.35
    body.castShadow = true
    g.add(body)
    // 座舱：高度只有车身一半、宽度收进 0.1、整段往后坐。
    // 原来座舱和车身差不多高、又是正立方体、还骑在车身正中，
    // 于是车头连一小截引擎盖都没有——正面看就是个货箱。
    // 顶面从后往前压掉 0.2（座舱高 0.28），前脸只剩一道 0.06 的窗线，
    // 侧影就出来了斜挡风玻璃。
    // glass 预设的 envMapIntensity 是 1.8，在摄影棚环境里顶盖会把顶部柔光箱
    // 整个反射回来 —— 俯视时车顶是一块白板，像车上搭了块被子。
    // 压掉反射、加一点金属度，才是深色玻璃。
    const cabin = new THREE.Mesh(slopedBox(0.92, 0.28, 0.72, 0.2, 0.02), pbr(0x101c26, 'glass', { envMapIntensity: 0.7, metalness: 0.45, roughness: 0.16 }))
    cabin.position.set(-0.14, 0.65, 0)
    cabin.castShadow = true
    g.add(cabin)
    // 头灯 / 尾灯：贴在两个端面上、只探出 1cm，别让它像贴纸糊在车身侧面
    for (const [lx, c, wz] of [[0.943, 0xffe9c4, 0.26], [-0.943, 0xe2454f, 0.26], [-0.943, 0xe2454f, -0.26]]) {
      const lamp = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.06, 0.14), glow(0x1a2630, c, 0.45))
      lamp.position.set(lx, 0.38, wz)
      g.add(lamp)
    }
    // 侧裙：藏在两个轮子之间、比车身窄，只露出一点深色下沿
    const skirt = new THREE.Mesh(new THREE.BoxGeometry(1.1, 0.05, 0.78), pbr(0x1b2a36, 'rubber'))
    skirt.position.y = 0.185
    g.add(skirt)
    const wheelGeo = new THREE.CylinderGeometry(0.165, 0.165, 0.1, 14)
    const wheels = []
    for (const [wx, wz] of [[0.58, 0.37], [0.58, -0.37], [-0.58, 0.37], [-0.58, -0.37]]) {
      const wheel = new THREE.Mesh(wheelGeo, pbr(0x16202a, 'rubber'))
      wheel.rotation.x = Math.PI / 2
      wheel.position.set(wx, 0.165, wz)
      g.add(wheel)
      wheels.push(wheel)
    }
    // 会跑的车要靠它转轮子；轮子底面在 y = 0（半径 0.165 = 轮心高度），
    // 所以整组车只要放到 y = 0 就是贴地的，别再额外给 0.32 的离地量。
    g.userData.wheels = wheels
    g.add(contactShadow(1.05, 0.42, 0.02))
    return g
  }

  // ============================================================
  // 4b. 主干道车流：车是真的在跑
  // ============================================================
  // 车位里那两辆是"停着的"，路上这两辆是"跑着的"——沙盘里有动静才不像一张静态图。
  // 几个约束都是量出来的，改的时候别踩：
  //   · 车道只能取 z = 1.75（路面 1.15~2.35 的中线）。车宽 0.82 → 占 1.34~2.16，
  //     离北侧路灯（z 0.94~1.06）和南侧车位线（2.5）都留得下；
  //   · 车到场地边缘必须淡出再绕回起点，否则会在边界上"啪"地闪一下；
  //   · 淡入淡出要改材质透明度，而 pbr() 带缓存 —— 必须克隆，不然车位里的车会跟着一起变透明。
  const ROAD = { z: 1.75, x0: -12.4, x1: 12.55, fade: 1.5, speed: 1.15 }
  const ROAD_SPAN = ROAD.x1 - ROAD.x0
  const traffic = []

  function spawnTraffic(color, t) {
    const node = simpleCar(0, 0, ROAD.z, color)
    const mats = []
    node.traverse(o => {
      if (!o.material) return
      o.material = o.material.clone()
      o.material.transparent = true
      mats.push({ m: o.material, base: o.material.opacity })
    })
    node.position.x = ROAD.x0 + t * ROAD_SPAN
    node.visible = false
    root.add(node)
    traffic.push({ node, mats, t, wheels: node.userData.wheels || [] })
  }
  // 两辆同向：园区内部道路就一条车道，别硬塞双向
  spawnTraffic(0xeef4f8, 0)
  spawnTraffic(0x44586b, 0.52)

  const chLabel = createLabel(ACCENT.CHARGE)
  chLabel.sprite.position.set(LAYOUT.charge.x + 0.3, 3.05, LAYOUT.charge.z - 0.2)
  chLabel.draw('充电站', '-- MW', false)
  root.add(chLabel.sprite)

  // ============================================================
  // 5. 母线 + 并网点
  // ============================================================
  const busRoot = new THREE.Group()
  root.add(busRoot)
  const B = LAYOUT.bus
  const busLen = B.x1 - B.x0
  const busCx = (B.x0 + B.x1) / 2

  // 母线槽槽体
  const trunk = new THREE.Mesh(new THREE.BoxGeometry(busLen, 0.15, 0.5), pbr(0x22323f, 'darkMetal'))
  trunk.position.set(busCx, 0.075, B.z)
  trunk.receiveShadow = true
  busRoot.add(trunk)
  // 母线芯（发光）。芯子必须比槽体高出一截、又低于盖板顶面，
  // 才能从两片盖板的缝里看出"里头发光"；原来它整体埋在 0.16 高的槽体里，只从缝里露出一线黑。
  const busCore = new THREE.Mesh(new THREE.BoxGeometry(busLen - 0.2, 0.05, 0.2), glow(0x0a2433, 0x2bd6ff, 1.4))
  busCore.position.set(busCx, 0.145, B.z)
  busRoot.add(busCore)
  pulsers.push({ node: busCore, base: 1.4, amp: 0.4 })
  // 盖板：两片留一道 0.155 宽的缝，光只从缝里透出来。
  // 盖板必须用 darkMetal：paintedMetal 在这种摄影棚环境里会把朝上的面打成一片银白，
  // 结果是两条亮盖板夹一道黑缝，跟"漏光"的意图正好反过来。
  for (const dz of [-0.17, 0.17]) {
    const lid = new THREE.Mesh(new THREE.BoxGeometry(busLen, 0.03, 0.185), pbr(0x243544, 'darkMetal'))
    lid.position.set(busCx, 0.175, B.z + dz)
    lid.castShadow = true
    busRoot.add(lid)
  }
  // 中间接头：每隔 4 米一个比槽体略宽的法兰，母线才有"分段拼接"的工程感
  for (let x = B.x0 + 2.4; x < B.x1 - 1; x += 4.2) {
    const joint = new THREE.Mesh(new THREE.BoxGeometry(0.22, 0.26, 0.58), pbr(0x2b3d4b, 'matte'))
    joint.position.set(x, 0.13, B.z)
    busRoot.add(joint)
  }

  // 母线铭牌
  const busLabel = createLabel('#2bd6ff')
  busLabel.sprite.position.set(-3.6, 0.9, B.z + 1.6)
  busLabel.draw('低压母线', '-- MW', false)
  root.add(busLabel.sprite)

  // ---- 并网点：变压器 + 门架 + 出线 ----
  const pccRoot = new THREE.Group()
  pccRoot.position.set(LAYOUT.pcc.x, 0, LAYOUT.pcc.z)
  busRoot.add(pccRoot)

  // 箱体：原来用灰绿（0x5f7a6c），远看就是个绿色垃圾箱。
  // 真实配电变压器是深灰蓝的油箱 + 一排白色瓷套管 + 侧挂散热片组。
  const xfmr = new THREE.Mesh(new THREE.BoxGeometry(1.16, 1.05, 0.92), pbr(0x3b4a58, 'paintedMetal'))
  xfmr.position.set(0, 0.56, 0)
  xfmr.castShadow = true
  pccRoot.add(xfmr)
  // 底座
  const xfmrBase = new THREE.Mesh(new THREE.BoxGeometry(1.26, 0.14, 1.02), pbr(0x1b2732, 'darkMetal'))
  xfmrBase.position.set(0, 0.07, 0)
  pccRoot.add(xfmrBase)
  // 散热片：成组挂在两侧（±z），不是插在箱体里当竖条纹
  for (const dz of [-0.49, 0.49]) {
    for (let i = 0; i < 6; i++) {
      const fin = new THREE.Mesh(new THREE.BoxGeometry(0.09, 0.78, 0.06), pbr(0x2f3d49, 'paintedMetal'))
      fin.position.set(-0.45 + i * 0.18, 0.56, dz)
      pccRoot.add(fin)
    }
  }
  const xfmrTop = new THREE.Mesh(new THREE.BoxGeometry(1.2, 0.08, 0.96), pbr(0x2a3742, 'darkMetal'))
  xfmrTop.position.set(0, 1.12, 0)
  pccRoot.add(xfmrTop)
  // 油枕：顶部横置的圆筒，变压器最有辨识度的一件
  const tank = new THREE.Mesh(new THREE.CylinderGeometry(0.12, 0.12, 0.62, 14), pbr(0x44545f, 'paintedMetal'))
  tank.rotation.z = Math.PI / 2
  tank.position.set(-0.1, 1.33, -0.3)
  pccRoot.add(tank)
  // 三相瓷套管：白瓷柱 + 顶部金具
  for (let i = 0; i < 3; i++) {
    const bush = new THREE.Mesh(new THREE.CylinderGeometry(0.048, 0.062, 0.46, 10), pbr(0xc9d6de, 'acrylic'))
    bush.position.set(-0.32 + i * 0.32, 1.4, 0.16)
    bush.castShadow = true
    pccRoot.add(bush)
    for (let k = 0; k < 3; k++) {
      const shed = new THREE.Mesh(new THREE.CylinderGeometry(0.085, 0.085, 0.022, 10), pbr(0xb3c2cc, 'acrylic'))
      shed.position.set(-0.32 + i * 0.32, 1.26 + k * 0.11, 0.16)
      pccRoot.add(shed)
    }
    const cap = new THREE.Mesh(new THREE.CylinderGeometry(0.03, 0.03, 0.08, 8), pbr(0x8d9aa4, 'metal'))
    cap.position.set(-0.32 + i * 0.32, 1.66, 0.16)
    pccRoot.add(cap)
  }

  // 门架：两根立柱 + 横梁 + 三只绝缘子
  const mastMat = pbr(0x8b98a4, 'brushed')
  for (const dz of [-0.75, 0.75]) {
    const mast = new THREE.Mesh(new THREE.CylinderGeometry(0.07, 0.09, 3.2, 10), mastMat)
    mast.position.set(0.95, 1.6, dz)
    mast.castShadow = true
    pccRoot.add(mast)
  }
  const beam = new THREE.Mesh(new THREE.BoxGeometry(0.1, 0.1, 1.7), mastMat)
  beam.position.set(0.95, 3.2, 0)
  pccRoot.add(beam)
  for (let i = 0; i < 3; i++) {
    const ins = new THREE.Mesh(new THREE.CylinderGeometry(0.06, 0.07, 0.24, 8), pbr(0xd8e2ea, 'acrylic'))
    ins.position.set(0.95, 3.05, -0.55 + i * 0.55)
    pccRoot.add(ins)
  }
  // 出线：三根往场外走的高压线
  for (let i = 0; i < 3; i++) {
    const z = -0.55 + i * 0.55
    const curve = new THREE.CatmullRomCurve3([
      new THREE.Vector3(0.95, 3.05, z),
      new THREE.Vector3(3.2, 2.55, z * 1.2),
      new THREE.Vector3(6.6, 1.9, z * 1.4),
      new THREE.Vector3(9.5, 1.5, z * 1.6),
    ])
    const line = new THREE.Mesh(new THREE.TubeGeometry(curve, 44, 0.034, 7, false), pbr(0x1e2e3a, 'rubber'))
    pccRoot.add(line)
  }
  // 套管跳线：三只瓷套管顶端用软跳线接到门架横梁。
  // 原来套管是光杆立着的，上面什么都没接——一台变压器不可能有接不出去的出线，
  // 少了这三根线，套管就成了三根白色塑料柱。
  const jumperMat = pbr(0x1e2e3a, 'rubber')
  for (let i = 0; i < 3; i++) {
    const bx = -0.32 + i * 0.32
    const tz = -0.55 + i * 0.55
    const curve = new THREE.CatmullRomCurve3([
      new THREE.Vector3(bx, 1.7, 0.16),
      new THREE.Vector3(bx + 0.14, 2.4, 0.2),
      new THREE.Vector3(0.52, 2.88, tz * 0.55),
      new THREE.Vector3(0.95, 3.04, tz),
    ], false, 'centripetal')
    const wire = new THREE.Mesh(new THREE.TubeGeometry(curve, 30, 0.018, 6, false), jumperMat)
    pccRoot.add(wire)
  }
  pccRoot.add(glowPad(1.6, 0x2bd6ff, 0.16, 0.016))

  const pccLabel = createLabel('#2bd6ff')
  pccLabel.sprite.position.set(LAYOUT.pcc.x, 3.75, LAYOUT.pcc.z + 1.5)
  pccLabel.draw('并网点 PCC', '-- MW', false)
  root.add(pccLabel.sprite)

  // ============================================================
  // 6. 接引馈线：母线 → 四类资源
  // ============================================================
  const FEEDER_MAT = pbr(0x23384a, 'darkMetal')

  function addFeeder({ fromX, toX, toZ, toY, color, path = null, post = true }) {
    // 默认是"出母线 → 抬到 0.5 米 → 横到设备上方 → 落到接线箱"。
    // 充电站那条要跨主干道（路面上现在有车在跑），必须走高架，因此允许传 path 覆盖折线。
    const pts = path
      ? path.map(p => new THREE.Vector3(p[0], p[1], p[2]))
      : [
        new THREE.Vector3(fromX, 0.16, B.z),
        new THREE.Vector3(fromX, 0.5, B.z),
        new THREE.Vector3(fromX, 0.5, toZ),
        new THREE.Vector3(toX, 0.5, toZ),
        new THREE.Vector3(toX, Math.max(toY, 0.5), toZ),
      ]
    // 去掉重复点（toX 与 fromX 相同、或 toZ 与 B.z 相同时）
    const cleaned = pts.filter((p, i) => i === 0 || p.distanceTo(pts[i - 1]) > 0.02)
    const curve = new THREE.CatmullRomCurve3(roundedPath(cleaned, 0.26, 8), false, 'centripetal')
    const tube = new THREE.Mesh(new THREE.TubeGeometry(curve, 96, 0.055, 8, false), FEEDER_MAT)
    root.add(tube)

    // 母线接头端子。原来用 paintedMetal/darkMetal，金属度高，正对主光的那一面反光直接过曝成白块，
    // 看着像一块泡沫塑料贴在线槽上——改成 matte（近乎无金属）就压住了。
    const node = new THREE.Mesh(new THREE.BoxGeometry(0.34, 0.2, 0.5), pbr(0x33495c, 'matte'))
    node.position.set(fromX, 0.16, B.z)
    root.add(node)

    // 拐点立柱：馈线从母线横穿到设备上方再下落，中间那一段本来是悬空的，
    // 不给根柱子托着，看起来就是一根飘在空中的发光线。
    if (post && Math.abs(toZ - B.z) > 0.9) {
      // 立柱做成直的方杆 + 底板。原来是一根下粗上细的圆柱，
      // 在近景里就是一个插在地上的锥形尖，颜色又被主光打成米白，像根蜡。
      const post = new THREE.Mesh(new THREE.BoxGeometry(0.075, 0.5, 0.075), pbr(0x2b3f4d, 'matte'))
      post.position.set(fromX, 0.25, toZ)
      post.castShadow = true
      root.add(post)
      const foot = new THREE.Mesh(new THREE.BoxGeometry(0.17, 0.03, 0.17), pbr(0x22323f, 'matte'))
      foot.position.set(fromX, 0.015, toZ)
      root.add(foot)
      const clamp = new THREE.Mesh(new THREE.BoxGeometry(0.13, 0.07, 0.13), pbr(0x33495c, 'matte'))
      clamp.position.set(fromX, 0.5, toZ)
      root.add(clamp)
    }

    // 末端接线箱：馈线不能凭空断在半空，要有个"进柜"的落点
    const tail = cleaned[cleaned.length - 1]
    const terminal = new THREE.Mesh(new THREE.BoxGeometry(0.34, 0.42, 0.22), pbr(0x3a5266, 'matte'))
    terminal.position.set(tail.x, tail.y - 0.1, tail.z + 0.06)
    root.add(terminal)
    // 落地穿管：接线箱离地一米多的时候，下面得有一根管子接着
    if (tail.y > 0.6) {
      const drop = new THREE.Mesh(new THREE.CylinderGeometry(0.032, 0.032, tail.y - 0.3, 6), pbr(0x24384a, 'darkMetal'))
      drop.position.set(tail.x, (tail.y - 0.3) / 2, tail.z + 0.06)
      root.add(drop)
    }
    const led = new THREE.Mesh(new THREE.PlaneGeometry(0.12, 0.06), glow(0x102a38, color, 1.6))
    led.position.set(tail.x, tail.y + 0.02, tail.z + 0.175)
    root.add(led)

    const dots = []
    for (let i = 0; i < 3; i++) {
      const d = flowDot(color)
      root.add(d)
      dots.push({ sprite: d, t: i / 3 })
    }
    const f = { curve, dots, dir: 1, active: true }
    feeders.push(f)
    return f
  }

  // 空调：从楼体正面接进机房
  addFeeder({
    fromX: -7.6, toX: -7.0, toZ: LAYOUT.tower.z + T.d / 2 + 0.15, toY: 1.3, color: 0xf5a44a,
  })
  // 光伏：从楼体正面爬到屋顶（走立面桥架）
  addFeeder({
    fromX: -4.3, toX: -4.0, toZ: LAYOUT.tower.z + T.d / 2 + 0.15, toY: T.h + 0.2, color: 0xf2d05a,
  })
  // 储能：接储能区
  addFeeder({
    fromX: 4.6, toX: 4.6, toZ: LAYOUT.storage.z + 0.9, toY: 1.0, color: 0x45d3a0,
  })
  // 充电站：这条馈线必须横穿主干道，而主干道上现在有车在跑。
  // 原来它从母线出来贴着 0.5 米高横穿路面、拐点立柱正好戳在车道正中——
  // 车开过来就是"撞杆 + 电缆穿车窗"。改成跨路桥架：
  // 路面两侧各立一根 1.96 米的矮杆，电缆在 2.06 米高跨过去，再从东侧落进配电箱。
  for (const mz of [0.78, 2.3]) {
    const mast = new THREE.Mesh(new THREE.BoxGeometry(0.085, 1.96, 0.085), pbr(0x2b3f4d, 'matte'))
    mast.position.set(9.3, 0.98, mz)
    mast.castShadow = true
    root.add(mast)
    const cap = new THREE.Mesh(new THREE.BoxGeometry(0.15, 0.04, 0.15), pbr(0x33495c, 'matte'))
    cap.position.set(9.3, 1.94, mz)
    root.add(cap)
  }
  addFeeder({
    fromX: 9.3, toX: 9.3, toZ: 2.52, toY: 1.26, color: 0x5aa9f0, post: false,
    path: [
      [9.3, 0.16, B.z],
      [9.3, 0.5, B.z],
      [9.3, 0.66, 0.78],
      [9.3, 2.06, 0.78],
      [9.3, 2.06, 2.3],
      [9.3, 1.26, 2.52],
    ],
  })

  // 并网点接入母线（母线右端到变压器）
  const pccCurve = new THREE.CatmullRomCurve3(roundedPath([
    new THREE.Vector3(B.x1 - 0.2, 0.16, B.z),
    new THREE.Vector3(B.x1 + 0.3, 0.3, B.z),
    new THREE.Vector3(LAYOUT.pcc.x - 0.4, 0.85, B.z),
    new THREE.Vector3(LAYOUT.pcc.x, 0.85, B.z),
  ], 0.2, 6), false, 'centripetal')
  const pccCable = new THREE.Mesh(new THREE.TubeGeometry(pccCurve, 40, 0.05, 8, false), pbr(0x2a4258, 'darkMetal'))
  root.add(pccCable)
  const pccDots = []
  for (let i = 0; i < 3; i++) {
    const d = flowDot(0x2bd6ff)
    root.add(d)
    pccDots.push({ sprite: d, t: i / 3 })
  }
  feeders.push({ curve: pccCurve, dots: pccDots, dir: -1, active: true, isPcc: true })

  // ============================================================
  // 场地绿化与路灯：前景那一大片空地不填点东西，沙盘会显得没做完。
  // 这些是纯装饰，不挂实体，点不到。
  // ============================================================
  const dressing = new THREE.Group()
  root.add(dressing)

  const hedgeMat = pbr(0x1d4438, 'matte')
  // 西侧那道绿篱原来是一整条 6.2 米长、横跨 z -1.9~4.3，
  // 正好把主干道（1.15~2.35）堵死 —— 路面画到这儿就一头撞进绿篱里。
  // 拆成两段、中间留 1.6 米的道口，车道才通得出去。
  ;[[-6.4, 7.5, 5.2, 0.55], [-0.4, 8.0, 4.6, 0.55], [5.6, 7.7, 3.4, 0.55],
    [-11.4, -0.45, 0.55, 2.9], [-11.4, 3.45, 0.55, 1.7], [-11.4, -4.6, 0.55, 3.2],
    [11.9, 6.2, 0.55, 3.4]].forEach(([x, z, w, d]) => {
    const hedge = new THREE.Mesh(new THREE.BoxGeometry(w, 0.34, d), hedgeMat)
    hedge.position.set(x, 0.17, z)
    hedge.castShadow = true
    hedge.receiveShadow = true
    dressing.add(hedge)
  })

  function streetLamp(x, z) {
    const g = new THREE.Group()
    g.position.set(x, 0, z)
    const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.045, 0.06, 2.1, 8), pbr(0x4a5c6b, 'brushed'))
    pole.position.y = 1.05
    pole.castShadow = true
    g.add(pole)
    const head = new THREE.Mesh(new THREE.BoxGeometry(0.36, 0.07, 0.17), glow(0x22333f, 0xffd9a0, 1.6))
    head.position.set(0.15, 2.16, 0)
    g.add(head)
    g.add(glowPad(0.85, 0xffd9a0, 0.14, 0.02))
    return g
  }
  ;[[-9.8, 1.0], [-3.2, 1.0], [2.6, 1.0], [-9.8, 5.6], [-3.2, 5.6]].forEach(([x, z]) => dressing.add(streetLamp(x, z)))

  // ============================================================
  // 实体表：射线拾取后按这个结构出详情
  // ============================================================
  function makeEntity(cfg) {
    const entity = {
      id: cfg.id,
      type: cfg.type,
      name: cfg.name,
      root: cfg.root,
      focus: cfg.focus || new THREE.Vector3(),
      label: cfg.label || null,
      state: {},
      selected: false,
      apply() {},
      ...cfg.extra,
    }
    cfg.root.traverse(o => { o.userData.entity = entity })

    // 受控光环：参与本次调控的资源，脚下常亮一圈资源本色的圆角描边。
    // 这是"下发完一眼看得出谁在动"的关键，不能只靠标签上的两个字。
    const ringSize = cfg.ringSize
    let ring = null
    let ringMatCtrl = null
    if (ringSize) {
      ringMatCtrl = new THREE.MeshBasicMaterial({
        color: ACCENT[cfg.type] || '#7fe3ff',
        transparent: true,
        opacity: 0,
        side: THREE.DoubleSide,
        depthWrite: false,
      })
      ring = new THREE.Mesh(outlineRect(ringSize[0], ringSize[1], 0.13, 0.5), ringMatCtrl)
      ring.position.set(cfg.root.position.x, 0.026, cfg.root.position.z)
      ring.visible = false
      ring.raycast = () => {}
      root.add(ring)
    }
    entity.ctrlRing = ring
    entity.ctrlMat = ringMatCtrl

    // 把 apply 包一层：实体自己只管业务字段，光环统一在这里跟着 ctrl 走
    const baseApply = entity.apply
    entity.apply = function (state) {
      baseApply.call(entity, state)
      if (ring) ring.visible = !!(state && state.ctrl)
    }

    entities.push(entity)
    return entity
  }

  const acEntity = makeEntity({
    id: 'ac',
    type: 'LOAD',
    ringSize: [9.2, 7.8],
    name: '中央空调',
    root: acRoot,
    focus: new THREE.Vector3(T.x, 2.2, T.z + 1.5),
    label: { widget: acLabel, title: '中央空调机房' },
    extra: {
      apply(state) {
        this.state = state
        acLabel.draw('中央空调机房', state.ctrl ? `${state.setpoint}℃ 受控` : `${state.setpoint}℃`, state.ctrl)
        acRoot.userData.fanSpeed = state.run ? 6.5 : 0
      },
    },
  })

  const pvEntity = makeEntity({
    id: 'pv',
    type: 'PV',
    ringSize: [4.8, 4.0],
    name: '屋顶光伏',
    root: pvRoot,
    focus: new THREE.Vector3(T.x, T.h + 0.8, T.z),
    label: { widget: pvLabel, title: '屋顶光伏' },
    extra: {
      apply(state) {
        this.state = state
        pvLabel.draw('屋顶光伏', `${state.powerMw.toFixed(3)} MW`, state.ctrl)
        pvGlow.material.emissiveIntensity = 0.6 + Math.min(2.2, state.powerMw * 3)
      },
    },
  })

  const stEntity = makeEntity({
    id: 'storage',
    type: 'STORAGE',
    ringSize: [7.6, 2.8],
    name: '储能集装箱',
    root: storeRoot,
    focus: new THREE.Vector3(LAYOUT.storage.x + 0.2, 1.2, LAYOUT.storage.z + 1.4),
    label: { widget: stLabel, title: '储能集装箱' },
    extra: {
      apply(state) {
        this.state = state
        const soc = Math.max(0, Math.min(100, state.socPct))
        // SOC 条按百分比缩，并且从底部往上长（scale 以中心缩放，所以位置要跟着挪）
        socBars.forEach(bar => {
          const k = Math.max(0.04, soc / 100)
          bar.fill.scale.y = k
          bar.fill.position.y = bar.bg.position.y - bar.h / 2 + (bar.h * k) / 2
          const col = soc < 20 ? 0xff6b74 : soc < 45 ? 0xf5bb65 : 0x45d3a0
          bar.mat.color.setHex(col)
          bar.mat.emissive.setHex(col)
        })
        const mode = state.powerMw > 0.005 ? '放电' : state.powerMw < -0.005 ? '充电' : '待机'
        const lampColor = mode === '放电' ? 0xe2454f : mode === '充电' ? 0x36b98a : 0x3d5a68
        statusLights.forEach(l => {
          l.material.color.setHex(lampColor)
          l.material.emissive.setHex(lampColor)
        })
        stLabel.draw('储能集装箱', `SOC ${soc.toFixed(0)}% · ${mode}`, state.ctrl)
      },
    },
  })

  const chEntity = makeEntity({
    id: 'charge',
    type: 'CHARGE',
    ringSize: [7.4, 4.4],
    name: '充电站',
    root: chargeRoot,
    focus: new THREE.Vector3(LAYOUT.charge.x, 1.0, LAYOUT.charge.z),
    label: { widget: chLabel, title: '充电站' },
    extra: {
      apply(state) {
        this.state = state
        chLabel.draw('充电站', `${state.powerMw.toFixed(3)} MW`, state.ctrl)
        pileScreens.forEach((s, i) => {
          // 屏幕亮度和"在用桩数"挂钩：功率越高，亮的桩越多
          const on = state.powerMw > 0.02 + i * 0.06
          s.material.emissiveIntensity = on ? 1.15 : 0.32
        })
      },
    },
  })

  // 母线 / 并网点也可以点，详情里看平衡
  const busEntity = makeEntity({
    id: 'bus',
    type: 'BUS',
    name: '低压母线 / 并网点',
    root: busRoot,
    focus: new THREE.Vector3(2.0, 1.0, B.z + 1.0),
    label: { widget: busLabel, title: '低压母线' },
    extra: {
      apply(state) {
        this.state = state
        busLabel.draw('低压母线', `${state.balance >= 0 ? '+' : ''}${state.balance.toFixed(3)} MW`, false)
        pccLabel.draw('并网点 PCC', `${state.balance >= 0 ? '外送' : '受电'} ${Math.abs(state.balance).toFixed(3)} MW`, false)
      },
    },
  })

  // ---------------- 每帧动画 ----------------
  let time = 0
  function update(dt) {
    time += dt
    // 冷却塔 / 屋顶风机：运行转速跟空调开机状态挂钩，停机时只做怠速抖动
    const acRun = acEntity.state.run ? 1 : 0
    for (const f of fans) {
      f.node.rotation.y += dt * f.rate * (0.18 + acRun * 0.82)
    }

    // 流光点：方向代表潮流方向，速度代表"这条支路通不通"
    for (const f of feeders) {
      const speed = 0.26
      for (const d of f.dots) {
        if (f.active) d.t += dt * speed * f.dir
        d.t = ((d.t % 1) + 1) % 1
        const p = f.curve.getPointAt(d.t)
        d.sprite.position.copy(p)
        d.sprite.visible = f.active
        d.sprite.material.opacity = 0.5 + 0.35 * Math.sin(time * 4 + d.t * 8)
      }
    }

    // 车流：沿主干道匀速通过。两端各留 1.5 米淡入淡出，
    // 车是"开出园区/从道口进来"，而不是在边界上凭空闪现。
    for (const c of traffic) {
      c.t = (c.t + (dt * ROAD.speed) / ROAD_SPAN) % 1
      const x = ROAD.x0 + c.t * ROAD_SPAN
      c.node.position.x = x
      const a = Math.max(0, Math.min(1, Math.min(x - ROAD.x0, ROAD.x1 - x) / ROAD.fade))
      c.node.visible = a > 0.015
      for (const it of c.mats) it.m.opacity = it.base * a
      // 轮子按线速度滚。轮子是沿 x 转了 90° 的圆柱，它的局部 Y 轴就是轮轴，
      // 所以 rotateY 转的是"绕轴自转"，不会把轮子翻过来。
      for (const w of c.wheels) w.rotateY((-dt * ROAD.speed) / 0.165)
    }

    // 受控光环呼吸：参与调控的资源脚下那一圈一直起伏
    for (const e of entities) {
      if (e.ctrlRing && e.ctrlRing.visible) {
        e.ctrlMat.opacity = 0.34 + 0.16 * (0.5 + 0.5 * Math.sin(time * 2.4))
      }
    }

    // 母线呼吸
    for (const p of pulsers) {
      p.node.material.emissiveIntensity = p.base + Math.sin(time * 1.6) * p.amp
    }
  }

  return {
    root,
    entities,
    feeders,
    update,
    setFeederDir(index, dir) {
      const f = feeders[index]
      if (f) f.dir = dir === 0 ? 1 : dir
      if (f) f.active = dir !== 0
    },
  }
}
