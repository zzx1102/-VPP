// ============================================================
// 全域站群 · 多户号聚合沙盘 —— 站型建模
//
// 10 个户号全部来自后台台账「设备列表」：3 座充电站 + 3 座储能站 +
// 3 座光伏站 + 1 座办公楼宇，字段一一对应
//（户号编码 / 户号名称 / 所属用户 / 资源类型 / 设备类型 / 台数 / 额定功率 / 最大可下调）。
//
// 每座站占一块 9 × 6.6 的台板，按 3 列 × 4 行网格排开，同类横排：
//   第 1 行 充电设施 CHARGE     第 2 行 电化学储能 STORAGE
//   第 3 行 光伏电站 PV         第 4 行 楼宇照明 LOAD
// 这样"三座充电站谁大谁小"一眼能比出来 —— 这也正是台账最想让人看到的东西。
//
// 建模原则沿用另外两套沙盘：不做写实 BIM，只做一眼能读懂的体块示意，
// 但每一类的"结构语言"必须不一样 ——
//   充电站 = 光伏车棚 + 成排桩 + 车位线；储能站 = 集装箱 + PCS 柜 + 升压变；
//   地面光伏 = 倾斜支架阵列；屋顶光伏 = 坡屋面 + 屋面阵列；办公楼 = 亮窗立面 + 路灯。
// ============================================================
import * as THREE from 'three'
import { pbr, glow, contactShadow } from './materials.js'
import { outlineRect } from './park-models.js'

export { outlineRect }

// ---------------- 台板与网格 ----------------
export const PAD = { w: 9.0, d: 6.6, t: 0.45 }
// 行距 9.75（板深 6.6 → 留 3.15 净空）：再窄的话，透视一压缩
// 后面两行就贴在一起，四行的层次读不出来了
const COLS = [-11.6, 0, 11.6]
const ROWS = [-14.6, -4.85, 4.85, 14.6]

// ---------------- 台账数据 ----------------
// rated：额定功率 MW；down：最大可下调 MW；count：台数
// stalls：车位数（仅充电站）。台账「台数」必须等于模型里真正摆出来的桩数 ——
// 原来写成 16/10/6，模型按车棚宽度只排得下 5/4/3 根，一数就露馅。
// 一台桩对一个车位，桩均功率才是可信的（0.26/5 ≈ 52 kW、0.36/3 = 120 kW）。
export const FLEET = [
  { id: 'cz-ev', code: 'M-CZ-EV-01', name: '长治充电设施', user: '长治潞州区用户', kind: 'CHARGE', device: '充电桩', count: 5, stalls: 5, rated: 0.26, down: 0.15, col: 0, row: 0 },
  { id: 'dt-ev', code: 'M-DT-EV-01', name: '大同充电桩组', user: '大同运营用户', kind: 'CHARGE', device: '充电桩', count: 4, stalls: 4, rated: 0.30, down: 0.18, col: 1, row: 0 },
  { id: 'ty-ev', code: 'M-TY-EV-01', name: '太原充电站', user: '太原工业用户', kind: 'CHARGE', device: '充电桩', count: 3, stalls: 3, rated: 0.36, down: 0.22, col: 2, row: 0 },

  // 舱数由 two = rated >= 0.35 决定（0.35 及以上摆两舱），
  // 所以 count 必须跟着走，否则「2 个舱 · 1 台」自相矛盾
  { id: 'jz-ess', code: 'M-JZ-ESS-01', name: '晋中储能站', user: '长治园区用户', kind: 'STORAGE', device: '电化学储能', count: 1, rated: 0.28, down: 0.24, col: 0, row: 1 },
  { id: 'yc-ess', code: 'M-YC-ESS-01', name: '运城储能站', user: '运城设施用户', kind: 'STORAGE', device: '电化学储能', count: 2, rated: 0.35, down: 0.30, col: 1, row: 1 },
  { id: 'ty-ess', code: 'M-TY-ESS-02', name: '太原储能站', user: '太原工业用户', kind: 'STORAGE', device: '电化学储能', count: 2, rated: 0.40, down: 0.35, col: 2, row: 1 },

  { id: 'yc-pv', code: 'M-YC-PV-01', name: '运城光伏电站', user: '运城设施用户', kind: 'PV', device: '地面光伏', count: 1, rated: 0.72, down: 0.06, col: 0, row: 2 },
  { id: 'dt-pv', code: 'M-DT-PV-01', name: '大同分布式光伏', user: '大同运营用户', kind: 'PV', device: '地面光伏', count: 1, rated: 0.62, down: 0.05, col: 1, row: 2 },
  { id: 'ty-pv', code: 'M-TY-PV-01', name: '太原屋顶光伏', user: '太原工业用户', kind: 'PVROOF', device: '屋顶光伏', count: 1, rated: 0.48, down: 0.04, col: 2, row: 2 },

  { id: 'yq-off', code: 'M-YQ-OFF-01', name: '阳泉办公楼宇', user: '大同运营用户', kind: 'LOAD', device: '照明负荷', count: 20, rated: 0.36, down: 0.11, col: 1, row: 3 },
].map(s => ({ ...s, x: COLS[s.col], z: ROWS[s.row] }))

// 站型 → 资源类型 / 主色 / 中文名。颜色沿用户号03 的四类资源色，
// 让"充电蓝 / 储能绿 / 光伏黄 / 负荷橙"在三套沙盘里是同一套语言。
export const KIND = {
  CHARGE: { type: 'CHARGE', color: '#5aa9f0', hex: 0x5aa9f0, text: '充电设施', icon: '⚡' },
  STORAGE: { type: 'STORAGE', color: '#45d3a0', hex: 0x45d3a0, text: '电化学储能', icon: '🔋' },
  PV: { type: 'PV', color: '#f2d05a', hex: 0xf2d05a, text: '地面光伏', icon: '☀' },
  PVROOF: { type: 'PV', color: '#f2d05a', hex: 0xf2d05a, text: '屋顶光伏', icon: '☀' },
  LOAD: { type: 'LOAD', color: '#f5a44a', hex: 0xf5a44a, text: '照明负荷', icon: '💡' },
}

const FONT = '"Microsoft YaHei", "PingFang SC", sans-serif'
const MONO = 'Consolas, "Courier New", monospace'

// ---------------- canvas / 几何小工具 ----------------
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

function box(w, h, d, color, surface, pos, opts = {}) {
  const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), pbr(color, surface, opts))
  m.position.set(pos[0], pos[1], pos[2])
  m.castShadow = true
  m.receiveShadow = true
  return m
}
// 细杆默认不投影：一座充电站几十根立柱都投的话，阴影贴图会糊成一片
function bar(w, h, d, color, surface, pos, opts = {}) {
  const m = box(w, h, d, color, surface, pos, opts)
  m.castShadow = false
  return m
}
function cyl(r, h, color, surface, pos, seg = 16, opts = {}) {
  const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, h, seg), pbr(color, surface, opts))
  m.position.set(pos[0], pos[1], pos[2])
  m.castShadow = true
  m.receiveShadow = true
  return m
}

// ---------------- 贴图 ----------------
// 台板顶面：深色沥青 + 2 米混凝土分仓缝 + 边缘收边带 + 排水沟 + 污渍。10 块板共用一张。
// 上一版只有 1 米淡网格（alpha .09），投影后基本看不见，整块台板读作"一块深色贴图"；
// 现在是"沥青场坪 + 混凝土收边 + 排水沟"，同一块板上就有了三种铺装层次。
let deckMat = null
function deckMaterial() {
  if (deckMat) return deckMat
  const S = 512
  const { c, ctx } = canvasOf(S, Math.round((S * PAD.d) / PAD.w))
  const H = c.height
  ctx.fillStyle = '#0d2130'
  ctx.fillRect(0, 0, S, H)
  const g = ctx.createRadialGradient(S * 0.5, H * 0.46, 30, S * 0.5, H * 0.46, S * 0.66)
  g.addColorStop(0, 'rgba(40,96,128,0.42)')
  g.addColorStop(1, 'rgba(5,16,26,0.5)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, S, H)

  const cell = S / PAD.w // 1 米一格
  // 沥青颗粒
  for (let i = 0; i < 5200; i++) {
    ctx.fillStyle = `rgba(${110 + Math.random() * 60},${170 + Math.random() * 50},215,${0.02 + Math.random() * 0.05})`
    ctx.fillRect(Math.random() * S, Math.random() * H, 1.5, 1.5)
  }

  // 混凝土收边带：沿台板四边一圈 0.45m 的浅色铺装，给场坪一个"边界"
  const apron = Math.round(cell * 0.45)
  ctx.fillStyle = 'rgba(96,134,158,0.13)'
  ctx.fillRect(0, 0, S, apron)
  ctx.fillRect(0, H - apron, S, apron)
  ctx.fillRect(0, 0, apron, H)
  ctx.fillRect(S - apron, 0, apron, H)
  ctx.strokeStyle = 'rgba(120,168,196,0.22)'
  ctx.lineWidth = 1.5
  ctx.strokeRect(apron, apron, S - apron * 2, H - apron * 2)

  // 排水沟：沿收边带内侧一条，带篦子横档
  const gutterY = H - apron - Math.round(cell * 0.22)
  ctx.fillStyle = 'rgba(4,12,20,0.72)'
  ctx.fillRect(apron, gutterY, S - apron * 2, Math.max(4, cell * 0.16))
  ctx.strokeStyle = 'rgba(110,152,180,0.2)'
  ctx.lineWidth = 1
  for (let x = apron + 6; x < S - apron; x += 9) {
    ctx.beginPath(); ctx.moveTo(x, gutterY); ctx.lineTo(x, gutterY + Math.max(4, cell * 0.16)); ctx.stroke()
  }

  // 2 米混凝土分仓缝：比 1 米网格更实，是场坪真正"铺装过"的证据
  ctx.strokeStyle = 'rgba(120,182,216,0.16)'
  ctx.lineWidth = 1.6
  for (let x = 0; x <= S; x += cell * 2) {
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke()
  }
  for (let y = 0; y <= H; y += cell * 2) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(S, y); ctx.stroke()
  }
  // 1 米细网格：压得更淡，只做"尺度参照"
  ctx.strokeStyle = 'rgba(88,168,208,0.055)'
  ctx.lineWidth = 1
  for (let x = 0; x <= S; x += cell) {
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke()
  }
  for (let y = 0; y <= H; y += cell) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(S, y); ctx.stroke()
  }

  // 低频污渍：设备下沿的油渍/水痕，打散"纯色板"的均质感
  for (let i = 0; i < 14; i++) {
    const cx = Math.random() * S
    const cy = Math.random() * H
    const r = 18 + Math.random() * 54
    const rg = ctx.createRadialGradient(cx, cy, 0, cx, cy, r)
    rg.addColorStop(0, `rgba(6,18,28,${0.1 + Math.random() * 0.12})`)
    rg.addColorStop(1, 'rgba(6,18,28,0)')
    ctx.fillStyle = rg
    ctx.fillRect(cx - r, cy - r, r * 2, r * 2)
  }

  deckMat = pbr(0xffffff, 'concrete', { map: texOf(c), roughness: 0.74, unique: true })
  return deckMat
}

// 储能集装箱：深蓝灰波纹板 + 绿色标识带 + 散热格栅
let corrTex = null
function corrugatedTexture() {
  if (corrTex) return corrTex
  const W = 512, H = 256
  const { c, ctx } = canvasOf(W, H)
  ctx.fillStyle = '#27414f'
  ctx.fillRect(0, 0, W, H)
  for (let x = 0; x < W; x += 16) {
    const g = ctx.createLinearGradient(x, 0, x + 16, 0)
    g.addColorStop(0, 'rgba(255,255,255,0.14)')
    g.addColorStop(0.45, 'rgba(112,142,162,0.15)')
    g.addColorStop(0.55, 'rgba(4,14,22,0.36)')
    g.addColorStop(1, 'rgba(255,255,255,0.05)')
    ctx.fillStyle = g
    ctx.fillRect(x, 0, 16, H)
  }
  // 上下包边（箱体顶梁/底梁）
  ctx.fillStyle = 'rgba(8,22,32,0.85)'
  ctx.fillRect(0, 0, W, 14)
  ctx.fillRect(0, H - 14, W, 14)
  // 两道横向板缝：整张钢板是分幅压出来的，只有竖肋会像一块塑料瓦楞板
  ctx.strokeStyle = 'rgba(6,18,26,0.45)'
  ctx.lineWidth = 2
  for (const y of [H * 0.36, H * 0.68]) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke()
  }
  // 注意：铭牌 / 散热格栅 / 门缝都改成了几何件。
  // 早先把它们画在贴图里，结果六个面共用同一套 UV，
  // 两个舱的前后左右各贴了一遍同一块"假铭牌"，近景一眼就露馅。
  corrTex = texOf(c)
  return corrTex
}

// 光伏电池片：6×6 双色片 + 银框。单块板贴一整张，比用 frame mesh 垫底稳。
let solarTex = null
function solarTexture() {
  if (solarTex) return solarTex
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
      ctx.strokeStyle = 'rgba(170,210,250,0.32)'
      ctx.lineWidth = 1.4
      ctx.strokeRect(col * s + 3, r * s + 3, s - 6, s - 6)
    }
  }
  ctx.strokeStyle = 'rgba(198,216,230,0.9)'
  ctx.lineWidth = 9
  ctx.strokeRect(4.5, 4.5, S - 9, S - 9)
  solarTex = texOf(c)
  return solarTex
}
let solarMat = null
function solarMaterial() {
  if (!solarMat) {
    solarMat = pbr(0xffffff, 'solarCell', { map: solarTexture(), unique: true })
  }
  return solarMat
}
let frameMat = null
function panelFrameMaterial() {
  if (!frameMat) frameMat = pbr(0x9aa9b4, 'metal', { roughness: 0.46 })
  return frameMat
}
function solarPanel(w, d) {
  // 多材质：只有顶面贴电池片，四个侧面用铝型材色。
  // 整块都贴电池片的话，从侧面看就是"蓝板子"——真实组件四周是一圈 3cm 的铝边框。
  const face = solarMaterial()
  const frame = panelFrameMaterial()
  const m = new THREE.Mesh(
    new THREE.BoxGeometry(w, 0.05, d),
    [frame, frame, face, frame, frame, frame]
  )
  m.castShadow = true
  m.receiveShadow = true
  return m
}

