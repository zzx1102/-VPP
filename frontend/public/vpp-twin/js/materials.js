// ============================================================
// 材质库：PBR 表面预设 + 摄影棚环境光（IBL）
// 所有设备共用同一张环境贴图，金属件才有干净的高光与反射。
// ============================================================
import * as THREE from 'three'

// 表面预设：用金属度/粗糙度/环境反射强度区分设备类型
export const SURFACE = {
  plastic:      { metalness: 0.05, roughness: 0.48, envMapIntensity: 1.0 },
  matte:        { metalness: 0.02, roughness: 0.78, envMapIntensity: 0.7 },
  paintedMetal: { metalness: 0.32, roughness: 0.34, envMapIntensity: 1.25 },
  metal:        { metalness: 0.95, roughness: 0.24, envMapIntensity: 1.5 },
  brushed:      { metalness: 0.88, roughness: 0.38, envMapIntensity: 1.35 },
  darkMetal:    { metalness: 0.78, roughness: 0.45, envMapIntensity: 1.1 },
  glass:        { metalness: 0.12, roughness: 0.07, envMapIntensity: 1.8 },
  rubber:       { metalness: 0.0,  roughness: 0.88, envMapIntensity: 0.45 },
  pcb:          { metalness: 0.22, roughness: 0.52, envMapIntensity: 0.9 },
  // 电池片原来 envMapIntensity 1.9 + metalness 0.62 + roughness 0.11，
  // 在这种摄影棚环境下等于一面镜子，深蓝电池片直接反射成一块白板，
  // 整块光伏板在画面里就是一团白色，看不出是光伏。压低反射后才见蓝。
  solarCell:    { metalness: 0.42, roughness: 0.2, envMapIntensity: 0.85 },
  gold:         { metalness: 1.0,  roughness: 0.2,  envMapIntensity: 1.7 },
  copper:       { metalness: 1.0,  roughness: 0.28, envMapIntensity: 1.5 },
  concrete:     { metalness: 0.04, roughness: 0.82, envMapIntensity: 0.55 },
  acrylic:      { metalness: 0.55, roughness: 0.16, envMapIntensity: 1.6 },
}

const materialCache = new Map()

// unique:true 时不共享材质，用于需要单独改 emissive 的自发光件
export function pbr(color, surface = 'plastic', opts = {}) {
  const { unique, ...rest } = opts
  const preset = SURFACE[surface] || SURFACE.plastic
  const key = `${color}|${surface}|${JSON.stringify(rest)}`
  if (!unique && materialCache.has(key)) return materialCache.get(key)
  const material = new THREE.MeshStandardMaterial({
    color,
    metalness: preset.metalness,
    roughness: preset.roughness,
    envMapIntensity: preset.envMapIntensity,
    ...rest
  })
  if (!unique) materialCache.set(key, material)
  return material
}

// 自发光件：灯带、指示灯、屏幕背光
export function glow(color, emissive, intensity = 1, opts = {}) {
  return new THREE.MeshStandardMaterial({
    color,
    emissive,
    emissiveIntensity: intensity,
    metalness: 0.0,
    roughness: 0.3,
    envMapIntensity: 0.9,
    ...opts
  })
}

// ---------- 边缘高光壳 ----------
// 沿轮廓渲染一圈加法混合的菲涅尔亮边，设备剪影立刻从背景里跳出来。
export function rimShell(geometry, color = 0x86dcff, power = 2.4, strength = 0.55, inflate = 1.035) {
  const material = new THREE.ShaderMaterial({
    uniforms: {
      uColor: { value: new THREE.Color(color) },
      uPower: { value: power },
      uStrength: { value: strength }
    },
    vertexShader: /* glsl */`
      varying vec3 vNormalV;
      varying vec3 vViewDirV;
      void main() {
        vNormalV = normalize(normalMatrix * normal);
        vec4 mvPosition = modelViewMatrix * vec4(position, 1.0);
        vViewDirV = normalize(-mvPosition.xyz);
        gl_Position = projectionMatrix * mvPosition;
      }
    `,
    fragmentShader: /* glsl */`
      uniform vec3 uColor;
      uniform float uPower;
      uniform float uStrength;
      varying vec3 vNormalV;
      varying vec3 vViewDirV;
      void main() {
        float facing = clamp(dot(normalize(vNormalV), normalize(vViewDirV)), 0.0, 1.0);
        float fresnel = pow(1.0 - facing, uPower);
        gl_FragColor = vec4(uColor * fresnel * uStrength, fresnel);
      }
    `,
    transparent: true,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
    side: THREE.BackSide
  })
  const m = new THREE.Mesh(geometry, material)
  m.scale.setScalar(inflate)
  m.renderOrder = 3
  m.userData.rimShell = true
  return m
}

