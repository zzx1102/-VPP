// ============================================================
// 连接线：工装线管风格
// 端口附近短直出线 → 抬升中段 → 对端接入；双层管体 + 端接头 + 流动光点。
// ============================================================
import * as THREE from 'three'

const TUBE_SEGMENTS = 72
const TUBE_RADIAL = 12

// 管体：外皮条纹 + 菲涅尔边缘 + 能量脉冲
function tubeMaterial(color, { striped = true } = {}) {
  return new THREE.ShaderMaterial({
    uniforms: {
      uTime: { value: 0 },
      uColor: { value: new THREE.Color(color) },
      uCore: { value: new THREE.Color(color).lerp(new THREE.Color(0xffffff), 0.5) },
      uActive: { value: 0 },
      uGrow: { value: 0 },
      uStripe: { value: striped ? 1 : 0 },
    },
    vertexShader: /* glsl */`
      uniform float uGrow;
      varying vec2 vUv;
      varying vec3 vNormalV;
      varying vec3 vViewDirV;
      void main() {
        vUv = uv;
        vec3 pos = position + normal * uGrow;
        vNormalV = normalize(normalMatrix * normal);
        vec4 mv = modelViewMatrix * vec4(pos, 1.0);
        vViewDirV = normalize(-mv.xyz);
        gl_Position = projectionMatrix * mv;
      }
    `,
    fragmentShader: /* glsl */`
      uniform float uTime;
      uniform vec3 uColor;
      uniform vec3 uCore;
      uniform float uActive;
      uniform float uStripe;
      varying vec2 vUv;
      varying vec3 vNormalV;
      varying vec3 vViewDirV;
      void main() {
        float facing = clamp(dot(normalize(vNormalV), normalize(vViewDirV)), 0.0, 1.0);
        float rim = pow(1.0 - facing, 1.65);
        vec3 sheath = mix(uColor * 0.55, uColor, 0.45 + facing * 0.35);

        // 沿管周向的浅色条纹，像护套线
        float band = smoothstep(0.35, 0.5, abs(fract(vUv.y * 4.0) - 0.5) * 2.0);
        sheath = mix(sheath, sheath * 1.25, band * 0.35 * uStripe);

        // 沿线能量纹理
        float pulse = sin(vUv.x * 28.0 - uTime * 4.2) * 0.5 + 0.5;
        vec3 color = mix(sheath, uCore, rim * 0.55);
        color += uCore * pulse * 0.28 * uActive;

        // 端头附近略亮，强调接头
        float tip = smoothstep(0.0, 0.08, vUv.x) * smoothstep(1.0, 0.92, vUv.x);
        color += uCore * (1.0 - tip) * 0.25;

        color *= 0.7 + uActive * 0.85;
        float alpha = 0.72 + uActive * 0.22 + rim * 0.12;
        gl_FragColor = vec4(color, alpha);
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: THREE.NormalBlending,
    side: THREE.DoubleSide,
  })
}

// 内芯发光管（电力线用）
function coreMaterial(color) {
  return new THREE.ShaderMaterial({
    uniforms: {
      uTime: { value: 0 },
      uColor: { value: new THREE.Color(color).lerp(new THREE.Color(0xffe08a), 0.35) },
      uActive: { value: 0 },
    },
    vertexShader: /* glsl */`
      varying float vAlong;
      void main() {
        vAlong = uv.x;
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }
    `,
    fragmentShader: /* glsl */`
      uniform float uTime;
      uniform vec3 uColor;
      uniform float uActive;
      varying float vAlong;
      void main() {
        float wave = sin(vAlong * 40.0 - uTime * 6.0) * 0.5 + 0.5;
        float a = (0.25 + uActive * 0.55) * (0.55 + wave * 0.45);
        gl_FragColor = vec4(uColor, a);
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
  })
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

function makeFitting(color, radius) {
  const group = new THREE.Group()
  const metal = new THREE.MeshStandardMaterial({
    color: 0x8a9aab,
    metalness: 0.85,
    roughness: 0.32,
  })
  // 圆柱默认沿 Y；alignFitting 会把 +Y 对齐到切线
  const sleeve = new THREE.Mesh(
    new THREE.CylinderGeometry(radius * 1.35, radius * 1.55, radius * 2.4, 10),
    new THREE.MeshStandardMaterial({
      color,
      metalness: 0.35,
      roughness: 0.4,
      emissive: new THREE.Color(color),
      emissiveIntensity: 0.25,
    })
  )
  group.add(sleeve)

  const collar = new THREE.Mesh(
    new THREE.TorusGeometry(radius * 1.5, radius * 0.38, 8, 16),
    metal
  )
  collar.rotation.x = Math.PI / 2
  collar.position.y = radius * 0.6
  group.add(collar)
  return group
}

function alignFitting(fitting, point, tangent) {
  fitting.position.copy(point)
  const dir = tangent.clone().normalize()
  if (dir.lengthSq() < 1e-8) return
  fitting.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir)
}

/**
 * 工装布线曲线：两端先水平短伸出，再抬升汇合，避免直线穿模与「气球线」感。
 */
export function makeCurve(start, end) {
  const a = start.clone()
  const b = end.clone()
  const delta = new THREE.Vector3().subVectors(b, a)
  const dist = Math.max(delta.length(), 0.01)
  const horiz = new THREE.Vector3(delta.x, 0, delta.z)
  if (horiz.lengthSq() < 1e-6) horiz.set(0.01, 0, 0)
  horiz.normalize()

  // 出线长度：近距短、远距略长，但封顶避免拱太大
  const stub = THREE.MathUtils.clamp(dist * 0.18, 0.22, 0.85)
  const lift = THREE.MathUtils.clamp(dist * 0.22 + 0.18, 0.32, 1.35)

  const aOut = a.clone().addScaledVector(horiz, stub)
  aOut.y = Math.max(a.y, aOut.y)
  const bOut = b.clone().addScaledVector(horiz, -stub)
  bOut.y = Math.max(b.y, bOut.y)

  const mid = aOut.clone().add(bOut).multiplyScalar(0.5)
  mid.y = Math.max(a.y, b.y) + lift
  // 轻微侧向偏移，交叉连线不叠在同一弧上
  const side = new THREE.Vector3(-horiz.z, 0, horiz.x)
  mid.addScaledVector(side, Math.sin(dist * 1.7) * Math.min(0.35, dist * 0.05))

  const c1 = aOut.clone()
  c1.y += lift * 0.55
  const c2 = bOut.clone()
  c2.y += lift * 0.55

  return new THREE.CatmullRomCurve3(
    [a, aOut, c1, mid, c2, bOut, b],
    false,
    'catmullrom',
    0.35
  )
}

export function createConnectionVisual(curve, { color = 0xdc2626, flow = true, baseRadius = 0.05 } = {}) {
  const group = new THREE.Group()
  const disposables = []

  const sheathMat = tubeMaterial(color, { striped: flow })
  const sheathGeo = new THREE.TubeGeometry(curve, TUBE_SEGMENTS, baseRadius, TUBE_RADIAL, false)
  const sheath = new THREE.Mesh(sheathGeo, sheathMat)
  sheath.renderOrder = 4
  group.add(sheath)
  disposables.push(sheathGeo, sheathMat)

  let core = null
  let coreMat = null
  if (flow) {
    coreMat = coreMaterial(color)
    const coreGeo = new THREE.TubeGeometry(curve, TUBE_SEGMENTS, baseRadius * 0.38, 8, false)
    core = new THREE.Mesh(coreGeo, coreMat)
    core.renderOrder = 5
    group.add(core)
    disposables.push(coreGeo, coreMat)
  }

  // 两端金属接头套环
  const startFit = makeFitting(color, baseRadius)
  const endFit = makeFitting(color, baseRadius)
  group.add(startFit, endFit)
  alignFitting(startFit, curve.getPoint(0), curve.getTangent(0))
  alignFitting(endFit, curve.getPoint(1), curve.getTangent(1).negate())

  const dots = []
  if (flow) {
    const dotColor = new THREE.Color(color).lerp(new THREE.Color(0xffe08a), 0.55)
    for (let i = 0; i < 5; i++) {
      const sprite = flowDot(dotColor)
      group.add(sprite)
      dots.push({ sprite, t: i / 5, speed: 0.26 + Math.random() * 0.14 })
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
      sheathMat.uniforms.uGrow.value = baseRadius * active * 0.55
      if (coreMat) coreMat.uniforms.uActive.value = active
      dots.forEach(d => {
        d.sprite.visible = active > 0.02
        d.sprite.scale.setScalar(0.16 + active * 0.14)
      })
    },
    update(dt, active) {
      sheathMat.uniforms.uTime.value += dt
      if (coreMat) coreMat.uniforms.uTime.value += dt
      if (active > 0.02) {
        for (const d of dots) {
          d.t = (d.t + dt * d.speed * (0.55 + active)) % 1
          d.sprite.position.copy(curve.getPointAt(d.t))
        }
      }
    },
    dispose() {
      disposables.forEach(d => d.dispose?.())
      startFit.traverse(o => {
        o.geometry?.dispose()
        o.material?.dispose()
      })
      endFit.traverse(o => {
        o.geometry?.dispose()
        o.material?.dispose()
      })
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