// 建筑立面：大窗格 + "整层一起亮"的规律（真实写字楼就是这么亮灯的）
// 同一张贴图既当 map 又当 emissiveMap，暗部不发光、亮窗发光，不用画两张图。
function facadeTexture(cols, rows, litRate) {
  const S = 512
  const { c, ctx } = canvasOf(S, S)
  ctx.fillStyle = '#182b3d'
  ctx.fillRect(0, 0, S, S)
  const cw = S / cols
  const ch = S / rows
  for (let r = 0; r < rows; r++) {
    const floorLit = Math.random() < 0.62 ? 1 : 0.35
    for (let col = 0; col < cols; col++) {
      const lit = Math.random() < litRate * floorLit
      const warm = Math.random() < 0.88
      ctx.fillStyle = lit
        ? (warm ? 'rgba(255,206,140,0.96)' : 'rgba(148,214,246,0.74)')
        : 'rgba(26,48,68,0.95)'
      ctx.fillRect(col * cw + 7, r * ch + 9, cw - 14, ch - 20)
    }
  }
  ctx.strokeStyle = 'rgba(120,170,205,0.22)'
  ctx.lineWidth = 3
  for (let r = 0; r <= rows; r++) {
    ctx.beginPath(); ctx.moveTo(0, r * ch); ctx.lineTo(S, r * ch); ctx.stroke()
  }
  return texOf(c)
}

// 百叶（逆变器房 / 配电箱外立面）
let louverTex = null
function louverTexture() {
  if (louverTex) return louverTex
  const { c, ctx } = canvasOf(256, 256)
  ctx.fillStyle = '#7d8e9c'
  ctx.fillRect(0, 0, 256, 256)
  ctx.strokeStyle = 'rgba(40,56,70,0.62)'
  ctx.lineWidth = 5
  for (let y = 8; y < 256; y += 14) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(256, y); ctx.stroke()
  }
  louverTex = texOf(c)
  return louverTex
}

// 厂房压型钢板外墙：竖向肋 + 每 4 根一道板缝 + 上下包边。
// 纯色大白盒在近景里完全读不出尺度——墙体没有一点纹理，5.8 米和 58 米看起来一样。
let cladTex = null
function cladTexture() {
  if (cladTex) return cladTex
  const W = 512, H = 256
  const { c, ctx } = canvasOf(W, H)
  ctx.fillStyle = '#b7c5cf'
  ctx.fillRect(0, 0, W, H)
  for (let x = 0; x < W; x += 16) {
    const g = ctx.createLinearGradient(x, 0, x + 16, 0)
    g.addColorStop(0, 'rgba(255,255,255,0.5)')
    g.addColorStop(0.5, 'rgba(170,188,200,0.26)')
    g.addColorStop(1, 'rgba(92,114,130,0.3)')
    ctx.fillStyle = g
    ctx.fillRect(x, 0, 16, H)
  }
  ctx.strokeStyle = 'rgba(84,106,122,0.5)'
  ctx.lineWidth = 2
  for (let x = 0; x <= W; x += 64) {
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke()
  }
  ctx.fillStyle = 'rgba(70,92,108,0.5)'
  ctx.fillRect(0, 0, W, 9)
  ctx.fillRect(0, H - 9, W, 9)
  cladTex = texOf(c)
  cladTex.wrapS = cladTex.wrapT = THREE.RepeatWrapping
  cladTex.repeat.set(2, 1)
  return cladTex
}

// 小铭牌：白底 + 左侧色条 + 一行字。门牌 / 设备编号 / 高压警示都是这块。
const plateTexCache = new Map()
function plateTexture(text, accent = '#35505f') {
  const key = text + '|' + accent
  if (plateTexCache.has(key)) return plateTexCache.get(key)
  const W = 256, H = 64
  const { c, ctx } = canvasOf(W, H)
  ctx.fillStyle = '#e6eef4'
  ctx.fillRect(0, 0, W, H)
  ctx.fillStyle = accent
  ctx.fillRect(0, 0, 9, H)
  ctx.strokeStyle = 'rgba(40,60,76,0.35)'
  ctx.lineWidth = 3
  ctx.strokeRect(1.5, 1.5, W - 3, H - 3)
  ctx.fillStyle = '#17303f'
  // 字号按字数自适应并整体居中。
  // 固定 27px + 左对齐时，"消防沙"这种 3 字标签只占牌子左边 40%，
  // 剩下全是白底 —— 在一米外看就是一块空白铝板，字反而看不见。
  const font = size => `bold ${size}px "Microsoft YaHei", sans-serif`
  ctx.font = font(34)
  const w0 = ctx.measureText(text).width
  const size = Math.round(34 * Math.min(1.55, (W - 40) / Math.max(1, w0)))
  ctx.font = font(size)
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(text, W / 2 + 4, H / 2 + 1)
  const t = texOf(c)
  plateTexCache.set(key, t)
  return t
}

// 充电桩屏幕：深色 UI + 大写功率 + 分段 SOC。
// 用贴图而不是纯色发光块——一根纯青色的小方块在近景里完全读不出"这是充电桩"。
// 功率必须按站生成：原来写死 120 kW，可 cz-ev 台账是 0.26MW/5桩 = 52kW，
// 屏幕上却写着 120，凑近一看就和右栏的"桩均功率"打起来了。
const pileScreenCache = new Map()
function pileScreenTexture(kw = 120) {
  if (pileScreenCache.has(kw)) return pileScreenCache.get(kw)
  const { c, ctx } = canvasOf(128, 160)
  ctx.fillStyle = '#08161f'
  ctx.fillRect(0, 0, 128, 160)
  // 顶部状态条
  ctx.fillStyle = 'rgba(90,169,240,0.92)'
  ctx.fillRect(0, 0, 128, 20)
  ctx.fillStyle = '#04121c'
  ctx.font = 'bold 13px "Microsoft YaHei", sans-serif'
  ctx.textBaseline = 'middle'
  ctx.fillText('充 电 中', 9, 11)
  // 小圆点
  ctx.fillStyle = 'rgba(69,211,160,0.95)'
  ctx.beginPath(); ctx.arc(112, 10, 4, 0, Math.PI * 2); ctx.fill()
  // 功率：数字缩到 46px，'kW' 单独排到数字右侧，别压在一起
  const num = String(kw)
  ctx.fillStyle = '#8fe6ff'
  ctx.font = 'bold 46px Consolas, monospace'
  ctx.fillText(num, 8, 64)
  const numW = ctx.measureText(num).width
  ctx.fillStyle = 'rgba(150,200,225,0.95)'
  ctx.font = 'bold 16px Consolas, monospace'
  ctx.fillText('kW', Math.min(100, 8 + numW + 6), 72)
  // 分隔线
  ctx.fillStyle = 'rgba(90,169,240,0.35)'
  ctx.fillRect(8, 98, 112, 2)
  // SOC 分段
  ctx.fillStyle = 'rgba(140,180,205,0.75)'
  ctx.font = 'bold 12px Consolas, monospace'
  ctx.fillText('SOC', 8, 112)
  for (let i = 0; i < 6; i++) {
    ctx.fillStyle = i < 4 ? 'rgba(69,211,160,0.95)' : 'rgba(60,90,110,0.9)'
    ctx.fillRect(10 + i * 18, 122, 14, 10)
  }
  // 底部时间
  ctx.fillStyle = 'rgba(120,160,185,0.8)'
  ctx.font = '11px Consolas, monospace'
  ctx.fillText('00:23:18', 8, 148)
  const t = texOf(c)
  pileScreenCache.set(kw, t)
  return t
}

// 桩编号牌：深底 + 青字。车位地贴那套是白字，贴到近白的桩身上等于没贴。
const pileTagCache = new Map()
function pileTagTexture(n) {
  if (pileTagCache.has(n)) return pileTagCache.get(n)
  const W = 128, H = 40
  const { c, ctx } = canvasOf(W, H)
  ctx.fillStyle = '#1b2c39'
  ctx.fillRect(0, 0, W, H)
  ctx.strokeStyle = 'rgba(90,169,240,0.55)'
  ctx.lineWidth = 3
  ctx.strokeRect(1.5, 1.5, W - 3, H - 3)
  ctx.fillStyle = '#8fe6ff'
  ctx.font = 'bold 26px Consolas, monospace'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(String(n).padStart(2, '0'), W / 2, H / 2 + 1)
  const t = texOf(c)
  pileTagCache.set(n, t)
  return t
}

// 车位编号：每格一块小地贴，白字压在深色沥青上
const bayTexCache = new Map()
function bayNumberTexture(n) {
  if (bayTexCache.has(n)) return bayTexCache.get(n)
  const { c, ctx } = canvasOf(96, 96)
  ctx.clearRect(0, 0, 96, 96)
  ctx.fillStyle = 'rgba(226,240,248,0.55)'
  ctx.font = 'bold 64px Consolas, monospace'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(String(n).padStart(2, '0'), 48, 50)
  const t = texOf(c)
  bayTexCache.set(n, t)
  return t
}

// 站名牌：两块小牌面（站名 + 户号编码）。10 座站台板上都立一块，
// 近看能读出"这是哪座站"，远看是一排统一制式的标识牌。
const siteSignCache = new Map()
function siteSignTexture(name, code, accent) {
  const key = name + '|' + code + '|' + accent
  if (siteSignCache.has(key)) return siteSignCache.get(key)
  const W = 256, H = 128
  const { c, ctx } = canvasOf(W, H)
  ctx.fillStyle = '#0e1f2b'
  ctx.fillRect(0, 0, W, H)
  ctx.fillStyle = accent
  ctx.fillRect(0, 0, 8, H)
  ctx.strokeStyle = 'rgba(150,190,215,0.45)'
  ctx.lineWidth = 3
  ctx.strokeRect(1.5, 1.5, W - 3, H - 3)
  ctx.fillStyle = '#eaf4fa'
  ctx.font = 'bold 30px "Microsoft YaHei", sans-serif'
  ctx.textBaseline = 'middle'
  ctx.fillText(name, 22, 46)
  ctx.fillStyle = 'rgba(150,195,220,0.9)'
  ctx.font = 'bold 22px Consolas, monospace'
  ctx.fillText(code, 22, 92)
  const t = texOf(c)
  siteSignCache.set(key, t)
  return t
}

// ---------------- 悬浮标签 ----------------
// 三行：户号编码 / 户号名称 / 额定功率 + 台数。
// 场景里没有 CSS2DRenderer，只能用 sprite；字号在 canvas 里要占够高度，
// 否则 40 米开外就是一坨糊点。
//
// 10 个标签同屏必然互相压（总览时尤甚），所以标签尺寸只做到台板宽的 2/3，
// 再靠 updateLabels() 做屏幕矩形碰撞剔除 —— 谁先占位谁显示，被压住的让位。
// 侧栏清单补足"没显示出来的那几座站"。
const LW = 512
const LH = 208
// 6.4×2.6 时 10 块牌子在总览里几乎糊成一片深色卡墙，把身后的站台、光伏阵列
// 全压住了。缩到 5.5×2.2（面积 -27%）再配合背板降透明度，牌子才只是"标注"
// 而不是"盖在场景上的十张贴纸"。字号没动 —— 都在 canvas 里按像素排。
const LABEL_W = 5.9
const LABEL_H = 2.3
function createStationLabel(cfg, accent) {
  const { c, ctx } = canvasOf(LW, LH)
  const tex = texOf(c)
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: tex,
    transparent: true,
    depthWrite: false,
    sizeAttenuation: true,
  }))
  sprite.scale.set(LABEL_W, LABEL_H, 1)
  sprite.renderOrder = 30

  ctx.clearRect(0, 0, LW, LH)
  // 背板
  roundRect(ctx, 5, 5, LW - 10, LH - 12, 22)
  // 背板别做实：0.90 的实底在总览里叠十块，整片区域就成了一块死黑
  ctx.fillStyle = 'rgba(5,17,28,0.76)'
  ctx.fill()
  ctx.lineWidth = 3
  ctx.strokeStyle = 'rgba(96,158,198,0.5)'
  ctx.stroke()
  // 左侧色条：一眼分清是哪类资源
  ctx.fillStyle = accent
  roundRect(ctx, 20, 26, 9, LH - 62, 4)
  ctx.fill()

  ctx.textBaseline = 'middle'
  // 户号编码
  ctx.font = `600 26px ${MONO}`
  ctx.fillStyle = 'rgba(126,168,198,0.95)'
  ctx.fillText(cfg.code, 44, 46)
  // 户号名称
  ctx.font = `700 50px ${FONT}`
  ctx.fillStyle = 'rgba(230,244,255,0.98)'
  ctx.fillText(cfg.name, 42, 102)
  // 额定功率 + 台数
  ctx.font = `700 42px ${MONO}`
  ctx.fillStyle = accent
  ctx.fillText(`${cfg.rated.toFixed(3)}`, 42, 164)
  const wNum = ctx.measureText(`${cfg.rated.toFixed(3)}`).width
  ctx.font = `600 28px ${MONO}`
  ctx.fillStyle = 'rgba(150,190,215,0.9)'
  ctx.fillText('MW', 42 + wNum + 10, 168)
  ctx.textAlign = 'right'
  ctx.font = `600 26px ${FONT}`
  ctx.fillStyle = 'rgba(150,190,215,0.86)'
  ctx.fillText(`${cfg.count} 台`, LW - 34, 166)
  ctx.textAlign = 'left'

  tex.needsUpdate = true
  return {
    sprite,
    dispose() {
      tex.dispose()
      sprite.material.dispose()
    },
  }
}

