// ============================================================
// 连接线：台面跳线（patch cable）
//
// 之前这版的问题（用户反馈"管道太差"）：
//   1. 管体只有视角菲涅尔、没有 N·L，整根管子同一个亮度 —— 读起来是根发光塑料条，
//      不是圆柱体，所以贴着深色台面也像悬空；
//   2. 线径恒定、两端直接断开，没有护套/卡箍，接头处只有一颗红球；
//   3. 拱高 0.62 太高，整条线是个完美的彩虹弧，跟"桌面上接线"的语义对不上；
//   4. 线在台面上没有投影，进一步加重悬浮感。
//
// 现在：
//   · 管体按主光方向做圆柱明暗（暗面 0.2 / 亮面 1.0）+ 顶部窄高光 + 细罗纹；
//   · 两端加橡胶护套 + 金属卡箍，线从护套里"出来"；
//   · 走线改成"端口水平出线 → 下坡贴到台面 → 沿台面走 → 起坡进对端"
//     （原来是各根线各拱各的高度，被用户吐槽"歪七扭八"）；
//   · 每根线在台面上投一条软阴影带（沿曲线投影的 ribbon），落位感立刻成立。
// ============================================================
import * as THREE from 'three'

const TUBE_SEGMENTS = 128
const TUBE_RADIAL = 14

// 与 main.js 里 sun.position = (8, 14, 6) 保持一致，
// 否则线的受光方向和设备的受光方向会打架，一眼就假。
const LIGHT_DIR = new THREE.Vector3(8, 14, 6).normalize()

const GROUND_Y = 0.008

// 贴台面走线的高度基准。台面本体贴在 y=0，上面还有一层网格（y=0.004）。
// 取 0.075 而不是 0：台面上立着设备底座，线完全压到 0 会从底座里穿出来；
// 抬这 7 厘米在 20 米外是亚像素级的，仍然读作"躺在台面上"。
const REST_Y = 0.075

function smoothstep(edge0, edge1, x) {
  const t = Math.min(Math.max((x - edge0) / (edge1 - edge0), 0), 1)
  return t * t * (3 - 2 * t)
}

// ---- 管体材质：橡胶护套的圆柱明暗 + 罗纹 + 能量流光 ----
function tubeMaterial(color, { striped = true } = {}) {
  return new THREE.ShaderMaterial({
    uniforms: {
      uTime: { value: 0 },
      uColor: { value: new THREE.Color(color) },
      // 高光色只往白里提 20%：原来提到 55% 后，管顶那道高光是近白色的，
      // 沿整根管子连成一条"灯芯"，远看像发光亚克力管而不是橡胶皮。
      uCore: { value: new THREE.Color(color).lerp(new THREE.Color(0xfff1d6), 0.2) },
      uActive: { value: 0 },
      uGrow: { value: 0 },
      uLightDir: { value: LIGHT_DIR.clone() },
      uRib: { value: striped ? 1 : 0 },
    },
    vertexShader: /* glsl */`
      uniform float uGrow;
      varying vec2 vUv;
      varying vec3 vN;
      varying vec3 vV;
      void main() {
        vUv = uv;
        vec3 pos = position + normal * uGrow;
        vN = normalize(mat3(modelMatrix) * normal);
        vec3 wp = (modelMatrix * vec4(pos, 1.0)).xyz;
        vV = normalize(cameraPosition - wp);
        gl_Position = projectionMatrix * viewMatrix * vec4(wp, 1.0);
      }
    `,
    fragmentShader: /* glsl */`
      uniform float uTime;
      uniform vec3 uColor;
      uniform vec3 uCore;
      uniform float uActive;
      uniform float uRib;
      uniform vec3 uLightDir;
      varying vec2 vUv;
      varying vec3 vN;
      varying vec3 vV;

      void main() {
        vec3 n = normalize(vN);
        vec3 v = normalize(vV);
        float ndl = dot(n, uLightDir);

        // 圆柱明暗：暗面保留 18% 底光，避免背面死黑成一条剪影
        float diff = smoothstep(-0.55, 0.85, ndl);
        vec3 base = uColor * (0.18 + 0.72 * diff);

        // 顶部窄高光：pow 加到 48 让它收成很细一条，强度也只给 0.16。
        // 这一项是"线缆像不像线缆"的关键，给多了立刻变成塑料管。
        float spec = pow(clamp(ndl, 0.0, 1.0), 48.0);
        base += uCore * spec * 0.16;

        // 极轻的轮廓菲涅尔：线在深色台面上不至于糊成一片
        float fres = pow(1.0 - clamp(dot(n, v), 0.0, 1.0), 3.0);
        base += uCore * fres * 0.07;

        // 沿管身的细罗纹（护套压纹），频率压到 24 次，远了也不闪
        float rib = sin((vUv.x * 24.0 + vUv.y * 6.0) * 6.2831853) * 0.5 + 0.5;
        base *= 1.0 - uRib * (1.0 - rib) * 0.28;

        // 端头压暗，像护套插进卡箍里的阴影
        float tip = smoothstep(0.0, 0.06, vUv.x) * smoothstep(1.0, 0.94, vUv.x);
        base *= 0.78 + 0.22 * tip;

        // 通电时沿线走的一条亮带（不是整根发光）
        float band = fract(vUv.x * 1.6 - uTime * 0.42);
        float pulse = smoothstep(0.70, 0.98, band) * (1.0 - smoothstep(0.98, 1.0, band));
        pulse += smoothstep(0.0, 0.14, band) * (1.0 - smoothstep(0.14, 0.32, band));
        base += uCore * pulse * 0.55 * uActive;

        gl_FragColor = vec4(base, 1.0);
      }
    `,
    transparent: false,
    depthWrite: true,
    side: THREE.FrontSide,
  })
}

