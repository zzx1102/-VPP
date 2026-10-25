import * as THREE from 'three'

// ============================================================
// 户号02 · 光储充一体化智慧温室农业基地 —— 场景建模
// 浅色日间风格：白灰地面 + 半透明膜 + 浅色金属骨架。
// 每类设备都要有自己的"结构语言"：
//   温室 = 拱肋 + 檩条 + 膜 + 苗床；储能舱 = 波纹箱 + 顶排风；
//   配电室 = 屋檐 + 卷帘门 + 百叶；集控中心 = 玻璃幕墙 + 屋顶机组。
// ============================================================

const mats = new Map()
function material(color, opts = {}) {
  const key = `${color}-${JSON.stringify(opts)}`
  if (!mats.has(key)) {
    // 这个场景没有 envMap：metalness 一高，金属项反射的就是纯黑，
    // 表面上会同时"发闷"和"发脏"。统一夹到 0.3 以内，靠漫反射显色最稳。
    const o = { ...opts }
    if (typeof o.metalness === 'number') o.metalness = Math.min(o.metalness, .3)
    mats.set(key, new THREE.MeshStandardMaterial({ color, roughness: 0.52, metalness: 0.1, ...o }))
  }
  return mats.get(key)
}
function box(w, h, d, color, position, opts = {}) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material(color, opts))
  mesh.position.set(...position); mesh.castShadow = true; mesh.receiveShadow = true
  return mesh
}
function cyl(radius, height, color, position, opts = {}) {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius * 1.04, height, 20), material(color, opts))
  mesh.position.set(...position); mesh.castShadow = true; mesh.receiveShadow = true
  return mesh
}
// 细杆：默认不投影，避免几百根小方柱把阴影贴图糊满
function bar(w, h, d, color, position, opts = {}) {
  const mesh = box(w, h, d, color, position, opts)
  mesh.castShadow = false
  return mesh
}
function label(text, scale = [2, .42, 1]) {
  const canvas = document.createElement('canvas'); canvas.width = 512; canvas.height = 112
  const ctx = canvas.getContext('2d'); ctx.fillStyle = 'rgba(11,28,40,.92)'; ctx.roundRect(8, 8, 496, 96, 18); ctx.fill()
  ctx.strokeStyle = '#4ee0ae'; ctx.lineWidth = 3; ctx.stroke(); ctx.fillStyle = '#eafff6'; ctx.font = 'bold 34px Microsoft YaHei'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(text, 256, 56, 460)
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({ map: new THREE.CanvasTexture(canvas), depthTest: false, transparent: true })); sprite.scale.set(...scale); return sprite
}
function beam(from, to, color = 0x6ed9bb, radius = .025) {
  const a = new THREE.Vector3(...from), b = new THREE.Vector3(...to), delta = b.clone().sub(a)
  const mesh = cyl(radius, delta.length(), color, [0, 0, 0], { metalness: .5, roughness: .3 }); mesh.position.copy(a.clone().add(b).multiplyScalar(.5)); mesh.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), delta.normalize()); return mesh
}

// ---------- 贴图：波纹钢板 / 玻璃幕墙 / 光伏板 ----------
function corrugatedTexture(base = '#8d9ea8', line = '#71838d') {
  const c = document.createElement('canvas'); c.width = 128; c.height = 128
  const ctx = c.getContext('2d'); ctx.fillStyle = base; ctx.fillRect(0, 0, 128, 128)
  for (let x = 0; x < 128; x += 16) {
    ctx.fillStyle = 'rgba(255,255,255,.10)'; ctx.fillRect(x, 0, 7, 128)
    ctx.fillStyle = line; ctx.fillRect(x + 7, 0, 2, 128)
  }
  const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.colorSpace = THREE.SRGBColorSpace
  return t
}
function curtainWallTexture() {
  // 3 列 × 2 行大玻璃 + 细竖梃。
  // 原来做成 6×3 的小格，贴在 2.4×1.35 的墙面上就是一片"卷帘窗"，
  // 玻璃幕墙的关键是"大面积玻璃 + 细框"，格子一密就反过来了。
  const c = document.createElement('canvas'); c.width = 256; c.height = 192
  const ctx = c.getContext('2d'); ctx.fillStyle = '#b6c9d2'; ctx.fillRect(0, 0, 256, 192)
  for (let y = 0; y < 2; y++) for (let x = 0; x < 3; x++) {
    const gx = 10 + x * 82, gy = 12 + y * 90, gw = 72, gh = 78
    const g = ctx.createLinearGradient(gx, gy, gx + gw, gy + gh)
    g.addColorStop(0, '#f4fcff'); g.addColorStop(.52, '#cfe8f4'); g.addColorStop(1, '#e6f5fb')
    ctx.fillStyle = g; ctx.fillRect(gx, gy, gw, gh)
    ctx.strokeStyle = 'rgba(110,140,155,.45)'; ctx.lineWidth = 2
    ctx.beginPath(); ctx.moveTo(gx + gw / 2, gy); ctx.lineTo(gx + gw / 2, gy + gh); ctx.stroke()
    ctx.beginPath(); ctx.moveTo(gx, gy + gh / 2); ctx.lineTo(gx + gw, gy + gh / 2); ctx.stroke()
  }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace
  return t
}
function solarCellTexture() {
  const S = 256, c = document.createElement('canvas'); c.width = c.height = S
  const ctx = c.getContext('2d')
  ctx.fillStyle = '#c9d6dd'; ctx.fillRect(0, 0, S, S)          // 白色背板＝边框
  ctx.fillStyle = '#12293c'; ctx.fillRect(9, 9, S - 18, S - 18) // 深蓝电池片区
  for (let i = 0; i < 6; i++) for (let j = 0; j < 6; j++) {
    ctx.fillStyle = (i + j) % 2 ? '#173650' : '#1b3d59'
    ctx.fillRect(12 + j * 39, 12 + i * 39, 36, 36)
  }
  ctx.strokeStyle = 'rgba(200,225,240,.35)'; ctx.lineWidth = 1
  for (let i = 0; i <= 6; i++) { ctx.beginPath(); ctx.moveTo(12 + i * 39, 12); ctx.lineTo(12 + i * 39, S - 12); ctx.stroke() }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace
  return t
}