// ============================================================
// 站型 1：充电站（光伏车棚 + 成排充电桩 + 车位）
// 台数 16 / 10 / 6 → 车棚下画 5 / 4 / 3 个车位，规模差异直接看得见
// ============================================================
function buildCharge(cfg) {
  const g = new THREE.Group()
  const acc = KIND.CHARGE.hex
  // 车位/桩数直接由台账给：count 与模型必须一一对应，不能再按 count 猜
  const stalls = cfg.stalls || (cfg.count >= 16 ? 5 : cfg.count >= 10 ? 4 : 3)
  // 单桩额定功率：0.26MW / 5 桩 = 52kW，桩屏幕显示这个数才和右栏对得上
  const pileKw = Math.round((cfg.rated * 1000) / stalls)
  const stallW = 1.05
  const span = stalls * stallW          // 车位总宽
  const cw = span + 0.8                 // 车棚宽
  const half = cw / 2
  const canopyY = 2.62                  // 棚面下沿
  const zBack = -2.275                  // 棚后沿
  const zFront = 1.675                  // 棚前沿

  const lineMat = pbr(0xdbe8f2, 'matte', { transparent: true, opacity: 0.4 })

  // ---- 车位线 + 车位编号 ----
  for (let i = 0; i <= stalls; i++) {
    const x = -span / 2 + i * stallW
    // 车位深 3.0（车长 1.9 的 1.58 倍，接近真实的 5.3/4.8）：原来画 3.5，
    // 车只占中间一小截，车尾到桩中间空出一大片，看着像"车位没停满"
    const bar1 = new THREE.Mesh(new THREE.BoxGeometry(0.045, 0.008, 3.0), lineMat)
    bar1.position.set(x, 0.006, -1.0)
    g.add(bar1)
  }
  const front = new THREE.Mesh(new THREE.BoxGeometry(span, 0.008, 0.045), lineMat)
  front.position.set(0, 0.006, -2.5)
  g.add(front)
  // 编号地贴：白字压在沥青上，俯视时每格车位都有自己的号
  for (let i = 0; i < stalls; i++) {
    const x = -span / 2 + stallW * (i + 0.5)
    const num = new THREE.Mesh(
      new THREE.PlaneGeometry(0.42, 0.42),
      new THREE.MeshBasicMaterial({ map: bayNumberTexture(i + 1), transparent: true, depthWrite: false })
    )
    num.rotation.x = -Math.PI / 2
    // 编号放在车位入口端并左偏 0.28：放中间会被车压住、放正中会被桩挡住
    num.position.set(x - 0.28, 0.009, 0.28)
    num.renderOrder = 1
    g.add(num)
    // 挡车器：横在车位尽头的一根橡胶减速带，空车位靠它才不像"画了几条线"
    // 本体用 0x203342 时和场坪同色，远看只剩 4 段黄条"浮在地上"，
    // 换成偏灰的混凝土色，黄黑警示才有依附的实体
    g.add(bar(0.86, 0.07, 0.13, 0x566b79, 'concrete', [x, 0.035, -2.22]))
    for (let k = 0; k < 4; k++) {
      g.add(bar(0.11, 0.012, 0.135, 0xd8c168, 'matte', [x - 0.3 + k * 0.2, 0.075, -2.22]))
    }
  }

  // ---- 车棚：柱 + 柱脚 + 檩条 + 顶板 + 檐口 + 落水管 ----
  for (const sx of [-1, 1]) for (const cz of [-2.05, 1.45]) {
    g.add(box(0.14, canopyY, 0.14, 0x33495a, 'paintedMetal', [sx * (half - 0.12), canopyY / 2, cz]))
    // 柱脚：比柱子大一圈的底板 + 两侧加劲肋
    g.add(box(0.32, 0.07, 0.32, 0x27394a, 'matte', [sx * (half - 0.12), 0.035, cz]))
    for (const r of [-1, 1]) {
      g.add(bar(0.16, 0.1, 0.02, 0x2c3f4e, 'paintedMetal', [sx * (half - 0.12) + r * 0.09, 0.12, cz]))
    }
  }
  const slabY = canopyY + 0.05
  // 檩条：顶板下 5 道横向钢梁，棚底才不是一个空盒子
  for (let i = 0; i < 5; i++) {
    const cz = zBack + 0.3 + i * ((zFront - zBack - 0.6) / 4)
    g.add(bar(cw + 0.24, 0.075, 0.06, 0x3a5164, 'paintedMetal', [0, canopyY - 0.04, cz]))
  }
  // 顶板改哑光：paintedMetal 的朝上大平面会把环境里的青色背光板整块反出来，
  // 远看是一顶薄荷绿的棚顶，和"深色钢结构"完全不是一回事
  g.add(box(cw + 0.34, 0.1, (zFront - zBack), 0x2f4354, 'matte', [0, slabY, (zFront + zBack) / 2]))
  // 檐口
  g.add(box(cw + 0.4, 0.16, 0.1, 0x223447, 'paintedMetal', [0, slabY + 0.03, zFront + 0.02]))
  g.add(box(cw + 0.4, 0.16, 0.1, 0x223447, 'paintedMetal', [0, slabY + 0.03, zBack - 0.02]))
  // 落水管：右侧一根竖管 + 上弯头 + 底部散水
  const pipeX = half + 0.02
  g.add(cyl(0.038, 2.5, 0x2d4353, 'paintedMetal', [pipeX, 1.27, -2.15], 10))
  g.add(bar(0.18, 0.06, 0.06, 0x2d4353, 'paintedMetal', [pipeX - 0.07, 2.5, -2.15]))
  g.add(cyl(0.055, 0.1, 0x223447, 'paintedMetal', [pipeX, 0.05, -2.15], 10))

  // 棚下灯带：前后各一条暖白 LED
  const strip = new THREE.Mesh(new THREE.BoxGeometry(cw - 0.3, 0.035, 0.07), glow(0x2a2418, 0xffe0b0, 1.25))
  strip.position.set(0, canopyY - 0.1, 1.28)
  g.add(strip)
  const strip2 = new THREE.Mesh(new THREE.BoxGeometry(cw - 0.3, 0.035, 0.07), glow(0x2a2418, 0xffe0b0, 1.05))
  strip2.position.set(0, canopyY - 0.1, -1.9)
  g.add(strip2)

  // ---- 棚顶光伏：每格车位一块板，铺四排铺满 ----
  // 只铺两排时棚面前沿空出 1.2 米，俯视是一大片裸顶板，读不出"光储充一体"
  const pitch = cw / stalls
  const pw = pitch - 0.16
  const panRows = 4
  const panD = 0.86
  const rowGap = (3.7 - panRows * panD) / (panRows - 1)
  for (let i = 0; i < stalls; i++) {
    const px = -cw / 2 + pitch * (i + 0.5)
    for (let r = 0; r < panRows; r++) {
      const pz = -2.15 + panD / 2 + r * (panD + rowGap)
      const panel = solarPanel(pw, panD)
      panel.position.set(px, slabY + 0.09, pz)
      panel.rotation.x = 0.1
      g.add(panel)
      g.add(bar(pw * 0.9, 0.05, 0.05, 0x54697a, 'metal', [px, slabY + 0.055, pz]))
    }
  }

  // ---- 充电桩：一个车位一根，桩身立在车位前沿 ----
  const pileX = []
  const leds = []
  for (let i = 0; i < stalls; i++) {
    const x = -span / 2 + stallW * (i + 0.5)
    pileX.push(x)
    const pile = new THREE.Group()
    pile.position.set(x, 0, 0.55)
    // 基础 + 桩身 + 顶盖（顶盖比桩身出檐 1cm，雨天不进水）
    pile.add(box(0.3, 0.07, 0.26, 0x2a3d4d, 'matte', [0, 0.035, 0]))
    pile.add(box(0.21, 0.86, 0.16, 0xdfe9f0, 'paintedMetal', [0, 0.47, 0]))
    pile.add(box(0.24, 0.055, 0.19, 0x1f3140, 'paintedMetal', [0, 0.925, 0]))
    // 屏幕：贴图 UI，不再是一块纯色发光板
    const screen = new THREE.Mesh(
      new THREE.PlaneGeometry(0.15, 0.185),
      pbr(0xffffff, 'matte', {
        map: pileScreenTexture(pileKw), emissive: 0xffffff, emissiveMap: pileScreenTexture(pileKw),
        emissiveIntensity: 0.85, unique: true,
      })
    )
    screen.position.set(0, 0.76, 0.082)
    pile.add(screen)
    // 屏幕外框
    pile.add(bar(0.175, 0.215, 0.012, 0x182936, 'paintedMetal', [0, 0.76, 0.076]))
    // 指示灯：呼吸
    const led = new THREE.Mesh(new THREE.BoxGeometry(0.045, 0.045, 0.012), glow(0x0d2a22, 0x45d3a0, 1.6))
    led.position.set(-0.065, 0.6, 0.083)
    pile.add(led)
    leds.push(led)
    // 侧面散热格栅
    for (let k = 0; k < 3; k++) {
      pile.add(bar(0.012, 0.05, 0.1, 0x1b2c39, 'matte', [-0.106, 0.34 + k * 0.09, 0]))
    }
    // 枪座 + L 形枪体
    pile.add(box(0.055, 0.3, 0.08, 0x27394a, 'matte', [0.128, 0.44, 0]))
    pile.add(box(0.05, 0.14, 0.1, 0x8fa2ae, 'plastic', [0.145, 0.62, 0.01]))
    pile.add(box(0.05, 0.05, 0.14, 0x8fa2ae, 'plastic', [0.145, 0.69, 0.03]))
    // 桩编号：贴在屏幕下方，近景能读出 01/02/03…，不像一排复制品
    const tag = new THREE.Mesh(
      new THREE.PlaneGeometry(0.1, 0.032),
      pbr(0xffffff, 'matte', { map: pileTagTexture(i + 1), unique: true })
    )
    tag.position.set(0, 0.545, 0.082)
    pile.add(tag)
    // 桩群标识带
    pile.add(bar(0.212, 0.035, 0.162, acc, 'matte', [0, 0.16, 0]))
    g.add(pile)
  }

  // ---- 车位里的车 ----
  // 在场车辆：车位多的站多停一辆，别让三个站看起来是同一张图
  const cars = Math.min(stalls, stalls >= 5 ? 3 : 2)
  for (let i = 0; i < cars; i++) {
    const car = simpleCar([0xdde7ee, 0x8aa3b5, 0x415a70][i % 3])
    car.position.set(pileX[i], 0, -1.52)
    g.add(car)
  }

  // ---- 充电枪线：从桩侧挂出来，垂一段再接到车尾 ----
  // 没有线的时候，桩和车是两个互不相干的摆件；一根下垂的管子就把"正在充电"讲清楚了。
  const cableMat = pbr(0x0e171f, 'rubber')
  for (let i = 0; i < cars; i++) {
    const x = pileX[i]
    // 线必须"挂下来 → 落地 → 再上去"，直接拉一条直线就成了根钢筋；
    // 末端要落在车身右后翼子板上（车辆中心 x、车宽 ±0.4），插在空气里最假
    const curve = new THREE.CatmullRomCurve3([
      new THREE.Vector3(x + 0.15, 0.6, 0.52),
      new THREE.Vector3(x + 0.35, 0.36, 0.16),
      new THREE.Vector3(x + 0.45, 0.09, -0.28),
      new THREE.Vector3(x + 0.47, 0.26, -0.6),
      new THREE.Vector3(x + 0.42, 0.41, -0.72),
    ])
    const tube = new THREE.Mesh(new THREE.TubeGeometry(curve, 36, 0.02, 6, false), cableMat)
    tube.castShadow = true
    g.add(tube)
    // 充电枪头 + 车身充电口盖
    g.add(box(0.05, 0.07, 0.05, 0x2f4453, 'plastic', [x + 0.42, 0.41, -0.72]))
    g.add(bar(0.012, 0.09, 0.11, 0x1d2b38, 'matte', [x + 0.405, 0.41, -0.72]))
  }

  // ---- 配套箱变（棚后一条窄带里，靠右角）----
  const tx = 3.6
  g.add(box(0.88, 0.92, 0.76, 0x8fa0ac, 'paintedMetal', [tx, 0.46, -2.84]))
  g.add(box(0.96, 0.08, 0.84, 0x35505f, 'matte', [tx, 0.96, -2.84]))
  // 柜门 + 散热百叶 + 警示牌
  g.add(box(0.5, 0.44, 0.02, 0x6f8494, 'brushed', [tx, 0.42, -2.45]))
  for (let k = 0; k < 6; k++) {
    g.add(bar(0.44, 0.02, 0.012, 0x46596a, 'matte', [tx, 0.28 + k * 0.028, -2.44]))
  }
  g.add(box(0.13, 0.11, 0.012, 0xe8c060, 'matte', [tx - 0.3, 0.8, -2.45]))
  const txLed = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.05, 0.014), glow(0x0d2a22, 0x45d3a0, 1.4))
  txLed.position.set(tx + 0.36, 0.84, -2.45)
  g.add(txLed)
  // 电缆沟：箱变 → 车棚
  g.add(bar(0.14, 0.06, 0.62, 0x1d3140, 'matte', [tx, 0.03, -2.3]))

  return {
    group: g,
    topY: slabY + 0.16,
    // power 必须给初值：详情面板首帧就会读，等到 update() 才赋值会先闪一串 "--"
    sim: { pct: 0.54, cars, stalls, power: cfg.rated * 0.62 },
    update(dt, t, sim) {
      const k = 0.82 + 0.18 * Math.sin(t * 2.1 + cfg.x)
      for (const led of leds) led.material.emissiveIntensity = 0.9 + 0.9 * k
      strip.material.emissiveIntensity = 1.05 + 0.2 * Math.sin(t * 1.3 + cfg.z)
      strip2.material.emissiveIntensity = 0.9 + 0.16 * Math.sin(t * 1.3 + cfg.z + 1)
    },
  }
}