// ---- 端点护套：橡胶套 + 金属卡箍 + 色环 ----
// 模块级共享材质：每个连接都新建一份会白白多出几百个 draw call 的材质切换
// 护套用线缆本色压暗后的颜色：像和线一体的注塑插头。
// 固定深蓝灰在深色台面上等于隐形，护套看不见，"接头"这层语义就没了。
const bootMatCache = new Map()
function bootMaterial(color) {
  const c = new THREE.Color(color).multiplyScalar(0.42)
  const key = c.getHexString()
  if (!bootMatCache.has(key)) {
    bootMatCache.set(key, new THREE.MeshStandardMaterial({ color: c, metalness: 0.25, roughness: 0.55 }))
  }
  return bootMatCache.get(key)
}
const collarMat = new THREE.MeshStandardMaterial({ color: 0x9aa8b6, metalness: 0.9, roughness: 0.3 })

function makeBoot(color, radius) {
  const g = new THREE.Group()
  // 圆柱默认沿 +Y，alignBoot 会把 +Y 对齐到曲线切线（即离开端口的方向）
  // 上端半径必须比线径大出一截（1.25r vs 1.0r），否则管壁和护套内壁几乎共面，
  // 会沿整段护套闪烁 z-fighting。
  const boot = new THREE.Mesh(
    new THREE.CylinderGeometry(radius * 1.25, radius * 1.85, radius * 6.0, 14, 1, false),
    bootMaterial(color)
  )
  boot.position.y = radius * 3.0
  g.add(boot)

  const collar = new THREE.Mesh(
    new THREE.TorusGeometry(radius * 1.88, radius * 0.36, 8, 18),
    collarMat
  )
  collar.rotation.x = Math.PI / 2
  collar.position.y = radius * 0.24
  g.add(collar)

  // 护套中部一圈色环，用来区分电力 / 数据
  const ring = new THREE.Mesh(
    new THREE.TorusGeometry(radius * 1.6, radius * 0.17, 6, 16),
    new THREE.MeshStandardMaterial({ color, metalness: 0.1, roughness: 0.6 })
  )
  ring.rotation.x = Math.PI / 2
  ring.position.y = radius * 1.5
  g.add(ring)
  return g
}

