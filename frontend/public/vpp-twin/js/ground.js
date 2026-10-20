// ============================================================
// 地面：单张着色器绘制网格渐隐、区域色带、菲涅尔反射与呼吸光晕
// 比堆 LineSegments 更省，也让纵深一层层拉开。
// ============================================================
import * as THREE from 'three'
import { pbr } from './materials.js'

const ZONES = [
  { x: -7.5, width: 6.6, color: new THREE.Color(0x1c9bb5) },
  { x: -1.1, width: 6.0, color: new THREE.Color(0x2c79aa) },
  { x: 6.4,  width: 8.0, color: new THREE.Color(0x198c93) },
]

function groundTexture() {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 512
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#0d2438'
  ctx.fillRect(0, 0, 512, 512)
  // 细微噪点，避免大面积纯色塑料感
  const image = ctx.getImageData(0, 0, 512, 512)
  for (let i = 0; i < image.data.length; i += 4) {
    const n = (Math.random() - 0.5) * 12
    image.data[i] += n
    image.data[i + 1] += n
    image.data[i + 2] += n
  }
  ctx.putImageData(image, 0, 0)
  const tex = new THREE.CanvasTexture(canvas)
  tex.wrapS = tex.wrapT = THREE.RepeatWrapping
  tex.repeat.set(4, 3)
  return tex
}

export function createGround(renderer) {
  const group = new THREE.Group()
  group.name = 'ground'

  // ---- 主地面：一个自定义 Shader，负责网格 + 区域 + 反射感 ----
  const uniforms = {
    uTime: { value: 0 },
    uGridColor: { value: new THREE.Color(0x3f86ad) },
    uBaseColor: { value: new THREE.Color(0x0c2337) },
    uCameraPos: { value: new THREE.Vector3() },
    uFogColor: { value: new THREE.Color(0x071b30) },
    uFogNear: { value: 26 },
    uFogFar: { value: 68 },
    uZone0: { value: new THREE.Vector4(ZONES[0].x, ZONES[0].width, 0, 0) },
    uZone0Color: { value: ZONES[0].color },
    uZone1: { value: new THREE.Vector4(ZONES[1].x, ZONES[1].width, 0, 0) },
    uZone1Color: { value: ZONES[1].color },
    uZone2: { value: new THREE.Vector4(ZONES[2].x, ZONES[2].width, 0, 0) },
    uZone2Color: { value: ZONES[2].color },
  }
  uniforms.uZone0.value.z = 0

  const groundMat = new THREE.ShaderMaterial({
    uniforms,
    vertexShader: /* glsl */`
      varying vec3 vWorldPos;
      varying vec3 vViewDir;
      void main() {
        vec4 world = modelMatrix * vec4(position, 1.0);
        vWorldPos = world.xyz;
        vViewDir = normalize(cameraPosition - world.xyz);
        gl_Position = projectionMatrix * viewMatrix * world;
      }
    `,
    fragmentShader: /* glsl */`
      uniform float uTime;
      uniform vec3 uGridColor;
      uniform vec3 uBaseColor;
      uniform vec3 uCameraPos;
      uniform vec3 uFogColor;
      uniform float uFogNear;
      uniform float uFogFar;
      uniform vec4 uZone0; uniform vec3 uZone0Color;
      uniform vec4 uZone1; uniform vec3 uZone1Color;
      uniform vec4 uZone2; uniform vec3 uZone2Color;
      varying vec3 vWorldPos;
      varying vec3 vViewDir;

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

        // 底色带一点纵向渐变
        float depthGrad = smoothstep(-8.0, 8.0, p.y);
        vec3 color = mix(uBaseColor * 0.82, uBaseColor * 1.12, depthGrad);

        // 区域色带
        float m0 = zoneMask(p, uZone0);
        float m1 = zoneMask(p, uZone1);
        float m2 = zoneMask(p, uZone2);
        color += uZone0Color * m0 * 0.10;
        color += uZone1Color * m1 * 0.10;
        color += uZone2Color * m2 * 0.10;

        // 双层网格：主格 1 单位 + 次格 5 单位
        float fine = gridLine(p, 1.0, 1.0);
        float coarse = gridLine(p, 5.0, 1.2);

        // 距离渐隐：远处网格淡出，拉开纵深
        float dist = length(uCameraPos - vWorldPos);
        float fade = 1.0 - smoothstep(18.0, 46.0, dist);
        float fineFade = fade;
        float coarseFade = 1.0 - smoothstep(30.0, 62.0, dist);

        color += uGridColor * fine * 0.16 * fineFade;
        color += uGridColor * coarse * 0.30 * coarseFade;

        // 菲涅尔反射：视线越平，地面越像镜面，模拟亚克力打磨感
        float fres = pow(1.0 - clamp(vViewDir.y, 0.0, 1.0), 3.0);
        color += vec3(0.16, 0.34, 0.5) * fres * 0.5;

        // 沿网格缓慢流动的能量光带，暗示“数字化”
        float flow = sin((p.x * 0.5 + p.y * 0.5) * 0.6 - uTime * 0.6) * 0.5 + 0.5;
        color += uGridColor * coarse * flow * 0.06 * coarseFade;

        // 手动雾：与场景 fog 同步
        float fogFactor = smoothstep(uFogNear, uFogFar, dist);
        color = mix(color, uFogColor, fogFactor);

        gl_FragColor = vec4(color, 1.0);
      }
    `,
  })

  const floor = new THREE.Mesh(new THREE.PlaneGeometry(22, 15, 1, 1), groundMat)
  floor.rotation.x = -Math.PI / 2
  floor.position.y = 0.0
  floor.receiveShadow = false
  group.add(floor)

  // ---- 沙盘底板侧壁（实体厚度，边缘高光）----
  const slab = new THREE.Mesh(
    new THREE.BoxGeometry(22, 0.34, 15),
    pbr(0x123049, 'darkMetal')
  )
  slab.position.y = -0.2
  slab.castShadow = false
  slab.receiveShadow = true
  group.add(slab)

  // 底板外框：金属描边 + 内侧亮边，强化工作台台面轮廓
  const frameMat = pbr(0x2a5f82, 'metal')
  const edgeGlowMat = new THREE.MeshBasicMaterial({ color: 0x5ec8e8, transparent: true, opacity: 0.45 })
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
  const seamMat = new THREE.MeshBasicMaterial({ color: 0x4eb9dd, transparent: true, opacity: 0.5 })
  for (const x of [-4.2, 2.0]) {
    const seam = new THREE.Mesh(new THREE.PlaneGeometry(0.06, 15), seamMat)
    seam.rotation.x = -Math.PI / 2
    seam.position.set(x, 0.012, 0)
    group.add(seam)
  }

  // 区域落位引导圆点（工作台工位标记）
  const padMat = new THREE.MeshBasicMaterial({ color: 0x3aa0c0, transparent: true, opacity: 0.22 })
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
      floor.geometry.dispose()
      groundMat.dispose()
    },
  }
}