// 一辆示意车（车头朝 -Z）。轮子落地：轮心 y = 半径。
// 车身高度按"长 1.9 米 → 高 0.65 米"的真实比例压：一开始做高了 0.15，
// 在桩旁边看就是三个白纸箱。
function simpleCar(color) {
  const g = new THREE.Group()
  // 座舱玻璃：metalness 一旦上到 0.5，在没有 envMap 的场景里就是一块纯黑塑料，
  // 远看像"车顶压在一个黑箱子上"。压低金属度、抬亮基色，才有玻璃反天空的味道；
  // envMapIntensity 也不能给太高——环境里那块青色背光板会把风挡染成一贴青纸。
  const glassMat = pbr(0x33495b, 'glass', { envMapIntensity: 0.95, metalness: 0.1, roughness: 0.18 })

  // 侧裙：一条深色底边压住车底，轮子才从车身里"露"出来
  g.add(box(0.78, 0.12, 1.86, 0x1b2836, 'matte', [0, 0.25, 0]))
  // 车身
  g.add(box(0.8, 0.24, 1.9, color, 'paintedMetal', [0, 0.38, 0]))
  // 腰线亮条
  g.add(bar(0.81, 0.016, 1.86, 0xdfeef8, 'metal', [0, 0.455, 0]))
  // 座舱：四棱台（下大上小）。
  // 原来是一个上下等宽的盒子 + 一块车顶板，近看就是"盖子盖在箱子上"——
  // 真实轿车的识别点全在那两片带倾角的风挡上，箱体是给不出来的。
  // 做法：4 段圆柱 = 四棱柱，先把 45° 烘进几何体，再沿 z 拉长成客车舱。
  // 高度 0.17→0.26、下口 0.56→0.51：座舱太扁时，后窗会接近水平，
  // 俯视就是车尾平白多了一块青色贴片；抬高收口后风挡才有 60° 左右的倾角。
  const cabinGeo = new THREE.CylinderGeometry(0.424, 0.51, 0.26, 4, 1)
  cabinGeo.rotateY(Math.PI / 4)
  const cabin = new THREE.Mesh(cabinGeo, glassMat)
  // z 方向拉到 1.30：1.62 时座舱占了车长的 62%，俯视只看得见一块大车顶板，
  // 两片风挡被压到看不见；轿车座舱大约占车长一半。
  cabin.scale.z = 1.3
  cabin.position.set(0, 0.585, 0.04)
  cabin.castShadow = true
  g.add(cabin)
  // 车顶：尺寸比座舱顶面各多 1cm、底面压进去 1cm。
  // 上一版把车顶做成和顶面同尺寸（0.60×0.78）且底面正好落在 0.715，
  // 与座舱顶面严格共面 —— 两个材质在同一平面上打架，车顶看起来是一块发青的怪板。
  g.add(box(0.62, 0.028, 0.8, color, 'paintedMetal', [0, 0.719, 0.04]))
  // 接触阴影：车底离地 19cm，没有这层暗影车就是"贴"在场坪上的贴纸
  const carShadow = contactShadow(0.56, 0.5, 0.012)
  carShadow.scale.set(0.95, 1.78, 1)
  g.add(carShadow)
  // 后视镜
  for (const sx of [-1, 1]) {
    g.add(box(0.075, 0.038, 0.095, 0x2a3b4a, 'plastic', [sx * 0.44, 0.55, -0.34]))
    g.add(box(0.02, 0.014, 0.03, 0x16202a, 'matte', [sx * 0.4, 0.545, -0.34]))
  }
  // 前后灯：缩小到 0.13 宽，原来 0.19 的两块红片在近景里像贴了两张红纸
  for (const sx of [-1, 1]) {
    g.add(box(0.13, 0.045, 0.018, 0xe6f6ff, 'matte', [sx * 0.245, 0.42, -0.951]))
    g.add(box(0.13, 0.042, 0.018, 0xc4503f, 'matte', [sx * 0.245, 0.43, 0.951]))
  }
  // 前后保险杠：比车身深一档，车头和车尾才有"收口"
  g.add(bar(0.78, 0.07, 0.03, 0x2a3a48, 'matte', [0, 0.3, -0.945]))
  g.add(bar(0.78, 0.07, 0.03, 0x2a3a48, 'matte', [0, 0.3, 0.945]))
  // 前后牌照（白底 + 一道深色字条，1cm 的小牌不用真画字）
  g.add(box(0.17, 0.05, 0.012, 0xeef4f8, 'matte', [0, 0.33, 0.964]))
  g.add(box(0.12, 0.016, 0.004, 0x2a3a48, 'matte', [0, 0.33, 0.971]))
  // 轮子：轮心 0.13，正好压在地上；轮毂做一圈浅色，深色轮胎才看得出在转
  const tyreGeo = new THREE.CylinderGeometry(0.13, 0.13, 0.1, 16)
  const hubGeo = new THREE.CylinderGeometry(0.062, 0.062, 0.104, 12)
  for (const [wx, wz] of [[0.37, 0.58], [-0.37, 0.58], [0.37, -0.58], [-0.37, -0.58]]) {
    const tyre = new THREE.Mesh(tyreGeo, pbr(0x151f28, 'rubber'))
    tyre.rotation.z = Math.PI / 2
    tyre.position.set(wx, 0.13, wz)
    tyre.castShadow = true
    g.add(tyre)
    const hub = new THREE.Mesh(hubGeo, pbr(0x9fb2be, 'metal'))
    hub.rotation.z = Math.PI / 2
    hub.position.set(wx, 0.13, wz)
    g.add(hub)
  }
  return g
}

// ============================================================
// 站型 2：储能站（集装箱 + PCS 柜 + 升压变 + 围栏）
// 额定 0.28 MW 画 1 舱，0.35 / 0.40 MW 画 2 舱
// ============================================================
function buildStorage(cfg) {
  const g = new THREE.Group()
  const acc = KIND.STORAGE.hex
  const two = cfg.rated >= 0.35
  const contW = 2.1
  const contH = 0.95
  const contD = 0.85
  const plinthTop = 0.1

  // ---- 混凝土基础台 ----
  g.add(box(7.3, plinthTop, 3.2, 0x21333f, 'concrete', [0, plinthTop / 2, -1.0]))
  // 台沿警示条
  g.add(bar(7.3, 0.02, 0.06, 0xe8c060, 'matte', [0, plinthTop + 0.01, 0.58]))

  // ---- 储能舱 ----
  // BoxGeometry 六个面共用同一套 UV，直接整盒贴波纹板，顶面会被拉成一片糊纹。
  // 拆成材质数组：四个立面用波纹板，顶/底用纯色钢板。
  const contMat = pbr(0xffffff, 'paintedMetal', { map: corrugatedTexture(), roughness: 0.52, unique: true })
  const plateMat = pbr(0x33495a, 'paintedMetal')
  const contMats = [contMat, contMat, plateMat, plateMat, contMat, contMat]
  const xs = two ? [-2.25, -0.05] : [-1.2]
  const bars = []
  for (const cx of xs) {
    const cont = new THREE.Mesh(new THREE.BoxGeometry(contW, contH, contD), contMats)
    cont.position.set(cx, plinthTop + contH / 2, -1.62)
    cont.castShadow = true
    cont.receiveShadow = true
    g.add(cont)
    // 顶部包边 + 吊装角件
    g.add(bar(contW + 0.06, 0.06, contD + 0.06, 0x1b2f3c, 'paintedMetal', [cx, plinthTop + contH + 0.02, -1.62]))
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      g.add(bar(0.09, 0.12, 0.09, 0x14242f, 'metal', [cx + sx * (contW / 2 - 0.05), plinthTop + contH + 0.06, -1.62 + sz * (contD / 2 - 0.05)]))
    }
    // 舱顶排风筒 + 风扇（会转）
    for (const dz of [-0.22, 0.22]) {
      g.add(cyl(0.14, 0.09, 0x2b4250, 'paintedMetal', [cx, plinthTop + contH + 0.1, -1.62 + dz], 16))
      const blades = new THREE.Group()
      blades.position.set(cx, plinthTop + contH + 0.15, -1.62 + dz)
      blades.add(bar(0.26, 0.012, 0.04, 0x8fa2ae, 'metal', [0, 0, 0]))
      blades.add(bar(0.04, 0.012, 0.26, 0x8fa2ae, 'metal', [0, 0, 0]))
      g.add(blades)
      blades.userData.fan = true
    }
    // ---- 舱门：4 根锁杆 + 铰链 + 警示贴 ----
    // 集装箱门最重要的识别特征就是那几根贯穿上下的锁杆，少了它们就是一只普通铁箱
    const doorZ = -1.185
    for (const dx of [-0.9, -0.3, 0.3, 0.9]) {
      g.add(bar(0.024, 0.62, 0.024, 0xb3c3cd, 'metal', [cx + dx, plinthTop + 0.45, doorZ]))
      // 锁杆两端的固定座
      g.add(bar(0.05, 0.035, 0.03, 0x243745, 'paintedMetal', [cx + dx, plinthTop + 0.14, doorZ]))
      g.add(bar(0.05, 0.035, 0.03, 0x243745, 'paintedMetal', [cx + dx, plinthTop + 0.76, doorZ]))
    }
    // 门缝 + 铰链
    g.add(bar(0.012, 0.88, 0.014, 0x13242f, 'matte', [cx, plinthTop + 0.47, doorZ]))
    for (const hy of [0.22, 0.47, 0.72]) {
      for (const hx of [-0.06, 0.06]) {
        g.add(bar(0.05, 0.07, 0.028, 0x8a9ca8, 'matte', [cx + hx, plinthTop + hy, doorZ]))
      }
    }
    // 高压警示贴
    g.add(box(0.17, 0.13, 0.012, 0xe8c060, 'matte', [cx + 0.78, plinthTop + 0.66, doorZ]))
    g.add(box(0.05, 0.07, 0.014, 0x1a1a10, 'matte', [cx + 0.78, plinthTop + 0.66, doorZ + 0.008]))
    // 舱体铭牌：真铭牌是贴在门上的铝板，不是烤进钢板的图案
    const cname = new THREE.Mesh(
      new THREE.PlaneGeometry(0.4, 0.1),
      pbr(0xffffff, 'matte', { map: plateTexture(`储能舱 0${xs.indexOf(cx) + 1}`, '#45d3a0'), unique: true })
    )
    cname.position.set(cx - 0.72, plinthTop + 0.73, doorZ + 0.006)
    g.add(cname)
    // 舱侧散热格栅：6 道百叶，贴着侧墙往外 1cm
    for (let k = 0; k < 6; k++) {
      g.add(bar(0.02, 0.055, 0.26, 0x1b2f3c, 'matte', [cx + contW / 2 + 0.008, plinthTop + 0.34 + k * 0.075, -1.62]))
    }
    // 侧面绿色标识带（原来靠贴图画，现在给一条实体带）
    g.add(bar(0.014, 0.05, contD - 0.1, acc, 'matte', [cx + contW / 2 + 0.006, plinthTop + 0.83, -1.62]))

    // ---- 舱顶 SOC 分段条：10 格，scale.x 就是荷电状态 ----
    // 放在顶部一横条：放中部会被 4 根锁杆切成碎块
    const socGeo = new THREE.BoxGeometry(1.6, 0.075, 0.02)
    socGeo.translate(0.8, 0, 0)
    // 1.3 太亮：近景里十格会糊成一排霓虹灯管，看不出"分段"
    const socBar = new THREE.Mesh(socGeo, glow(0x0d2a22, acc, 0.95))
    // y 必须压在包边下面：柜顶 1.05、顶部包边 1.02~1.08，
    // 原来给 0.92（绝对 1.02）正好顶到包边里，整条 SOC 被挡得看不见
    socBar.position.set(cx - 0.8, plinthTop + 0.8, -1.185)
    socBar.scale.x = 0.68
    g.add(socBar)
    bars.push(socBar)
    // 9 道分隔缝：不跟着 scale 走，发光条看上去就是一格一格的
    for (let k = 1; k < 10; k++) {
      g.add(bar(0.014, 0.085, 0.026, 0x1b2c37, 'matte', [cx - 0.8 + k * 0.16, plinthTop + 0.8, -1.183]))
    }
    // SOC 条外框
    g.add(bar(1.66, 0.012, 0.028, 0x243745, 'paintedMetal', [cx, plinthTop + 0.865, -1.183]))
    g.add(bar(1.66, 0.012, 0.028, 0x243745, 'paintedMetal', [cx, plinthTop + 0.735, -1.183]))
    // 锁杆下端固定座上方留一块铭牌
    g.add(bar(0.34, 0.05, 0.016, 0x18293a, 'matte', [cx - 0.55, plinthTop + 0.68, -1.185]))
  }

  // ---- PCS 柜：舱体右侧，一台一柜 ----
  const pcsX = two ? [1.55, 2.45] : [0.65, 1.55]
  for (const px of pcsX) {
    // 柜底抬 8mm：柜体底面和基础台面严格共面会打架，边上那一圈白噪点就是这么来的
    g.add(box(0.62, 0.92, 0.5, 0xbccbd6, 'paintedMetal', [px, plinthTop + 0.468, -0.35]))
    g.add(bar(0.66, 0.05, 0.54, 0x2b4250, 'matte', [px, plinthTop + 0.943, -0.35]))
    // 柜底槽钢基础：必须比柜体宽出去 3cm。
    // 尺寸一样时两者前脸严格共面，渲染出来就是柜脚一条锯齿状白噪点
    g.add(bar(0.68, 0.06, 0.56, 0x243745, 'paintedMetal', [px, plinthTop + 0.033, -0.35]))
    // 正面散热百叶：先做一块凹底板，再压 7 道叶片。
    // 只放 7 根悬空的细条，近看是"柜子前面飘着七根黑棍"
    // 底板不能太深：0x30414e 在一米外就是一整块黑屏，柜子看着像自动售货机。
    // 用与柜体同色系的浅灰做底、深色做叶片，反差才落在"百叶"上而不是"整块面板"上
    g.add(box(0.44, 0.5, 0.012, 0x9aabb7, 'matte', [px, plinthTop + 0.5, -0.104]))
    for (let k = 0; k < 7; k++) {
      g.add(bar(0.4, 0.024, 0.016, 0x33475a, 'matte', [px, plinthTop + 0.29 + k * 0.058, -0.108]))
    }
    // 门缝 + 把手（挪到百叶右侧，原来压在叶片上）
    g.add(bar(0.012, 0.78, 0.014, 0x9fb0bc, 'matte', [px + 0.19, plinthTop + 0.48, -0.104]))
    g.add(bar(0.028, 0.14, 0.028, 0xb9cbd6, 'metal', [px + 0.24, plinthTop + 0.5, -0.11]))
    // 柜门铭牌
    const pcsTag = new THREE.Mesh(
      new THREE.PlaneGeometry(0.22, 0.055),
      pbr(0xffffff, 'matte', { map: plateTexture('PCS', '#45d3a0'), unique: true })
    )
    pcsTag.position.set(px - 0.12, plinthTop + 0.86, -0.103)
    g.add(pcsTag)
    const led = new THREE.Mesh(new THREE.BoxGeometry(0.055, 0.055, 0.014), glow(0x0d2a22, 0x45d3a0, 1.5))
    led.position.set(px - 0.2, plinthTop + 0.8, -0.108)
    g.add(led)
    led.userData.blink = px
  }

  // ---- 升压变：右前方，带散热排 + 套管 ----
  const tx = 3.05, tz = 1.9
  g.add(box(1.0, 1.02, 0.78, 0x8b9dab, 'paintedMetal', [tx, 0.51, tz]))
  g.add(box(1.06, 0.08, 0.84, 0x35505f, 'matte', [tx, 1.06, tz]))
  // 散热片
  for (let i = 0; i < 5; i++) {
    g.add(bar(0.03, 0.66, 0.2, 0x9db0bd, 'metal', [tx - 0.54, 0.52, tz - 0.2 + i * 0.1]))
  }
  // 高压套管
  for (const dz of [-0.22, 0, 0.22]) {
    g.add(cyl(0.05, 0.26, 0xdfe9f0, 'plastic', [tx, 1.21, tz + dz], 10))
  }
  g.add(box(0.42, 0.3, 0.02, 0x6f8494, 'brushed', [tx, 0.56, tz + 0.4]))

  // ---- 站前设备区：通信柜 + 消防沙箱 + 电缆井盖 ----
  // 光有舱体和升压变，台板前半边是空的，看着像"还没摆完的模型"。
  // 补三件真实储能站一定有的东西，画面立刻"装满了"。
  g.add(box(0.5, 0.86, 0.42, 0xc9d5dd, 'paintedMetal', [-2.6, 0.43, 1.55]))
  g.add(box(0.56, 0.05, 0.48, 0x35505f, 'paintedMetal', [-2.6, 0.88, 1.55]))
  g.add(box(0.36, 0.3, 0.02, 0x5c7280, 'brushed', [-2.6, 0.66, 1.77]))
  const commLed = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.05, 0.014), glow(0x2a2408, 0xf2d05a, 1.3))
  commLed.position.set(-2.72, 0.34, 1.77)
  g.add(commLed)

  // 消防沙箱：红箱 + 深色盖 + 黄黑警示带 + "消防沙"铭牌。
  // 原来就是一块 0xb8564a 的方块顶一块更深的板，近景里像一只塑料周转箱。
  g.add(box(0.62, 0.44, 0.46, 0x9d4a3c, 'paintedMetal', [-1.55, 0.22, 1.6]))
  g.add(box(0.66, 0.05, 0.5, 0x7d382d, 'matte', [-1.55, 0.465, 1.6]))
  // 盖沿反包边，箱子才是个"有盖的箱"而不是一个实心块
  g.add(bar(0.6, 0.03, 0.02, 0x5f2a22, 'matte', [-1.55, 0.44, 1.83]))
  // 底部黄黑警示带
  for (let k = 0; k < 6; k++) {
    g.add(bar(0.09, 0.06, 0.014, k % 2 ? 0x1e2429 : 0xe8c060, 'matte', [-1.83 + k * 0.105, 0.12, 1.832]))
  }
  const sandSign = new THREE.Mesh(
    new THREE.PlaneGeometry(0.32, 0.085),
    pbr(0xffffff, 'matte', { map: plateTexture('消防沙', '#c0392b'), unique: true })
  )
  sandSign.position.set(-1.55, 0.27, 1.833)
  g.add(sandSign)


  // 电缆井盖：0x2a3f4d 的 'metal' 平铺在场坪上就是一块纯黑方块，读起来像地上有个洞。
  // 加一圈浅色混凝土边框、盖板提亮，再给一个提手孔，才认得出是检修井盖。
  for (const [gx, gz] of [[0.9, 1.6], [2.1, 1.5]]) {
    g.add(bar(0.6, 0.018, 0.6, 0x54697a, 'concrete', [gx, 0.009, gz]))
    g.add(bar(0.5, 0.032, 0.5, 0x46606f, 'paintedMetal', [gx, 0.022, gz]))
    g.add(bar(0.12, 0.012, 0.04, 0x1b2c37, 'matte', [gx, 0.04, gz]))
  }

  // ---- 围栏：低矮，只在俯视时起"站界"作用，不挡视线 ----
  // 和地面光伏同一套改法：'metal' + 0.03 的细杆会被青色轮廓光打成发光灯管，
  // 深色涂装钢 + 0.04 才有金属件的重量感
  const fx = 4.0
  const z0 = -2.95, z1 = 2.72
  for (const px of [-fx, -fx / 2, 0, fx / 2, fx]) {
    for (const pz of [z0, z1]) {
      g.add(bar(0.055, 0.62, 0.055, 0x5d7585, 'paintedMetal', [px, 0.31, pz]))
    }
  }
  for (let i = 0; i < 16; i++) {
    const px = -fx + (fx * 2 / 16) * (i + 0.5)
    for (const pz of [z0, z1]) g.add(bar(0.022, 0.25, 0.022, 0x5d7585, 'paintedMetal', [px, 0.42, pz]))
  }
  for (const pz of [z0, z1]) {
    g.add(bar(fx * 2, 0.04, 0.04, 0x5d7585, 'paintedMetal', [0, 0.55, pz]))
    g.add(bar(fx * 2, 0.04, 0.04, 0x5d7585, 'paintedMetal', [0, 0.3, pz]))
  }
  for (const px of [-fx, fx]) {
    g.add(bar(0.04, 0.04, z1 - z0, 0x5d7585, 'paintedMetal', [px, 0.55, (z0 + z1) / 2]))
    g.add(bar(0.04, 0.04, z1 - z0, 0x5d7585, 'paintedMetal', [px, 0.3, (z0 + z1) / 2]))
  }
  // 警示牌
  g.add(box(0.34, 0.26, 0.02, 0xe8c060, 'matte', [-fx + 1.3, 0.36, z1 + 0.01]))

  // 电缆桥架：PCS → 升压变
  g.add(bar(0.1, 0.08, 1.3, 0x1d3140, 'matte', [2.72, 0.04, 0.85]))

  return {
    group: g,
    topY: plinthTop + contH + 0.22,
    sim: { soc: two ? 66 : 58, dir: 1, power: cfg.rated * 0.44 },
    update(dt, t, sim) {
      // SOC 在 42~88 之间来回走，充放方向灯跟着变
      sim.soc += sim.dir * dt * 1.7
      if (sim.soc >= 88) { sim.soc = 88; sim.dir = -1 }
      if (sim.soc <= 42) { sim.soc = 42; sim.dir = 1 }
      const k = sim.soc / 100
      for (const b of bars) b.scale.x = Math.max(0.06, k)
      for (const o of g.children) {
        if (o.userData.fan) o.rotateY(dt * (sim.dir > 0 ? 7 : 5))
        if (o.userData.blink !== undefined) {
          o.material.emissiveIntensity = sim.dir > 0 ? 0.9 + 0.9 * Math.abs(Math.sin(t * 3)) : 1.6
        }
      }
    },
  }
}

