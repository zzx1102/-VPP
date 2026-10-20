import * as THREE from 'three'

const mats = new Map()
function material(color, opts = {}) {
  const key = `${color}-${JSON.stringify(opts)}`
  if (!mats.has(key)) mats.set(key, new THREE.MeshStandardMaterial({ color, roughness: 0.52, metalness: 0.12, ...opts }))
  return mats.get(key)
}
function box(w, h, d, color, position, opts = {}) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material(color, opts))
  mesh.position.set(...position); mesh.castShadow = true; mesh.receiveShadow = true
  return mesh
}
function cyl(radius, height, color, position, opts = {}) {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius * 1.04, height, 20), material(color, opts))
  mesh.position.set(...position); mesh.castShadow = true; mesh.receiveShadow = true
  return mesh
}
function label(text, scale = [2, .42, 1]) {
  const canvas = document.createElement('canvas'); canvas.width = 512; canvas.height = 112
  const ctx = canvas.getContext('2d'); ctx.fillStyle = 'rgba(11,28,40,.92)'; ctx.roundRect(8, 8, 496, 96, 18); ctx.fill()
  ctx.strokeStyle = '#4ee0ae'; ctx.lineWidth = 3; ctx.stroke(); ctx.fillStyle = '#eafff6'; ctx.font = 'bold 34px Microsoft YaHei'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(text, 256, 56, 460)
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({ map: new THREE.CanvasTexture(canvas), depthTest: false, transparent: true })); sprite.scale.set(...scale); return sprite
}
function beam(from, to, color = 0x6ed9bb, radius = .025) {
  const a = new THREE.Vector3(...from), b = new THREE.Vector3(...to), delta = b.clone().sub(a)
  const mesh = cyl(radius, delta.length(), color, [0, 0, 0], { metalness: .5, roughness: .3 }); mesh.position.copy(a.clone().add(b).multiplyScalar(.5)); mesh.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), delta.normalize()); return mesh
}

function greenhouse(x, name) {
  const root = new THREE.Group(); root.name = name
  const frame = material(0xc6d8d1, { metalness: .6, roughness: .28 })
  const roof = material(0x8fe0c1, { transparent: true, opacity: .15, depthWrite: false, side: THREE.DoubleSide })
  const body = new THREE.Group()
  const halfW = 2.25, halfL = 4.9
  const roofPoints = []
  for (let i = 0; i <= 24; i++) { const px = -halfW + i * halfW * 2 / 24; roofPoints.push(new THREE.Vector3(px, .35 + 2.1 * Math.sqrt(Math.max(0, 1 - (px / halfW) ** 2)), 0)) }
  for (const z of [-halfL, -halfL / 2, 0, halfL / 2, halfL]) {
    body.add(new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(roofPoints.map(p => new THREE.Vector3(p.x, p.y, z))), 38, .035, 6), frame))
  }
  body.add(new THREE.Mesh(new THREE.PlaneGeometry(4.35, 9.8), roof)); body.children.at(-1).rotation.x = -Math.PI / 2; body.children.at(-1).position.y = .35
  for (const px of [-halfW, halfW]) body.add(beam([px, .3, 0], [px, 2.05, 0], 0xc6d8d1, .045))
  for (const bedX of [-1.25, 0, 1.25]) {
    body.add(box(.68, .14, 8.4, 0x8e6e3e, [bedX, .15, 0])); body.add(box(.6, .06, 8.15, 0x453a27, [bedX, .26, 0]))
    for (let z = -3.5; z <= 3.5; z += .72) { body.add(cyl(.09, .2, 0x3da86b, [bedX, .42, z])); body.add(new THREE.Mesh(new THREE.SphereGeometry(.14, 8, 6), material(0x55be77))) ; body.children.at(-1).position.set(bedX, .55, z) }
  }
  root.add(body); const tag = label(name, [1.8, .38, 1]); tag.position.set(0, 2.72, -4.3); root.add(tag); root.position.set(x, 0, -.7)
  const rack = new THREE.Group(); rack.name = `${name}-vertical-rack`
  for (let level = 0; level < 3; level++) { rack.add(box(1.35, .08, .65, 0x8ba49b, [0, .52 + level * .38, 0])); for (let i = -2; i <= 2; i++) { const plant = new THREE.Mesh(new THREE.SphereGeometry(.11, 8, 6), material(0x54bb79)); plant.position.set(i * .23, .64 + level * .38, 0); rack.add(plant) } }
  rack.position.set(0, 0, 1.4); root.add(rack)
  return { root, rack, update(sim) { const growth = .86 + Math.sin(sim.time * .05) * .08; rack.scale.y = growth } }
}

function solarArray() {
  const root = new THREE.Group(); root.name = 'distributed-pv'
  for (let row = 0; row < 2; row++) for (let col = 0; col < 5; col++) { const panel = box(1.05, .04, .62, 0x145b85, [-4.8 + col * 1.14, .75, -6.75 + row * .76], { metalness: .4, roughness: .2 }); panel.rotation.x = -.24; root.add(panel) }
  root.add(label('分布式光伏阵列', [2.2, .42, 1])); root.children.at(-1).position.set(-2, 1.7, -6.45)
  return { root, update(sim) { const daylight = Math.max(0, Math.sin(sim.dayPhase * Math.PI * 2)); root.children.forEach(child => { if (child.material?.emissiveIntensity !== undefined) child.material.emissiveIntensity = daylight * .25 }) } }
}

