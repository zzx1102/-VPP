// ============================================================
// 虚拟电厂硬件数字孪生 Demo · 主逻辑
// 场景 / 拖拽摆放 / 接口吸附连接 / 能量流动画 / 功率平衡模拟 / 面板联动
// ============================================================
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { COMPONENT_DEFS, CATEGORIES, CAT_ICONS, createComponentModel, makeLabel, PORT_COLORS } from './components.js';
import { createStudioEnvironment } from './materials.js';
import { createGround } from './ground.js';
import { createWorkbench } from './workbench.js';
import { createConnectionVisual, makeCurve as buildConnectionCurve, createPreviewLine } from './connections.js';
import { createPostFX } from './postfx.js';
import {
  dispatchFanLive,
  dispatchRelayLive,
  dispatchRgbLive,
  fetchDeviceStatus,
  formatOledMirror,
  RGB_LABELS,
} from './live-dispatch.js';
import { createBackdrop } from './backdrop.js';

let oledPollTimer = null;

// 嵌在沙盘外壳里时，顶栏右上角要留出外层「户号切换」的位置；
// 独立打开（直接开 hardware.html）不该白留 310px
if (window.parent && window.parent !== window) document.body.classList.add('is-embedded');

// ---------------- 基础场景 ----------------
const viewport = document.getElementById('viewport');
const scene = new THREE.Scene();
// 纯色背景只作为兜底（天幕球壳万一没加载出来不至于白屏）
scene.background = new THREE.Color(0x071b30);
scene.fog = new THREE.Fog(0x071b30, 34, 86);

const camera = new THREE.PerspectiveCamera(46, viewport.clientWidth / viewport.clientHeight, 0.1, 200);
camera.position.set(3.4, 13.2, 17.4);

const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setSize(viewport.clientWidth, viewport.clientHeight);
renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
// 场景渲染进 HDR 目标，色调映射交给后期链，避免二次映射
renderer.toneMapping = THREE.NoToneMapping;
renderer.outputColorSpace = THREE.SRGBColorSpace;
viewport.appendChild(renderer.domElement);

// 摄影棚环境贴图：金属件的高光与反射全部来自它
const envTexture = createStudioEnvironment(renderer);
scene.environment = envTexture;
scene.environmentIntensity = 0.85;

// 背景天幕：竖向渐变 + 背后柔光，取代原来那块纯色
scene.add(createBackdrop().mesh);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.dampingFactor = 0.08;
controls.rotateSpeed = 0.65;
controls.zoomSpeed = 0.5;
controls.minPolarAngle = 0.02;
controls.maxPolarAngle = 1.35;
controls.minDistance = 3.5;
controls.maxDistance = 80;
controls.enablePan = false;
controls.target.set(0, 0.35, 0);
controls.update();
controls.saveState();
// 鼠标每格固定小步缩放，触控板按较小增量连续缩放，避免一次跳到边界。
renderer.domElement.addEventListener('wheel', event => {
  event.preventDefault();
  event.stopImmediatePropagation();
  if (!event.deltaY || !controls.enabled) return;
  const distance = camera.position.distanceTo(controls.target);
  const amount = event.deltaMode === 0
    ? THREE.MathUtils.clamp(Math.abs(event.deltaY) / 100, 0.15, 1)
    : 1;
  const factor = Math.exp(Math.sign(event.deltaY) * 0.035 * amount);
  const next = THREE.MathUtils.clamp(
    distance * factor, controls.minDistance, controls.maxDistance
  );
  camera.position.sub(controls.target).setLength(next).add(controls.target);
  controls.update();
}, { capture: true, passive: false });

// ---------------- 调试：定点看组件 ----------------
// ?_at=x,y,z&_to=x,y,z 直接把相机摆到指定位置，?_bare=1 收起所有面板。
// 只用来逐个检查建模细节，正常访问不带参数就完全无影响。
const dbg = new URLSearchParams(location.search);
if (dbg.has('_at')) {
  const at = dbg.get('_at').split(',').map(Number);
  const to = (dbg.get('_to') || '0,0.35,0').split(',').map(Number);
  camera.position.set(at[0], at[1], at[2]);
  controls.target.set(to[0], to[1], to[2]);
  controls.minDistance = 0.4;
  controls.maxDistance = 200;
  controls.maxPolarAngle = Math.PI * 0.54;
  controls.update();
}
if (dbg.get('_bare') === '1') {
  // 只留三维画面：顶栏 / 左侧组件库 / 右侧详情 / 底部图例与提示
  for (const sel of ['#topbar', '#library', '#detail', '.stage-controls', '.stage-legend', '#connection-hint', '#toast']) {
    const el = document.querySelector(sel);
    if (el) el.style.display = 'none';
  }
}

function resetView() {  flyTo(new THREE.Vector3(3.4, 13.2, 17.4), new THREE.Vector3(0, 0.55, 0));
}
function topView() {
  flyTo(new THREE.Vector3(0, 24, 0.1), new THREE.Vector3(0, 0, 0));
}

// ---------------- 相机缓动 ----------------
// 视角切换不再是瞬移，而是 easeInOutCubic 插值到位，长距离飞过去也不晕。
const cameraFlight = { active: false, t: 0, duration: 1.05, fromPos: new THREE.Vector3(), toPos: new THREE.Vector3(), fromTarget: new THREE.Vector3(), toTarget: new THREE.Vector3() };
function flyTo(position, target, duration = 1.05) {
  cameraFlight.fromPos.copy(camera.position);
  cameraFlight.toPos.copy(position);
  cameraFlight.fromTarget.copy(controls.target);
  cameraFlight.toTarget.copy(target);
  cameraFlight.t = 0;
  cameraFlight.duration = duration;
  cameraFlight.active = true;
}
const easeInOutCubic = x => x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
function updateCameraFlight(dt) {
  if (!cameraFlight.active) return;
  cameraFlight.t += dt / cameraFlight.duration;
  const k = easeInOutCubic(Math.min(cameraFlight.t, 1));
  camera.position.lerpVectors(cameraFlight.fromPos, cameraFlight.toPos, k);
  controls.target.lerpVectors(cameraFlight.fromTarget, cameraFlight.toTarget, k);
  if (cameraFlight.t >= 1) {
    cameraFlight.active = false;
    controls.update();
    controls.saveState();
  }
}

// 灯光
scene.add(new THREE.AmbientLight(0xdcefff, 0.42));
const sun = new THREE.DirectionalLight(0xfff4e2, 2.1);
sun.position.set(8, 14, 6);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.bias = -0.0006;
sun.shadow.normalBias = 0.02;
sun.shadow.radius = 2.4;
sun.shadow.camera.left = -15; sun.shadow.camera.right = 15;
sun.shadow.camera.top = 15; sun.shadow.camera.bottom = -15;
scene.add(sun);

// 冷色补光 + 青色轮廓光，模拟摄影棚的两侧布光
const fill = new THREE.DirectionalLight(0x8fd8ff, 0.75);
fill.position.set(-11, 8, 5);
scene.add(fill);
const rimLight = new THREE.DirectionalLight(0x39f0d8, 0.5);
rimLight.position.set(-3, 6, -13);
scene.add(rimLight);

// 地面：网格渐隐 + 区域色带 + 菲涅尔反射，全部在一张着色器里绘制
const ground = createGround(renderer);
scene.add(ground.group);

// 工作台环境：桌裙立柱、背板线槽、侧柜与台面仪器，衬托设备沙盘
const workbench = createWorkbench();
scene.add(workbench.group);

// 大棚沙盘：每个种植分区里的设备，以及它相对分区中心的落位 [defId, dx, z]。
// 这是唯一的一份点位表 —— 建模（苗床上的苗）和摆设备都用它，
// 否则苗会长在设备脚下，直接从机身里穿出来。
const GH_ZONE_DEVICES = [
  ['ghTemp', -1.9, -4.0], ['ghLight', 0, -4.0], ['ghSoil', 1.9, -4.0],
  ['ghCo2', -1.9, -1.4], ['ghFan', 0, 2.2], ['ghValve', 1.9, 2.2],
  ['ghLightBar', -1.9, 4.4], ['ghHeater', 0, 4.4], ['ghShade', 1.9, 4.4],
  ['ghMist', 0, 5.75], ['ghCamera', -2.3, 0.8],
]