// ============================================================
// 站型 3：地面光伏（倾斜支架阵列 + 逆变器房 + 汇流箱）
// 支架腿高按倾角算 —— 板一倾斜，两端下沿高度不一样，腿长必须分别给
// ============================================================
function buildPV(cfg) {
  const g = new THREE.Group()
  const tilt = 0.42
  const sin = Math.sin(tilt)
  const cos = Math.cos(tilt)
  // 板宽 1.40 / 列距 1.45 → 缝 5cm。原来 1.35 留 10cm，远看是一排分开的展板，
  // 真实地面电站的组件是压块夹在一起的
  const panW = 1.4, panD = 0.9, panT = 0.045
  const panCy = 0.6

  // 四列 × 四行：三列时阵列只占左半边，右边逆变器房孤零零的，画面是歪的
  const cols = [-3.45, -2.0, -0.55, 0.9]
  const rows = [-2.45, -1.15, 0.15, 1.45]

  for (const rz of rows) {
    for (const cx of cols) {
      const panel = solarPanel(panW, panD)
      panel.position.set(cx, panCy, rz)
      panel.rotation.x = tilt
      g.add(panel)
      // 下沿 = 板心 - 半深·sin - 半厚·cos（+z 侧被倾角压下去）
      const yAt = zl => panCy - zl * sin - (panT / 2) * cos
      for (const zl of [-0.3, 0.3]) {
        const h = yAt(zl)
        for (const lx of [-0.5, 0.5]) {
          // 立柱加粗到 0.07 并配混凝土墩：0.05 的细杆在深色场坪上根本看不见，
          // 远看就是"板浮在空中"
          g.add(bar(0.07, h, 0.07, 0x6f8494, 'metal', [cx + lx, h / 2, rz + zl * cos]))
          g.add(bar(0.16, 0.06, 0.16, 0x2b3f4d, 'concrete', [cx + lx, 0.03, rz + zl * cos]))
        }
        // 檩条：托住板底
        g.add(bar(panW * 0.82, 0.04, 0.05, 0x9fb2bd, 'metal', [cx, h - 0.025, rz + zl * cos]))
      }
      // 前后立柱之间加一道斜撑，支架才不像四根牙签
      g.add(bar(0.035, 0.035, 0.62, 0x6f8494, 'metal', [cx - 0.5, yAt(0.3) * 0.55, rz + 0.02]))
      g.add(bar(0.035, 0.035, 0.62, 0x6f8494, 'metal', [cx + 0.5, yAt(0.3) * 0.55, rz + 0.02]))
    }
    // 组串电缆：每一排组件背面挂一根，从阵列左端一直拉到右端。
    // 光有板子没有线，阵列读起来像"展台上的样板"，真实电站每排都有直流线。
    const arrCx = (cols[0] + cols[cols.length - 1]) / 2
    const arrW = (cols[cols.length - 1] - cols[0]) + panW + 0.3
    g.add(bar(arrW, 0.022, 0.022, 0x16222c, 'matte', [arrCx, 0.42, rz + 0.55]))
  }
  // 接地扁铁 + 汇流导线：沿阵列左端通到逆变器房
  g.add(bar(0.03, 0.03, 4.0, 0x4a5f4f, 'matte', [-4.05, 0.16, -0.5]))
  g.add(bar(4.6, 0.024, 0.024, 0x16222c, 'matte', [0.4, 0.14, 1.9]))

  // ---- 逆变器房 ----
  const hx = 2.75
  g.add(box(1.4, 1.44, 1.15, 0xb9c6cf, 'paintedMetal', [hx, 0.72, -0.25]))
  g.add(box(1.5, 0.08, 1.25, 0x35505f, 'matte', [hx, 1.48, -0.25]))
  // 百叶门
  const louver = new THREE.Mesh(
    new THREE.BoxGeometry(0.72, 0.92, 0.02),
    pbr(0xffffff, 'matte', { map: louverTexture(), unique: true })
  )
  louver.position.set(hx - 0.28, 0.62, -0.25 + 0.59)
  g.add(louver)
  g.add(box(0.04, 0.92, 0.06, 0x5c7280, 'paintedMetal', [hx + 0.08, 0.62, 0.35]))
  // 侧墙通风扇：圆筒 + 格栅，逆变器房的"散热"一眼能看出来
  for (const fz of [-0.55, 0.05]) {
    const fan = new THREE.Mesh(
      new THREE.CylinderGeometry(0.19, 0.19, 0.03, 16),
      pbr(0x2b3f4d, 'paintedMetal')
    )
    fan.rotation.z = Math.PI / 2
    fan.position.set(hx + 0.71, 0.92, fz)
    g.add(fan)
    for (let k = 0; k < 5; k++) {
      g.add(bar(0.012, 0.3, 0.02, 0x14232e, 'matte', [hx + 0.725, 0.92, fz - 0.12 + k * 0.06]))
    }
  }
  // 门口雨棚
  g.add(box(0.9, 0.05, 0.34, 0x35505f, 'paintedMetal', [hx - 0.28, 1.25, 0.69]))
  // 高压警示牌
  g.add(box(0.15, 0.11, 0.012, 0xe8c060, 'matte', [hx + 0.44, 0.45, 0.34]))
  const houseLed = new THREE.Mesh(new THREE.BoxGeometry(0.055, 0.055, 0.014), glow(0x2a2408, 0xf2d05a, 1.4))
  houseLed.position.set(hx + 0.5, 1.14, 0.34)
  g.add(houseLed)

  // ---- 汇流箱：立在房子前面，两个 ----
  for (const bz of [0.55, 1.2]) {
    g.add(box(0.42, 0.56, 0.26, 0xd2dde4, 'paintedMetal', [2.35, 0.44, bz]))
    g.add(box(0.5, 0.05, 0.32, 0x35505f, 'paintedMetal', [2.35, 0.74, bz]))
    g.add(bar(0.08, 0.16, 0.08, 0x54697a, 'metal', [2.35, 0.08, bz]))
  }
  // 直流电缆沟：阵列 → 房子
  g.add(bar(2.4, 0.05, 0.12, 0x1d3140, 'matte', [1.2, 0.03, 1.72]))

  // ---- 站用箱变：台前右侧，把右半边的空场子压住 ----
  g.add(box(1.0, 1.0, 0.72, 0xa9b8c3, 'paintedMetal', [3.25, 0.5, 2.05]))
  g.add(box(1.06, 0.07, 0.78, 0x35505f, 'matte', [3.25, 1.03, 2.05]))
  g.add(box(0.5, 0.42, 0.02, 0x6f8494, 'brushed', [3.25, 0.56, 2.42]))
  const pvBoxLed = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.05, 0.014), glow(0x2a2408, 0xf2d05a, 1.3))
  pvBoxLed.position.set(3.45, 0.86, 2.42)
  g.add(pvBoxLed)

  // ---- 站界围栏：和储能站同一套低矮栏杆，一眼看出"这是一座电站" ----
  // 4.13 是量出来的：阵列最左一列板外沿在 -4.125，栏杆必须让开 5mm
  // 横杆原来用 'metal' + 0.028 细杆，被青色轮廓光一打就成了一条发光的霓虹管
  // （后期 bloom 会把它糊成一团光晕）。改成深色涂装钢、加粗到 0.04，才是栏杆。
  const fx = 4.13
  const fz0 = -2.95, fz1 = 2.85
  const railMat = 'paintedMetal'
  for (const px of [-fx, -fx / 2, 0, fx / 2, fx]) {
    for (const pz of [fz0, fz1]) g.add(bar(0.055, 0.56, 0.055, 0x5d7585, railMat, [px, 0.28, pz]))
  }
  // 立柱之间补加密立杆：只有两根横杆 + 5 根柱子，远看像两根绳子飘在场坪上
  for (let i = 0; i < 16; i++) {
    const px = -fx + (fx * 2 / 16) * (i + 0.5)
    for (const pz of [fz0, fz1]) g.add(bar(0.022, 0.24, 0.022, 0x5d7585, railMat, [px, 0.39, pz]))
  }
  for (const pz of [fz0, fz1]) {
    g.add(bar(fx * 2, 0.04, 0.04, 0x5d7585, railMat, [0, 0.5, pz]))
    g.add(bar(fx * 2, 0.04, 0.04, 0x5d7585, railMat, [0, 0.27, pz]))
  }
  for (const px of [-fx, fx]) {
    g.add(bar(0.04, 0.04, fz1 - fz0, 0x5d7585, railMat, [px, 0.5, (fz0 + fz1) / 2]))
    g.add(bar(0.04, 0.04, fz1 - fz0, 0x5d7585, railMat, [px, 0.27, (fz0 + fz1) / 2]))
  }

  // ---- 检修通道标线 ----
  const lineMat = pbr(0xdbe8f2, 'matte', { transparent: true, opacity: 0.28 })
  const lane = new THREE.Mesh(new THREE.BoxGeometry(7.4, 0.006, 0.06), lineMat)
  lane.position.set(0, 0.005, 2.62)
  g.add(lane)

  return {
    group: g,
    topY: 1.62,
    sim: { irr: 0.78, power: cfg.rated * 0.74 },
    update(dt, t, sim) {
      sim.irr = 0.74 + 0.1 * Math.sin(t * 0.42 + cfg.x * 0.3)
      houseLed.material.emissiveIntensity = 1.0 + 1.1 * Math.max(0, Math.sin(t * 2.6))
      pvBoxLed.material.emissiveIntensity = 0.9 + 1.0 * Math.max(0, Math.sin(t * 2.2 + 1.1))
    },
  }
}