function alignBoot(boot, point, tangent) {
  boot.position.copy(point)
  const dir = tangent.clone().normalize()
  if (dir.lengthSq() < 1e-8) return
  boot.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir)
}

// ---- 台面软阴影带：把曲线压到地面上拉一条 ribbon ----
let shadowTex = null
function shadowTexture() {
  if (shadowTex) return shadowTex
  const c = document.createElement('canvas')
  c.width = 64
  c.height = 1
  const ctx = c.getContext('2d')
  const g = ctx.createLinearGradient(0, 0, 64, 0)
  g.addColorStop(0.0, 'rgba(0,0,0,0)')
  g.addColorStop(0.32, 'rgba(0,0,0,0.62)')
  g.addColorStop(0.5, 'rgba(0,0,0,0.82)')
  g.addColorStop(0.68, 'rgba(0,0,0,0.62)')
  g.addColorStop(1.0, 'rgba(0,0,0,0)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, 64, 1)
  shadowTex = new THREE.CanvasTexture(c)
  return shadowTex
}

function ribbonGeometry(curve, width, segments = 80) {
  const pos = []
  const uv = []
  const idx = []
  // 按主光方向把投影点推到"影子该在的位置"：点 (x,h,z) 投到台面上的位置是
  // (x - h·Lx/Ly, z - h·Lz/Ly)。不做这一步的话，带子正好压在缆线正下方，
  // 从这个俯视角看几乎被缆线自己挡掉，剩下的部分又因为视差跑到旁边，像桌面上的一团污渍。
  const kx = LIGHT_DIR.x / LIGHT_DIR.y
  const kz = LIGHT_DIR.z / LIGHT_DIR.y
  for (let i = 0; i <= segments; i++) {
    const t = i / segments
    const p = curve.getPointAt(t)
    const tan = curve.getTangentAt(t)
    const h = Math.max(p.y - GROUND_Y, 0)
    // 水平法向：阴影躺在台面上，只取切线的水平分量
    let nx = -tan.z
    let nz = tan.x
    const len = Math.hypot(nx, nz) || 1
    nx /= len
    nz /= len
    // 越高越虚：带子稍微加宽，淡的那部分由贴图两端渐隐承担
    const w = width * (1 + h * 0.55)
    const sx = p.x - h * kx
    const sz = p.z - h * kz
    pos.push(sx + nx * w, GROUND_Y, sz + nz * w)
    pos.push(sx - nx * w, GROUND_Y, sz - nz * w)
    uv.push(0, t, 1, t)
  }
  for (let i = 0; i < segments; i++) {
    const a = i * 2
    idx.push(a, a + 2, a + 1, a + 1, a + 2, a + 3)
  }
  const geo = new THREE.BufferGeometry()
  geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3))
  geo.setAttribute('uv', new THREE.Float32BufferAttribute(uv, 2))
  geo.setIndex(idx)
  return geo
}

function flowDot(color) {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 64
  const ctx = canvas.getContext('2d')
  const g = ctx.createRadialGradient(32, 32, 2, 32, 32, 30)
  g.addColorStop(0, 'rgba(255,255,255,1)')
  g.addColorStop(0.3, 'rgba(255,255,255,0.8)')
  g.addColorStop(1, 'rgba(255,255,255,0)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, 64, 64)
  const tex = new THREE.CanvasTexture(canvas)
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: tex,
    color,
    transparent: true,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  }))
  sprite.scale.setScalar(0.2)
  return sprite
}