// ---------- 接触阴影 / 光晕地贴 ----------
let radialTex = null
function radialTexture() {
  if (radialTex) return radialTex
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 256
  const ctx = canvas.getContext('2d')
  const gradient = ctx.createRadialGradient(128, 128, 8, 128, 128, 126)
  gradient.addColorStop(0, 'rgba(255,255,255,0.95)')
  gradient.addColorStop(0.45, 'rgba(255,255,255,0.42)')
  gradient.addColorStop(1, 'rgba(255,255,255,0)')
  ctx.fillStyle = gradient
  ctx.fillRect(0, 0, 256, 256)
  radialTex = new THREE.CanvasTexture(canvas)
  return radialTex
}

// 压在设备底部的暗影，补足平行光阴影缺失的近距接触感
export function contactShadow(radius = 1, opacity = 0.5, y = 0.014) {
  const m = new THREE.Mesh(
    new THREE.PlaneGeometry(radius * 2, radius * 2),
    new THREE.MeshBasicMaterial({
      map: radialTexture(),
      color: 0x000000,
      transparent: true,
      opacity,
      depthWrite: false
    })
  )
  m.rotation.x = -Math.PI / 2
  m.position.y = y
  m.renderOrder = 1
  return m
}

// 设备底座光晕，暗示设备把光洒在板上，兼作地面反射的近场替代
export function glowPad(radius = 1, color = 0x38bdf8, opacity = 0.32, y = 0.018) {
  const m = new THREE.Mesh(
    new THREE.PlaneGeometry(radius * 2, radius * 2),
    new THREE.MeshBasicMaterial({
      map: radialTexture(),
      color,
      transparent: true,
      opacity,
      blending: THREE.AdditiveBlending,
      depthWrite: false
    })
  )
  m.rotation.x = -Math.PI / 2
  m.position.y = y
  m.renderOrder = 2
  return m
}

// ============================================================
// 摄影棚环境：用几块发光面板搭出 HDR 环境，再烘成 PMREM
// 金属设备上的长条高光就来自这里的面光源形状。
// ============================================================
export function createStudioEnvironment(renderer) {
  const pmrem = new THREE.PMREMGenerator(renderer)
  const envScene = new THREE.Scene()
  const disposables = []

  const room = new THREE.Mesh(
    new THREE.BoxGeometry(24, 16, 24),
    new THREE.MeshBasicMaterial({ color: new THREE.Color(0x0a1826).multiplyScalar(0.4), side: THREE.BackSide })
  )
  envScene.add(room)
  disposables.push(room)

  const panel = (w, h, color, intensity, pos, lookAt) => {
    const material = new THREE.MeshBasicMaterial({
      color: new THREE.Color(color).multiplyScalar(intensity),
      side: THREE.DoubleSide
    })
    const p = new THREE.Mesh(new THREE.PlaneGeometry(w, h), material)
    p.position.set(pos[0], pos[1], pos[2])
    p.lookAt(new THREE.Vector3(lookAt[0], lookAt[1], lookAt[2]))
    envScene.add(p)
    disposables.push(p)
  }

  panel(14, 7, 0xfff2dd, 7.5, [4, 7.5, 6], [0, 0, 0])       // 主光：暖白大柔光箱
  panel(9, 9, 0x8fd8ff, 3.2, [-9, 3.5, 2], [0, 0, 0])        // 补光：冷蓝侧光
  panel(12, 5, 0x39f0d8, 2.1, [0, 2, -10], [0, 0, 0])         // 轮廓光：青绿背光
  panel(16, 16, 0x123048, 0.9, [0, -3.2, 0], [0, 6, 0])       // 地面反弹

  const target = pmrem.fromScene(envScene, 0.02)
  disposables.forEach(o => {
    o.geometry?.dispose()
    o.material?.dispose()
  })
  pmrem.dispose()
  return target.texture
}