// ============================================================
// 站型 4：屋顶光伏（双坡厂房 + 屋面阵列）
// 坡屋面用两块倾斜板 + 两个山墙三角，脊高按坡度算准
// ============================================================
function buildPVRoof(cfg) {
  const g = new THREE.Group()
  const bx = -0.5, bz = -0.6
  const bw = 5.8, bh = 2.2, bd = 3.4
  const pitch = 0.23
  const halfD = bd / 2           // 1.7
  const rise = halfD * Math.tan(pitch) // 0.396
  const eaveY = bh
  const ridgeY = bh + rise

  // ---- 厂房主体：压型钢板外墙 ----
  const facade = new THREE.Mesh(
    new THREE.BoxGeometry(bw, bh, bd),
    pbr(0xffffff, 'paintedMetal', { map: cladTexture(), roughness: 0.58, metalness: 0.18 })
  )
  facade.position.set(bx, bh / 2, bz)
  facade.castShadow = true
  facade.receiveShadow = true
  g.add(facade)
  // 勒脚
  g.add(bar(bw + 0.08, 0.16, bd + 0.08, 0x50646f, 'concrete', [bx, 0.08, bz]))

  // 正立面：卷帘门 + 窗带 + 雨棚
  // 立面统一取这层 z，所有贴面构件都从这里往外 1~6cm，避免互相咬进去
  const fz2 = bz + halfD
  const doorMat = pbr(0xffffff, 'matte', { map: louverTexture(), unique: true })
  // 门要落在勒脚（前脸 fz2+0.04）之外，否则两者共面，门脚会出现一条锯齿白线；
  // 门高改成 1.40、底边贴地，卷帘门本来就要压到地面
  const door = new THREE.Mesh(new THREE.BoxGeometry(1.5, 1.4, 0.04), doorMat)
  door.position.set(bx - 1.1, 0.7, fz2 + 0.055)
  g.add(door)
  // 门框：两侧导轨 + 门楣 + 卷帘盒。没有导轨的卷帘门就是墙上贴的一张灰纸。
  for (const dx of [-0.81, 0.81]) {
    g.add(bar(0.1, 1.54, 0.1, 0x4a606f, 'paintedMetal', [bx - 1.1 + dx, 0.77, fz2 + 0.06]))
  }
  g.add(bar(1.74, 0.1, 0.11, 0x4a606f, 'paintedMetal', [bx - 1.1, 1.5, fz2 + 0.06]))
  g.add(bar(1.64, 0.2, 0.16, 0x3d5261, 'paintedMetal', [bx - 1.1, 1.65, fz2 + 0.06]))
  // 门楣编号牌
  const doorSign = new THREE.Mesh(
    new THREE.PlaneGeometry(0.62, 0.16),
    pbr(0xffffff, 'matte', { map: plateTexture('逆变间', '#f2d05a'), unique: true })
  )
  doorSign.position.set(bx + 1.62, 1.74, fz2 + 0.03)
  g.add(doorSign)
  g.add(bar(1.86, 0.1, 0.54, 0x35505f, 'paintedMetal', [bx - 1.1, 1.78, fz2 + 0.22]))
  // 雨棚两端的托架：从墙面伸出的三角小牛腿，比斜拉杆安分，不会在立面外飘一根棍
  for (const dx of [-0.86, 0.86]) {
    g.add(bar(0.05, 0.2, 0.4, 0x2c4250, 'paintedMetal', [bx - 1.1 + dx, 1.71, fz2 + 0.2]))
  }
  // 窗带：窗套 + 中挺 + 外挑窗台，三个构件缺一个窗户就是墙上的一块蓝贴纸
  const winMat = pbr(0x6fa6c8, 'glass', { envMapIntensity: 1.0, opacity: 0.9, transparent: true })
  for (const wx of [0.5, 1.5, 2.35]) {
    const cxw = bx + wx
    const win = new THREE.Mesh(new THREE.BoxGeometry(0.62, 0.42, 0.05), winMat)
    win.position.set(cxw, 1.3, fz2 + 0.01)
    g.add(win)
    for (const wy of [1.54, 1.06]) {
      g.add(bar(0.74, 0.055, 0.075, 0x8ea1b0, 'paintedMetal', [cxw, wy, fz2 + 0.03]))
    }
    for (const wx2 of [-0.345, 0.345]) {
      g.add(bar(0.055, 0.52, 0.075, 0x8ea1b0, 'paintedMetal', [cxw + wx2, 1.3, fz2 + 0.03]))
    }
    g.add(bar(0.03, 0.46, 0.07, 0x8ea1b0, 'paintedMetal', [cxw, 1.3, fz2 + 0.03]))
    // 窗台外挑 + 窗下墙面挂的空调支架
    g.add(bar(0.82, 0.045, 0.13, 0xb9c8d2, 'paintedMetal', [cxw, 1.035, fz2 + 0.06]))
  }

  // ---- 山墙三角（两端）----
  const shape = new THREE.Shape()
  shape.moveTo(-halfD, 0)
  shape.lineTo(halfD, 0)
  shape.lineTo(0, rise)
  shape.closePath()
  const gableGeo = new THREE.ExtrudeGeometry(shape, { depth: 0.12, bevelEnabled: false })
  // 山墙的局部 x 旋转后映射到世界 z，所以原点必须落在厂房 z 中心（bz），
  // 写到 bz + halfD 会把两个三角整体前移 1.7 米，屋顶两端就"开着口"。
  for (const gx of [bx - bw / 2, bx + bw / 2 - 0.12]) {
    const gable = new THREE.Mesh(gableGeo, pbr(0xb6c4cd, 'paintedMetal', { roughness: 0.62, metalness: 0.2 }))
    gable.rotation.y = Math.PI / 2
    gable.position.set(gx, eaveY, bz)
    gable.castShadow = true
    g.add(gable)
  }

  // ---- 双坡屋面 + 屋面光伏 ----
  // 坡面板长度必须"檐口出挑、屋脊齐平"：原来脊侧也留了 0.17 出檐，
  // 两块板在脊线处互相插进去，渲染出来是一道刺眼的白缝。
  const cosP = Math.cos(pitch), sinP = Math.sin(pitch)
  const slopeLen = halfD / cosP           // 1.746
  const roofHalf = slopeLen / 2 + 0.085   // 只在檐口加 0.17 出挑
  const roofLen = roofHalf * 2
  const panCols = 4, panRows = 2
  for (const s of [1, -1]) {
    const grp = new THREE.Group()
    // 板中心：沿坡面从屋脊往檐口退 roofHalf
    grp.position.set(bx, ridgeY - roofHalf * sinP, bz + s * roofHalf * cosP)
    grp.rotation.x = s * pitch
    const slab = new THREE.Mesh(new THREE.BoxGeometry(bw + 0.3, 0.07, roofLen), pbr(0x465966, 'matte'))
    slab.castShadow = true
    slab.receiveShadow = true
    grp.add(slab)
    // 屋面板
    const step = (bw + 0.3 - 0.3) / panCols
    for (let i = 0; i < panCols; i++) {
      const px = -(bw + 0.3) / 2 + 0.15 + step * (i + 0.5)
      for (let r = 0; r < panRows; r++) {
        const pz = (r - (panRows - 1) / 2) * (roofLen / panRows)
        const panel = solarPanel(step - 0.12, roofLen / panRows - 0.16)
        panel.position.set(px, 0.075, pz)
        grp.add(panel)
      }
    }
    g.add(grp)
  }
  // 屋脊盖板
  g.add(bar(bw + 0.34, 0.09, 0.24, 0x768995, 'matte', [bx, ridgeY + 0.03, bz]))

  // ---- 檐口：滴水包边 + 檐沟 + 落水管 ----
  // 屋顶光伏最容易被问"水往哪走"，一条檐沟一根落水管就把这个问题答了。
  for (const s of [1, -1]) {
    const zz = bz + s * (halfD + 0.1)
    g.add(bar(bw + 0.34, 0.06, 0.1, 0x768995, 'matte', [bx, eaveY - 0.03, zz]))
    g.add(bar(bw + 0.3, 0.1, 0.13, 0x46596a, 'matte', [bx, eaveY - 0.11, zz + s * 0.03]))
  }
  // 落水管：正面左角一根 + 右侧山墙一根，末端散水
  const dp1 = { x: bx - bw / 2 + 0.1, z: bz + halfD + 0.17 }
  const dp2 = { x: bx + bw / 2 + 0.14, z: bz + 0.55 }
  for (const dp of [dp1, dp2]) {
    const pipeH = eaveY - 0.16
    g.add(cyl(0.055, pipeH, 0x8fa2ae, 'paintedMetal', [dp.x, pipeH / 2, dp.z], 10))
    g.add(box(0.17, 0.13, 0.17, 0x46596a, 'paintedMetal', [dp.x, eaveY - 0.13, dp.z]))
    for (const py of [0.55, 1.3]) {
      g.add(box(0.13, 0.045, 0.13, 0x6d8494, 'metal', [dp.x, py, dp.z]))
    }
    // 散水簸箕：落水管直接插进地面像个棍子，加个水泥墩就有落点了
    g.add(box(0.26, 0.09, 0.26, 0x4a5f6c, 'concrete', [dp.x, 0.045, dp.z]))
  }

  // ---- 屋脊避雷带 + 引下线 ----
  // 光伏阵列铺满屋面，防雷是必答题；一根 3cm 的细杆就看得出做过。
  g.add(bar(bw + 0.16, 0.028, 0.028, 0xc8d6df, 'metal', [bx, ridgeY + 0.115, bz]))
  for (const dx of [-bw / 2 + 0.1, 0, bw / 2 - 0.1]) {
    g.add(bar(0.026, 0.1, 0.026, 0xc8d6df, 'metal', [bx + dx, ridgeY + 0.07, bz]))
  }
  for (const s of [1, -1]) {
    // 沿坡面下来的引下线，贴在山墙外侧
    // 旋转方向必须和屋面板一致（s * pitch）：写成 -s * pitch 会顺着坡面往上翘，
    // 越过屋脊插进天空里，远看就是两条飘着的白线。
    const len = Math.hypot(halfD, rise) + 0.1
    const down = bar(0.024, 0.024, len, 0xc8d6df, 'metal', [bx + bw / 2 + 0.02, ridgeY - rise / 2 + 0.06, bz + s * (halfD / 2 + 0.06)])
    down.rotation.x = s * pitch
    g.add(down)
  }

  // ---- 屋面通风帽：屋脊两端各一个，打破"整面都是板"的单调 ----
  for (const dx of [-bw / 2 + 0.55, bw / 2 - 0.55]) {
    g.add(cyl(0.07, 0.2, 0x93a5b2, 'paintedMetal', [bx + dx, ridgeY + 0.13, bz - 0.02], 10))
    g.add(cyl(0.105, 0.05, 0x5c7280, 'darkMetal', [bx + dx, ridgeY + 0.25, bz - 0.02], 12))
  }

  // ---- 箱式变电站：厂房右侧 ----
  const sx = 3.3, sz = 0.2
  // 混凝土基础台：箱变直接坐在地上，箱门会被地面积水泡着
  g.add(box(1.4, 0.12, 1.14, 0x4a5f6c, 'concrete', [sx, 0.06, sz]))
  g.add(box(1.24, 1.16, 0.98, 0xa9b8c3, 'paintedMetal', [sx, 0.7, sz]))
  g.add(box(1.32, 0.08, 1.06, 0x35505f, 'matte', [sx, 1.32, sz]))
  // 正面两扇箱门 + 门缝 + 把手
  g.add(box(0.6, 0.96, 0.02, 0x93a5b2, 'brushed', [sx - 0.31, 0.72, sz + 0.5]))
  g.add(box(0.6, 0.96, 0.02, 0x93a5b2, 'brushed', [sx + 0.31, 0.72, sz + 0.5]))
  g.add(bar(0.02, 0.96, 0.03, 0x35474f, 'matte', [sx, 0.72, sz + 0.51]))
  for (const dx of [-0.09, 0.09]) {
    g.add(bar(0.03, 0.16, 0.04, 0x2c3d47, 'metal', [sx + dx, 0.75, sz + 0.52]))
  }
  // 侧面散热片：一排薄翅片，箱变才不是个灰盒子
  for (let k = 0; k < 6; k++) {
    g.add(bar(0.02, 0.62, 0.9, 0x8fa2ae, 'metal', [sx + 0.63 + k * 0.026, 0.7, sz]))
  }
  // 高压警示牌 + 状态灯
  const warn = new THREE.Mesh(
    new THREE.PlaneGeometry(0.34, 0.1),
    pbr(0xffffff, 'matte', { map: plateTexture('高压危险', '#e0653f'), unique: true })
  )
  warn.position.set(sx - 0.31, 1.14, sz + 0.512)
  g.add(warn)
  const boxLed = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.06, 0.014), glow(0x2a2408, 0xf2d05a, 1.4))
  boxLed.position.set(sx + 0.42, 1.02, sz + 0.51)
  g.add(boxLed)

  // ---- 电缆桥架：箱变 → 厂房，贴墙落地走 ----
  g.add(bar(1.1, 0.07, 0.16, 0x5c7280, 'metal', [2.68, 0.34, sz + 0.02]))
  for (const px of [2.35, 2.85]) {
    g.add(bar(0.05, 0.3, 0.05, 0x54697a, 'metal', [px, 0.17, sz + 0.02]))
  }

  // ---- 成品车位 1 个 + 电缆沟 ----
  // 画了车位线就必须停一辆车，否则那块空地看起来像"线画错了"
  g.add(bar(0.045, 0.006, 1.9, 0xdbe8f2, 'matte', [2.35, 0.005, 2.0], { transparent: true, opacity: 0.34 }))
  g.add(bar(0.045, 0.006, 1.9, 0xdbe8f2, 'matte', [3.45, 0.005, 2.0], { transparent: true, opacity: 0.34 }))
  g.add(bar(1.15, 0.006, 0.045, 0xdbe8f2, 'matte', [2.9, 0.005, 1.06], { transparent: true, opacity: 0.34 }))
  // 车位是 1.15 宽 × 1.9 深，车长正好 1.9 —— 顺着 z 停就行，转 90° 反而压线
  const pvCar = simpleCar(0x7d95a8)
  pvCar.position.set(2.9, 0, 2.0)
  g.add(pvCar)
  g.add(bar(1.15, 0.05, 0.1, 0x1d3140, 'matte', [sx, 0.03, 1.0]))

  return {
    group: g,
    topY: ridgeY + 0.2,
    sim: { irr: 0.72, power: cfg.rated * 0.7 },
    update(dt, t, sim) {
      sim.irr = 0.7 + 0.09 * Math.sin(t * 0.38 + 1.2)
      boxLed.material.emissiveIntensity = 1.0 + 1.0 * Math.max(0, Math.sin(t * 2.2 + 0.7))
    },
  }
}