function createGreenhouseEnvironment() {
  const group = new THREE.Group();
  group.name = 'greenhouse-environment';
  const frameMaterial = new THREE.MeshStandardMaterial({ color: 0xc4d5d1, metalness: 0.56, roughness: 0.3 });
  const roofMaterial = new THREE.MeshPhysicalMaterial({
    color: 0xa5e7dc, roughness: 0.16, metalness: 0.05, transparent: true,
    opacity: 0.18, side: THREE.DoubleSide, depthWrite: false, transmission: 0.24,
  });
  const soilMaterial = new THREE.MeshStandardMaterial({ color: 0x493e2d, roughness: 0.92 });
  const bedMaterial = new THREE.MeshStandardMaterial({ color: 0x8a6b3b, roughness: 0.8 });
  const leafMaterial = new THREE.MeshStandardMaterial({ color: 0x43a66b, roughness: 0.75 });
  const zoneCenters = [-7.2, 0, 7.2];
  const zoneNames = ['育苗区', '叶菜区', '果蔬区'];
  zoneCenters.forEach((centerX, zoneIndex) => {
    const halfWidth = 3.2;
    const length = 12.6;
    const halfLength = length / 2;
    const roofPositions = [];
    const roofIndices = [];
    const nx = 20, nz = 12;
    for (let ix = 0; ix <= nx; ix++) {
      const x = -halfWidth + (2 * halfWidth * ix) / nx;
      for (let iz = 0; iz <= nz; iz++) {
        const z = -halfLength + (length * iz) / nz;
        const curve = Math.sqrt(Math.max(0, 1 - (x / halfWidth) ** 2));
        roofPositions.push(centerX + x, 0.32 + 3.05 * curve, z);
        if (ix < nx && iz < nz) {
          const a = ix * (nz + 1) + iz;
          const b = a + nz + 1;
          roofIndices.push(a, b, a + 1, b, b + 1, a + 1);
        }
      }
    }
    const roofGeometry = new THREE.BufferGeometry();
    roofGeometry.setAttribute('position', new THREE.Float32BufferAttribute(roofPositions, 3));
    roofGeometry.setIndex(roofIndices);
    roofGeometry.computeVertexNormals();
    group.add(new THREE.Mesh(roofGeometry, roofMaterial));
    for (const z of [-halfLength, -halfLength / 3, halfLength / 3, halfLength]) {
      const points = [];
      for (let i = 0; i <= 32; i++) {
        const x = -halfWidth + (2 * halfWidth * i) / 32;
        points.push(new THREE.Vector3(centerX + x, 0.32 + 3.05 * Math.sqrt(Math.max(0, 1 - (x / halfWidth) ** 2)), z));
      }
      group.add(new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(points), 48, 0.045, 6, false), frameMaterial));
    }
    for (const x of [-halfWidth, halfWidth]) {
      const rail = new THREE.Mesh(new THREE.CylinderGeometry(0.045, 0.045, 2.8, 10), frameMaterial);
      rail.position.set(centerX + x, 1.68, 0);
      group.add(rail);
    }
    for (const z of [-halfLength, halfLength]) {
      const endFrame = new THREE.Mesh(new THREE.TorusGeometry(halfWidth, 0.045, 8, 32, Math.PI), frameMaterial);
      endFrame.position.set(centerX, 0.34, z);
      endFrame.rotation.z = Math.PI;
      group.add(endFrame);
    }

    for (const bedX of [-1.55, 0, 1.55]) {
      const bed = new THREE.Mesh(new THREE.BoxGeometry(0.92, 0.16, 10.4), bedMaterial);
      bed.position.set(centerX + bedX, 0.16, 0);
      group.add(bed);
      const soil = new THREE.Mesh(new THREE.BoxGeometry(0.82, 0.08, 10.15), soilMaterial);
      soil.position.set(centerX + bedX, 0.27, 0);
      group.add(soil);
      // 苗要避开设备：设备机身是实心的，苗长在它脚下就会从机身侧面穿出来。
      // 判断用"同一列 + z 相距 0.55 以内"，正好卡住设备的真实占地。
      const blocked = (z) => GH_ZONE_DEVICES.some(([, dx, dz]) => Math.abs(bedX - dx) < 0.62 && Math.abs(z - dz) < 0.55);
      for (let z = -4.5; z <= 4.5; z += 0.9) {
        if (blocked(z)) continue;
        const stem = new THREE.Mesh(new THREE.CylinderGeometry(0.028, 0.035, 0.24, 7), leafMaterial);
        stem.position.set(centerX + bedX, 0.44, z);
        group.add(stem);
        const leaf = new THREE.Mesh(new THREE.SphereGeometry(0.16, 8, 6), leafMaterial);
        leaf.scale.set(1.1, 0.55, 0.8);
        leaf.position.set(centerX + bedX, 0.55, z);
        group.add(leaf);
      }
    }
    const label = makeLabel(zoneNames[zoneIndex]);
    label.position.set(centerX, 3.58, -5.5);
    label.scale.set(2.3, 0.58, 1);
    group.add(label);
  });
  return group;
}

const greenhouseEnvironment = createGreenhouseEnvironment();
greenhouseEnvironment.visible = false;
scene.add(greenhouseEnvironment);

// ---------------- 状态 ----------------
let components = [];   // { id, defId, def, group, ports, anim, state:{on,level}, power }
let connections = [];  // { a:{comp,port}, b:{comp,port}, line, dots:[], active }
let selected = null;
let nextId = 1;

const raycaster = new THREE.Raycaster();
const pointer = new THREE.Vector2();
const groundPlane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0);
const SNAP_DIST = 1.3;

// 手动连线状态：从一个接口拖到另一个兼容接口后松开即可创建连接。
let connecting = null; // { comp, port, previewLine, hoverPort }

const connectionHint = document.getElementById('connection-hint');
const connectionHintText = document.getElementById('connection-hint-text');
const accountSelect = document.getElementById('btn-account');
const ACCOUNTS = [
  { id: 'esp32', label: '户号 01 · ESP 单片机沙盘', title: 'ESP 单片机沙盘' },
  { id: 'greenhouse', label: '户号 02 · 大棚沙盘', title: '大棚沙盘' },
];
let activeAccountId = localStorage.getItem('vpp-twin-account') || 'esp32';
if (!ACCOUNTS.some(item => item.id === activeAccountId)) activeAccountId = 'esp32';

function isGreenhouseDef(defId) {
  return String(defId || '').startsWith('gh');
}

function activeAccount() {
  return ACCOUNTS.find(item => item.id === activeAccountId) || ACCOUNTS[0];
}

function sceneStorageKey(accountId = activeAccountId) {
  return `vpp-twin-scene:${accountId}`;
}

function setupAccountSelect() {
  if (!accountSelect) return;
  accountSelect.innerHTML = ACCOUNTS.map(item =>
    `<option value="${item.id}">${item.label}</option>`
  ).join('');
  accountSelect.value = activeAccountId;
  accountSelect.onchange = event => switchAccount(event.target.value);
}

function setConnectionHint(message, visible = true) {
  if (!connectionHint) return;
  connectionHint.classList.toggle('visible', visible);
  if (connectionHintText && message) connectionHintText.textContent = message;
}

function setPortEmphasis(port, active) {
  if (!port) return;
  const baseScale = port.userData.baseScale || 1;
  port.scale.setScalar(active ? baseScale * 1.55 : baseScale);
  const material = port.material;
  if (material && material.color) {
    if (!port.userData.baseColor) port.userData.baseColor = material.color.clone();
    material.color.copy(active ? new THREE.Color(0xfbbf24) : port.userData.baseColor);
  }
}

// ---------------- 组件库 UI ----------------
const libList = document.getElementById('lib-list');
// 户号 01 只放现场能接到 ESP32 上的器件。大棚器件仍走 gh 前缀。
const HARDWARE_IDS = new Set(['gateway', 'oled', 'pwm', 'mos', 'rgb', 'fan', 'buzzer']);
const HARDWARE_LAYOUT = 3;

function renderLibrary() {
  if (!libList) return;
  libList.innerHTML = '';
  const greenhouse = activeAccountId === 'greenhouse';
  for (const cat of CATEGORIES) {
    const entries = Object.entries(COMPONENT_DEFS).filter(([id, def]) => {
      if (def.cat !== cat) return false;
      if (greenhouse) return isGreenhouseDef(id);
      return HARDWARE_IDS.has(id);
    });
    if (!entries.length) continue;
    const catEl = document.createElement('div');
    catEl.className = 'lib-cat';
    catEl.textContent = `${CAT_ICONS[cat]} ${cat}`;
    libList.appendChild(catEl);
    for (const [id, def] of entries) {
      const item = document.createElement('div');
      item.className = 'lib-item';
      item.innerHTML = `<span class="icon">${def.icon}</span><span class="name">${def.name}</span>`;
      item.title = def.desc;
      item.onclick = () => addComponent(id);
      libList.appendChild(item);
    }
  }
}