/**
 * 跳线曲线：端口水平出线 → 平滑下坡贴到台面 → 沿台面走 → 起坡进对端。
 *
 * 上一版是"7 个控制点的 Catmull-Rom + 中点抬高"，用户看了说"歪七扭八"，原因有三：
 *   1. 抬高点放在弧长的中点，而 c1/c2 又各自往上抬 lift/2，垂直方向等于
 *      上-上-更上-上，Catmull-Rom 再过冲一次，就在离端点很近的地方顶出一个尖峰，
 *      后面还接一小段短平台 —— 每根线都是个小山包；
 *   2. 中点的侧向偏移取 sin(dist * 1.7)，每条线的摆动量都不一样，十根线凑在一起
 *      就是一团没有规律的乱麻；
 *   3. 每条线的拱高按各自距离算，线条之间高低参差，整片区域没有统一基准面。
 *
 * 现在整条线只有一个基准面（台面）：垂直方向恒等于 REST_Y，只在两端用 smoothstep
 * 平滑升到端口高度；水平方向几乎是一条直线。十根线摆在一起是排得整整齐齐的。
 */
class PatchCableCurve extends THREE.Curve {
  constructor(a, b) {
    super()
    this.a = a.clone()
    this.b = b.clone()

    const dx = this.b.x - this.a.x
    const dz = this.b.z - this.a.z
    const dist = Math.hypot(dx, dz)
    const dir = dist > 1e-4
      ? new THREE.Vector3(dx / dist, 0, dz / dist)
      : new THREE.Vector3(1, 0, 0)

    // 出线直段：从端口先水平挪出去一小段再下坡。少了这一段，线一出头就往下扎，
    // 会贴着设备外壁擦下去，像被设备压着。距离越远这段越长，上限 0.9 米。
    const stub = THREE.MathUtils.clamp(dist * 0.16, 0.18, 0.9)
    this.p0 = this.a.clone()
    this.p3 = this.b.clone()
    this.p1 = this.a.clone().addScaledVector(dir, stub)
    this.p2 = this.b.clone().addScaledVector(dir, -stub)

    // 极轻的侧弯：只为了避免两根线连着同一对设备时完全重合。
    // 给到距离的 2%（上限 12cm），肉眼几乎看不出弯，但足够把两根线分开。
    const bow = Math.min(dist * 0.02, 0.12)
    const side = new THREE.Vector3(-dir.z, 0, dir.x)
    this.p1.addScaledVector(side, bow)
    this.p2.addScaledVector(side, bow)

    // 下坡段占整条线的比例。按"落差"算而不是按距离算：
    // 光伏板挂得高、端口离台面有半米多，如果还按距离给 20%，线就会在端口旁边
    // 直接扎下去，像从板子上掉下来。给到落差的 1.8 倍长（约 30° 坡），
    // 落差小的短线也不会拖得满台面都是坡。
    const drop = Math.max(this.a.y - REST_Y, this.b.y - REST_Y, 0)
    const rampLen = Math.min(drop * 1.8, dist * 0.42)
    this.ramp = THREE.MathUtils.clamp(rampLen / Math.max(dist, 0.01), 0.1, 0.42)
  }

  getPoint(t, target = new THREE.Vector3()) {
    const u = 1 - t
    const b0 = u * u * u
    const b1 = 3 * u * u * t
    const b2 = 3 * u * t * t
    const b3 = t * t * t
    const x = b0 * this.p0.x + b1 * this.p1.x + b2 * this.p2.x + b3 * this.p3.x
    const z = b0 * this.p0.z + b1 * this.p1.z + b2 * this.p2.z + b3 * this.p3.z

    // 垂直：中段恒等于 REST_Y，两端平滑升到端口高度。
    // smoothstep 在两端导数为 0，所以线是"水平出线、缓缓下坡"，端口处不会折出角；
    // t=0 恰好等于 a.y、t=1 恰好等于 b.y，管口和护套仍然严丝合缝。
    const riserA = 1 - smoothstep(0, this.ramp, t)
    const riserB = smoothstep(1 - this.ramp, 1, t)
    const y = REST_Y + (this.a.y - REST_Y) * riserA + (this.b.y - REST_Y) * riserB

    return target.set(x, y, z)
  }
}

export function makeCurve(start, end) {
  return new PatchCableCurve(start, end)
}

