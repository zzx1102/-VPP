// ============================================================
// 沙盘工作台：台面主体、控制面板、线槽、走线架、护栏与地脚
// 围绕中心沙盘布置底板，强化真实实验室工作台氛围，衬托设备主体。
// ============================================================
import * as THREE from 'three'
import { pbr, glow } from './materials.js'

const BENCH_W = 22
const BENCH_D = 15

function addBox(group, w, h, d, x, y, z, material, { cast = false, receive = true } = {}) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material)
  mesh.position.set(x, y, z)
  mesh.castShadow = cast
  mesh.receiveShadow = receive
  group.add(mesh)
  return mesh
}

function addCyl(group, rTop, rBot, h, x, y, z, material, { cast = false, radial = 10 } = {}) {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(rTop, rBot, h, radial), material)
  mesh.position.set(x, y, z)
  mesh.castShadow = cast
  mesh.receiveShadow = true
  group.add(mesh)
  return mesh
}

function makeLabelSprite(text, color = '#9fd4ef') {
  const canvas = document.createElement('canvas')
  canvas.width = 512
  canvas.height = 96
  const ctx = canvas.getContext('2d')
  ctx.clearRect(0, 0, 512, 96)
  ctx.fillStyle = 'rgba(8, 28, 48, 0.72)'
  ctx.strokeStyle = 'rgba(79, 185, 221, 0.55)'
  ctx.lineWidth = 3
  roundRect(ctx, 8, 12, 496, 72, 12)
  ctx.fill()
  ctx.stroke()
  ctx.font = 'bold 36px "Microsoft YaHei", "PingFang SC", sans-serif'
  ctx.fillStyle = color
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(text, 256, 48)
  const tex = new THREE.CanvasTexture(canvas)
  tex.colorSpace = THREE.SRGBColorSpace
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: tex,
    transparent: true,
    depthWrite: false,
  }))
  sprite.scale.set(2.8, 0.52, 1)
  return sprite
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

function buildBackPanel(group, mats) {
  // 铝型材框架：工作台后方立柱 + 顶部横梁
  addBox(group, BENCH_W + 0.6, 3.2, 0.12, 0, 1.55, -BENCH_D / 2 - 0.28, mats.panel, { cast: true })
  addBox(group, BENCH_W + 0.8, 0.18, 0.22, 0, 0.12, -BENCH_D / 2 - 0.28, mats.darkMetal)
  // 顶盖原来是 mats.aluminum（metalness 0.95 的近镜面），在摄影棚环境贴图下
  // 会沿整条横梁反射出一条青色到黄绿的亮带，像一根发光的灯管横在背景上。
  // 换成缎面铝（低金属度 + 较高粗糙度），高光被打散，才像阳极氧化型材。
  addBox(group, BENCH_W + 0.8, 0.12, 0.18, 0, 3.12, -BENCH_D / 2 - 0.28, mats.satin)

  // 背部挡板（遮挡飞线，兼作后景）
  const peg = new THREE.InstancedMesh(
    new THREE.CircleGeometry(0.035, 8),
    new THREE.MeshBasicMaterial({ color: 0x2a6f8e, transparent: true, opacity: 0.55 }),
    14 * 6
  )
  peg.instanceMatrix.setUsage(THREE.StaticDrawUsage)
  const dummy = new THREE.Object3D()
  let i = 0
  for (let row = 0; row < 6; row++) {
    for (let col = 0; col < 14; col++) {
      dummy.position.set(-9.5 + col * 1.45, 0.7 + row * 0.42, -BENCH_D / 2 - 0.21)
      dummy.rotation.x = 0
      dummy.updateMatrix()
      peg.setMatrixAt(i++, dummy.matrix)
    }
  }
  peg.instanceMatrix.needsUpdate = true
  group.add(peg)

  // 台架横梁
  addBox(group, BENCH_W - 1.2, 0.08, 0.28, 0, 2.35, -BENCH_D / 2 - 0.08, mats.satin)
  addBox(group, BENCH_W - 1.2, 0.05, 0.22, 0, 2.28, -BENCH_D / 2 - 0.08, mats.darkMetal)

  // 原「台架内几条预留走线」已删除：4 根 19.6 米长、半径 0.022 的彩色圆柱，
  // 横在 2.32 米高的空中（并不是躺在后面那条线槽里），距相机 20 多米时每根
  // 只占 1 个像素，红/蓝/黄/绿四色叠在一起经 Bloom 一糊，就变成背景上那条
  // 青色渐变到黄绿的发光横条 —— 一直以为是什么灯带，其实是这四根"装饰线"。
}