// 育苗穴盘：深色托盘 + 一格一穴。苗床上直接铺一层，比纯色土面更像"育苗"
function trayTexture() {
  const c = document.createElement('canvas'); c.width = c.height = 128
  const ctx = c.getContext('2d')
  ctx.fillStyle = '#7d6440'; ctx.fillRect(0, 0, 128, 128)
  for (let i = 0; i < 8; i++) for (let j = 0; j < 8; j++) {
    ctx.fillStyle = '#9c8156'; ctx.fillRect(i * 16 + 1, j * 16 + 1, 14, 14)
    ctx.fillStyle = '#463724'; ctx.fillRect(i * 16 + 3, j * 16 + 3, 10, 10)
  }
  const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(1, 14); t.colorSpace = THREE.SRGBColorSpace
  return t
}
const trayTex = trayTexture()
const trayMat = new THREE.MeshStandardMaterial({ map: trayTex, roughness: .92, metalness: .02 })

// ---------- 小件：苗 / 树 ----------
function sprout(x, y, z, s = 1, tone = 0x63c07f) {
  const g = new THREE.Group()
  g.add(bar(.026 * s, .17 * s, .026 * s, 0x4c9a63, [0, .085 * s, 0]))
  // 三片叶绕茎斜向上张开。原来是两片压扁的球贴在茎顶，侧看就是两枚绿硬币。
  for (let i = 0; i < 3; i++) {
    const a = (i * Math.PI * 2) / 3 + .5
    const leaf = new THREE.Mesh(new THREE.SphereGeometry(.078 * s, 7, 5), material(tone, { roughness: .62 }))
    leaf.scale.set(1.5, .34, .78)
    leaf.position.set(Math.cos(a) * .085 * s, .17 * s, Math.sin(a) * .085 * s)
    leaf.rotation.set(0, -a, .58)
    leaf.castShadow = false
    g.add(leaf)
  }
  const bud = new THREE.Mesh(new THREE.SphereGeometry(.042 * s, 6, 5), material(0x8ed7a3, { roughness: .6 }))
  bud.position.set(0, .19 * s, 0); bud.castShadow = false
  g.add(bud)
  g.position.set(x, y, z)
  return g
}
function tree(x, z, s = 1) {
  const g = new THREE.Group()
  g.add(cyl(.075 * s, .7 * s, 0x6d5b45, [0, .35 * s, 0], { roughness: .85 }))
  for (const [y, r, c] of [[.78, .44, 0x5aa877], [1.02, .34, 0x69bb87], [1.22, .22, 0x7fca9b]]) {
    const crown = new THREE.Mesh(new THREE.SphereGeometry(r * s, 9, 7), material(c, { roughness: .8 }))
    crown.position.set(0, y * s, 0); crown.scale.set(1, .82, 1); crown.castShadow = true
    g.add(crown)
  }
  g.position.set(x, 0, z)
  return g
}

// 膜的渐变：沿圆周方向中段（拱顶）最不透明、檐口最透，拱顶才看得出"绷着一层膜"
function filmGradientTexture() {
  const c = document.createElement('canvas'); c.width = 128; c.height = 8
  const ctx = c.getContext('2d')
  const grad = ctx.createLinearGradient(0, 0, 128, 0)
  grad.addColorStop(0, 'rgba(206,234,221,.55)')
  grad.addColorStop(.5, 'rgba(238,250,244,.98)')
  grad.addColorStop(1, 'rgba(206,234,221,.55)')
  ctx.fillStyle = grad; ctx.fillRect(0, 0, 128, 8)
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace
  return t
}

