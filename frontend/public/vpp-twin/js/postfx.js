// ============================================================
// 后期处理：Bloom（亮度提取 + 分离高斯） + ACES 色调映射 + 暗角
// three 主包不含 EffectComposer/UnrealBloomPass，这里手写最小链路，
// 依赖更少，参数完全可控。
// ============================================================
import * as THREE from 'three'

const QUAD_VERT = /* glsl */`
  varying vec2 vUv;
  void main() {
    vUv = uv;
    gl_Position = vec4(position.xy, 0.0, 1.0);
  }
`

// 亮度提取：暗部不参与辉光，只让高光和自发光件溢出
const BRIGHT_FRAG = /* glsl */`
  uniform sampler2D tDiffuse;
  uniform float uThreshold;
  uniform float uSoftKnee;
  varying vec2 vUv;
  void main() {
    vec3 c = texture2D(tDiffuse, vUv).rgb;
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float knee = uThreshold * uSoftKnee + 1e-5;
    float soft = clamp(lum - uThreshold + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee);
    float contribution = max(soft, lum - uThreshold) / max(lum, 1e-5);
    gl_FragColor = vec4(c * contribution, 1.0);
  }
`

// 可分离高斯模糊，9 抽样，偏移量随半径与纹素尺寸对齐
const BLUR_FRAG = /* glsl */`
  uniform sampler2D tDiffuse;
  uniform vec2 uDirection;
  varying vec2 vUv;
  void main() {
    vec2 texel = uDirection;
    vec3 sum = texture2D(tDiffuse, vUv).rgb * 0.227027;
    sum += texture2D(tDiffuse, vUv + texel * 1.3846).rgb * 0.316216;
    sum += texture2D(tDiffuse, vUv - texel * 1.3846).rgb * 0.316216;
    sum += texture2D(tDiffuse, vUv + texel * 3.2308).rgb * 0.070270;
    sum += texture2D(tDiffuse, vUv - texel * 3.2308).rgb * 0.070270;
    gl_FragColor = vec4(sum, 1.0);
  }
`

// 合成：Bloom 叠加 + ACES 近似色调映射 + 轻微暗角 + 饱和度提升
const COMPOSITE_FRAG = /* glsl */`
  uniform sampler2D tDiffuse;
  uniform sampler2D tBloom;
  uniform float uBloomStrength;
  uniform float uExposure;
  uniform float uVignette;
  uniform float uSaturation;
  uniform vec3 uTint;
  varying vec2 vUv;

  vec3 acesToneMapping(vec3 x) {
    const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
  }

  // 合成用的是 RawShaderMaterial，three 不会自动注入色彩空间转换，手动做一次线性 -> sRGB
  vec3 linearToSRGB(vec3 c) {
    return mix(pow(c, vec3(0.41666)) * 1.055 - 0.055, c * 12.92, step(c, vec3(0.0031308)));
  }

  void main() {
    vec3 base = texture2D(tDiffuse, vUv).rgb;
    vec3 bloom = texture2D(tBloom, vUv).rgb;
    vec3 color = base + bloom * uBloomStrength;

    color *= uExposure;
    color = acesToneMapping(color);

    // 暗角：把注意力压向沙盘中心
    vec2 centered = vUv - 0.5;
    float vig = 1.0 - dot(centered, centered) * uVignette;
    color *= clamp(vig, 0.0, 1.0);

    // 饱和度与冷调：数字孪生的“科技蓝”味道
    float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(vec3(lum), color, uSaturation);
    color *= uTint;

    gl_FragColor = vec4(linearToSRGB(color), 1.0);
  }
`

