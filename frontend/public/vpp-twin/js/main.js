// ============================================================
// 虚拟电厂硬件数字孪生 Demo · 主逻辑
// 场景 / 拖拽摆放 / 接口吸附连接 / 能量流动画 / 功率平衡模拟 / 面板联动
// ============================================================
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { COMPONENT_DEFS, CATEGORIES, CAT_ICONS, createComponentModel, PORT_COLORS } from './components.js';

// ---------------- 基础场景 ----------------
const viewport = document.getElementById('viewport');
const scene = new THREE.Scene();
scene.background = new THREE.Color(0x071b30);
scene.fog = new THREE.Fog(0x071b30, 120, 250);

const camera = new THREE.PerspectiveCamera(46, viewport.clientWidth / viewport.clientHeight, 0.1, 200);
camera.position.set(3, 16, 20);

const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setSize(viewport.clientWidth, viewport.clientHeight);
renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
viewport.appendChild(renderer.domElement);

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

function resetView() {
  controls.reset();
  controls.update();
}
function topView() {
  controls.reset();
  camera.position.set(0, 24, 0.1);
  controls.update();
}

// 灯光
scene.add(new THREE.AmbientLight(0xffffff, 0.75));
const sun = new THREE.DirectionalLight(0xffffff, 1.2);
sun.position.set(8, 14, 6);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.camera.left = -15; sun.shadow.camera.right = 15;
sun.shadow.camera.top = 15; sun.shadow.camera.bottom = -15;
scene.add(sun);

// 亚克力沙盘底板 + 网格
const board = new THREE.Mesh(
  new THREE.BoxGeometry(22, 0.3, 15),
  new THREE.MeshStandardMaterial({ color: 0x13324c, roughness: 0.55, metalness: 0.12 })
);
board.position.y = -0.15;
board.receiveShadow = true;
scene.add(board);

// 三个功能区与底板齐平；网格只绘制在底板范围内。
for (const zone of [
  { x: -7.5, width: 6.6, color: 0x1c9bb5 },
  { x: -1.1, width: 6.0, color: 0x2c79aa },
  { x: 6.4, width: 8.0, color: 0x198c93 }
]) {
  const panel = new THREE.Mesh(
    new THREE.PlaneGeometry(zone.width, 14.4),
    new THREE.MeshBasicMaterial({ color: zone.color, transparent: true, opacity: 0.10, depthWrite: false })
  );
  panel.rotation.x = -Math.PI / 2;
  panel.position.set(zone.x, 0.009, 0);
  scene.add(panel);
}
const gridPoints = [];
for (let x = -10; x <= 10; x += 1) {
  gridPoints.push(new THREE.Vector3(x, 0.02, -7.2), new THREE.Vector3(x, 0.02, 7.2));
}
for (let z = -7; z <= 7; z += 1) {
  gridPoints.push(new THREE.Vector3(-10.6, 0.02, z), new THREE.Vector3(10.6, 0.02, z));
}
const grid = new THREE.LineSegments(
  new THREE.BufferGeometry().setFromPoints(gridPoints),
  new THREE.LineBasicMaterial({ color: 0x3a789a, transparent: true, opacity: 0.42 })
);
scene.add(grid);
const zoneBorders = new THREE.LineSegments(
  new THREE.BufferGeometry().setFromPoints([
    new THREE.Vector3(-4.2, 0.03, -7.2), new THREE.Vector3(-4.2, 0.03, 7.2),
    new THREE.Vector3(2.0, 0.03, -7.2), new THREE.Vector3(2.0, 0.03, 7.2)
  ]),
  new THREE.LineBasicMaterial({ color: 0x4eb9dd, transparent: true, opacity: 0.62 })
);
scene.add(zoneBorders);

const boardEdge = new THREE.Mesh(
  new THREE.BoxGeometry(22.4, 0.34, 15.4),
  new THREE.MeshStandardMaterial({ color: 0x285574, roughness: 0.55, metalness: 0.16 })
);
boardEdge.position.y = -0.18;
scene.add(boardEdge);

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
for (const cat of CATEGORIES) {
  const catEl = document.createElement('div');
  catEl.className = 'lib-cat';
  catEl.textContent = `${CAT_ICONS[cat]} ${cat}`;
  libList.appendChild(catEl);
  for (const [id, def] of Object.entries(COMPONENT_DEFS)) {
    if (def.cat !== cat) continue;
    const item = document.createElement('div');
    item.className = 'lib-item';
    item.innerHTML = `<span class="icon">${def.icon}</span><span class="name">${def.name}</span>`;
    item.title = def.desc;
    item.onclick = () => addComponent(id);
    libList.appendChild(item);
  }
}