// ============================================================
// 站型 5：办公楼宇照明（亮窗立面 + 路灯 + 草坪灯）
// 台账「台数 20」= 20 盏灯：8 根路灯 + 12 盏草坪灯，模型里一盏不少地摆出来
// ============================================================
function buildOffice(cfg) {
  const g = new THREE.Group()
  const acc = KIND.LOAD.hex

  // ---- 裙楼 + 主楼 ----
  // 裙楼原来用浅灰混凝土（0x9aa9b4），在深色台板上就是一块大白板，
  // 把上面那座亮窗主楼整个压住。改成深一档的石材灰，再加一圈窗带和檐口。
  g.add(box(5.6, 1.1, 3.5, 0x6b7f8c, 'concrete', [-0.55, 0.55, -0.75]))
  // 裙楼屋面：深色卷材 + 四周女儿墙压顶。
  // 原来这里是一整块 5.7×3.6 的板，把屋面盖成了一片青色玻璃台，
  // 俯视时完全读不出"这是屋顶"，还比主楼顶面更抢眼。
  g.add(bar(5.36, 0.04, 3.26, 0x2f414b, 'matte', [-0.55, 1.12, -0.75]))
  const pwH = 0.32
  for (const s of [1, -1]) {
    g.add(bar(5.6, pwH, 0.14, 0x54697a, 'concrete', [-0.55, 1.1 + pwH / 2 - 0.02, -0.75 + s * 1.71]))
    g.add(bar(0.14, pwH, 3.5, 0x54697a, 'concrete', [-0.55 + s * 2.74, 1.1 + pwH / 2 - 0.02, -0.75]))
    // 压顶石：比墙身宽 4cm、颜色浅一档，女儿墙才有"收头"
    g.add(bar(5.72, 0.055, 0.2, 0x87949e, 'concrete', [-0.55, 1.1 + pwH - 0.02, -0.75 + s * 1.71]))
    g.add(bar(0.2, 0.055, 3.62, 0x87949e, 'concrete', [-0.55 + s * 2.74, 1.1 + pwH - 0.02, -0.75]))
  }
  // 屋面分格缝：卷材屋面是大张铺的，不画缝就是一块黑板
  for (const gx of [-1.0, 1.4]) {
    g.add(bar(0.02, 0.006, 1.4, 0x1d2c35, 'matte', [gx, 1.143, 0.55]))
  }
  // 屋面设备：两组空调室外机（顶出风格栅 + 混凝土支墩）
  for (const ux of [1.28, 2.02]) {
    g.add(box(0.52, 0.34, 0.44, 0x9fb0bc, 'paintedMetal', [ux, 1.32, 0.5]))
    for (let k = 0; k < 4; k++) {
      g.add(bar(0.46, 0.012, 0.022, 0x5c7280, 'metal', [ux, 1.5, 0.33 + k * 0.115]))
    }
    for (const dz of [-0.15, 0.15]) {
      g.add(box(0.44, 0.09, 0.06, 0x4a5f6c, 'concrete', [ux, 1.185, 0.5 + dz]))
    }
    // 冷凝水管沿屋面走
    g.add(bar(0.026, 0.026, 0.5, 0x8fa2ae, 'metal', [ux + 0.24, 1.17, 0.24]))
  }
  // 两道横向分缝：裙楼是 5.6×3.5 的一大片石材面，不分缝就是一块白板
  g.add(bar(5.64, 0.035, 3.54, 0x50646f, 'matte', [-0.55, 0.4, -0.75]))
  g.add(bar(5.64, 0.035, 3.54, 0x50646f, 'matte', [-0.55, 0.96, -0.75]))
  // 裙楼正面窗带：加一圈深色窗套 + 外挑窗台，浅蓝玻璃才不会像贴在墙上的便利贴
  const podiumWinMat = pbr(0x5f9fc4, 'glass', { envMapIntensity: 1.0, opacity: 0.92, transparent: true })
  for (const [wx, ww] of [[-2.4, 1.1], [-0.9, 1.3], [1.4, 1.1]]) {
    const win = new THREE.Mesh(new THREE.BoxGeometry(ww, 0.6, 0.04), podiumWinMat)
    win.position.set(wx, 0.62, 1.01)
    g.add(win)
    for (const wy of [0.95, 0.29]) {
      g.add(bar(ww + 0.12, 0.07, 0.09, 0x44596a, 'paintedMetal', [wx, wy, 1.03]))
    }
    for (const wx2 of [-(ww / 2 + 0.03), ww / 2 + 0.03]) {
      g.add(bar(0.07, 0.72, 0.09, 0x44596a, 'paintedMetal', [wx + wx2, 0.62, 1.03]))
    }
    g.add(bar(ww + 0.16, 0.05, 0.14, 0x7d8f9c, 'concrete', [wx, 0.255, 1.05]))
  }
  // 主楼立面：一张贴图同时当 map 和 emissiveMap，亮窗自己会发光
  const facadeTex = facadeTexture(9, 8, 0.66)
  const facadeMat = pbr(0xffffff, 'matte', {
    map: facadeTex,
    emissive: 0xffffff,
    emissiveMap: facadeTex,
    emissiveIntensity: 0.55,
    unique: true,
  })
  const tower = new THREE.Mesh(new THREE.BoxGeometry(3.3, 3.6, 2.4), facadeMat)
  tower.position.set(-0.9, 1.1 + 1.8, -1.05)
  tower.castShadow = true
  tower.receiveShadow = true
  g.add(tower)
  // 顶檐
  // 原写法 paintedMetal + 朝上的大平面，等于把屋顶做成一面镜子：
  // 环境里那块青色背光板一照，整块屋面就成了青绿色玻璃台。
  // 主楼屋面必须用哑光深色卷材，再加一圈女儿墙，俯视才读得出"这是屋顶"。
  g.add(box(3.5, 0.14, 2.6, 0x2f414b, 'matte', [-0.9, 4.77, -1.05]))
  // 女儿墙 + 压顶：主楼 3.5×2.6 的平屋面没有女儿墙就是一块悬空的板
  for (const s of [1, -1]) {
    g.add(bar(3.44, 0.22, 0.1, 0x54697a, 'concrete', [-0.9, 4.95, -1.05 + s * 1.26]))
    g.add(bar(0.1, 0.22, 2.52, 0x54697a, 'concrete', [-0.9 + s * 1.67, 4.95, -1.05]))
    g.add(bar(3.56, 0.05, 0.15, 0x87949e, 'concrete', [-0.9, 5.06, -1.05 + s * 1.26]))
    g.add(bar(0.15, 0.05, 2.6, 0x87949e, 'concrete', [-0.9 + s * 1.67, 5.06, -1.05]))
  }
  // 屋顶机组：混凝土基础 + 四面百叶 + 冷媒管 + 顶部风扇。
  // 一台光溜溜的白盒子放在屋顶，读起来是"建模没做完"，不是"空调机组"。
  g.add(box(1.3, 0.1, 1.1, 0x4a5f6c, 'concrete', [-1.05, 4.89, -1.15]))
  g.add(box(1.2, 0.42, 1.0, 0xa9b8c3, 'paintedMetal', [-1.05, 5.15, -1.15]))
  // 机组顶板：朝上的浅灰金属面同样会被青色环境光染成湖绿，压一块哑光深色顶盖
  g.add(box(1.24, 0.035, 1.04, 0x6d8494, 'matte', [-1.05, 5.375, -1.15]))
  const unitLouver = pbr(0xffffff, 'matte', { map: louverTexture(), unique: true })
  for (const s of [1, -1]) {
    const lv = new THREE.Mesh(new THREE.PlaneGeometry(1.08, 0.28), unitLouver)
    lv.position.set(-1.05, 5.15, -1.15 + s * 0.503)
    if (s < 0) lv.rotation.y = Math.PI
    g.add(lv)
    const lv2 = new THREE.Mesh(new THREE.PlaneGeometry(0.88, 0.28), unitLouver)
    lv2.position.set(-1.05 + s * 0.603, 5.15, -1.15)
    lv2.rotation.y = s * Math.PI / 2
    g.add(lv2)
  }
  // 冷媒管：从机组侧面引到女儿墙，再沿墙落下
  g.add(bar(0.36, 0.045, 0.045, 0x8fa2ae, 'metal', [-0.3, 5.06, -1.15]))
  g.add(bar(0.045, 0.46, 0.045, 0x8fa2ae, 'metal', [-0.14, 4.88, -1.15]))
  // 检修口 + 通风立管：屋面有管线，才不是一块空板
  g.add(box(0.5, 0.12, 0.4, 0x54697a, 'paintedMetal', [-0.25, 4.9, -1.6]))
  g.add(cyl(0.07, 0.34, 0xa9b8c3, 'paintedMetal', [0.02, 5.0, -1.85], 10))
  g.add(cyl(0.1, 0.05, 0x6d8494, 'metal', [0.02, 5.19, -1.85], 12))
  const fanBlades = new THREE.Group()
  fanBlades.position.set(-1.05, 5.41, -1.15)
  fanBlades.add(bar(0.5, 0.014, 0.07, 0x4a5f6c, 'matte', [0, 0, 0]))
  fanBlades.add(bar(0.07, 0.014, 0.5, 0x4a5f6c, 'matte', [0, 0, 0]))
  g.add(fanBlades)
  // 楼层线：一圈薄檐口，把 8 层分开。
  // 立面贴图本身只有窗格，没有层高，凑近看就是一张发光的壁纸
  for (let f = 1; f <= 7; f++) {
    const fy = 1.1 + f * 0.45
    g.add(bar(3.36, 0.035, 0.05, 0x54697a, 'matte', [-0.9, fy, 0.155]))
    g.add(bar(0.05, 0.035, 2.46, 0x54697a, 'matte', [-2.56, fy, -1.05]))
    g.add(bar(0.05, 0.035, 2.46, 0x54697a, 'matte', [0.76, fy, -1.05]))
  }
  // 主楼竖向装饰肋：0.1 宽在近景里像外挂的脚手架，收细到 0.07 并压深一档
  for (const rx of [-2.2, -1.55, 0.15]) {
    g.add(bar(0.07, 3.5, 0.09, 0x415a6b, 'paintedMetal', [rx, 2.9, 0.2]))
  }

  // ---- 入口雨棚 + 门厅 ----
  // 雨棚原来挂在 y=2.36、z 0.9~1.4，可主楼正立面在 z=0.15，
  // 它跟墙面之间隔着 0.75 米的空气，只靠两根立杆撑着 —— 远看是一块悬空的青板。
  // 改成贴着裙楼正立面（z=1.0）出挑 0.7 米、压到门头正上方，用斜拉杆回墙。
  g.add(box(1.92, 0.09, 0.6, 0x35505f, 'matte', [-0.9, 1.23, 1.3]))
  g.add(bar(1.98, 0.13, 0.06, 0x2c4250, 'paintedMetal', [-0.9, 1.17, 1.58]))
  // 牛腿：从裙楼墙面伸出的两块小托板，雨棚有落脚点
  for (const px of [-1.74, -0.06]) {
    g.add(bar(0.07, 0.09, 0.3, 0x2c4250, 'paintedMetal', [px, 1.15, 1.16]))
  }
  // 门厅：拆成"门框 + 两扇亮玻璃"，一整块亮黄板看着像灯箱广告
  g.add(box(2.0, 1.06, 0.08, 0x3b4f5d, 'paintedMetal', [-0.9, 0.55, 1.02]))
  // 四扇玻璃 + 三道竖框：一整片 0.8×0.86 的发光板近看就是个灯箱
  for (const dx of [-0.66, -0.22, 0.22, 0.66]) {
    const pane = new THREE.Mesh(new THREE.BoxGeometry(0.4, 0.84, 0.03), glow(0x2a2418, 0xffd79a, 0.82))
    pane.position.set(-0.9 + dx, 0.55, 1.07)
    g.add(pane)
  }
  for (const dx of [-0.44, 0, 0.44]) {
    g.add(bar(0.05, 0.9, 0.06, 0x3b4f5d, 'paintedMetal', [-0.9 + dx, 0.55, 1.08]))
  }
  // 推杆 + 地弹簧
  g.add(bar(1.5, 0.032, 0.032, 0x6d8494, 'darkMetal', [-0.9, 0.52, 1.1]))
  g.add(bar(1.7, 0.05, 0.06, 0x2c3d4b, 'matte', [-0.9, 0.04, 1.09]))

  // ---- 20 盏灯 ----
  const lamps = []
  const poleMat = 0x43596a
  // 8 根路灯
  const poleSpots = [
    [-3.3, 2.35], [-1.65, 2.35], [0, 2.35], [1.65, 2.35], [3.3, 2.35],
    [-2.5, 2.88], [0.85, 2.88], [2.5, 2.88],
  ]
  for (const [px, pz] of poleSpots) {
    g.add(bar(0.055, 0.8, 0.055, poleMat, 'metal', [px, 0.4, pz]))
    // 灯头做成"横向灯盘 + 上方薄顶盖"：原来灯头 0.15 正好塞进 0.16 的顶盖里，
    // 被遮得只剩一根黑柱子，8 根路灯在画面里全是黑棍。
    const head = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.05, 0.17), glow(0x3a3018, 0xffd79a, 1.8))
    head.position.set(px, 0.81, pz)
    g.add(head)
    lamps.push(head)
    g.add(bar(0.34, 0.045, 0.21, poleMat, 'metal', [px, 0.855, pz]))
    // 灯杆下的地面光斑
    g.add(makeGlowPatch(0.42, acc, 0.2, [px, 0.016, pz]))
  }
  // 12 盏草坪灯：沿裙楼前沿均匀排开，避开正门雨棚
  for (let i = 0; i < 12; i++) {
    const px = -3.2 + i * 0.49
    const pz = 1.28
    g.add(bar(0.07, 0.17, 0.07, poleMat, 'metal', [px, 0.085, pz]))
    const head = new THREE.Mesh(new THREE.BoxGeometry(0.085, 0.065, 0.085), glow(0x3a3018, 0xffe0b0, 1.35))
    head.position.set(px, 0.2, pz)
    g.add(head)
    lamps.push(head)
  }

  // ---- 绿化带 + 铺装收边 ----
  // 原来放在 [-3.3, 0.95] / [2.6, 0.95]，正好半截埋在裙楼里（裙楼 z -2.5~1.0）。
  // 挪到台前两侧的空地，绿块才像"种在院子里"。
  for (const [cx, cw] of [[-3.55, 1.1], [2.95, 1.1]]) {
    g.add(box(cw, 0.14, 0.7, 0x2c4a3c, 'matte', [cx, 0.07, 1.95]))
    g.add(bar(cw + 0.08, 0.06, 0.78, 0x4a5f52, 'concrete', [cx, 0.03, 1.95]))
    // 几丛灌木
    for (let k = 0; k < 3; k++) {
      const b = new THREE.Mesh(new THREE.IcosahedronGeometry(0.16, 0), pbr(0x3f7a5c, 'matte'))
      b.position.set(cx - cw / 2 + 0.22 + k * (cw / 2.6), 0.24, 1.95 + (k % 2 ? 0.12 : -0.1))
      b.castShadow = true
      g.add(b)
    }
  }
  // 场前铺装：一块浅色广场砖的暗面，比画几条白线干净
  const plaza = new THREE.Mesh(
    new THREE.PlaneGeometry(7.6, 1.7),
    pbr(0x1d3648, 'concrete', { transparent: true, opacity: 0.55 })
  )
  plaza.rotation.x = -Math.PI / 2
  plaza.position.set(-0.3, 0.004, 2.4)
  plaza.receiveShadow = true
  g.add(plaza)

  return {
    group: g,
    topY: 5.3,
    labelY: 5.9,
    sim: { lit: 0.72, power: cfg.rated * 0.72 },
    update(dt, t, sim) {
      // 亮灯率轻微起伏：办公楼夜间负荷本来就在动
      sim.lit = 0.7 + 0.06 * Math.sin(t * 0.34)
      // 原来 0.42+0.3*lit ≈ 0.63，亮窗直接烧成一片白,
      // 窗格与竖肋全被吃掉，主楼看着像一块发光板
      facadeMat.emissiveIntensity = 0.26 + 0.18 * sim.lit
      const k = 0.86 + 0.14 * Math.sin(t * 1.4)
      for (const l of lamps) l.material.emissiveIntensity = 1.3 * k + 0.5
      fanBlades.rotateY(dt * 1.1)
    },
  }
}