// ---------------- 组件增删 ----------------
function addComponent(defId, pos, state, customName, silent, zone) {
  const { group, def, ports, anim, label } = createComponentModel(defId, customName);
  group.scale.setScalar(1.45);
  const defaultOn = def.electric.kind === 'source' || def.electric.kind === 'sensor' || def.electric.kind === 'ctrl';
  const comp = {
    id: nextId++,
    defId, def, group, ports, anim, label,
    zone,
    state: state || {
      on: defaultOn,
      level: 0.8,
      mode: def.electric.modes ? 'auto' : undefined,
      soc: def.electric.kind === 'storage' ? 50 : undefined,
    },
    power: 0
  };
  group.position.copy(pos || new THREE.Vector3((Math.random() - 0.5) * 6, 0, (Math.random() - 0.5) * 4));
  group.userData.comp = comp;
  group.traverse(o => { o.userData.comp = comp; });
  // 端口略微放大，方便在 3D 视口中精准拖拽；高亮时会再次放大。
  ports.forEach(port => { port.userData.baseScale = 1.35; port.scale.setScalar(1.35); });
  scene.add(group);
  components.push(comp);
  if (!silent) toast(`${def.icon} ${def.name} 已加入沙盘`);
  selectComponent(comp);
  return comp;
}

function removeComponent(comp) {
  connections.filter(c => c.a.comp === comp || c.b.comp === comp).forEach(removeConnection);
  scene.remove(comp.group);
  components = components.filter(c => c !== comp);
  if (selected === comp) selectComponent(null);
  toast(`🗑 已删除 ${comp.def.name}`);
}

// ---------------- 连接（接口吸附） ----------------
function portWorldPos(comp, portMesh) {
  return portMesh.getWorldPosition(new THREE.Vector3());
}
function pickPort(e) {
  setPointer(e);
  raycaster.setFromCamera(pointer, camera);
  const portMeshes = components.flatMap(c => c.ports);
  const hits = raycaster.intersectObjects(portMeshes, false);
  return hits.length ? hits[0].object : null;
}
function portsCompatible(t1, t2) {
  if (t1 === 'data' || t2 === 'data') return t1 === 'data' && t2 === 'data';
  return t1 !== t2; // power-out ↔ power-in
}
function findConnection(compA, portA, compB, portB) {
  return connections.find(c =>
    (c.a.comp === compA && c.a.port === portA && c.b.comp === compB && c.b.port === portB) ||
    (c.b.comp === compA && c.b.port === portA && c.a.comp === compB && c.a.port === portB));
}
function addConnection(compA, portA, compB, portB) {
  if (!portA || !portB || compA === compB) return null;
  if (!portsCompatible(portA.userData.portType, portB.userData.portType)) return null;
  if (findConnection(compA, portA, compB, portB)) return null;
  // 一个电力输入接口只允许接一条线
  const used = (comp, port) => connections.some(c =>
    (c.a.comp === comp && c.a.port === port) || (c.b.comp === comp && c.b.port === port));
  if (portA.userData.portType === 'power-in' && used(compA, portA)) return null;
  if (portB.userData.portType === 'power-in' && used(compB, portB)) return null;
  // 电力线统一从输出端指向输入端，确保反向拖拽时能量流方向也正确。
  if (portA.userData.portType === 'power-in') {
    [compA, compB] = [compB, compA];
    [portA, portB] = [portB, portA];
  }
  const isData = portA.userData.portType === 'data' || portB.userData.portType === 'data';
  // 数据线细而偏蓝，电力线粗而带暖色光点，视觉上一眼能分开
  const conn = {
    a: { comp: compA, port: portA },
    b: { comp: compB, port: portB },
    visual: null,
    isData
  };
  updateConnectionGeometry(conn);
  connections.push(conn);
  if (selected === compA || selected === compB) renderDetail();
  toast(`🔗 ${compA.def.name} ↔ ${compB.def.name} 已连接`);
  return conn;
}
function removeConnection(conn) {
  if (conn.visual) {
    scene.remove(conn.visual.group);
    conn.visual.dispose();
  }
  connections = connections.filter(c => c !== conn);
  if (selected) renderDetail();
}
function updateConnectionGeometry(conn) {
  const pa = portWorldPos(conn.a.comp, conn.a.port);
  const pb = portWorldPos(conn.b.comp, conn.b.port);
  // 端点没动就跳过，避免拖拽时每帧重建管体几何
  if (conn.lastA && conn.lastA.distanceTo(pa) < 0.004 && conn.lastB.distanceTo(pb) < 0.004) return;
  conn.lastA = pa.clone();
  conn.lastB = pb.clone();
  const curve = makeConnectionCurve(pa, pb);
  conn.curve = curve;
  const wasActive = conn.activeValue || 0;
  // 端点移动后重建管体（曲线变了，几何必须跟着变），保留当前激活度
  if (conn.visual) {
    scene.remove(conn.visual.group);
    conn.visual.dispose();
  }
  conn.visual = createConnectionVisual(curve, {
    color: conn.isData ? 0x2f7fe0 : 0xe0483a,
    flow: !conn.isData,
    // 线径：从 0.05 收细过一轮，但线现在贴着台面走，太细就只剩一条彩线、
    // 看不出是圆柱了，停在 0.04 / 0.026。
    baseRadius: conn.isData ? 0.026 : 0.04
  });
  scene.add(conn.visual.group);
  conn.activeValue = wasActive;
  conn.visual.setActive(wasActive);
}

function makeConnectionCurve(start, end) {
  return buildConnectionCurve(start, end);
}

function updatePreviewConnection(endPoint) {
  if (!connecting) return;
  const start = portWorldPos(connecting.comp, connecting.port);
  const end = endPoint.clone();
  // 将预览线抬到接口高度，避免落入底板网格中。
  end.y = Math.max(end.y, start.y);
  if (connecting.previewLine) {
    scene.remove(connecting.previewLine);
    connecting.previewLine.geometry.dispose();
    connecting.previewLine.material.dispose();
  }
  const preview = createPreviewLine(start, end);
  preview.line.material.color.setHex(PORT_COLORS[connecting.port.userData.portType] || 0x64748b);
  scene.add(preview.line);
  connecting.previewLine = preview.line;
}

function beginPortConnection(comp, port) {
  if (connecting) cancelPortConnection();
  connecting = { comp, port, previewLine: null, hoverPort: null };
  setPortEmphasis(port, true);
  viewport.classList.add('is-connecting');
  setConnectionHint('拖到兼容接口后松开 · Esc 取消', true);
  toast(`🔗 ${comp.def.name} 的${port.userData.portType === 'data' ? '数据' : '电力'}接口：请选择目标接口`);
}

function cancelPortConnection(message) {
  if (!connecting) return;
  setPortEmphasis(connecting.port, false);
  setPortEmphasis(connecting.hoverPort, false);
  if (connecting.previewLine) {
    scene.remove(connecting.previewLine);
    connecting.previewLine.geometry.dispose();
    connecting.previewLine.material.dispose();
  }
  connecting = null;
  viewport.classList.remove('is-connecting');
  setConnectionHint('', false);
  if (message) toast(message);
}

function finishPortConnection(targetPort) {
  if (!connecting) return;
  const source = connecting;
  const targetComp = targetPort && targetPort.userData.comp;
  const valid = targetPort && targetComp && targetComp !== source.comp &&
    portsCompatible(source.port.userData.portType, targetPort.userData.portType);
  if (valid) {
    const made = addConnection(source.comp, source.port, targetComp, targetPort);
    cancelPortConnection(made ? '✅ 接口连线已创建' : '⚠️ 该接口已连接或不允许重复连接');
  } else {
    cancelPortConnection(targetPort ? '⚠️ 接口类型不兼容，请连接红↔橙或蓝↔蓝' : '已取消连线');
  }
}

// 拖拽释放时尝试吸附
function trySnap(comp) {
  for (const portA of comp.ports) {
    const pa = portWorldPos(comp, portA);
    for (const other of components) {
      if (other === comp) continue;
      for (const portB of other.ports) {
        if (!portsCompatible(portA.userData.portType, portB.userData.portType)) continue;
        if (findConnection(comp, portA, other, portB)) continue;
        const pb = portWorldPos(other, portB);
        if (pa.distanceTo(pb) < SNAP_DIST) {
          // 先确认接口可以连接，再移动组件，避免占用接口导致无效吸附。
          if (!addConnection(comp, portA, other, portB)) continue;
          const delta = pb.clone().sub(pa);
          comp.group.position.add(delta);
          comp.group.position.y = 0;
          connections.forEach(c => { if (c.a.comp === comp || c.b.comp === comp) updateConnectionGeometry(c); });
          return true;
        }
      }
    }
  }
  return false;
}

// ---------------- 拾取 & 拖拽 ----------------
let dragging = null;
let dragOffset = new THREE.Vector3();
let downPos = null;