// ---------------- 组件增删 ----------------
function addComponent(defId, pos, state, customName, silent) {
  const { group, def, ports, anim, label } = createComponentModel(defId, customName);
  group.scale.setScalar(1.25);
  const comp = {
    id: nextId++,
    defId, def, group, ports, anim, label,
    state: state || { on: def.electric.kind === 'source', level: 0.8, soc: def.electric.kind === 'storage' ? 50 : undefined },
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
  const line = new THREE.Line(
    new THREE.BufferGeometry(),
    new THREE.LineBasicMaterial({ color: portA.userData.portType === 'data' ? 0x2563eb : 0xdc2626, linewidth: 2 })
  );
  scene.add(line);
  // 能量流粒子（电力线才有）
  const dots = [];
  if (portA.userData.portType !== 'data' && portB.userData.portType !== 'data') {
    for (let i = 0; i < 3; i++) {
      const d = new THREE.Mesh(new THREE.SphereGeometry(0.06, 8, 8), new THREE.MeshBasicMaterial({ color: 0xffb300 }));
      scene.add(d);
      dots.push({ mesh: d, t: i / 3 });
    }
  }
  const conn = { a: { comp: compA, port: portA }, b: { comp: compB, port: portB }, line, dots };
  updateConnectionGeometry(conn);
  connections.push(conn);
  if (selected === compA || selected === compB) renderDetail();
  toast(`🔗 ${compA.def.name} ↔ ${compB.def.name} 已连接`);
  return conn;
}
function removeConnection(conn) {
  scene.remove(conn.line);
  conn.line.geometry.dispose();
  conn.line.material.dispose();
  conn.dots.forEach(d => {
    scene.remove(d.mesh);
    d.mesh.geometry.dispose();
    d.mesh.material.dispose();
  });
  connections = connections.filter(c => c !== conn);
  if (selected) renderDetail();
}
function updateConnectionGeometry(conn) {
  const pa = portWorldPos(conn.a.comp, conn.a.port);
  const pb = portWorldPos(conn.b.comp, conn.b.port);
  // 贝塞尔弧线，更有"线缆"感
  const mid = pa.clone().add(pb).multiplyScalar(0.5);
  mid.y = Math.max(pa.y, pb.y) + pa.distanceTo(pb) * 0.18 + 0.15;
  const curve = new THREE.QuadraticBezierCurve3(pa, mid, pb);
  conn.curve = curve;
  conn.line.geometry.setFromPoints(curve.getPoints(20));
}

function makeConnectionCurve(start, end) {
  const mid = start.clone().add(end).multiplyScalar(0.5);
  mid.y = Math.max(start.y, end.y) + start.distanceTo(end) * 0.18 + 0.15;
  return new THREE.QuadraticBezierCurve3(start, mid, end);
}

function updatePreviewConnection(endPoint) {
  if (!connecting) return;
  const start = portWorldPos(connecting.comp, connecting.port);
  const end = endPoint.clone();
  // 将预览线抬到接口高度，避免落入底板网格中。
  end.y = Math.max(end.y, start.y);
  connecting.previewLine.geometry.setFromPoints(makeConnectionCurve(start, end).getPoints(20));
  connecting.previewLine.computeLineDistances();
}

function beginPortConnection(comp, port) {
  if (connecting) cancelPortConnection();
  const material = new THREE.LineDashedMaterial({
    color: PORT_COLORS[port.userData.portType] || 0x64748b,
    dashSize: 0.16,
    gapSize: 0.1,
    transparent: true,
    opacity: 0.85
  });
  const previewLine = new THREE.Line(new THREE.BufferGeometry(), material);
  scene.add(previewLine);
  connecting = { comp, port, previewLine, hoverPort: null };
  setPortEmphasis(port, true);
  viewport.classList.add('is-connecting');
  setConnectionHint('拖到兼容接口后松开 · Esc 取消', true);
  toast(`🔗 ${comp.def.name} 的${port.userData.portType === 'data' ? '数据' : '电力'}接口：请选择目标接口`);
}

function cancelPortConnection(message) {
  if (!connecting) return;
  setPortEmphasis(connecting.port, false);
  setPortEmphasis(connecting.hoverPort, false);
  scene.remove(connecting.previewLine);
  connecting.previewLine.geometry.dispose();
  connecting.previewLine.material.dispose();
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
  components.forEach(c => c.label && (c.label.scale.set(1.6, 0.4, 1)));
  if (comp && comp.label) comp.label.scale.set(2.0, 0.5, 1);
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
  let html = `
    <div class="d-head"><span class="icon">${c.def.icon}</span>
      <div><div class="name">${c.def.name}</div><div class="cat">${CAT_ICONS[c.def.cat]} ${c.def.cat} · #${c.id}</div></div>
    </div>
    <div class="d-row"><span class="k">实时功率</span><span class="v" id="d-power">${c.power.toFixed(1)} W</span></div>
    <div class="d-row"><span class="k">工作电压</span><span class="v">5.0 V</span></div>
    <div class="d-row"><span class="k">电流</span><span class="v" id="d-current">${(c.power / 5).toFixed(2)} A</span></div>
    <div class="d-row"><span class="k">连接数</span><span class="v">${connCount}</span></div>`;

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

  // 控制区
  if (e.kind === 'load') {
    html += `<div class="d-section">🎮 调度控制</div>
      <div class="switch-row"><span>投切状态</span>
        <label class="switch"><input type="checkbox" id="d-on" ${c.state.on ? 'checked' : ''}><span class="slider"></span></label>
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
  const lvEl = document.getElementById('d-level');
  if (lvEl) lvEl.oninput = ev => {
    c.state.level = ev.target.value / 100;
    document.getElementById('d-level-val').textContent = ev.target.value + '%';
  };
  document.getElementById('d-del').onclick = () => removeComponent(c);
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

  for (const c of components) {
    const e = c.def.electric;
    const noise = 1 + (Math.random() - 0.5) * 0.04;
    if (e.kind === 'source') {
      c.power = c.state.on ? e.maxPower * c.state.level * noise : 0;
      gen += c.power;
    } else if (e.kind === 'load') {
      const ratio = e.pwm ? c.state.level : 1;
      c.power = c.state.on ? e.maxPower * ratio * noise : 0;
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

  const balance = gen - load - (battPower > 0 ? 0 : -battPower) + (battPower > 0 ? battPower : 0);
  document.getElementById('stat-gen').textContent = gen.toFixed(1) + ' W';
  document.getElementById('stat-load').textContent = load.toFixed(1) + ' W';
  document.getElementById('stat-batt').textContent =
    battPower > 0.05 ? `放电 ${battPower.toFixed(1)}W` : battPower < -0.05 ? `充电 ${(-battPower).toFixed(1)}W` : '待机';
  document.getElementById('stat-batt').style.color = battPower > 0.05 ? '#dc2626' : battPower < -0.05 ? '#16a34a' : '#c8dced';
  document.getElementById('stat-soc').textContent = batt ? batt.state.soc.toFixed(0) + '%' : '--%';
  const bus = gen + (battPower > 0 ? battPower : 0) - load;
  const busEl = document.getElementById('stat-bus');
  busEl.textContent = (bus >= 0 ? '+' : '') + bus.toFixed(1) + ' W';
  busEl.style.color = bus >= 0 ? '#dc2626' : '#16a34a';

  refreshDetailNumbers();
}

// ---------------- 保存 / 加载 ----------------
function saveScene(silent = false) {
  const data = {
    layoutVersion: 2,
    nextId,
    components: components.map(c => ({
      id: c.id, defId: c.defId, name: c.defId === 'custom' ? c.def.name : undefined,
      pos: c.group.position.toArray(), state: c.state
    })),
    connections: connections.map(c => ({
      aId: c.a.comp.id, aPort: c.a.comp.ports.indexOf(c.a.port),
      bId: c.b.comp.id, bPort: c.b.comp.ports.indexOf(c.b.port)
    }))
  };
  localStorage.setItem('vpp-twin-scene', JSON.stringify(data));
  if (!silent) toast('💾 场景已保存到本地');
}
function loadScene() {
  const raw = localStorage.getItem('vpp-twin-scene');
  if (!raw) return false;
  try {
    const data = JSON.parse(raw);
    const map = {};
    for (const cd of data.components) {
      const comp = addComponent(cd.defId, new THREE.Vector3(...cd.pos), cd.state, cd.name, true);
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
    pv: [[-8, -3.6]], wind: [[-8, 3.6]],
    gateway: [[-3, -2.8]], battery: [[-3, 3.6]], oled: [[-3, -5.4]],
    terminal: [[2, -3.2], [2, 3.2]],
    led: [[7.2, -5.1]], fan: [[7.2, -1.7]],
    relay: [[7.2, 1.7]], ev: [[7.2, 5.1]]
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

// 默认演示场景：源-网-荷-储 一套
function buildDefaultScene() {
  const pv = addComponent('pv', new THREE.Vector3(-8, 0, -3.6), null, null, true);
  const wind = addComponent('wind', new THREE.Vector3(-8, 0, 3.6), null, null, true);
  const gw = addComponent('gateway', new THREE.Vector3(-3, 0, -2.8), null, null, true);
  const t1 = addComponent('terminal', new THREE.Vector3(2, 0, -3.2), null, null, true);
  const t2 = addComponent('terminal', new THREE.Vector3(2, 0, 3.2), null, null, true);
  const batt = addComponent('battery', new THREE.Vector3(-3, 0, 3.6), null, null, true);
  const led = addComponent('led', new THREE.Vector3(7.2, 0, -5.1), { on: true, level: 0.8 }, null, true);
  const fan = addComponent('fan', new THREE.Vector3(7.2, 0, -1.7), { on: true, level: 0.6 }, null, true);
  const relay = addComponent('relay', new THREE.Vector3(7.2, 0, 1.7), null, null, true);
  const ev = addComponent('ev', new THREE.Vector3(7.2, 0, 5.1), null, null, true);
  const oled = addComponent('oled', new THREE.Vector3(-3, 0, -5.4), null, null, true);

  // 电力连接
  addConnection(pv, pv.ports[0], gw, gw.ports[0]);
  addConnection(wind, wind.ports[0], batt, batt.ports[1]);
  addConnection(batt, batt.ports[0], t2, t2.ports[0]);
  addConnection(t1, t1.ports[2], led, led.ports[0]);
  addConnection(t1, t1.ports[2], fan, fan.ports[0]);
  addConnection(t2, t2.ports[2], relay, relay.ports[0]);
  addConnection(t2, t2.ports[2], ev, ev.ports[0]);
  // 数据连接
  addConnection(gw, gw.ports[1], t1, t1.ports[1]);
  addConnection(gw, gw.ports[2], t2, t2.ports[1]);
  addConnection(gw, gw.ports[1], oled, oled.ports[0]);
  selectComponent(null);
  toast('👋 已加载演示场景，从彩色接口拖出连线即可连接设备！');
}

// ---------------- 顶栏按钮 & AI 弹窗 ----------------
document.getElementById('btn-view-home').onclick = resetView;
document.getElementById('btn-view-top').onclick = topView;
document.getElementById('btn-layout').onclick = () => {
  const old = localStorage.getItem('vpp-twin-scene');
  if (old) {
    try { localStorage.setItem('vpp-twin-scene-before-layout-v2', old); } catch {}
  }
  arrangeScene();
  saveScene(true);
  toast('已整理摆盘，设备、连线与运行状态均已保留');
};
document.getElementById('btn-save').onclick = () => saveScene();
document.getElementById('btn-clear').onclick = () => {
  [...components].forEach(removeComponent);
  localStorage.removeItem('vpp-twin-scene');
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

function animate() {
  requestAnimationFrame(animate);
  const dt = Math.min(clock.getDelta(), 0.05);

  // 组件动画（风机叶片 / 风扇 / 灯带亮度…）
  for (const c of components) {
    if (c.anim) c.anim(dt, c.state.on, c.state.level);
  }
  // 能量流粒子
  for (const conn of connections) {
    if (!conn.dots.length || !conn.curve) continue;
    const consumer = conn.a.port.userData.portType === 'power-in' ? conn.a.comp : conn.b.comp;
    const active = consumer.state.on && consumer.power > 0.05;
    for (const d of conn.dots) {
      d.mesh.visible = active;
      if (active) {
        d.t = (d.t + dt * 0.35) % 1;
        d.mesh.position.copy(conn.curve.getPoint(d.t));
      }
    }
  }

  // 功率模拟（每 0.5s 一次）
  simAcc += dt;
  if (simAcc > 0.5) { simulate(simAcc); simAcc = 0; }

  controls.update();
  renderer.render(scene, camera);
}

// ---------------- 启动 ----------------
function resizeViewport() {
  const width = Math.max(1, viewport.clientWidth);
  const height = Math.max(1, viewport.clientHeight);
  camera.aspect = width / height;
  camera.updateProjectionMatrix();
  renderer.setSize(width, height);
}
window.addEventListener('resize', resizeViewport);
new ResizeObserver(resizeViewport).observe(viewport);

if (!loadScene()) buildDefaultScene();
animate();