function powerFlow(from, to) {
  const root = new THREE.Group(); const a = new THREE.Vector3(...from), b = new THREE.Vector3(...to); const curve = new THREE.LineCurve3(a, b)
  const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(curve.getPoints(18)), new THREE.LineBasicMaterial({ color: 0x2e70ae, transparent: true, opacity: .62 })); root.add(line)
  const dots = [0, .33, .66].map(offset => { const dot = new THREE.Mesh(new THREE.SphereGeometry(.075, 10, 8), new THREE.MeshBasicMaterial({ color: 0x43a9e8 })); dot.userData.offset = offset; root.add(dot); return dot })
  return { root, update(sim, dt) { const flow = sim.power.generation > sim.power.load ? 1 : .55; line.material.opacity = .3 + flow * .45; dots.forEach(dot => { dot.userData.offset = (dot.userData.offset + dt * (.12 + flow * .18)) % 1; dot.position.copy(curve.getPoint(dot.userData.offset)); dot.material.color.setHex(sim.alarm ? 0xef6b55 : sim.power.batteryMode === '充电' ? 0x54d39f : 0x43a9e8) }) } }
}

function facility(name, position, color = 0x416d78, size = [2.1, 1.1, 1.6]) {
  const root = new THREE.Group(); root.name = name; root.position.set(...position); root.add(box(...size, color, [0, size[1] / 2, 0], { metalness: .25, roughness: .4 })); root.add(box(size[0] * .66, size[1] * .36, .03, 0x122a3a, [0, size[1] * .56, size[2] / 2 + .02])); const tag = label(name, [1.9, .38, 1]); tag.position.set(0, size[1] + .4, 0); root.add(tag); return { root }
}

function powerHub() {
  const root = new THREE.Group(); root.name = 'power-hub'; root.position.set(-8.5, 0, 6.55)
  const battery = facility('储能电池舱', [0, 0, 0], 0x345c68, [1.8, 1, 1.5]); const room = facility('微电网配电室', [2.7, 0, 0], 0x536a76, [2, 1.25, 1.55]); const control = facility('虚拟电厂集控中心', [5.6, 0, 0], 0x2b5870, [2.4, 1.35, 1.65]); root.add(battery.root, room.root, control.root)
  const glow = new THREE.Mesh(new THREE.BoxGeometry(.18, .32, .03), material(0x39f0a9, { emissive: 0x39f0a9, emissiveIntensity: 1.4 })); glow.position.set(5.6, .72, .85); root.add(glow)
  return { root, battery: battery.root, control: control.root, update(sim) { glow.material.emissiveIntensity = sim.alarm ? 2.6 : 1.2 + Math.sin(sim.time * 2) * .25 } }
}

function roadNetwork() {
  const root = new THREE.Group(); root.name = 'maintenance-roads'; const roadMat = material(0x79868a, { roughness: .85 });
  for (const [x, z, w, d] of [[-10, 0, 1.0, 15], [-3.5, 0, 1.0, 15], [3.5, 0, 1.0, 15], [10, 0, 1.0, 15], [0, -5.1, 20, 1.0], [-7, 5.1, 6, 1.0], [-.5, 5.1, 1.0, 1.0], [7, 5.1, 6, 1.0]]) root.add(box(w, .035, d, roadMat, [x, .025, z]))
  for (let x = -9; x <= 9; x += 2) { const stripe = box(.75, .04, .045, 0xdde7db, [x, .06, -5.1]); root.add(stripe) }
  return { root }
}

function vehicle(name, path, color) {
  const root = new THREE.Group(); root.name = name; const body = box(.72, .3, 1.05, color, [0, .35, 0], { metalness: .4, roughness: .35 }); root.add(body); root.add(cyl(.11, .12, 0x111827, [-.26, .12, -.36])); root.add(cyl(.11, .12, 0x111827, [.26, .12, -.36])); root.add(cyl(.11, .12, 0x111827, [-.26, .12, .36])); root.add(cyl(.11, .12, 0x111827, [.26, .12, .36])); const lamp = new THREE.Mesh(new THREE.SphereGeometry(.06, 10, 8), material(0x86f7cc, { emissive: 0x39f0a9, emissiveIntensity: 1.2 })); lamp.position.set(0, .52, -.44); root.add(lamp)
  return { root, update(sim) { const t = (sim.time * .035 + (name === '电力运维巡检车' ? .45 : 0)) % 1; const segment = Math.floor(t * (path.length - 1)); const local = t * (path.length - 1) - segment; const a = new THREE.Vector3(...path[segment]), b = new THREE.Vector3(...path[Math.min(segment + 1, path.length - 1)]); root.position.copy(a.lerp(b, local)); root.lookAt(b.x, root.position.y, b.z); lamp.material.emissiveIntensity = sim.alarm ? 2.4 : 1.1 } }
}