function setPointer(e) {
  const r = renderer.domElement.getBoundingClientRect();
  pointer.x = ((e.clientX - r.left) / r.width) * 2 - 1;
  pointer.y = -((e.clientY - r.top) / r.height) * 2 + 1;
}
function pickComponent(e) {
  setPointer(e);
  raycaster.setFromCamera(pointer, camera);
  const hits = raycaster.intersectObjects(components.map(c => c.group), true);
  return hits.length ? hits[0].object.userData.comp : null;
}

renderer.domElement.addEventListener('pointerdown', e => {
  if (e.button !== 0) return;
  const port = pickPort(e);
  if (port && port.userData.comp) {
    controls.enabled = false;
    if (renderer.domElement.setPointerCapture) renderer.domElement.setPointerCapture(e.pointerId);
    beginPortConnection(port.userData.comp, port);
    return;
  }
  const comp = pickComponent(e);
  downPos = { x: e.clientX, y: e.clientY };
  if (comp) {
    dragging = comp;
    controls.enabled = false;
    if (renderer.domElement.setPointerCapture) renderer.domElement.setPointerCapture(e.pointerId);
    const p = new THREE.Vector3();
    raycaster.ray.intersectPlane(groundPlane, p);
    dragOffset.copy(comp.group.position).sub(p);
    selectComponent(comp);
  }
}, { capture: true });
renderer.domElement.addEventListener('pointermove', e => {
  if (connecting) {
    setPointer(e);
    raycaster.setFromCamera(pointer, camera);
    const hover = pickPort(e);
    const validHover = hover && hover !== connecting.port && hover.userData.comp !== connecting.comp &&
      portsCompatible(connecting.port.userData.portType, hover.userData.portType) ? hover : null;
    if (connecting.hoverPort !== validHover) {
      setPortEmphasis(connecting.hoverPort, false);
      connecting.hoverPort = validHover;
      setPortEmphasis(validHover, true);
    }
    if (validHover) {
      updatePreviewConnection(portWorldPos(validHover.userData.comp, validHover));
      setConnectionHint('松开鼠标完成连线 · Esc 取消', true);
    } else {
      const p = new THREE.Vector3();
      if (raycaster.ray.intersectPlane(groundPlane, p)) updatePreviewConnection(p);
      setConnectionHint(hover ? '接口类型不兼容 · 连接红↔橙或蓝↔蓝' : '拖到兼容接口后松开 · Esc 取消', true);
    }
    return;
  }
  if (!dragging) return;
  setPointer(e);
  raycaster.setFromCamera(pointer, camera);
  const p = new THREE.Vector3();
  if (raycaster.ray.intersectPlane(groundPlane, p)) {
    dragging.group.position.copy(p.add(dragOffset));
    dragging.group.position.y = 0;
    // 限制在沙盘范围内
    dragging.group.position.x = THREE.MathUtils.clamp(dragging.group.position.x, -10, 10);
    dragging.group.position.z = THREE.MathUtils.clamp(dragging.group.position.z, -6.5, 6.5);
    connections.forEach(c => { if (c.a.comp === dragging || c.b.comp === dragging) updateConnectionGeometry(c); });
  }
});
renderer.domElement.addEventListener('pointerup', e => {
  if (connecting) {
    finishPortConnection(pickPort(e));
    if (renderer.domElement.releasePointerCapture && renderer.domElement.hasPointerCapture?.(e.pointerId)) {
      renderer.domElement.releasePointerCapture(e.pointerId);
    }
    controls.enabled = true;
    return;
  }
  if (dragging) {
    const moved = downPos && (Math.abs(e.clientX - downPos.x) + Math.abs(e.clientY - downPos.y)) > 6;
    if (moved) trySnap(dragging);
    dragging = null;
    controls.enabled = true;
    markInteraction();
  }
  downPos = null;
});
renderer.domElement.addEventListener('lostpointercapture', () => {
  if (connecting) cancelPortConnection('已取消连线');
  dragging = null;
  controls.enabled = true;
  downPos = null;
});
renderer.domElement.addEventListener('pointercancel', () => {
  if (connecting) cancelPortConnection('已取消连线');
  dragging = null;
  controls.enabled = true;
  downPos = null;
});
renderer.domElement.addEventListener('dblclick', e => {
  if (pickPort(e)) return;
  const comp = pickComponent(e);
  if (comp) removeComponent(comp);
});
window.addEventListener('keydown', e => {
  if (e.key === 'Escape' && connecting) {
    cancelPortConnection('已取消连线');
    controls.enabled = true;
  }
});
window.addEventListener('blur', () => {
  if (connecting) cancelPortConnection();
  dragging = null;
  controls.enabled = true;
  downPos = null;
});

// ---------------- 详情 / 控制面板 ----------------
const detailBody = document.getElementById('detail-body');
function selectComponent(comp) {
  selected = comp;
  // 高亮
  components.forEach(c => c.group.traverse(o => {
    if (o.isMesh && o.material && o.material.emissive !== undefined && !o.userData.portType) {
      // 不改材质，仅通过 label 缩放提示选中
    }
  }));
  components.forEach(c => c.label && (c.label.scale.set(1.28, 0.32, 1)));
  if (comp && comp.label) comp.label.scale.set(1.7, 0.42, 1);
  renderDetail();
}