export function createConnectionVisual(curve, { color = 0xdc2626, flow = true, baseRadius = 0.032 } = {}) {
  const group = new THREE.Group()
  const disposables = []

  // ---- 台面投影（先加，保证画在管体下方）----
  // 线现在贴着台面走，投下的是一条"接触阴影"而不是悬空的远影，所以要比管径宽出一截，
  // 让带子从管子两侧各露出一点，才有"压在台面上"的重量感。
  const shadowGeo = ribbonGeometry(curve, baseRadius * 3.2)
  const shadowMat = new THREE.MeshBasicMaterial({
    map: shadowTexture(),
    color: 0x000000,
    transparent: true,
    // 带子窄了，透明度就得给足，否则在深色台面上完全看不见
    opacity: 0.95,
    depthWrite: false,
  })
  const shadow = new THREE.Mesh(shadowGeo, shadowMat)
  shadow.renderOrder = 1
  group.add(shadow)
  disposables.push(shadowGeo, shadowMat)

  // ---- 管体 ----
  const sheathMat = tubeMaterial(color, { striped: flow })
  const sheathGeo = new THREE.TubeGeometry(curve, TUBE_SEGMENTS, baseRadius, TUBE_RADIAL, false)
  const sheath = new THREE.Mesh(sheathGeo, sheathMat)
  // 不投 shadow map：缆线太细，2048 的阴影图铺在 30 米范围上必然出锯齿和断裂，
  // 台面落位感改由下面那条 ribbon 软阴影负责，比 shadow map 干净得多。
  sheath.castShadow = false
  sheath.renderOrder = 4
  group.add(sheath)
  disposables.push(sheathGeo, sheathMat)

  // ---- 两端护套 ----
  const startBoot = makeBoot(color, baseRadius)
  const endBoot = makeBoot(color, baseRadius)
  group.add(startBoot, endBoot)
  alignBoot(startBoot, curve.getPoint(0), curve.getTangent(0))
  alignBoot(endBoot, curve.getPoint(1), curve.getTangent(1).negate())

  // ---- 流动光点 ----
  const dots = []
  if (flow) {
    const dotColor = new THREE.Color(color).lerp(new THREE.Color(0xffe08a), 0.5)
    for (let i = 0; i < 3; i++) {
      const sprite = flowDot(dotColor)
      sprite.material.opacity = 0.5
      group.add(sprite)
      dots.push({ sprite, t: i / 3, speed: 0.24 + Math.random() * 0.12 })
    }
  }

  return {
    group,
    tube: sheath,
    dots,
    curve,
    baseRadius,
    material: sheathMat,
    setActive(active) {
      sheathMat.uniforms.uActive.value = active
      sheathMat.uniforms.uGrow.value = baseRadius * active * 0.35
      const dotScale = baseRadius * 2.2 + active * baseRadius * 0.8
      dots.forEach(d => {
        d.sprite.visible = active > 0.02
        d.sprite.scale.setScalar(dotScale)
      })
    },
    update(dt, active) {
      sheathMat.uniforms.uTime.value += dt
      if (active > 0.02) {
        for (const d of dots) {
          d.t = (d.t + dt * d.speed * (0.55 + active)) % 1
          d.sprite.position.copy(curve.getPointAt(d.t))
        }
      }
    },
    dispose() {
      disposables.forEach(d => d.dispose?.())
      for (const boot of [startBoot, endBoot]) {
        boot.traverse(o => {
          o.geometry?.dispose()
        })
      }
      // bootMatCache / collarMat 是模块级共享材质，不能在这里 dispose
      dots.forEach(d => {
        d.sprite.material.map?.dispose()
        d.sprite.material.dispose()
      })
    },
  }
}

export function createPreviewLine(start, end) {
  const curve = makeCurve(start, end)
  const material = new THREE.LineDashedMaterial({
    color: 0x4fc3f7,
    dashSize: 0.14,
    gapSize: 0.08,
    transparent: true,
    opacity: 0.9,
  })
  const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(curve.getPoints(48)), material)
  line.computeLineDistances()
  return { line, curve }
}