function buildLegsAndSkirt(group, mats) {
  // 裙板与地脚：把整体抬高，避免台面直接贴地
  addBox(group, BENCH_W + 0.5, 0.9, 0.14, 0, -0.72, BENCH_D / 2 + 0.05, mats.darkMetal)
  addBox(group, BENCH_W + 0.5, 0.9, 0.14, 0, -0.72, -BENCH_D / 2 - 0.05, mats.darkMetal)
  addBox(group, 0.14, 0.9, BENCH_D, -BENCH_W / 2 - 0.05, -0.72, 0, mats.darkMetal)
  addBox(group, 0.14, 0.9, BENCH_D, BENCH_W / 2 + 0.05, -0.72, 0, mats.darkMetal)

  const posts = [
    [-BENCH_W / 2 - 0.15, -BENCH_D / 2 - 0.15],
    [BENCH_W / 2 + 0.15, -BENCH_D / 2 - 0.15],
    [-BENCH_W / 2 - 0.15, BENCH_D / 2 + 0.15],
    [BENCH_W / 2 + 0.15, BENCH_D / 2 + 0.15],
  ]
  for (const [x, z] of posts) {
    addBox(group, 0.22, 3.4, 0.22, x, 1.3, z, mats.satin, { cast: true })
    // 立柱内藏走线槽
    addBox(group, 0.04, 3.2, 0.04, x + 0.1, 1.3, z + 0.1, mats.accent)
  }

  // 顶部纵向铝型材已并入 buildOverheadRail 的 U 形框架（原来这里 y=2.95 与那边
  // y=3.0 两根横梁重叠，肉眼可见 z-fighting 闪边）
}

function buildOverheadRail(group, mats) {
  // 顶部框架：只做"从后立柱延伸出来的 U 形横梁"，贴着立柱顶（y≈3.0）。
  //
  // 原先这里有两条横跨整个台面的悬空横梁（y=3.45, z=-1.2 / z=2.4）+ 两条灯管。
  // 它们在透视里正好从设备区上方横穿过去，还把器件挡住了，读起来就是"画面中间
  // 有两根莫名其妙的亮棍"，是整张图最割裂的地方。现在横梁只沿 Z 走两侧，
  // 横跨方向只留后面一根（和背板顶盖重合），不再从设备前面穿过。
  const topY = 3.0
  for (const side of [-1, 1]) {
    addBox(group, 0.14, 0.14, BENCH_D + 0.3, side * (BENCH_W / 2 + 0.15), topY, 0, mats.satin, { cast: true })
  }
  addBox(group, BENCH_W + 0.5, 0.14, 0.14, 0, topY, -BENCH_D / 2 - 0.15, mats.satin, { cast: true })

  // 原 PointLight 已移除：它按距离平方衰减，在台面上烧出一块边缘发硬的椭圆光斑，
  // 是画面里最脏的部分。台面主光改由平行光 + 环境贴图承担。
}

function buildSideShelf(group, mats, side = -1) {
  const x = side * (BENCH_W / 2 + 1.15)
  // 层板
  addBox(group, 1.6, 0.1, 4.2, x, 0.55, -2.2, mats.panel, { cast: true })
  addBox(group, 1.6, 0.1, 4.2, x, 1.35, -2.2, mats.panel, { cast: true })
  addBox(group, 1.5, 1.9, 0.08, x, 1.0, -4.25, mats.darkMetal)
  addBox(group, 0.08, 1.9, 4.2, x - side * 0.76, 1.0, -2.2, mats.darkMetal)

  // 收纳盒 / 仪表箱
  const boxes = [
    { y: 0.72, z: -3.4, color: 0xc45c26, w: 0.7, h: 0.28, d: 0.45 },
    { y: 0.72, z: -2.5, color: 0x2d6a4f, w: 0.55, h: 0.28, d: 0.4 },
    { y: 1.52, z: -3.2, color: 0x1d3557, w: 0.8, h: 0.22, d: 0.5 },
    { y: 1.52, z: -2.3, color: 0x457b9d, w: 0.5, h: 0.22, d: 0.35 },
  ]
  for (const b of boxes) {
    addBox(group, b.w, b.h, b.d, x, b.y, b.z, pbr(b.color, 'plastic'), { cast: true })
  }

  // 线轴
  const spool = new THREE.Mesh(
    new THREE.TorusGeometry(0.22, 0.08, 8, 16),
    pbr(0xb91c1c, 'rubber')
  )
  spool.position.set(x, 0.85, -1.5)
  spool.rotation.x = Math.PI / 2
  spool.castShadow = true
  group.add(spool)

  // 状态指示灯
  addCyl(group, 0.04, 0.04, 0.04, x, 1.92, -4.15, glow(0x22c55e, 0x22c55e, 1.8), { cast: false, radial: 8 })
}

function buildFrontTray(group, mats) {
  // 台面前沿挡边，防止小件掉落
  addBox(group, BENCH_W - 1.5, 0.12, 0.35, 0, 0.08, BENCH_D / 2 - 0.35, mats.brushed)
  addBox(group, BENCH_W - 2, 0.06, 0.22, 0, 0.16, BENCH_D / 2 - 0.35, mats.darkMetal)

  // 治具板本体
  addBox(group, 3.2, 0.18, 0.32, -5.5, 0.28, BENCH_D / 2 - 0.35, mats.plastic, { cast: true })
  for (let i = 0; i < 5; i++) {
    addBox(group, 0.28, 0.04, 0.18, -6.7 + i * 0.55, 0.38, BENCH_D / 2 - 0.35, mats.darkMetal)
  }
  addCyl(group, 0.035, 0.035, 0.05, -4.1, 0.4, BENCH_D / 2 - 0.35, glow(0xf59e0b, 0xf59e0b, 1.2), { radial: 8 })
}