// ============================================================
// 温室：拱肋 + 纵向檩条 + 半透明膜 + 端墙 + 苗床 + 立体育苗架
// ============================================================
function greenhouse(x, name) {
  const root = new THREE.Group(); root.name = name
  const frameMat = material(0xa8bdb6, { metalness: .58, roughness: .3 })
  const filmMat = new THREE.MeshStandardMaterial({
    color: 0xb4d6c7, map: filmGradientTexture(), transparent: true, opacity: .62,
    depthWrite: false, side: THREE.DoubleSide, roughness: .22, metalness: .04,
  })
  const halfW = 2.25, halfL = 4.9, arcH = 2.05, sillH = .35
  const body = new THREE.Group()

  // 拱壳：半圆筒沿 z 躺下再压成椭圆拱。
  // 原来这里是一张平面 PlaneGeometry 铺在 0.35 高——从侧面看温室是"没有顶"的，
  // 只有 5 根拱管架在空中。半圆筒一给，拱顶的体积立刻就有了。
  const shellGeo = new THREE.CylinderGeometry(halfW, halfW, halfL * 2, 30, 1, true, -Math.PI / 2, Math.PI)
  shellGeo.rotateX(-Math.PI / 2)
  shellGeo.scale(1, arcH / halfW, 1)
  const shell = new THREE.Mesh(shellGeo, filmMat)
  shell.position.y = sillH
  shell.castShadow = false
  body.add(shell)

  // 拱形轮廓（用于拱肋与端墙竖框）
  const arcPoint = a => new THREE.Vector3(-halfW * Math.cos(a), sillH + arcH * Math.sin(a), 0)
  // 5 道拱肋（含两端山墙）
  for (const z of [-halfL, -halfL / 2, 0, halfL / 2, halfL]) {
    const pts = []
    for (let i = 0; i <= 24; i++) { const p = arcPoint(Math.PI * i / 24); pts.push(new THREE.Vector3(p.x, p.y, z)) }
    const rib = new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 40, .042, 6), frameMat)
    rib.castShadow = true
    body.add(rib)
  }
  // 纵向檩条：沿拱面爬 5 根，拱架才成"网"而不是 5 个孤立拱
  for (const t of [.18, .42, .58, .82]) {
    const ax = -halfW * Math.cos(Math.PI * t), ay = sillH + arcH * Math.sin(Math.PI * t)
    const rail = cyl(.026, halfL * 2, 0xb4c9c2, [ax, ay, 0], { metalness: .55, roughness: .32 })
    rail.rotation.x = Math.PI / 2
    rail.castShadow = false
    body.add(rail)
  }
  // 两侧矮墙 + 卷帘筒
  for (const px of [-halfW, halfW]) {
    body.add(box(.09, sillH, halfL * 2, 0xd3ded9, [px, sillH / 2, 0], { roughness: .8 }))
    const roller = cyl(.075, halfL * 2 - .3, 0xa8bcb6, [px * 1.06, sillH + .08, 0], { metalness: .5, roughness: .35 })
    roller.rotation.x = Math.PI / 2; roller.castShadow = false
    body.add(roller)
  }
  // 端墙：半圆膜 + 竖框 + 门
  for (const z of [-halfL, halfL]) {
    const gableGeo = new THREE.CircleGeometry(halfW, 26, 0, Math.PI)
    gableGeo.scale(1, arcH / halfW, 1)
    const gable = new THREE.Mesh(gableGeo, filmMat)
    gable.position.set(0, sillH, z); gable.castShadow = false
    body.add(gable)
    for (const k of [-.62, 0, .62]) {
      const px = halfW * k
      const h = sillH + arcH * Math.sqrt(Math.max(0, 1 - k * k))
      body.add(bar(.06, h, .06, 0xb4c9c2, [px, h / 2, z], { metalness: .5, roughness: .35 }))
    }
  }
  // 门：南端山墙一樘推拉门（深色框 + 半透门扇）
  // 门楣原来在 1.72，而门扇顶只到 1.36、两侧立框 1.42 —— 门楣比门框高出 0.3，悬空挂着
  body.add(bar(1.0, .07, .07, 0x8fa8a1, [0, 1.4, halfL + .02], { metalness: .5 }))
  body.add(box(.92, 1.36, .04, 0xbfd7ce, [0, .68, halfL + .03], { transparent: true, opacity: .55 }))
  body.add(bar(.06, 1.42, .06, 0x8fa8a1, [-.48, .71, halfL + .03]))
  body.add(bar(.06, 1.42, .06, 0x8fa8a1, [.48, .71, halfL + .03]))

  // 苗床 ×3：槽体 + 基质 + 滴灌主管 + 苗
  for (const bedX of [-1.25, 0, 1.25]) {
    body.add(box(.74, .28, 8.4, 0xd6e2dd, [bedX, .2, 0], { roughness: .78 }))
    body.add(box(.6, .06, 8.2, 0x6b5638, [bedX, .32, 0], { roughness: .92 }))
    // 穴盘：土面铺一层带格子的托盘，远看就是一盘盘的苗，不再是"土沟"
    const tray = new THREE.Mesh(new THREE.PlaneGeometry(.58, 8.16), trayMat)
    tray.rotation.x = -Math.PI / 2; tray.position.set(bedX, .353, 0); tray.receiveShadow = true
    body.add(tray)
    const drip = cyl(.024, 8.1, 0x37505c, [bedX + .21, .37, 0], { metalness: .3, roughness: .5 })
    drip.rotation.x = Math.PI / 2; drip.castShadow = false
    body.add(drip)
    for (let z2 = -3.5; z2 <= 3.5; z2 += .78) body.add(sprout(bedX - .04, .34, z2, 1.18))
  }
  root.add(body)

  // 立体育苗架：4 立柱 + 3 层板 + 每层苗 + 顶部补光灯管
  // 架子跨在中间那条苗床上，所以最低一层必须高过苗：苗床苗顶 ≈ 0.58，
  // 而整架还在按 scale.y = .78~.94 上下呼吸（最矮时 0.78 倍）。
  // 原来最低层在 0.5，缩放一压就只剩 0.39 —— 苗直接从层板里穿出来。
  // 现在 0.84 起、每层 0.42，最矮时 0.655（板底 0.635），留得下。
  const rack = new THREE.Group(); rack.name = `${name}-vertical-rack`
  for (const px of [-.72, .72]) for (const pz of [-.32, .32]) rack.add(bar(.05, 1.92, .05, 0xb4c9c2, [px, .96, pz], { metalness: .55 }))
  for (let level = 0; level < 3; level++) {
    const y = .84 + level * .42
    rack.add(box(1.5, .05, .72, 0xc3d6cf, [0, y, 0], { roughness: .7 }))
    rack.add(box(1.42, .02, .64, 0x6b5638, [0, y + .035, 0], { roughness: .92 }))
    for (let i = -2; i <= 2; i++) rack.add(sprout(i * .27, y + .04, 0, .92))
  }
  // 补光灯：两根细管吊在最上层，浅浅发光
  for (const pz of [-.22, .22]) {
    const lamp = new THREE.Mesh(new THREE.CylinderGeometry(.022, .022, 1.34, 8), material(0xffe6f0, { emissive: 0xff9ec4, emissiveIntensity: .85 }))
    lamp.rotation.z = Math.PI / 2; lamp.position.set(0, 1.8, pz); lamp.castShadow = false
    rack.add(lamp)
  }
  rack.position.set(0, 0, 1.4); root.add(rack)
  const tag = label(name, [1.8, .38, 1]); tag.position.set(0, 2.72, -4.3); root.add(tag)
  root.position.set(x, 0, -.7)
  return { root, rack, update(sim) { const growth = .86 + Math.sin(sim.time * .05) * .08; rack.scale.y = growth } }
}