function renderDetail() {
  if (!selected) {
    detailBody.innerHTML = '<div class="detail-empty">点击场景中的组件<br>查看实时数据与控制项</div>';
    return;
  }
  const c = selected;
  const e = c.def.electric;
  const connCount = connections.filter(x => x.a.comp === c || x.b.comp === c).length;
  const zoneText = c.zone ? ` · ${c.zone}` : '';
  let html = `
    <div class="d-head"><span class="icon">${c.def.icon}</span>
      <div><div class="name">${c.def.name}</div><div class="cat">${CAT_ICONS[c.def.cat]} ${c.def.cat}${zoneText} · #${c.id}</div></div>
    </div>
    <div class="d-row"><span class="k">实时功率</span><span class="v" id="d-power">${c.power.toFixed(1)} W</span></div>
    <div class="d-row"><span class="k">工作电压</span><span class="v">5.0 V</span></div>
    <div class="d-row"><span class="k">电流</span><span class="v" id="d-current">${(c.power / 5).toFixed(2)} A</span></div>
    <div class="d-row"><span class="k">连接数</span><span class="v">${connCount}</span></div>`;

  if (e.kind === 'sensor' && e.reading) {
    html += `<div class="d-row"><span class="k">实时读数</span><span class="v">${e.reading}</span></div>`;
  }

  const relatedConnections = connections.filter(x => x.a.comp === c || x.b.comp === c);
  html += `<div class="d-section">🔗 设备连线</div>
    <p class="connection-help">从彩色接口拖线：红色输出接橙色输入，蓝色数据接口相连。</p>
    <div id="d-connections"></div>`;

  if (e.kind === 'storage') {
    html += `
      <div class="d-row"><span class="k">SOC 电量</span><span class="v" id="d-soc">${c.state.soc.toFixed(0)}%</span></div>
      <div class="soc-bar"><div class="soc-fill" id="d-socbar" style="width:${c.state.soc}%"></div></div>
      <div class="d-row" style="margin-top:6px"><span class="k">状态</span><span class="v" id="d-batt-state">待机</span></div>`;
  }

  if (c.defId === 'rgb') {
    const liveText = c.state.liveStatus || '未下发'
    html += `<div class="d-section">📡 下发到真实设备</div>
      <p class="connection-help">通过 MQTT 主题 <b>vpp/cmd</b> 控制现场 ESP32。下方「PWM 功率调节」松手后按当前颜色调亮度（如 red:80）。</p>
      <div class="live-rgb-actions">
        <button class="btn live-rgb-btn live-rgb-red" data-live-color="red" type="button">红灯</button>
        <button class="btn live-rgb-btn live-rgb-yellow" data-live-color="yellow" type="button">黄灯</button>
        <button class="btn live-rgb-btn live-rgb-green" data-live-color="green" type="button">绿灯</button>
        <button class="btn live-rgb-btn" data-live-color="off" type="button">熄灭</button>
      </div>
      <div class="live-dispatch-status" id="d-live-status">${liveText}</div>`;
  }

  if (c.defId === 'fan' || c.defId === 'ghFan') {
    const liveText = c.state.liveStatus || '未下发';
    html += `<div class="d-section">📡 下发到真实设备</div>
      <p class="connection-help">通过 MQTT 主题 <b>vpp/cmd</b> 控制现场 ESP32 风扇转速。下方「PWM 功率调节」松手后自动下发。</p>
      <div class="live-rgb-actions">
        <button class="btn live-rgb-btn" data-live-fan-speed="0" type="button">停</button>
        <button class="btn live-rgb-btn" data-live-fan-speed="50" type="button">50%</button>
        <button class="btn live-rgb-btn" data-live-fan-speed="100" type="button">全速</button>
      </div>
      <div class="live-dispatch-status" id="d-live-status">${liveText}</div>`;
  }

  if (c.defId === 'oled') {
    html += `<div class="d-section">🖥 现场 OLED 同步</div>
      <p class="connection-help">订阅设备 <b>vpp/status</b> 上报，内容与现场 0.96 寸屏一致（每 3 秒刷新）。</p>
      <pre class="oled-mirror-screen" id="d-oled-mirror">加载中...</pre>
      <button class="btn" id="d-oled-refresh" type="button">立即刷新</button>
      <div class="live-dispatch-status" id="d-oled-sync-status">等待同步</div>`;
  }

  if (c.defId === 'buzzer') {
    const liveText = c.state.liveStatus || '未下发';
    html += `<div class="d-section">📡 下发到真实设备</div>
      <p class="connection-help">经 MOS 驱动现场蜂鸣器。下发走现有开关位。</p>
      <div class="live-rgb-actions">
        <button class="btn live-rgb-btn live-rgb-green" data-live-relay="on" type="button">鸣叫</button>
        <button class="btn live-rgb-btn" data-live-relay="off" type="button">停止</button>
      </div>
      <div class="live-dispatch-status" id="d-live-status">${liveText}</div>`;
  }

  if (c.defId === 'pwm') {
    html += `<div class="d-section">PWM 模块</div>
      <p class="connection-help">数据口接网关，功率输出口接 MOS。风扇转速和三色灯亮度都由这里的占空比决定。</p>`;
  }
  if (c.defId === 'mos') {
    html += `<div class="d-section">MOS 模块</div>
      <p class="connection-help">功率开关。输入接 PWM，三个输出分别接三色灯、风扇、蜂鸣器。</p>`;
  }

  // 控制区
  if (e.kind === 'load') {
    html += `<div class="d-section">🎮 调度控制</div>
      ${e.modes ? `<div class="switch-row"><span>控制模式</span><select class="mode-select" id="d-mode"><option value="auto" ${c.state.mode === 'auto' ? 'selected' : ''}>自动</option><option value="manual" ${c.state.mode !== 'auto' ? 'selected' : ''}>手动</option></select></div>` : ''}
      <div class="switch-row"><span>投切状态</span>
        <label class="switch"><input type="checkbox" id="d-on" ${c.state.on ? 'checked' : ''} ${e.modes && c.state.mode === 'auto' ? 'disabled' : ''}><span class="slider"></span></label>
      </div>`;
    if (e.pwm) {
      html += `<div class="switch-row"><span>PWM 功率调节</span></div>
        <input type="range" id="d-level" min="0" max="100" value="${c.state.level * 100}">
        <div class="range-val" id="d-level-val">${Math.round(c.state.level * 100)}%</div>`;
    }
  }
  if (e.kind === 'source' && e.hasLevel) {
    html += `<div class="d-section">🌤 环境模拟</div>
      <div class="switch-row"><span>${e.levelName}</span></div>
      <input type="range" id="d-level" min="0" max="100" value="${c.state.level * 100}">
      <div class="range-val" id="d-level-val">${Math.round(c.state.level * 100)}%</div>`;
  }

  html += `<div class="d-actions"><button class="btn btn-danger" id="d-del">🗑 删除组件</button></div>`;
  detailBody.innerHTML = html;

  const connectionList = document.getElementById('d-connections');
  if (!relatedConnections.length) {
    const empty = document.createElement('div');
    empty.className = 'connection-empty';
    empty.textContent = '暂无连接';
    connectionList.appendChild(empty);
  }
  relatedConnections.forEach(conn => {
    const other = conn.a.comp === c ? conn.b.comp : conn.a.comp;
    const row = document.createElement('div');
    row.className = 'connection-row';
    const name = document.createElement('span');
    name.textContent = `${conn.a.port.userData.portType === 'data' ? '数据' : '电力'} · ${other.def.name} #${other.id}`;
    name.title = name.textContent;
    const remove = document.createElement('button');
    remove.type = 'button';
    remove.className = 'btn connection-remove';
    remove.textContent = '断开';
    remove.setAttribute('aria-label', `断开与 ${other.def.name} 的连接`);
    remove.onclick = () => {
      removeConnection(conn);
      toast(`已断开与 ${other.def.name} 的连接`);
    };
    row.append(name, remove);
    connectionList.appendChild(row);
  });

  const onEl = document.getElementById('d-on');
  if (onEl) onEl.onchange = ev => { c.state.on = ev.target.checked; };
  const modeEl = document.getElementById('d-mode');
  if (modeEl) modeEl.onchange = ev => {
    c.state.mode = ev.target.value;
    renderDetail();
  };
  const lvEl = document.getElementById('d-level');
  if (lvEl) lvEl.oninput = ev => {
    c.state.level = ev.target.value / 100;
    document.getElementById('d-level-val').textContent = ev.target.value + '%';
  };
  document.getElementById('d-del').onclick = () => removeComponent(c);
  bindLiveRgbControls(c);
  bindLiveFanControls(c);
  bindLiveRelayControls(c);
  bindLiveOledMirror(c);
}

function bindLiveOledMirror(comp) {
  if (oledPollTimer) {
    clearInterval(oledPollTimer);
    oledPollTimer = null;
  }
  if (comp.defId !== 'oled') return;

  const mirrorEl = document.getElementById('d-oled-mirror');
  const statusEl = document.getElementById('d-oled-sync-status');
  const refreshBtn = document.getElementById('d-oled-refresh');

  const refresh = async () => {
    if (refreshBtn) refreshBtn.disabled = true;
    if (statusEl) statusEl.textContent = '正在同步...';
    try {
      await fetchDeviceStatus();
      if (mirrorEl) mirrorEl.textContent = formatOledMirror();
      if (statusEl) statusEl.textContent = '已同步现场状态';
    } catch (error) {
      if (mirrorEl) mirrorEl.textContent = formatOledMirror();
      if (statusEl) statusEl.textContent = `同步失败：${error.message}`;
    } finally {
      if (refreshBtn) refreshBtn.disabled = false;
    }
  };

  if (refreshBtn) refreshBtn.onclick = refresh;
  refresh();
  oledPollTimer = setInterval(refresh, 3000);
}

function applyLiveRgbState(comp, color, brightnessPercent) {
  comp.state.liveColor = color;
  comp.state.on = color !== 'off';
  if (brightnessPercent != null) {
    comp.state.liveBrightness = brightnessPercent;
    comp.state.level = brightnessPercent / 100;
  } else if (color === 'off') {
    comp.state.liveBrightness = 0;
    comp.state.level = 0;
  } else if (comp.state.liveBrightness == null) {
    comp.state.liveBrightness = 100;
    comp.state.level = 1;
  }
}

function bindLiveRgbControls(comp) {
  if (comp.defId !== 'rgb') return;
  const levelEl = document.getElementById('d-level');
  const levelValEl = document.getElementById('d-level-val');
  const onEl = document.getElementById('d-on');
  const colorButtons = [...document.querySelectorAll('[data-live-color]')];

  const currentBrightness = () => {
    if (levelEl) return Math.max(0, Math.min(100, Math.round(Number(levelEl.value) || 0)));
    return Math.round((comp.state.liveBrightness ?? comp.state.level * 100) || 100);
  };

  const setBrightness = value => {
    const normalized = Math.max(0, Math.min(100, Math.round(Number(value) || 0)));
    if (levelEl) levelEl.value = normalized;
    if (levelValEl) levelValEl.textContent = `${normalized}%`;
    comp.state.level = normalized / 100;
    comp.state.liveBrightness = normalized;
    comp.state.on = normalized > 0 && comp.state.liveColor && comp.state.liveColor !== 'off';
    if (onEl) onEl.checked = comp.state.on;
    return normalized;
  };

  const dispatchColor = async (color, brightness) => {
    const statusEl = document.getElementById('d-live-status');
    colorButtons.forEach(btn => { btn.disabled = true; });
    if (levelEl) levelEl.disabled = true;
    if (onEl) onEl.disabled = true;
    const label = color === 'off'
      ? RGB_LABELS.off
      : `${RGB_LABELS[color] || color} ${brightness}%`;
    if (statusEl) statusEl.textContent = `正在下发${label}...`;
    try {
      const res = await dispatchRgbLive(color, color === 'off' ? null : brightness);
      applyLiveRgbState(comp, color, color === 'off' ? 0 : brightness);
      comp.state.liveStatus = color === 'off'
        ? `已下发 ${RGB_LABELS.off}`
        : `已下发 ${RGB_LABELS[color] || color} ${brightness}%`;
      if (statusEl) statusEl.textContent = comp.state.liveStatus;
      return res;
    } catch (error) {
      comp.state.liveStatus = `下发失败：${error.message}`;
      if (statusEl) statusEl.textContent = comp.state.liveStatus;
      toast(`⚠️ ${error.message}`);
      throw error;
    } finally {
      colorButtons.forEach(btn => { btn.disabled = false; });
      if (levelEl) levelEl.disabled = false;
      if (onEl) onEl.disabled = false;
    }
  };

  colorButtons.forEach(btn => {
    btn.onclick = async () => {
      const color = btn.dataset.liveColor;
      if (color === 'off') {
        await dispatchColor('off', 0);
        return;
      }
      const brightness = currentBrightness() || 100;
      setBrightness(brightness);
      await dispatchColor(color, brightness);
    };
  });

  if (levelEl) {
    levelEl.oninput = event => setBrightness(event.target.value);
    levelEl.onchange = async event => {
      const brightness = setBrightness(event.target.value);
      const color = comp.state.liveColor;
      if (!color || color === 'off') {
        toast('请先点选红/黄/绿灯，再调亮度');
        return;
      }
      if (brightness === 0) {
        await dispatchColor('off', 0);
        return;
      }
      await dispatchColor(color, brightness);
    };
  }

  if (onEl) {
    onEl.onchange = async ev => {
      if (!ev.target.checked) {
        await dispatchColor('off', 0);
        return;
      }
      const color = comp.state.liveColor && comp.state.liveColor !== 'off'
        ? comp.state.liveColor
        : 'red';
      const brightness = currentBrightness() || 100;
      setBrightness(brightness);
      await dispatchColor(color, brightness);
    };
  }
}

