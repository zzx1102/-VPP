// ============================================================
// 背景：摄影棚弧形天幕（cyclorama）
//
// 原来是 scene.background = 单色 0x071b30，一块纯色铺满屏幕，
// 沙盘像被剪下来贴在蓝纸上，四周完全是"洞"，没有空间感。
// 这里换成一个包住整个场景的巨大球壳，做三段式竖向渐变：
//   天顶极暗 → 地平线略亮 → 地面以下归黑
// 再在沙盘正后方打一块柔光（power 衰减的球面光斑），
// 相当于摄影棚里放在背景板后面的那盏背景灯，把主体从背景里"推"出来。
// 最后叠一层 1/255 的抖动噪点，消掉大面积渐变必然出现的色带（banding）。
// ============================================================
import * as THREE from 'three'

export function createBackdrop() {
  const uniforms = {
    uTop: { value: new THREE.Color(0x00040a) },
    uMid: { value: new THREE.Color(0x061a29) },
    uBottom: { value: new THREE.Color(0x010306) },
    uGlowColor: { value: new THREE.Color(0x16506e) },
    // 光心压到接近地平线（y 只留 0.06）：放太高就变成"头顶一片雾"，
    // 沙盘反而被压平。这一盏是打在背景板后面的背景灯，只负责把主体推出来。
    uGlowDir: { value: new THREE.Vector3(0.05, 0.06, -1).normalize() },
    uGlowPower: { value: 9.0 },
    uGlowStrength: { value: 0.55 },
  }

  const material = new THREE.ShaderMaterial({
    uniforms,
    vertexShader: /* glsl */`
      varying vec3 vDir;
      void main() {
        // 球心在原点，顶点位置方向即视线方向
        vDir = position;
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }
    `,
    fragmentShader: /* glsl */`
      uniform vec3 uTop;
      uniform vec3 uMid;
      uniform vec3 uBottom;
      uniform vec3 uGlowColor;
      uniform vec3 uGlowDir;
      uniform float uGlowPower;
      uniform float uGlowStrength;
      varying vec3 vDir;

      float hash(vec2 p) {
        return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
      }

      void main() {
        vec3 d = normalize(vDir);
        float h = d.y;

        vec3 col = mix(uMid, uTop, smoothstep(0.02, 0.62, h));
        col = mix(uBottom, col, smoothstep(-0.5, 0.0, h));

        float g = pow(max(dot(d, uGlowDir), 0.0), uGlowPower);
        col += uGlowColor * g * uGlowStrength;

        // 抖动：不加的话这么大面积的暗部渐变一定有肉眼可见的色阶
        col += (hash(gl_FragCoord.xy) - 0.5) / 255.0;

        gl_FragColor = vec4(col, 1.0);
      }
    `,
    side: THREE.BackSide,
    depthWrite: false,
    fog: false,
  })

  const mesh = new THREE.Mesh(new THREE.SphereGeometry(150, 40, 28), material)
  mesh.name = 'backdrop'
  mesh.renderOrder = -1
  mesh.frustumCulled = false
  // 背景不参与射线拾取，避免点空处被当成击中物体
  mesh.raycast = () => {}

  // ---- 展台地面 ----
  // 只有天幕、没有地面时，沙盘是一块悬在虚空里的板；补一层往下延伸的地面，
  // 中心亮、边缘沉进背景色，立刻有"站在展台上"的空间关系。
  const floorMat = new THREE.ShaderMaterial({
    uniforms: {
      uCenter: { value: new THREE.Color(0x11303f) },
      uEdge: { value: new THREE.Color(0x01050a) },
      uPool: { value: new THREE.Color(0x1d5163) },
    },
    vertexShader: /* glsl */`
      varying vec3 vWorld;
      void main() {
        vec4 wp = modelMatrix * vec4(position, 1.0);
        vWorld = wp.xyz;
        gl_Position = projectionMatrix * viewMatrix * wp;
      }
    `,
    fragmentShader: /* glsl */`
      uniform vec3 uCenter;
      uniform vec3 uEdge;
      uniform vec3 uPool;
      varying vec3 vWorld;

      float hash(vec2 p) {
        return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
      }

      void main() {
        float r = length(vWorld.xz);
        vec3 col = mix(uCenter, uEdge, smoothstep(7.0, 62.0, r));

        // 展台灯池：沙盘正下方一片柔和的亮度，边缘完全淡出
        float pool = 1.0 - smoothstep(2.0, 24.0, length(vWorld.xz * vec2(0.82, 1.1)));
        col += uPool * pool * 0.9;

        col += (hash(gl_FragCoord.xy) - 0.5) / 255.0;
        gl_FragColor = vec4(col, 1.0);
      }
    `,
    depthWrite: true,
    fog: false,
  })
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(170, 170), floorMat)
  floor.rotation.x = -Math.PI / 2
  // 略低于沙盘底板底面（-0.37），留 2cm，保证是"沙盘压在展台上"而不是穿模
  floor.position.y = -0.39
  floor.name = 'studio-floor'
  floor.renderOrder = -1
  floor.frustumCulled = false
  floor.raycast = () => {}

  const group = new THREE.Group()
  group.name = 'backdrop'
  group.add(floor, mesh)

  return {
    mesh: group,
    dispose() {
      mesh.geometry.dispose()
      material.dispose()
      floor.geometry.dispose()
      floorMat.dispose()
    },
  }
}