// ============================================================
// 分布式光伏：2 排 × 5 块，带支架、檩条、汇流箱
// ============================================================
function solarArray() {
  const root = new THREE.Group(); root.name = 'distributed-pv'
  const cellMat = new THREE.MeshStandardMaterial({ map: solarCellTexture(), roughness: .3, metalness: .28, emissive: 0x1d4460, emissiveIntensity: .1 })
  const legMat = material(0x9fb2ac, { metalness: .5, roughness: .38 })
  const tilt = -.24
  // 位置从"温室北侧"挪到"东侧边带、沿南北排一列"。
  // 北侧那排从任何南向机位看都被 2.4 米高的拱棚挡死，总览里等于不存在；
  // 排到东侧后，默认视角能完整看到这一列板，光伏这个卖点才立得住。
  for (let col = 0; col < 6; col++) {
    {
      const px = 10.95, pz = -6.2 + col * 1.15
      const panel = new THREE.Mesh(new THREE.BoxGeometry(1.05, .045, .62), cellMat)
      panel.position.set(px, .66, pz); panel.rotation.x = tilt; panel.castShadow = true
      root.add(panel)
      // 支架高度是按倾角算出来的，不是估的：板绕 x 转 -0.24 弧度，
      // ±0.24 处的下沿分别落在 0.581 / 0.695；檩条中心压板下一层（-0.02），
      // 腿顶再顶到檩条底（再 -0.02），于是腿高 0.541 / 0.655。
      // 原来腿只有 0.52 / 0.34、板心却在 0.78 —— 板是浮在支架上方 0.06~0.36 的，
      // 侧看就是"一块板悬在两根短棍上空"，怎么调机位都对不上。
      for (const [dz, h, ry] of [[-.24, .541, .561], [.24, .655, .675]]) {
        const leg = new THREE.Mesh(new THREE.BoxGeometry(.05, h, .05), legMat)
        leg.position.set(px, h / 2, pz + dz); leg.castShadow = false
        root.add(leg)
        // 每排腿顶一根通长檩条，板才是"坐在两根横梁上"的
        const rail = bar(1.02, .04, .05, 0x9fb2ac, [px, ry, pz + dz], { metalness: .5 })
        rail.rotation.x = tilt
        root.add(rail)
      }
    }
  }
  // 汇流箱 + 出线
  // 原来在 (10.4, .36, .9)：x = 10.4 正好压在东侧环路（9.5~10.5）上，
  // 巡检车开过去会直接穿过箱子。挪到路东侧 11.05、并往里收到板阵边缘；
  // 顺便把 y 从 .36 降到 .22 —— 台板顶面是 -0.03，原来那个高度整箱悬空 0.14。
  const comb = box(.42, .5, .18, 0xdfe8e4, [11.05, .22, .45], { roughness: .6 })
  root.add(comb)
  root.add(bar(.36, .04, .02, 0xd6a84a, [11.05, .4, .58]))
  root.add(beam([11.05, .2, .5], [11.05, .12, -.1], 0x8c9aa4, .03))
  const tag = label('分布式光伏阵列', [2.2, .42, 1]); tag.position.set(10.5, 1.7, -2.0); root.add(tag)
  return { root, update(sim) { const daylight = Math.max(0, Math.sin(sim.dayPhase * Math.PI * 2)); cellMat.emissiveIntensity = daylight * .22 } }
}

function powerFlow(from, to) {
  const root = new THREE.Group(); const a = new THREE.Vector3(...from), b = new THREE.Vector3(...to); const curve = new THREE.LineCurve3(a, b)
  const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(curve.getPoints(18)), new THREE.LineBasicMaterial({ color: 0x2e70ae, transparent: true, opacity: .62 })); root.add(line)
  const dots = [0, .33, .66].map(offset => { const dot = new THREE.Mesh(new THREE.SphereGeometry(.075, 10, 8), new THREE.MeshBasicMaterial({ color: 0x43a9e8 })); dot.userData.offset = offset; root.add(dot); return dot })
  return { root, update(sim, dt) { const flow = sim.power.generation > sim.power.load ? 1 : .55; line.material.opacity = .3 + flow * .45; dots.forEach(dot => { dot.userData.offset = (dot.userData.offset + dt * (.12 + flow * .18)) % 1; dot.position.copy(curve.getPoint(dot.userData.offset)); dot.material.color.setHex(sim.alarm ? 0xef6b55 : sim.power.batteryMode === '充电' ? 0x54d39f : 0x43a9e8) }) } }
}

// ============================================================
// 五类设施：每类一套结构，不再是同一个盒子换颜色
// ============================================================
const corrTex = corrugatedTexture()
function corrugatedMat(tint = 0xffffff) {
  return new THREE.MeshStandardMaterial({ color: tint, map: corrTex, roughness: .55, metalness: .28 })
}

// 储能电池舱：波纹箱体 + 顶置排风机 + 侧面 SOC 光带 + 检修门
function storageBay(name, position) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position)
  const W = 1.8, H = 1.0, D = 1.5
  const shell = new THREE.Mesh(new THREE.BoxGeometry(W, H, D), corrugatedMat(0x8098a4))
  shell.position.y = H / 2; shell.castShadow = true; shell.receiveShadow = true
  root.add(shell)
  // 顶部压边 + 底座
  root.add(box(W + .08, .07, D + .08, 0x6f8792, [0, H + .01, 0]))
  root.add(box(W + .1, .12, D + .1, 0x5f7580, [0, .06, 0]))
  // 检修门 + 把手
  root.add(box(.62, .72, .03, 0x6b8490, [-.42, .5, D / 2 + .01]))
  root.add(bar(.06, .1, .05, 0xc8d6dc, [-.42, .5, D / 2 + .04]))
  // SOC 光带：竖向 4 段
  for (let i = 0; i < 4; i++) {
    const seg = new THREE.Mesh(new THREE.BoxGeometry(.06, .16, .02), material(0x39f0a9, { emissive: 0x39f0a9, emissiveIntensity: .55 + i * .18 }))
    seg.position.set(.42, .3 + i * .19, D / 2 + .02); seg.castShadow = false
    root.add(seg)
  }
  // 顶置排风机 ×2：外圈 + 暗腔
  for (const px of [-.45, .45]) {
    const ring = cyl(.2, .05, 0x9fb3bc, [px, H + .05, 0], { metalness: .5, roughness: .35 })
    root.add(ring)
    const well = cyl(.17, .02, 0x2c414c, [px, H + .08, 0], { roughness: .9 })
    root.add(well)
    // 扇叶 + 防护格栅：只留一个黑圆洞的话，顶面像开了两个下水口
    for (let i = 0; i < 4; i++) {
      const blade = bar(.15, .012, .05, 0xaebfc6, [px, H + .09, 0], { metalness: .4 })
      blade.position.x += Math.cos(i * Math.PI / 2) * .07
      blade.position.z += Math.sin(i * Math.PI / 2) * .07
      blade.rotation.y = i * Math.PI / 2 + .4
      root.add(blade)
    }
    for (const rot of [0, Math.PI / 2]) {
      const g = bar(.34, .012, .014, 0x8fa3ac, [px, H + .1, 0])
      g.rotation.y = rot
      root.add(g)
    }
  }
  const tag = label(name, [1.8, .38, 1]); tag.position.set(0, H + .55, 0); root.add(tag)
  return { root }
}