function bindLiveFanControls(comp) {
  if (comp.defId !== 'fan' && comp.defId !== 'ghFan') return;
  const levelEl = document.getElementById('d-level');
  const levelValEl = document.getElementById('d-level-val');
  const onEl = document.getElementById('d-on');
  const buttons = [...document.querySelectorAll('[data-live-fan-speed]')];

  const setSpeed = speed => {
    const normalized = Math.max(0, Math.min(100, Math.round(Number(speed) || 0)));
    if (levelEl) levelEl.value = normalized;
    if (levelValEl) levelValEl.textContent = `${normalized}%`;
    comp.state.level = normalized / 100;
    comp.state.on = normalized > 0;
    if (onEl) onEl.checked = comp.state.on;
    return normalized;
  };

  const dispatchSpeed = async speed => {
    const normalized = setSpeed(speed);
    const statusEl = document.getElementById('d-live-status');
    buttons.forEach(btn => { btn.disabled = true; });
    if (levelEl) levelEl.disabled = true;
    if (onEl) onEl.disabled = true;
    if (statusEl) statusEl.textContent = `正在下发风扇转速 ${normalized}%...`;
    try {
      const res = await dispatchFanLive(normalized);
      comp.state.liveSpeed = normalized;
      comp.state.liveStatus = `已下发 风扇 ${normalized}%`;
      if (statusEl) statusEl.textContent = comp.state.liveStatus;
    } catch (error) {
      comp.state.liveStatus = `下发失败：${error.message}`;
      if (statusEl) statusEl.textContent = comp.state.liveStatus;
      toast(`⚠️ ${error.message}`);
    } finally {
      buttons.forEach(btn => { btn.disabled = false; });
      if (levelEl) levelEl.disabled = false;
      if (onEl) onEl.disabled = false;
    }
  };

  document.querySelectorAll('[data-live-fan-speed]').forEach(btn => {
    btn.onclick = () => dispatchSpeed(btn.dataset.liveFanSpeed);
  });

  if (levelEl) {
    levelEl.oninput = event => setSpeed(event.target.value);
    levelEl.onchange = event => dispatchSpeed(event.target.value);
  }
  if (onEl) {
    onEl.onchange = async ev => {
      if (ev.target.checked) {
        const speed = levelEl ? levelEl.value : Math.round(comp.state.level * 100);
        await dispatchSpeed(speed);
      } else {
        await dispatchSpeed(0);
      }
    };
  }
}

function bindLiveRelayControls(comp) {
  if (comp.defId !== 'buzzer') return;
  const buttons = [...document.querySelectorAll('[data-live-relay]')];
  buttons.forEach(btn => {
    btn.onclick = async () => {
      const on = btn.dataset.liveRelay === 'on';
      const action = on ? '鸣叫' : '停止';
      const statusEl = document.getElementById('d-live-status');
      buttons.forEach(item => { item.disabled = true; });
      if (statusEl) statusEl.textContent = `正在下发蜂鸣器${action}...`;
      try {
        const res = await dispatchRelayLive(on);
        comp.state.on = on;
        comp.state.liveStatus = `已下发 蜂鸣器${action}`;
        const localOnEl = document.getElementById('d-on');
        if (localOnEl) localOnEl.checked = on;
        if (statusEl) statusEl.textContent = comp.state.liveStatus;
      } catch (error) {
        comp.state.liveStatus = `下发失败：${error.message}`;
        if (statusEl) statusEl.textContent = comp.state.liveStatus;
        toast(`⚠️ ${error.message}`);
      } finally {
        buttons.forEach(item => { item.disabled = false; });
      }
    };
  });
}

// 每帧刷新详情里的数值（不重建 DOM）
function refreshDetailNumbers() {
  if (!selected) return;
  const p = document.getElementById('d-power');
  if (p) p.textContent = selected.power.toFixed(1) + ' W';
  const cur = document.getElementById('d-current');
  if (cur) cur.textContent = (Math.abs(selected.power) / 5).toFixed(2) + ' A';
  const soc = document.getElementById('d-soc');
  if (soc && selected.state.soc !== undefined) {
    soc.textContent = selected.state.soc.toFixed(0) + '%';
    document.getElementById('d-socbar').style.width = selected.state.soc + '%';
  }
  const bs = document.getElementById('d-batt-state');
  if (bs) bs.textContent = selected.power > 0.05 ? `放电 ${selected.power.toFixed(1)}W` : selected.power < -0.05 ? `充电 ${(-selected.power).toFixed(1)}W` : '待机';
}

// ---------------- 功率平衡模拟（源-网-荷-储） ----------------
function simulate(dt) {
  let gen = 0, load = 0;
  let batt = null;
  const seconds = performance.now() / 1000;

  for (const c of components) {
    const e = c.def.electric;
    const noise = 1 + (Math.random() - 0.5) * 0.04;
    if (e.kind === 'source') {
      c.power = c.state.on ? e.maxPower * c.state.level * noise : 0;
      gen += c.power;
    } else if (e.kind === 'load') {
      if (e.modes && c.state.mode === 'auto') {
        const cycle = (seconds + c.id * 0.7) % 12;
        if (c.defId === 'ghFan') c.state.on = cycle < 8;
        else if (c.defId === 'ghValve') c.state.on = cycle > 7.5 && cycle < 10.5;
        else if (c.defId === 'ghLightBar') c.state.on = cycle < 6;
        else if (c.defId === 'ghHeater') c.state.on = cycle > 8.5;
        else if (c.defId === 'ghShade') c.state.on = cycle > 5;
        else if (c.defId === 'ghMist') c.state.on = cycle > 4 && cycle < 7;
        else if (c.defId === 'ghPump') c.state.on = cycle > 7.5 && cycle < 10.5;
      }
      const ratio = e.pwm ? c.state.level : 1;
      c.power = c.state.on ? e.maxPower * ratio * noise : 0;
      load += c.power;
    } else if (e.kind === 'sensor') {
      c.power = e.power || 0;
      load += c.power;
    } else if (e.kind === 'ctrl') {
      c.power = e.power;
      load += c.power;
    } else if (e.kind === 'storage') {
      batt = c;
    }
  }

  // 储能平衡：盈余充电 / 缺口放电
  let battPower = 0;
  if (batt) {
    const surplus = gen - load;
    const cap = batt.def.electric.maxPower;
    if (surplus > 0.1 && batt.state.soc < 100) {
      battPower = -Math.min(surplus, cap);                       // 充电记负
      batt.state.soc = Math.min(100, batt.state.soc + (-battPower) * dt / batt.def.electric.capacity * 100 / 60);
    } else if (surplus < -0.1 && batt.state.soc > 5) {
      battPower = Math.min(-surplus, cap);                       // 放电记正
      batt.state.soc = Math.max(5, batt.state.soc - battPower * dt / batt.def.electric.capacity * 100 / 60);
    }
    batt.power = battPower;
  }

  if (activeAccountId !== 'greenhouse') {
    const fan = components.find(c => c.defId === 'fan');
    const rgb = components.find(c => c.defId === 'rgb');
    const buzz = components.find(c => c.defId === 'buzzer');
    const colorName = { red: '红', yellow: '黄', green: '绿' };
    document.getElementById('stat-gen').textContent = String(components.length);
    document.getElementById('stat-load').textContent = load.toFixed(1) + ' W';
    const battEl = document.getElementById('stat-batt');
    battEl.textContent = fan && fan.state.on ? `${Math.round(fan.state.level * 100)}%` : '停';
    battEl.style.color = '#c8dced';
    const socEl = document.getElementById('stat-soc');
    socEl.textContent = !rgb || !rgb.state.on ? '灭' : (colorName[rgb.state.liveColor] || '亮');
    socEl.style.color = '';
    socEl.removeAttribute('title');
    const busEl = document.getElementById('stat-bus');
    busEl.textContent = buzz && buzz.state.on ? '鸣' : '停';
    busEl.style.color = buzz && buzz.state.on ? '#f59e0b' : '#c8dced';
    refreshDetailNumbers();
    return;
  }

  document.getElementById('stat-gen').textContent = gen.toFixed(1) + ' W';
  document.getElementById('stat-load').textContent = load.toFixed(1) + ' W';
  document.getElementById('stat-batt').textContent =
    battPower > 0.05 ? `放电 ${battPower.toFixed(1)}W` : battPower < -0.05 ? `充电 ${(-battPower).toFixed(1)}W` : '待机';
  document.getElementById('stat-batt').style.color = battPower > 0.05 ? '#dc2626' : battPower < -0.05 ? '#16a34a' : '#c8dced';
  // 后台下发结果（由外层页面 postMessage 推送）优先：让三维场景的储能 SOC 跟随台账变化
  const socEl = document.getElementById('stat-soc');
  const sync = window.__vppTwinSync;
  if (sync && sync.socPct != null) {
    socEl.textContent = sync.socPct.toFixed(0) + '%';
    socEl.style.color = '#f59e0b';
    socEl.title = '后台下发结果 · ' + (sync.planNo || '');
  } else {
    socEl.textContent = batt ? batt.state.soc.toFixed(0) + '%' : '--%';
    socEl.style.color = '';
    socEl.removeAttribute('title');
  }
  const bus = gen + (battPower > 0 ? battPower : 0) - load;
  const busEl = document.getElementById('stat-bus');
  busEl.textContent = (bus >= 0 ? '+' : '') + bus.toFixed(1) + ' W';
  busEl.style.color = bus >= 0 ? '#dc2626' : '#16a34a';

  refreshDetailNumbers();
}