export function createPostFX(renderer, scene, camera) {
  const quad = new THREE.BufferGeometry()
  quad.setAttribute('position', new THREE.BufferAttribute(new Float32Array([-1, -1, 0, 3, -1, 0, -1, 3, 0]), 3))
  quad.setAttribute('uv', new THREE.BufferAttribute(new Float32Array([0, 0, 2, 0, 0, 2]), 2))

  const quadScene = new THREE.Scene()
  const quadCamera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1)
  const quadMesh = new THREE.Mesh(quad, null)
  quadMesh.frustumCulled = false
  quadScene.add(quadMesh)

  const targetOpts = { type: THREE.HalfFloatType, samples: 4 }
  let sceneTarget = new THREE.WebGLRenderTarget(1, 1, targetOpts)
  let brightTarget = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType })
  let blurTarget = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType })

  const brightMat = new THREE.RawShaderMaterial({
    uniforms: { tDiffuse: { value: null }, uThreshold: { value: 0.62 }, uSoftKnee: { value: 0.6 } },
    vertexShader: `precision highp float; attribute vec3 position; attribute vec2 uv; varying vec2 vUv;
      void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }`,
    fragmentShader: `precision highp float; ${BRIGHT_FRAG}`,
    depthTest: false, depthWrite: false,
  })
  const blurMat = new THREE.RawShaderMaterial({
    uniforms: { tDiffuse: { value: null }, uDirection: { value: new THREE.Vector2() } },
    vertexShader: `precision highp float; attribute vec3 position; attribute vec2 uv; varying vec2 vUv;
      void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }`,
    fragmentShader: `precision highp float; ${BLUR_FRAG}`,
    depthTest: false, depthWrite: false,
  })
  const compositeMat = new THREE.RawShaderMaterial({
    uniforms: {
      tDiffuse: { value: null },
      tBloom: { value: null },
      uBloomStrength: { value: 0.62 },
      uExposure: { value: 1.05 },
      uVignette: { value: 0.62 },
      uSaturation: { value: 1.12 },
      uTint: { value: new THREE.Color(0.98, 1.0, 1.06) },
    },
    vertexShader: `precision highp float; attribute vec3 position; attribute vec2 uv; varying vec2 vUv;
      void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }`,
    fragmentShader: `precision highp float; ${COMPOSITE_FRAG}`,
    depthTest: false, depthWrite: false,
  })

  function setSize(w, h, pixelRatio) {
    const width = Math.max(1, Math.floor(w * pixelRatio))
    const height = Math.max(1, Math.floor(h * pixelRatio))
    sceneTarget.setSize(width, height)
    const bw = Math.max(1, Math.floor(width / 2))
    const bh = Math.max(1, Math.floor(height / 2))
    brightTarget.setSize(bw, bh)
    blurTarget.setSize(bw, bh)
  }

  function blit(material, target) {
    quadMesh.material = material
    renderer.setRenderTarget(target)
    renderer.render(quadScene, quadCamera)
  }

  return {
    setSize,
    render() {
      // 1) 场景 -> HDR 目标（线性空间，不做色调映射）
      renderer.setRenderTarget(sceneTarget)
      renderer.clear()
      renderer.render(scene, camera)

      // 2) 亮度提取到半分辨率
      brightMat.uniforms.tDiffuse.value = sceneTarget.texture
      blit(brightMat, brightTarget)

      // 3) 两次分离式模糊：水平 + 垂直，形成柔和辉光
      const texel = new THREE.Vector2(1 / brightTarget.width, 1 / brightTarget.height)
      blurMat.uniforms.tDiffuse.value = brightTarget.texture
      blurMat.uniforms.uDirection.value.set(texel.x * 1.4, 0)
      blit(blurMat, blurTarget)

      blurMat.uniforms.tDiffuse.value = blurTarget.texture
      blurMat.uniforms.uDirection.value.set(0, texel.y * 1.4)
      blit(blurMat, brightTarget)

      // 4) 合成 + 色调映射 -> 屏幕
      compositeMat.uniforms.tDiffuse.value = sceneTarget.texture
      compositeMat.uniforms.tBloom.value = brightTarget.texture
      quadMesh.material = compositeMat
      renderer.setRenderTarget(null)
      renderer.render(quadScene, quadCamera)
    },
    dispose() {
      sceneTarget.dispose()
      brightTarget.dispose()
      blurTarget.dispose()
      quad.dispose()
      brightMat.dispose()
      blurMat.dispose()
      compositeMat.dispose()
    },
  }
}