// 微电网配电室：浅色房 + 出檐 + 卷帘门 + 侧百叶
function switchRoom(name, position) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position)
  const W = 2, H = 1.25, D = 1.55
  root.add(box(W, H, D, 0xdbe4e0, [0, H / 2, 0], { roughness: .74 }))
  root.add(box(W + .16, .08, D + .16, 0xb9c8c3, [0, H + .02, 0]))     // 出檐
  root.add(box(W + .06, .1, D + .06, 0xb0bfba, [0, .05, 0]))          // 勒脚
  // 卷帘门：门板分格 + 门框
  root.add(box(.95, .9, .04, 0x9fb2ba, [0, .5, D / 2 + .02]))
  for (let i = 0; i < 5; i++) root.add(bar(.92, .014, .02, 0xbccbd1, [0, .2 + i * .17, D / 2 + .05]))
  root.add(bar(1.04, .06, .05, 0x7f95a0, [0, .97, D / 2 + .03]))
  // 侧面百叶：3 道
  for (let i = 0; i < 3; i++) root.add(bar(.04, .1, .9, 0x9dafb8, [W / 2 + .03, .45 + i * .2, 0]))
  // 屋顶空调外机
  root.add(box(.52, .3, .42, 0xcfdad5, [-.5, H + .2, .1], { roughness: .6 }))
  root.add(box(.4, .04, .3, 0x9fb0b8, [-.5, H + .36, .1]))
  const tag = label(name, [1.9, .38, 1]); tag.position.set(0, H + .62, 0); root.add(tag)
  return { root }
}

// 虚拟电厂集控中心：玻璃幕墙 + 女儿墙 + 屋顶机组 + 天线
function controlCenter(name, position) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position)
  const W = 2.4, H = 1.35, D = 1.65
  const wallMat = new THREE.MeshStandardMaterial({ map: curtainWallTexture(), roughness: .3, metalness: .32 })
  root.add(box(W, H, D, 0x9fb6c2, [0, H / 2, 0], { roughness: .7 }))
  // 幕墙贴片：正面 + 侧面各一片
  const front = new THREE.Mesh(new THREE.PlaneGeometry(W - .06, H - .12), wallMat)
  front.position.set(0, H / 2 - .02, D / 2 + .02); front.castShadow = false
  root.add(front)
  const side = new THREE.Mesh(new THREE.PlaneGeometry(D - .06, H - .12), wallMat)
  side.position.set(W / 2 + .02, H / 2 - .02, 0); side.rotation.y = Math.PI / 2; side.castShadow = false
  root.add(side)
  // 女儿墙 + 屋顶机组
  root.add(box(W + .14, .1, D + .14, 0xb2c4cc, [0, H + .04, 0]))
  // 女儿墙压顶：四条窄边，别写成一块盖住整个屋顶的白板
  for (const [bw, bd, bx, bz] of [[W + .16, .07, 0, (D + .14) / 2], [W + .16, .07, 0, -(D + .14) / 2], [.07, D + .14, (W + .14) / 2, 0], [.07, D + .14, -(W + .14) / 2, 0]]) {
    root.add(bar(bw, .035, bd, 0xdde8ec, [bx, H + .1, bz]))
  }
  root.add(box(.7, .28, .5, 0xc6d3d8, [.55, H + .2, -.2], { roughness: .58 }))
  root.add(box(.76, .05, .56, 0xa8b8be, [.55, H + .35, -.2]))
  for (let i = 0; i < 5; i++) root.add(bar(.05, .2, .5, 0xb6c5ca, [.28 + i * .14, H + .2, -.2]))
  // 入口：玻璃门 + 门框
  root.add(box(.56, .86, .04, 0xa8c8d6, [0, .43, D / 2 + .03], { roughness: .22, metalness: .35 }))
  root.add(bar(.04, .3, .05, 0xdfeaf0, [.18, .45, D / 2 + .07]))
  root.add(bar(.04, .9, .05, 0x8fa6b2, [-.3, .45, D / 2 + .04]))
  root.add(bar(.04, .9, .05, 0x8fa6b2, [.3, .45, D / 2 + .04]))
  root.add(bar(.64, .05, .06, 0x8fa6b2, [0, .9, D / 2 + .04]))
  // 天线
  root.add(bar(.035, .8, .035, 0x9fb0b8, [-.85, H + .45, -.5]))
  root.add(bar(.3, .03, .03, 0x9fb0b8, [-.85, H + .72, -.5]))
  const tag = label(name, [1.9, .38, 1]); tag.position.set(0, H + .72, 0); root.add(tag)
  return { root }
}