// ---------------- 保存 / 加载 ----------------
function saveScene(silent = false, storageKey = sceneStorageKey()) {
  const data = {
    layoutVersion: activeAccountId === 'esp32' ? HARDWARE_LAYOUT : 2,
    nextId,
    components: components.map(c => ({
      id: c.id, defId: c.defId, name: c.defId === 'custom' ? c.def.name : undefined,
      zone: c.zone,
      pos: c.group.position.toArray(), state: c.state
    })),
    connections: connections.map(c => ({
      aId: c.a.comp.id, aPort: c.a.comp.ports.indexOf(c.a.port),
      bId: c.b.comp.id, bPort: c.b.comp.ports.indexOf(c.b.port)
    }))
  };
  localStorage.setItem(storageKey, JSON.stringify(data));
  if (activeAccountId === 'esp32') localStorage.setItem('vpp-twin-scene', JSON.stringify(data));
  if (!silent) toast('💾 场景已保存到本地');
}
function loadScene(storageKey = sceneStorageKey()) {
  const raw = localStorage.getItem(storageKey) || (activeAccountId === 'esp32' ? localStorage.getItem('vpp-twin-scene') : null);
  if (!raw) return false;
  try {
    const data = JSON.parse(raw);
    // 旧摆盘是光伏/风机/储能演示，和现场能接的器件对不上，户号 01 直接换成硬件台。
    if (activeAccountId === 'esp32' && data.layoutVersion !== HARDWARE_LAYOUT) return false;
    const map = {};
    for (const cd of data.components) {
      const comp = addComponent(cd.defId, new THREE.Vector3(...cd.pos), cd.state, cd.name, true, cd.zone);
      comp.id = cd.id;
      map[cd.id] = comp;
    }
    nextId = data.nextId || (components.length + 1);
    for (const cn of data.connections) {
      const a = map[cn.aId], b = map[cn.bId];
      if (a && b) addConnection(a, a.ports[cn.aPort], b, b.ports[cn.bPort]);
    }
    selectComponent(null);
    const demoIds = 'pv,wind,gateway,terminal,terminal,battery,led,fan,relay,ev,oled';
    if (!data.layoutVersion && data.components.map(c => c.defId).join(',') === demoIds
        && data.connections.length === 10) {
      try { localStorage.setItem('vpp-twin-scene-before-layout-v2', raw); } catch {}
      arrangeScene();
      try { saveScene(true); } catch {}
      toast('已优化原演示摆盘，可用全景按钮恢复视角');
    }
    return components.length > 0;
  } catch (err) { console.warn('加载失败', err); return false; }
}

// 整理现有设备时保留 ID、运行状态和每一条连线。
function arrangeScene() {
  const slots = {
    oled: [[-5.2, -3.2]],
    gateway: [[-2.2, -1.0]],
    pwm: [[1.4, -3.2]],
    mos: [[1.4, 1.0]],
    rgb: [[6.3, -3.4]],
    fan: [[6.3, 0]],
    buzzer: [[6.3, 3.4]],
  };
  const used = new Map();
  const occupied = [];
  const extras = [];
  for (const comp of components) {
    const index = used.get(comp.defId) || 0;
    used.set(comp.defId, index + 1);
    const slot = slots[comp.defId]?.[index];
    if (!slot) { extras.push(comp); continue; }
    comp.group.position.set(slot[0], 0, slot[1]);
    occupied.push(slot);
  }
  for (const comp of extras) {
    const preferredX = comp.def.cat === '源' ? [-8, -5.5] :
      comp.def.cat === '荷' ? [7, 9, 4.5] : [-3, 0, 2];
    let slot = null;
    for (const x of [...preferredX, -8, -5.5, -3, 0, 2, 4.5, 7, 9]) {
      for (const z of [-5.4, -2.7, 0, 2.7, 5.4]) {
        if (occupied.every(([ox, oz]) => Math.hypot(ox - x, oz - z) >= 2.25)) {
          slot = [x, z];
          break;
        }
      }
      if (slot) break;
    }
    if (slot) {
      comp.group.position.set(slot[0], 0, slot[1]);
      occupied.push(slot);
    }
  }
  connections.forEach(updateConnectionGeometry);
  resetView();
}

// 默认场景：现场能接到的 7 个器件。网关数据口分到 OLED 和 PWM，PWM 驱动 MOS，MOS 再带三路负荷。
function buildDefaultScene() {
  const place = (id, state) => {
    const [x, z] = {
      oled: [-5.2, -3.2], gateway: [-2.2, -1.0], pwm: [1.4, -3.2], mos: [1.4, 1.0],
      rgb: [6.3, -3.4], fan: [6.3, 0], buzzer: [6.3, 3.4],
    }[id];
    return addComponent(id, new THREE.Vector3(x, 0, z), state, null, true);
  };
  const oled = place('oled');
  const gw = place('gateway');
  const pwm = place('pwm');
  const mos = place('mos');
  const rgb = place('rgb', { on: true, level: 0.8 });
  const fan = place('fan', { on: true, level: 0.6 });
  const buzzer = place('buzzer', { on: false, level: 1 });

  addConnection(gw, gw.ports[1], oled, oled.ports[0]);
  addConnection(gw, gw.ports[2], pwm, pwm.ports[0]);
  addConnection(pwm, pwm.ports[1], mos, mos.ports[0]);
  addConnection(mos, mos.ports[1], rgb, rgb.ports[0]);
  addConnection(mos, mos.ports[2], fan, fan.ports[0]);
  addConnection(mos, mos.ports[3], buzzer, buzzer.ports[0]);
  selectComponent(null);
  toast('已按现场硬件摆好：网关、OLED、PWM、MOS、三色灯、风扇、蜂鸣器');
}

function clearScene(silent = true) {
  [...components].forEach(comp => removeComponent(comp));
  components = [];
  connections = [];
  selected = null;
  nextId = 1;
  if (silent) detailBody.innerHTML = '<div class="detail-empty">点击场景中的组件<br>查看实时数据与控制项</div>';
}