function transplantArm() {
  const root = new THREE.Group(); root.name = 'transplant-arm'; root.position.set(-7.2, .25, 1.7); const base = cyl(.35, .18, 0x416d78, [0, .1, 0]); const column = box(.14, 1.15, .14, 0xcbd8d2, [0, .7, 0]); const arm = box(.9, .13, .13, 0x8ccdb2, [.35, 1.18, 0]); const claw = box(.18, .08, .24, 0x4a8aa0, [.82, 1.08, 0]); root.add(base, column, arm, claw)
  return { root, arm, claw, update(sim) { const stage = sim.transplant.stage; const p = sim.transplant.stageTime; arm.position.y = stage === 2 ? 1.42 : stage === 3 ? 1.08 : 1.18; arm.rotation.z = stage === 1 ? -.34 : stage === 2 ? .12 : stage === 3 ? .32 : 0; claw.scale.x = stage === 1 ? .7 : stage === 3 ? 1.16 : .9; claw.position.y = arm.position.y - .1 + Math.sin(p * 3) * .015 } }
}

export function createSiteModels() {
  const root = new THREE.Group(); root.name = 'smart-greenhouse-base'
  const entities = []
  const register = (item, meta) => { const entity = { root: item.root, ...meta }; item.root.traverse(node => { node.userData.entity = entity }); entities.push(entity); return entity }
  const greenhouses = [-7, 0, 7].map((x, i) => greenhouse(x, ['育苗温室', '叶菜温室', '果蔬温室'][i])); greenhouses.forEach(item => root.add(item.root));
  const road = roadNetwork(); root.add(road.root); const pv = solarArray(); root.add(pv.root); const hub = powerHub(); root.add(hub.root)
  const flows = [powerFlow([-2.5, .98, -6.35], [-8.5, 1.0, 6.55]), powerFlow([-2.9, 1.0, 6.55], [-7, 1.0, -3]), powerFlow([-2.9, 1.0, 6.55], [0, 1.0, -3]), powerFlow([-2.9, 1.0, 6.55], [7, 1.0, -3])]; flows.forEach(flow => root.add(flow.root))
  const storage = facility('育苗仓储中心', [1.8, 0, 6.55], 0x526b72, [2.4, 1.35, 1.7]); const water = facility('水肥一体化处理站', [5.8, 0, 6.55], 0x3c7980, [2.2, 1.2, 1.7]); root.add(storage.root, water.root)
  const arm = transplantArm(); arm.root.position.set(-7.2, .25, 1.0); root.add(arm.root)
  const inspection = vehicle('园区巡检小车', [[-9, .1, -5.1], [9, .1, -5.1], [9, .1, 5.1], [-9, .1, 5.1], [-9, .1, -5.1]], 0x4cc49b); const powerCar = vehicle('电力运维巡检车', [[-9, .1, -5.1], [9, .1, -5.1], [9, .1, -5.1], [-9, .1, -5.1]], 0x3480c1); root.add(inspection.root, powerCar.root)
  greenhouses.forEach((item, i) => register(item, { id: `greenhouse-${i}`, type: 'greenhouse', name: item.root.name, category: '农业工序', metrics: ['温度 24.6 ℃', '湿度 68%', 'CO₂ 720 ppm', '土壤 42%'] }))
  register(storage, { id: 'nursery-storage', type: 'storage', name: '育苗仓储中心', category: '农业设施', metrics: ['苗盘 1,280 盘', '环境 23.8 ℃', '库存在线'] })
  register(water, { id: 'water-fertilizer', type: 'water', name: '水肥一体化处理站', category: '农业设施', metrics: ['流量 8.2 m³/h', 'EC 1.42 mS/cm', '水箱 78%'] })
  register(pv, { id: 'pv-array', type: 'pv', name: '分布式光伏阵列', category: '电力设备', metrics: ['装机 180 kWp', '跟随日照发电', '并网在线'] })
  register(hub, { id: 'energy-hub', type: 'energy', name: '储能与配电枢纽', category: '电力设备', metrics: ['储能 SOC 72%', '微网在线', '备用可用'] })
  register(arm, { id: 'transplant-arm', type: 'robot', name: '移栽机械臂', category: '农业工序', metrics: ['阶段 等待', '夹爪 已复位', '作业节拍 13 s'] })
  register(inspection, { id: 'inspection-car', type: 'vehicle', name: '园区巡检小车', category: '巡检运维', metrics: ['自动巡航', '跟车间距 2.6 m', '电量 86%'] })
  register(powerCar, { id: 'power-car', type: 'vehicle', name: '电力运维巡检车', category: '巡检运维', metrics: ['配电优先', '路线在线', '电量 91%'] })
  const focus = [greenhouses[1].root, arm.root, water.root, hub.control, pv.root]
  return { root, entities, focus, update(sim, dt) { greenhouses.forEach(item => item.update(sim)); pv.update(sim); hub.update(sim); arm.update(sim); inspection.update(sim); powerCar.update(sim); flows.forEach(flow => flow.update(sim, dt)) } }
}