// 育苗仓储中心：大库房 + 卷帘门 + 山墙招牌
function warehouse(name, position, size = [2.4, 1.35, 1.7]) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position)
  const [W, H, D] = size
  root.add(box(W, H, D, 0xd3ded9, [0, H / 2, 0], { roughness: .8 }))
  // 双坡屋顶：两块斜板
  for (const dir of [-1, 1]) {
    const roof = box(W + .1, .06, D * .58, 0xa9b8b4, [0, H + .1, dir * D * .26])
    roof.rotation.x = dir * .22
    root.add(roof)
  }
  root.add(box(W + .12, .05, .1, 0x8d9c98, [0, H + .21, 0]))
  // 卷帘门 + 分格
  root.add(box(1.1, 1.0, .05, 0x8798a2, [-.1, .55, D / 2 + .02]))
  for (let i = 0; i < 6; i++) root.add(bar(1.06, .012, .02, 0xa8b6bc, [-.1, .2 + i * .15, D / 2 + .05]))
  // 招牌
  root.add(box(1.3, .26, .04, 0x3f6f74, [-.1, H - .22, D / 2 + .04]))
  root.add(bar(1.1, .07, .02, 0x8fe0c1, [-.1, H - .22, D / 2 + .07]))
  const tag = label(name, [1.9, .38, 1]); tag.position.set(0, H + .62, 0); root.add(tag)
  return { root }
}

// 水肥一体化处理站：两只立式罐 + 管道 + 泵 + 控制柜
function waterStation(name, position, size = [2.2, 1.2, 1.7]) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position)
  const [W, H, D] = size
  root.add(box(W, .1, D, 0xc2d0cb, [0, .05, 0]))            // 混凝土台
  root.add(box(W - .2, H - .2, D - .2, 0xdae5e0, [0, (H - .2) / 2 + .1, 0], { roughness: .78 }))
  // 两只圆柱罐穿出屋顶
  for (const [px, r] of [[-.55, .32], [.12, .26]]) {
    root.add(cyl(r, .95, 0xb8cdc6, [px, H + .35, -.1], { metalness: .45, roughness: .35 }))
    root.add(cyl(r + .03, .07, 0x9fb6af, [px, H + .82, -.1], { metalness: .5 }))
    root.add(bar(.06, .06, .5, 0x94a8a2, [px, H + .7, .14]))  // 出水管
  }
  // 立管 + 泵 + 控制柜
  root.add(cyl(.06, .9, 0x7f97a0, [W / 2 - .2, .55, D / 2 - .1], { metalness: .55 }))
  root.add(box(.34, .3, .3, 0x5f7f84, [W / 2 - .5, .25, D / 2 - .12], { roughness: .5 }))
  root.add(box(.3, .5, .18, 0xe4ece8, [-W / 2 + .2, .35, D / 2 + .02], { roughness: .6 }))
  root.add(bar(.22, .12, .02, 0x3f6f74, [-W / 2 + .2, .48, D / 2 + .12]))
  const tag = label(name, [1.9, .38, 1]); tag.position.set(0, H + .72, 0); root.add(tag)
  return { root }
}

function powerHub() {
  const root = new THREE.Group(); root.name = 'power-hub'; root.position.set(-8.5, 0, 6.55)
  const battery = storageBay('储能电池舱', [0, 0, 0])
  const room = switchRoom('微电网配电室', [2.7, 0, 0])
  const control = controlCenter('虚拟电厂集控中心', [5.6, 0, 0])
  root.add(battery.root, room.root, control.root)
  // 舱与室之间的桥架，三个箱子才不会像三块积木各摆各的
  root.add(bar(1.0, .07, .12, 0x9fb6af, [1.4, .95, 0]))
  root.add(bar(.9, .07, .12, 0x9fb6af, [4.2, .95, 0]))
  // 门头灯带：原来是一块 0.18×0.32 的竖条贴在幕墙正中，像贴了张荧光纸
  const glow = new THREE.Mesh(new THREE.BoxGeometry(.7, .05, .03), material(0x39f0a9, { emissive: 0x39f0a9, emissiveIntensity: 1.2 }))
  glow.position.set(5.6, 1.02, .86); root.add(glow)
  return { root, battery: battery.root, control: control.root, update(sim) { glow.material.emissiveIntensity = sim.alarm ? 2.6 : 1.2 + Math.sin(sim.time * 2) * .25 } }
}

// ============================================================
// 道路：沥青 + 白边线
// ============================================================
function roadNetwork() {
  const root = new THREE.Group(); root.name = 'maintenance-roads'
  const asphalt = material(0x8e9a9d, { roughness: .92 })
  const paint = material(0xe8efe9, { roughness: .8 })
  const roads = [[-10, 0, 1.0, 15], [-3.5, 0, 1.0, 15], [3.5, 0, 1.0, 15], [10, 0, 1.0, 15],
    // 南环路原来断成三截（三处"入户道"），巡检车开上去有一半路程在土里；
    // 北环路原来在 z = -5.1 —— 温室占 z -5.6~4.2，那条路是从三栋温室里穿过去的。
    [0, -6.3, 20, 1.0], [0, 5.1, 20, 1.0]]
  for (const [x, z, w, d] of roads) {
    root.add(box(w, .035, d, asphalt, [x, .025, z]))
    // 边线：纵向路的边线沿 z，横向路的边线沿 x
    const along = d > w
    for (const side of [-1, 1]) {
      const sw = along ? .055 : w - .06, sd = along ? d - .06 : .055
      root.add(bar(sw, .04, sd, paint, [x + (along ? side * (w / 2 - .04) : 0), .045, z + (along ? 0 : side * (d / 2 - .04))]))
    }
  }
  // 横向主路的中心虚线
  for (let x = -9; x <= 9; x += 2) root.add(bar(.75, .042, .05, paint, [x, .05, -6.3]))
  return { root }
}