function buildGreenhouseScene() {
  const zones = [
    { name: '育苗区', x: -7.2 },
    { name: '叶菜区', x: 0 },
    { name: '果蔬区', x: 7.2 },
  ];
  const zoneDevices = GH_ZONE_DEVICES;
  zones.forEach(zone => zoneDevices.forEach(([defId, dx, z]) => {
    addComponent(defId, new THREE.Vector3(zone.x + dx, 0, z), null, null, true, zone.name);
  }));
  const publicDevices = [
    ['ghPV', new THREE.Vector3(-9.2, 0, -5.7)],
    ['ghBattery', new THREE.Vector3(-6.3, 0, -5.7)],
    ['ghInverter', new THREE.Vector3(-3.4, 0, -5.7)],
    ['ghTank', new THREE.Vector3(3.4, 0, -5.7)],
    ['ghPump', new THREE.Vector3(5.2, 0, -5.7)],
    ['ghMeter', new THREE.Vector3(7.0, 0, -5.7)],
    ['ghPanel', new THREE.Vector3(8.8, 0, -5.7)],
  ];
  publicDevices.forEach(([defId, pos]) => addComponent(defId, pos, null, null, true, '公共能源区'));
  const pv = components.find(c => c.defId === 'ghPV');
  const battery = components.find(c => c.defId === 'ghBattery');
  const inverter = components.find(c => c.defId === 'ghInverter');
  const panel = components.find(c => c.defId === 'ghPanel');
  if (pv && inverter) addConnection(pv, pv.ports[0], inverter, inverter.ports[0]);
  if (inverter && battery) addConnection(inverter, inverter.ports[1], battery, battery.ports[1]);
  if (battery && panel) addConnection(battery, battery.ports[0], panel, panel.ports[0]);
  selectComponent(null);
  resetView();
  toast('🌱 已加载大棚沙盘：3 个种植区与公共能源设备');
}

function updateAccountPresentation() {
  const greenhouse = activeAccountId === 'greenhouse';
  greenhouseEnvironment.visible = greenhouse;
  workbench.group.visible = !greenhouse;
  renderLibrary();
  document.title = `${activeAccount().title} · 虚拟电厂数字孪生`;
  const logo = document.querySelector('.logo');
  if (logo) logo.textContent = greenhouse ? '🌱 虚拟电厂 · 大棚数字孪生沙盘' : '⚡ 虚拟电厂 · 硬件数字孪生沙盘';
  const legend = document.querySelector('.stage-legend');
  if (legend) legend.innerHTML = greenhouse
    ? '<span>● 种植区设备</span><span>● 公共能源</span><span>● 自动控制</span>'
    : '<span>● 网关 / OLED</span><span>● PWM / MOS</span><span>● 三色灯 · 风扇 · 蜂鸣器</span>';
}

function switchAccount(nextId) {
  if (!ACCOUNTS.some(item => item.id === nextId) || nextId === activeAccountId) return;
  saveScene(true);
  activeAccountId = nextId;
  localStorage.setItem('vpp-twin-account', activeAccountId);
  clearScene();
  updateAccountPresentation();
  if (!loadScene()) {
    if (activeAccountId === 'greenhouse') buildGreenhouseScene();
    else buildDefaultScene();
    saveScene(true);
  }
  if (accountSelect) accountSelect.value = activeAccountId;
}

// ---------------- 顶栏按钮 & AI 弹窗 ----------------
setupAccountSelect();
updateAccountPresentation();
document.getElementById('btn-view-home').onclick = resetView;
document.getElementById('btn-view-top').onclick = topView;
document.getElementById('btn-layout').onclick = () => {
  const old = localStorage.getItem(sceneStorageKey());
  if (old) {
    try { localStorage.setItem(`${sceneStorageKey()}-before-layout-v2`, old); } catch {}
  }
  arrangeScene();
  saveScene(true);
  toast('已整理摆盘，设备、连线与运行状态均已保留');
};
document.getElementById('btn-save').onclick = () => saveScene();
document.getElementById('btn-clear').onclick = () => {
  [...components].forEach(removeComponent);
  localStorage.removeItem(sceneStorageKey());
  if (activeAccountId === 'esp32') localStorage.removeItem('vpp-twin-scene');
  toast('🗑 场景已清空');
};

const aiModal = document.getElementById('ai-modal');
document.getElementById('btn-ai').onclick = () => aiModal.classList.remove('hidden');
document.getElementById('ai-cancel').onclick = () => aiModal.classList.add('hidden');
document.getElementById('ai-ok').onclick = () => {
  const name = document.getElementById('ai-name').value.trim();
  if (!name) { toast('⚠️ 请输入组件名称'); return; }
  addComponent('custom', null, null, name);
  aiModal.classList.add('hidden');
  document.getElementById('ai-name').value = '';
  document.getElementById('ai-desc').value = '';
};

// ---------------- Toast ----------------
let toastTimer = null;
function toast(msg) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 2200);
}

// ---------------- 主循环 ----------------
const clock = new THREE.Clock();
let simAcc = 0;
const postFX = createPostFX(renderer, scene, camera);

// 闲置环绕：停手 4 秒后相机开始极慢环绕，一动就立刻接管。
const IDLE_DELAY = 4;
let idleTimer = 0;
let orbiting = false;
function markInteraction() {
  idleTimer = 0;
  orbiting = false;
  cameraFlight.active = false;
}
['pointerdown', 'wheel', 'keydown'].forEach(type => {
  renderer.domElement.addEventListener(type, markInteraction, { passive: true });
  window.addEventListener(type, markInteraction, { passive: true });
});

function updateIdleOrbit(dt) {
  idleTimer += dt;
  if (idleTimer < IDLE_DELAY || dragging || connecting || cameraFlight.active) return;
  if (!orbiting) {
    orbiting = true;
    // 以当前相机位置为中心，保持距离与高度缓慢公转
    orbitState.center = controls.target.clone();
    orbitState.offset = camera.position.clone().sub(orbitState.center);
  }
  // 每帧只推进一小步，绕 Y 轴公转，半径与高度保持不变
  orbitState.offset.applyAxisAngle(ORBIT_AXIS, dt * 0.035);
  camera.position.copy(orbitState.center).add(orbitState.offset);
}
const orbitState = { center: new THREE.Vector3(), offset: new THREE.Vector3(), angle: 0 };
const ORBIT_AXIS = new THREE.Vector3(0, 1, 0);

function animate() {
  requestAnimationFrame(animate);
  const dt = Math.min(clock.getDelta(), 0.05);

  // 组件动画（风机叶片 / 风扇 / 灯带亮度…）
  for (const c of components) {
    if (c.anim) c.anim(dt, c.state.on, c.state.level, c.state.liveColor);
  }
  // 连接线：负载越接近额定值，管体越粗越亮，光点跑得越快
  for (const conn of connections) {
    if (!conn.visual) continue;
    const consumer = conn.a.port.userData.portType === 'power-in' ? conn.a.comp : conn.b.comp;
    const maxPower = consumer.def.electric.maxPower || consumer.def.electric.power || 1;
    const active = conn.isData
      ? 0.55
      : Math.max(0.08, Math.min(1, consumer.power / maxPower));
    conn.activeValue = active;
    conn.visual.setActive(active);
    conn.visual.update(dt, active);
  }

  // 功率模拟（每 0.5s 一次）
  simAcc += dt;
  if (simAcc > 0.5) { simulate(simAcc); simAcc = 0; }

  ground.update(dt, camera);
  workbench.update(dt);
  updateCameraFlight(dt);
  updateIdleOrbit(dt);
  controls.update();
  postFX.render();
}

// ---------------- 启动 ----------------
function resizeViewport() {
  const width = Math.max(1, viewport.clientWidth);
  const height = Math.max(1, viewport.clientHeight);
  camera.aspect = width / height;
  camera.updateProjectionMatrix();
  renderer.setSize(width, height);
  postFX.setSize(width, height, Math.min(devicePixelRatio, 2));
}
window.addEventListener('resize', resizeViewport);
new ResizeObserver(resizeViewport).observe(viewport);

resizeViewport();
if (!loadScene()) {
  if (activeAccountId === 'greenhouse') buildGreenhouseScene();
  else buildDefaultScene();
  saveScene(true);
}
animate();

// ---------------- 调控结果联动（外层页面 postMessage → 三维场景） ----------------
// 只落到一个 window 变量上，避免改动上面的仿真逻辑；顶栏 SOC 读取该变量即可跟随后台变化。
window.addEventListener('message', event => {
  if (event.origin !== window.location.origin) return;
  const msg = event.data;
  if (!msg || msg.type !== 'vpp:twin-sync') return;
  const p = msg.payload || {};
  const soc = Number(p.storageSocPct);
  window.__vppTwinSync = {
    socPct: Number.isFinite(soc) ? Math.min(100, Math.max(0, soc)) : null,
    planNo: typeof p.planNo === 'string' ? p.planNo.slice(0, 40) : '',
    syncedAt: Number(p.syncedAt) || 0
  };
});
