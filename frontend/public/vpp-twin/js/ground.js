// ============================================================
// 地面：实体 PBR 台面（接收阴影）+ 独立网格叠加层 + 区域色带 / 呼吸光晕
//
// 关键改动：台面原来是纯 ShaderMaterial 且 receiveShadow=false，
// 导致设备虽然 castShadow 却没有任何投影，整块板像一张贴纸。
// 现在拆成两层：
//   1) MeshStandardMaterial 实体面 —— 吃环境反射、接收平行光阴影，设备才有落地感
//   2) 加法混合的网格层 —— 只负责“刻度感”，不影响阴影与材质
// ============================================================
import * as THREE from 'three'
import { pbr } from './materials.js'

const ZONES = [
  { x: -7.5, width: 6.6, color: new THREE.Color(0x1c9bb5) },
  { x: -1.1, width: 6.0, color: new THREE.Color(0x2c79aa) },
  { x: 6.4,  width: 8.0, color: new THREE.Color(0x198c93) },
]

export function createGround(renderer) {
  const group = new THREE.Group()
  group.name = 'ground'

  // ---- 1) 实体台面：真正的 PBR 表面 ----
  // 底色抬到偏中性的深蓝灰：原来 0x061523 太暗，暗到只剩青色轮廓光在起作用，
  // 而暗值经 sRGB 编码后会被大幅抬亮，结果整块台面泛青绿、像刷了层荧光漆。
  // 抬亮底色 + 降金属度后，光照的色偏被压下去，同时阴影才看得见。
  const surfaceMat = new THREE.MeshStandardMaterial({
    color: 0x0b1b27,
    metalness: 0.12,
    roughness: 0.58,
    envMapIntensity: 0.18,
  })
  const surface = new THREE.Mesh(new THREE.PlaneGeometry(22, 15), surfaceMat)
  surface.rotation.x = -Math.PI / 2
  surface.position.y = 0
  surface.receiveShadow = true
  group.add(surface)

  // ---- 2) 网格叠加层：加法混合，只加光不遮挡 ----
  const uniforms = {
    uTime: { value: 0 },
    uGridColor: { value: new THREE.Color(0x3d84a6) },
    uCameraPos: { value: new THREE.Vector3() },
    uZone0: { value: new THREE.Vector4(ZONES[0].x, ZONES[0].width, 0, 0) },
    uZone0Color: { value: ZONES[0].color },
    uZone1: { value: new THREE.Vector4(ZONES[1].x, ZONES[1].width, 0, 0) },
    uZone1Color: { value: ZONES[1].color },
    uZone2: { value: new THREE.Vector4(ZONES[2].x, ZONES[2].width, 0, 0) },
    uZone2Color: { value: ZONES[2].color },
  }

  const gridMat = new THREE.ShaderMaterial({
    uniforms,
    vertexShader: /* glsl */`
      varying vec3 vWorldPos;
      void main() {
        vec4 world = modelMatrix * vec4(position, 1.0);
        vWorldPos = world.xyz;
        gl_Position = projectionMatrix * viewMatrix * world;
      }
    `,
    fragmentShader: /* glsl */`
      uniform float uTime;
      uniform vec3 uGridColor;
      uniform vec3 uCameraPos;
      uniform vec4 uZone0; uniform vec3 uZone0Color;
      uniform vec4 uZone1; uniform vec3 uZone1Color;
      uniform vec4 uZone2; uniform vec3 uZone2Color;
      varying vec3 vWorldPos;

      // 抗锯齿网格：基于屏幕空间导数，远处自动淡出防摩尔纹
      float gridLine(vec2 coord, float spacing, float thickness) {
        vec2 c = coord / spacing;
        vec2 g = abs(fract(c - 0.5) - 0.5) / fwidth(c);
        float line = min(g.x, g.y);
        return 1.0 - smoothstep(0.0, thickness, line);
      }

      float zoneMask(vec2 p, vec4 z) {
        float d = abs(p.x - z.x);
        return 1.0 - smoothstep(z.y * 0.5 - 0.35, z.y * 0.5, d);
      }

      void main() {
        vec2 p = vWorldPos.xz;

        // 区域色带（很淡，只做分区暗示）
        vec3 color = vec3(0.0);
        color += uZone0Color * zoneMask(p, uZone0) * 0.016;
        color += uZone1Color * zoneMask(p, uZone1) * 0.016;
        color += uZone2Color * zoneMask(p, uZone2) * 0.016;

        // 中心柔光：设备落位区略亮，避免整块板均匀发灰
        float centerGlow = 1.0 - smoothstep(0.0, 13.0, length(p * vec2(0.85, 1.15)));
        color += vec3(0.010, 0.022, 0.034) * centerGlow;

        // 双层网格：细格只留刻度暗示，粗格负责纵深
        float fine = gridLine(p, 1.0, 1.0);
        float coarse = gridLine(p, 5.0, 1.15);

        float dist = length(uCameraPos - vWorldPos);
        // 米格必须更早淡出：间距 1 米的细格在 20 米外已经小于一个像素，
        // 抗锯齿会把它糊成一整片，于是台面像蒙了层会发光的绿膜。
        float fineFade = 1.0 - smoothstep(9.0, 21.0, dist);
        float coarseFade = 1.0 - smoothstep(18.0, 38.0, dist);

        color += uGridColor * fine * 0.022 * fineFade;
        color += uGridColor * coarse * 0.075 * coarseFade;  

        // 沿网格缓慢流动的能量光带，暗示“数字化”
        float flow = sin((p.x * 0.5 + p.y * 0.5) * 0.6 - uTime * 0.6) * 0.5 + 0.5;
        color += uGridColor * coarse * flow * 0.018 * coarseFade;

        gl_FragColor = vec4(color, 1.0);
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
  })

  const grid = new THREE.Mesh(new THREE.PlaneGeometry(22, 15), gridMat)
  grid.rotation.x = -Math.PI / 2
  grid.position.y = 0.004
  grid.renderOrder = 1
  group.add(grid)

  // ---- 沙盘底板侧壁（实体厚度）----
  const slab = new THREE.Mesh(
    new THREE.BoxGeometry(22, 0.34, 15),
    pbr(0x0e2438, 'darkMetal')
  )
  slab.position.y = -0.2
  slab.castShadow = false
  slab.receiveShadow = true
  group.add(slab)

  // 底板外框：金属描边，弱化亮度，避免抢戏
  const frameMat = pbr(0x22455e, 'metal')
  const edgeGlowMat = new THREE.MeshBasicMaterial({ color: 0x5ec8e8, transparent: true, opacity: 0.13 })
  const frameThickness = 0.12
  const frameY = 0.06
  const addFrame = (w, d, x, z) => {
    const m = new THREE.Mesh(new THREE.BoxGeometry(w, 0.1, d), frameMat)
    m.position.set(x, frameY, z)
    m.castShadow = false
    m.receiveShadow = true
    group.add(m)
  }
  addFrame(22.4, frameThickness, 0, -7.5 - frameThickness / 2)
  addFrame(22.4, frameThickness, 0, 7.5 + frameThickness / 2)
  addFrame(frameThickness, 15, -11 - frameThickness / 2, 0)
  addFrame(frameThickness, 15, 11 + frameThickness / 2, 0)

  // 台面内侧一圈细亮边
  const inset = (w, d, x, z) => {
    const m = new THREE.Mesh(new THREE.BoxGeometry(w, 0.02, d), edgeGlowMat)
    m.position.set(x, 0.02, z)
    group.add(m)
  }
  inset(21.6, 0.04, 0, -7.2)
  inset(21.6, 0.04, 0, 7.2)
  inset(0.04, 14.4, -10.7, 0)
  inset(0.04, 14.4, 10.7, 0)

  // ---- 区域分隔发光缝 ----
  const seamMat = new THREE.MeshBasicMaterial({ color: 0x4eb9dd, transparent: true, opacity: 0.18 })
  for (const x of [-4.2, 2.0]) {
    const seam = new THREE.Mesh(new THREE.PlaneGeometry(0.05, 15), seamMat)
    seam.rotation.x = -Math.PI / 2
    seam.position.set(x, 0.012, 0)
    group.add(seam)
  }

  // 区域落位引导圆点（工作台工位标记）
  const padMat = new THREE.MeshBasicMaterial({ color: 0x3aa0c0, transparent: true, opacity: 0.16 })
  for (const [x, z] of [[-7.5, 0], [-1.1, 0], [6.4, 0], [-7.5, 3], [6.4, -3]]) {
    const pad = new THREE.Mesh(new THREE.CircleGeometry(0.55, 24), padMat)
    pad.rotation.x = -Math.PI / 2
    pad.position.set(x, 0.015, z)
    group.add(pad)
  }

  return {
    group,
    update(dt, camera) {
      uniforms.uTime.value += dt
      uniforms.uCameraPos.value.copy(camera.position)
    },
    dispose() {
      surface.geometry.dispose()
      surfaceMat.dispose()
      grid.geometry.dispose()
      gridMat.dispose()
    },
  }
}