// ============================================================
// 巡检车：车头 + 车厢 + 轮拱 + 头灯
// ============================================================
// 环形路线：每个拐角用**二次贝塞尔**采样成一段真正的圆角，
// 再把整串点交给 CatmullRom。
// 原来只在拐点两侧各收进 cut 米、只给两个点：两点之间是一条直线弦，
// 东南角那条 3.4 米长的弦会把拐角整个削掉，正好从果蔬温室的前角穿过去
// （温室 x 4.75~9.25 / z -5.6~4.2，弦上 (8.8, 3.9) 这一点就在温室里面）。
// 采样成圆角之后路径贴着直角走，离温室角最近处还有 0.66 米，车体半对角才 0.50。
// 半径不是越大越好：实测 r=1.3 时弧线离温室角只剩 0.56，r=1.0 反而有 0.66 ——
// 温室前角差不多就落在"两条路中心线的 45° 对角线上"，弧越贴路口越安全。
function ringPoints(corners, radius = 1.0, seg = 7, y = .03) {
  const out = []
  const n = corners.length
  const unit = (dx, dz) => {
    const d = Math.hypot(dx, dz) || 1
    return [dx / d, dz / d]
  }
  for (let i = 0; i < n; i++) {
    const c = corners[i]
    const prev = corners[(i - 1 + n) % n]
    const next = corners[(i + 1) % n]
    const din = unit(prev[0] - c[0], prev[1] - c[1])
    const dout = unit(next[0] - c[0], next[1] - c[1])
    // 入弯点 / 出弯点：沿两条边各退 radius；控制点就是直角顶点本身，
    // 二次贝塞尔天然与两条边相切，切线连续，不会在弯心打结
    const a = [c[0] + din[0] * radius, c[1] + din[1] * radius]
    const b = [c[0] + dout[0] * radius, c[1] + dout[1] * radius]
    for (let s = 0; s <= seg; s++) {
      const t = s / seg, u = 1 - t
      out.push([
        u * u * a[0] + 2 * u * t * c[0] + t * t * b[0],
        y,
        u * u * a[1] + 2 * u * t * c[1] + t * t * b[1],
      ])
    }
  }
  return out
}

function vehicle(name, path, color) {
  const root = new THREE.Group(); root.name = name
  // 车厢
  root.add(box(.78, .34, .62, color, [0, .42, .26], { metalness: .42, roughness: .36 }))
  root.add(bar(.74, .04, .58, 0xffffff, [0, .6, .26]))
  // 车头：略矮、深色玻璃舱
  root.add(box(.78, .26, .42, color, [0, .38, -.24], { metalness: .42, roughness: .36 }))
  root.add(box(.68, .2, .3, 0x2f4a58, [0, .56, -.24], { roughness: .18, metalness: .35 }))
  // 轮拱 + 轮
  for (const [wx, wz] of [[-.32, -.34], [.32, -.34], [-.32, .36], [.32, .36]]) {
    root.add(box(.1, .16, .24, 0x5d6f78, [wx * 1.18, .24, wz], { roughness: .8 }))
    const wheel = cyl(.115, .1, 0x1b242e, [wx, .13, wz], { roughness: .9 })
    wheel.rotation.z = Math.PI / 2
    root.add(wheel)
  }
  // 头灯 / 尾灯
  for (const px of [-.24, .24]) {
    const lamp = new THREE.Mesh(new THREE.BoxGeometry(.11, .06, .03), material(0xfff0c4, { emissive: 0xffe08a, emissiveIntensity: .9 }))
    lamp.position.set(px, .4, -.46); lamp.castShadow = false
    root.add(lamp)
    const tail = new THREE.Mesh(new THREE.BoxGeometry(.1, .05, .03), material(0xd9524f, { emissive: 0xd9524f, emissiveIntensity: .7 }))
    tail.position.set(px, .4, .58); tail.castShadow = false
    root.add(tail)
  }
  // 顶部警示灯
  const beacon = new THREE.Mesh(new THREE.SphereGeometry(.055, 10, 8), material(0x86f7cc, { emissive: 0x39f0a9, emissiveIntensity: 1.2 }))
  beacon.position.set(0, .66, -.24); beacon.castShadow = false
  root.add(beacon)
  // 路线用闭合样条：原来是在折线上线性插值、再 lookAt 下一个拐点，
  // 每到一个直角弯整台车"啪"地原地转 90°；
  // 而且车头在模型的 -z 一侧（头灯 z=-0.46、尾灯 z=+0.58），
  // lookAt 是让 +z 指向目标 —— 按原写法两台车全程都是倒着开的。
  const curve = new THREE.CatmullRomCurve3(path.map(p => new THREE.Vector3(...p)), true, 'centripetal')
  const head = new THREE.Vector3()
  return {
    root,
    update(sim) {
      const t = (sim.time * .035 + (name === '电力运维巡检车' ? .45 : 0)) % 1
      curve.getPointAt(t, root.position)
      curve.getTangentAt(t, head)
      root.lookAt(root.position.x - head.x, root.position.y, root.position.z - head.z)
      beacon.material.emissiveIntensity = sim.alarm ? 2.4 : 1.1
    },
  }
}