// 地面光斑（加法混合的径向渐变片）
let radialTexCached = null
function radialTexture() {
  if (radialTexCached) return radialTexCached
  const { c, ctx } = canvasOf(128, 128)
  const g = ctx.createRadialGradient(64, 64, 2, 64, 64, 62)
  g.addColorStop(0, 'rgba(255,255,255,0.9)')
  g.addColorStop(0.45, 'rgba(255,255,255,0.34)')
  g.addColorStop(1, 'rgba(255,255,255,0)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, 128, 128)
  radialTexCached = new THREE.CanvasTexture(c)
  return radialTexCached
}
function makeGlowPatch(radius, color, opacity, pos) {
  const m = new THREE.Mesh(
    new THREE.PlaneGeometry(radius * 2, radius * 2),
    new THREE.MeshBasicMaterial({
      map: radialTexture(),
      color,
      transparent: true,
      opacity,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
    })
  )
  m.rotation.x = -Math.PI / 2
  m.position.set(pos[0], pos[1], pos[2])
  m.renderOrder = 2
  return m
}

const BUILDERS = {
  CHARGE: buildCharge,
  STORAGE: buildStorage,
  PV: buildPV,
  PVROOF: buildPVRoof,
  LOAD: buildOffice,
}

// ============================================================
// 主体
// ============================================================
// 单站装配：台板 + 站型主体 + 实物站名牌 + 悬浮标签。
// 站群页（10 座并排）和单户号页（1 座全屏）共用这一份，
// 区别只在调用方把这个 group 摆到哪：站群页按台账 x/z，单站页放原点。
// 注意 pbr() / deckMaterial() 都是带缓存的，这里逐站调用不会重复建材质。
function composeStation(cfg, kind) {
  const station = new THREE.Group()

  // ---- 台板 ----
  const slab = new THREE.Mesh(new THREE.BoxGeometry(PAD.w, PAD.t, PAD.d), pbr(0x0a1a26, 'concrete'))
  slab.position.y = -PAD.t / 2
  slab.castShadow = true
  slab.receiveShadow = true
  station.add(slab)

  const deck = new THREE.Mesh(new THREE.PlaneGeometry(PAD.w, PAD.d), deckMaterial())
  deck.rotation.x = -Math.PI / 2
  deck.position.y = 0.002
  deck.receiveShadow = true
  station.add(deck)

  // 外沿一圈发光边：颜色跟着资源类型走，10 块板摆在一起就是一张"资源分布图"。
  // 强度压在 0.6 —— 一开始给到 1.0，黄色台板直接变霓虹灯，把旁边的模型全比下去了。
  const edgeMat = glow(0x0a1c2a, kind.hex, 0.6)
  const ew = PAD.w + 0.16, ed = PAD.d + 0.16
  ;[[ew, 0.1, 0, PAD.d / 2 + 0.03], [ew, 0.1, 0, -PAD.d / 2 - 0.03],
    [0.1, ed, PAD.w / 2 + 0.03, 0], [0.1, ed, -PAD.w / 2 - 0.03, 0]].forEach(([bw, bd, bx, bz]) => {
    const e = new THREE.Mesh(new THREE.BoxGeometry(bw, 0.09, bd), edgeMat)
    e.position.set(bx, -0.06, bz)
    station.add(e)
  })

  // ---- 站型主体 ----
  const body = BUILDERS[cfg.kind](cfg)
  station.add(body.group)

  // ---- 站名牌：台板前左角，两根立柱 + 一块灯箱牌 ----
  // 场景里原来只有悬浮的 HUD 标签，凑近看台板上没有任何"这是哪座站"的实物标识
  const signX = -PAD.w / 2 + 0.62
  const signZ = PAD.d / 2 - 0.42
  for (const dx of [-0.3, 0.3]) {
    station.add(bar(0.035, 0.5, 0.035, 0x54697a, 'metal', [signX + dx, 0.25, signZ]))
    station.add(bar(0.09, 0.02, 0.09, 0x2c3f4e, 'matte', [signX + dx, 0.012, signZ]))
  }
  const signMat = pbr(0xffffff, 'matte', {
    map: siteSignTexture(cfg.name, cfg.code, kind.color),
    emissive: 0xffffff,
    emissiveMap: siteSignTexture(cfg.name, cfg.code, kind.color),
    emissiveIntensity: 0.3,
    unique: true,
  })
  // 六个面分开给材质：只有正面贴字，背面和侧边用素板，
  // 否则背面会出现左右镜像的站名
  const signSide = pbr(0x243745, 'paintedMetal')
  const signBoard = new THREE.Mesh(
    new THREE.BoxGeometry(0.78, 0.39, 0.05),
    [signSide, signSide, signSide, signSide, signMat, signSide]
  )
  signBoard.position.set(signX, 0.62, signZ)
  station.add(signBoard)

  // ---- 悬浮标签 ----
  const label = createStationLabel(cfg, kind.color)
  // 每座站可以指定自己的牌子高度：办公楼 4.8 米高，用统一 +2.5 会把牌子
  // 顶到上一行台板头上，看着像"光伏站的牌"。
  label.sprite.position.set(0, body.labelY ?? body.topY + 2.5, 0)
  station.add(label.sprite)

  return { station, body, label, edgeMat }
}

export function createFleetModels() {
  const root = new THREE.Group()
  const entities = []
  let t = 0

  const edgeMats = []

  for (const cfg of FLEET) {
    const kind = KIND[cfg.kind]
    const { station, body, label, edgeMat } = composeStation(cfg, kind)
    station.position.set(cfg.x, 0, cfg.z)
    root.add(station)
    edgeMats.push({ mat: edgeMat, phase: cfg.x * 0.13 + cfg.z * 0.07 })


    const ent = {
      ...cfg,
      type: kind.type,
      kindText: kind.text,
      icon: kind.icon,
      color: kind.color,
      hex: kind.hex,
      root: station,
      label,
      body,
      sim: body.sim,
      ringSize: [PAD.w, PAD.d],
      focus: { x: cfg.x, y: Math.min(body.topY * 0.55, 2.2), z: cfg.z },
      // 选中后相机停在这个高度，太高会把邻站的标签框进来
      camDist: Math.max(11, body.topY * 3.4),
      snapshot() {
        const s = body.sim
        return {
          soc: s.soc,
          irr: s.irr,
          lit: s.lit,
          power: s.power,
        }
      },
    }
    ent._i = entities.length
    entities.push(ent)

    // 拾取：整站任意一个 mesh 上都挂实体引用
    station.traverse(o => {
      o.userData.entity = ent
    })
  }

  function update(dt) {
    t += dt
    for (const e of entities) {
      // 每站一个独立相位，10 个站的指示灯火不会齐刷刷一起闪
      const ph = e.x * 0.11 + e.z * 0.05
      if (e.kind === 'STORAGE') {
        e.sim.power = e.rated * 0.44 * (e.sim.dir > 0 ? 1 : -1)
      } else if (e.kind === 'CHARGE') {
        e.sim.power = e.rated * (0.58 + 0.12 * Math.sin(t * 0.4 + ph))
      } else if (e.kind === 'PV' || e.kind === 'PVROOF') {
        e.sim.power = e.rated * Math.max(0.42, 0.74 + 0.1 * Math.sin(t * 0.4 + ph))
      } else {
        e.sim.power = e.rated * (0.7 + 0.07 * Math.sin(t * 0.33 + ph))
      }
      e.body.update(dt, t, e.sim)
    }
    // 台板发光边呼吸
    for (const e of edgeMats) {
      e.mat.emissiveIntensity = 0.5 + 0.16 * (0.5 + 0.5 * Math.sin(t * 0.9 + e.phase))
    }
  }

  // 标签碰撞剔除：投影到屏幕算包围盒，被压住的让位。
  // 选中的站点排第一位，永远优先显示 —— 特写时不会出现"点了站却看不到它的标签"。
  const _v = new THREE.Vector3()
  const _rects = []
  function updateLabels(camera, W, H, selected) {
    const tanHalf = Math.tan((camera.fov * Math.PI) / 360)
    _rects.length = 0
    // 排序规则：选中的永远第一，其余按"离相机近的先占位"。
    // 按 FLEET 原顺序排过一版，最后一座（办公楼宇）永远输给所有前面的站，
    // 总览时它那块牌子直接消失——离得最近反而看不到，很反直觉。
    for (const e of entities) {
      e.label.sprite.getWorldPosition(_v)
      e._dist = _v.distanceTo(camera.position)
    }
    // 距离取整再比：两站几乎等距时，直接比浮点会逐帧互抢、牌子闪；
    // 取整到 1 米给了 1 米左右的滞回，等距时按台账顺序定胜负。
    const order = entities.slice().sort((a, b) => {
      if (a === selected) return -1
      if (b === selected) return 1
      const d = Math.round(a._dist) - Math.round(b._dist)
      return d !== 0 ? d : a._i - b._i
    })
    for (const e of order) {
      const sp = e.label.sprite
      const dist = e._dist
      sp.getWorldPosition(_v)
      _v.project(camera)
      if (_v.z > 1 || _v.z < -1 || Math.abs(_v.x) > 1.2 || Math.abs(_v.y) > 1.2) {
        sp.visible = false
        continue
      }
      // 贴近看的时候必须淡出：sprite 是世界尺寸的，相机一飞到站前，
      // 6.4 米宽的牌子会糊满整个屏幕，把模型全挡住。
      const fade = Math.max(0, Math.min(1, (dist - 15) / 13))
      sp.material.opacity = fade
      if (fade < 0.05) {
        sp.visible = false
        continue
      }
      const cx = (_v.x * 0.5 + 0.5) * W
      const cy = (-_v.y * 0.5 + 0.5) * H
      const hpx = (LABEL_H / (2 * Math.max(0.001, dist) * tanHalf)) * H
      const wpx = hpx * (LABEL_W / LABEL_H)
      const r = { x0: cx - wpx / 2, x1: cx + wpx / 2, y0: cy - hpx / 2, y1: cy + hpx / 2 }
      let hit = false
      for (const q of _rects) {
        // 留 4px 余量，贴边不算压
        if (r.x0 < q.x1 - 4 && r.x1 > q.x0 + 4 && r.y0 < q.y1 - 4 && r.y1 > q.y0 + 4) { hit = true; break }
      }
      sp.visible = !hit
      if (!hit) _rects.push(r)
    }
  }

  return { root, entities, update, updateLabels }
}

// ============================================================
// 单户号页：只装一座站，放在原点。
// 和站群页共用 composeStation()，所以模型、站名牌、材质完全一致，
// 区别只有两处：不摆其它九座；悬浮大牌子收掉（页面顶部和右侧已经有户号信息）。
// ============================================================
export function createStationModel(id) {
  const cfg = FLEET.find(s => s.id === id) || FLEET[0]
  const kind = KIND[cfg.kind]
  const { station, body, label, edgeMat } = composeStation(cfg, kind)
  label.sprite.visible = false

  const ent = {
    ...cfg,
    type: kind.type,
    kindText: kind.text,
    icon: kind.icon,
    color: kind.color,
    hex: kind.hex,
    root: station,
    body,
    sim: body.sim,
    // 相机围绕台板中心；y 取模型高度的一半，镜头才不会一直仰着看
    focus: { x: 0, y: Math.min(body.topY * 0.5, 2.4), z: 0 },
    snapshot() {
      const s = body.sim
      return { soc: s.soc, irr: s.irr, lit: s.lit, power: s.power }
    },
  }
  station.traverse(o => { o.userData.entity = ent })

  let t = 0
  function update(dt) {
    t += dt
    const ph = 0.7
    // 单站页只有一座站在动，波动幅度给得比站群页稍大，仪表才看得出来在跑
    if (cfg.kind === 'STORAGE') {
      body.sim.power = cfg.rated * 0.44 * (body.sim.dir > 0 ? 1 : -1)
    } else if (cfg.kind === 'CHARGE') {
      body.sim.power = cfg.rated * (0.58 + 0.16 * Math.sin(t * 0.5 + ph))
    } else if (cfg.kind === 'PV' || cfg.kind === 'PVROOF') {
      body.sim.power = cfg.rated * Math.max(0.4, 0.74 + 0.14 * Math.sin(t * 0.44 + ph))
    } else {
      body.sim.power = cfg.rated * (0.7 + 0.09 * Math.sin(t * 0.36 + ph))
    }
    body.update(dt, t, body.sim)
    edgeMat.emissiveIntensity = 0.5 + 0.16 * (0.5 + 0.5 * Math.sin(t * 0.9))
  }

  return { ent, update }
}

// 资源分类汇总，给顶部指标条用
export function fleetTotals() {
  const sum = k => FLEET.filter(s => s.kind === k).reduce((a, s) => a + s.rated, 0)
  return {
    count: FLEET.length,
    total: FLEET.reduce((a, s) => a + s.rated, 0),
    charge: sum('CHARGE'),
    storage: sum('STORAGE'),
    pv: sum('PV') + sum('PVROOF'),
    load: sum('LOAD'),
    down: FLEET.reduce((a, s) => a + s.down, 0),
    downLoad: FLEET.filter(s => s.type === 'LOAD' || s.kind === 'CHARGE').reduce((a, s) => a + s.down, 0),
    downStorage: FLEET.filter(s => s.kind === 'STORAGE').reduce((a, s) => a + s.down, 0),
    downPv: FLEET.filter(s => s.kind === 'PV' || s.kind === 'PVROOF').reduce((a, s) => a + s.down, 0),
  }
}