function buildZoneMarkers(group) {
  const zones = [
    { text: '网关 / OLED', x: -4.2, color: '#5ec8e0' },
    { text: 'PWM / MOS', x: 1.2, color: '#7eb8e8' },
    { text: '终端器件', x: 6.4, color: '#4fd0b8' },
  ]
  for (const z of zones) {
    const sprite = makeLabelSprite(z.text, z.color)
    // 区域名原来贴在台面最里侧（z=-6.65），投影出来正好和最后一排设备的名称标签
    // 叠在同一高度，一片乱码似的挤在背板前。挪到最前沿的空地上，既当"地贴分区牌"，
    // 也不跟设备标签打架。
    sprite.position.set(z.x, 0.34, BENCH_D / 2 - 1.45)
    group.add(sprite)
  }
}

function buildCornerInstruments(group, mats) {
  // 左前角：调试示波器 / 仪表台
  const x = -BENCH_W / 2 + 1.4
  const z = BENCH_D / 2 - 1.6
  addBox(group, 1.4, 0.7, 0.9, x, 0.45, z, mats.panel, { cast: true })
  addBox(group, 1.1, 0.45, 0.08, x, 0.72, z - 0.35, glow(0x0a1628, 0x38bdf8, 0.55))
  // 旋钮
  for (let i = 0; i < 3; i++) {
    addCyl(group, 0.05, 0.05, 0.06, x - 0.35 + i * 0.3, 0.82, z + 0.2, mats.aluminum, { radial: 8 })
  }

  // 右前角：小型物料架
  const rx = BENCH_W / 2 - 1.5
  addBox(group, 1.2, 1.1, 0.45, rx, 0.65, z, mats.darkMetal, { cast: true })
  addBox(group, 0.9, 0.7, 0.04, rx, 0.7, z + 0.24, mats.panel)
  for (let i = 0; i < 4; i++) {
    addBox(group, 0.7, 0.06, 0.03, rx, 0.95 - i * 0.14, z + 0.27, pbr(0x334155, 'matte'))
  }
  addCyl(group, 0.04, 0.04, 0.04, rx + 0.35, 1.12, z + 0.24, glow(0x22c55e, 0x22c55e, 2), { radial: 8 })
}

export function createWorkbench() {
  const group = new THREE.Group()
  group.name = 'workbench'

  const mats = {
    panel: pbr(0x1a3348, 'paintedMetal'),
    darkMetal: pbr(0x122536, 'darkMetal'),
    aluminum: pbr(0x8aa4b5, 'brushed'),
    // 立柱专用深色铝：原来的亮银 0x8aa4b5 在深色场景里只剩两根白杠，
    // 台面下方全黑时看着像悬空的白棍，压暗后才有"落地支撑"的感觉
    frame: pbr(0x3f5a70, 'brushed'),
    brushed: pbr(0x5b7388, 'brushed'),
    // 缎面铝：金属度压到 0.45、粗糙度提到 0.62，专门给横跨整个背景的长条构件用。
    // 长条 + 高金属度 + 低粗糙度 = 沿构件反射出一条刺眼的亮带，必须避免。
    satin: pbr(0x415a6b, 'brushed', { metalness: 0.45, roughness: 0.62, envMapIntensity: 0.85 }),
    plastic: pbr(0x1e293b, 'plastic'),
    accent: glow(0x4eb9dd, 0x4eb9dd, 0.85),
  }

  buildLegsAndSkirt(group, mats)
  buildBackPanel(group, mats)
  buildOverheadRail(group, mats)
  // 左右货架（buildSideShelf）已停用：两块深色平板悬在台面外侧，只添噪点不添信息
  buildFrontTray(group, mats)
  buildZoneMarkers(group)
  buildCornerInstruments(group, mats)

  // 台面边缘微光灯带（朝向前方）
  const edgeGlow = glow(0x14303f, 0x38bdf8, 0.16)
  const frontGlow = addBox(group, BENCH_W - 0.4, 0.03, 0.06, 0, 0.02, BENCH_D / 2 - 0.02, edgeGlow)
  const backGlow = addBox(group, BENCH_W - 0.4, 0.03, 0.06, 0, 0.02, -BENCH_D / 2 + 0.02, edgeGlow)

  return {
    group,
    update(dt) {
      const pulse = 0.28 + Math.sin(performance.now() * 0.0012) * 0.12
      if (frontGlow.material) frontGlow.material.emissiveIntensity = pulse
      if (backGlow.material) backGlow.material.emissiveIntensity = pulse
    },
    dispose() {
      group.traverse(obj => {
        if (obj.geometry) obj.geometry.dispose()
        if (obj.material) {
          if (Array.isArray(obj.material)) obj.material.forEach(m => m.dispose())
          else {
            obj.material.map?.dispose()
            obj.material.dispose()
          }
        }
      })
    },
  }
}