// ============================================================
// 移栽机械臂：转台 + 双节臂 + 双指爪
// ============================================================
function transplantArm() {
  const root = new THREE.Group(); root.name = 'transplant-arm'; root.position.set(-7.2, .25, 1.7)
  root.add(cyl(.36, .1, 0x5f7f84, [0, .05, 0], { metalness: .4, roughness: .45 }))     // 底盘
  root.add(cyl(.2, .16, 0x416d78, [0, .18, 0], { metalness: .5, roughness: .38 }))     // 转台
  for (let i = 0; i < 6; i++) root.add(bar(.02, .03, .07, 0xdfe8e4, [Math.cos(i * 1.05) * .26, .11, Math.sin(i * 1.05) * .26]))
  root.add(bar(.13, 1.0, .13, 0xcbd8d2, [0, .72, 0], { metalness: .45 }))              // 立柱
  root.add(box(.16, .16, .18, 0x4a8aa0, [0, 1.22, 0]))                                  // 肩关节
  const arm = new THREE.Group(); arm.position.set(.05, 1.22, 0)
  arm.add(box(.78, .12, .12, 0x8ccdb2, [.4, 0, 0], { metalness: .4, roughness: .38 })) // 上臂
  arm.add(box(.1, .1, .16, 0x4a8aa0, [.78, 0, 0]))                                     // 肘关节
  arm.add(box(.34, .09, .09, 0xcbd8d2, [.96, -.02, 0], { metalness: .45 }))            // 小臂
  // 双指爪
  const claw = new THREE.Group(); claw.position.set(1.16, -.04, 0)
  for (const pz of [-.07, .07]) claw.add(box(.2, .06, .05, 0x4a8aa0, [.06, 0, pz]))
  claw.add(box(.09, .1, .19, 0x5f7f84, [-.02, .02, 0]))
  arm.add(claw)
  root.add(arm)
  return {
    root, arm, claw,
    update(sim) {
      const stage = sim.transplant.stage; const p = sim.transplant.stageTime
      arm.position.y = stage === 2 ? 1.42 : stage === 3 ? 1.08 : 1.22
      arm.rotation.z = stage === 1 ? -.34 : stage === 2 ? .12 : stage === 3 ? .32 : 0
      claw.scale.x = stage === 1 ? .7 : stage === 3 ? 1.16 : .9
      claw.position.y = -.04 + Math.sin(p * 3) * .015
    },
  }
}

export function createSiteModels() {
  const root = new THREE.Group(); root.name = 'smart-greenhouse-base'
  const entities = []
  const register = (item, meta) => { const entity = { root: item.root, ...meta }; item.root.traverse(node => { node.userData.entity = entity }); entities.push(entity); return entity }
  const greenhouses = [-7, 0, 7].map((x, i) => greenhouse(x, ['育苗温室', '叶菜温室', '果蔬温室'][i])); greenhouses.forEach(item => root.add(item.root))
  const road = roadNetwork(); root.add(road.root); const pv = solarArray(); root.add(pv.root); const hub = powerHub(); root.add(hub.root)
  const flows = [powerFlow([10.4, .9, -2.4], [-8.5, 1.0, 6.55]), powerFlow([-2.9, 1.0, 6.55], [-7, 1.0, -3]), powerFlow([-2.9, 1.0, 6.55], [0, 1.0, -3]), powerFlow([-2.9, 1.0, 6.55], [7, 1.0, -3])]; flows.forEach(flow => root.add(flow.root))
  const storage = warehouse('育苗仓储中心', [1.8, 0, 6.55], [2.4, 1.35, 1.7]); const water = waterStation('水肥一体化处理站', [5.8, 0, 6.55], [2.2, 1.2, 1.7]); root.add(storage.root, water.root)
  const arm = transplantArm(); arm.root.position.set(-7.2, .25, 1.0); root.add(arm.root)
  // 巡检车绕外圈环路跑：x = ±10 两条纵路 + z = -6.3 / 5.1 两条横路。
  // 原来两台车都跑 z = -5.1 那条线 —— 那是从三栋温室内部穿过去的，
  // 车一路撞穿端墙、拱肋和苗床。
  const ring = ringPoints([[-10, -6.3], [10, -6.3], [10, 5.1], [-10, 5.1]])
  const inspection = vehicle('园区巡检小车', ring, 0x4cc49b)
  const powerCar = vehicle('电力运维巡检车', ring, 0x3480c1)
  root.add(inspection.root, powerCar.root)
  // 绿化：沿园区外围点几棵树，浅色场地才有生机
  // (12.0, -2.2) 那棵原来在台子外面 —— 台板只有 x ±11.5，树干整根悬在台沿外；
  // 挪到东侧环路东边，树冠正好压在路肩外沿。
  for (const [tx, tz, ts] of [[-11.3, -6.8, 1.1], [-11.3, 3.2, .95], [11.3, 4.6, .9], [-11.2, 6.9, .85], [11.2, 6.9, .95], [11.05, 2.3, .9], [8.6, 7.4, .85]]) root.add(tree(tx, tz, ts))

  greenhouses.forEach((item, i) => register(item, { id: `greenhouse-${i}`, type: 'greenhouse', name: item.root.name, category: '农业工序', metrics: ['温度 24.6 ℃', '湿度 68%', 'CO₂ 720 ppm', '土壤 42%'] }))
  register(storage, { id: 'nursery-storage', type: 'storage', name: '育苗仓储中心', category: '农业设施', metrics: ['苗盘 1,280 盘', '环境 23.8 ℃', '库存在线'] })
  register(water, { id: 'water-fertilizer', type: 'water', name: '水肥一体化处理站', category: '农业设施', metrics: ['流量 8.2 m³/h', 'EC 1.42 mS/cm', '水箱 78%'] })
  register(pv, { id: 'pv-array', type: 'pv', name: '分布式光伏阵列', category: '电力设备', metrics: ['装机 180 kWp', '跟随日照发电', '并网在线'] })
  register(hub, { id: 'energy-hub', type: 'energy', name: '储能与配电枢纽', category: '电力设备', metrics: ['储能 SOC 72%', '微网在线', '备用可用'] })
  register(arm, { id: 'transplant-arm', type: 'robot', name: '移栽机械臂', category: '农业工序', metrics: ['阶段 等待', '夹爪 已复位', '作业节拍 13 s'] })
  register(inspection, { id: 'inspection-car', type: 'vehicle', name: '园区巡检小车', category: '巡检运维', metrics: ['自动巡航', '跟车间距 2.6 m', '电量 86%'] })
  register(powerCar, { id: 'power-car', type: 'vehicle', name: '电力运维巡检车', category: '巡检运维', metrics: ['配电优先', '路线在线', '电量 91%'] })
  const focus = [greenhouses[1].root, arm.root, water.root, hub.control, pv.root]
  return { root, entities, focus, update(sim, dt) { greenhouses.forEach(item => item.update(sim)); pv.update(sim); hub.update(sim); arm.update(sim); inspection.update(sim); powerCar.update(sim); flows.forEach(flow => flow.update(sim, dt)) } }
}
