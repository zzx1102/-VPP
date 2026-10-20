// ============================================================
// ����̨����������̨���塢���Ͳ����������塢�߲ۡ����߼ܵ�
// Χ������ɳ�̵װ岼�ã���ǿ��ʵ���ҹ���̨����Χ�������豸���塣
// ============================================================
import * as THREE from 'three'
import { pbr, glow } from './materials.js'

const BENCH_W = 22
const BENCH_D = 15

function addBox(group, w, h, d, x, y, z, material, { cast = false, receive = true } = {}) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material)
  mesh.position.set(x, y, z)
  mesh.castShadow = cast
  mesh.receiveShadow = receive
  group.add(mesh)
  return mesh
}

function addCyl(group, rTop, rBot, h, x, y, z, material, { cast = false, radial = 10 } = {}) {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(rTop, rBot, h, radial), material)
  mesh.position.set(x, y, z)
  mesh.castShadow = cast
  mesh.receiveShadow = true
  group.add(mesh)
  return mesh
}

function makeLabelSprite(text, color = '#9fd4ef') {
  const canvas = document.createElement('canvas')
  canvas.width = 512
  canvas.height = 96
  const ctx = canvas.getContext('2d')
  ctx.clearRect(0, 0, 512, 96)
  ctx.fillStyle = 'rgba(8, 28, 48, 0.72)'
  ctx.strokeStyle = 'rgba(79, 185, 221, 0.55)'
  ctx.lineWidth = 3
  roundRect(ctx, 8, 12, 496, 72, 12)
  ctx.fill()
  ctx.stroke()
  ctx.font = 'bold 36px "Microsoft YaHei", "PingFang SC", sans-serif'
  ctx.fillStyle = color
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(text, 256, 48)
  const tex = new THREE.CanvasTexture(canvas)
  tex.colorSpace = THREE.SRGBColorSpace
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: tex,
    transparent: true,
    depthWrite: false,
  }))
  sprite.scale.set(2.8, 0.52, 1)
  return sprite
}

function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.arcTo(x + w, y, x + w, y + h, r)
  ctx.arcTo(x + w, y + h, x, y + h, r)
  ctx.arcTo(x, y + h, x, y, r)
  ctx.arcTo(x, y, x + w, y, r)
  ctx.closePath()
}

function buildBackPanel(group, mats) {
  // ���ѱ��壺����̨�󷽵��� + �����߲�
  addBox(group, BENCH_W + 0.6, 3.2, 0.12, 0, 1.55, -BENCH_D / 2 - 0.28, mats.panel, { cast: true })
  addBox(group, BENCH_W + 0.8, 0.18, 0.22, 0, 0.12, -BENCH_D / 2 - 0.28, mats.darkMetal)
  addBox(group, BENCH_W + 0.8, 0.12, 0.18, 0, 3.12, -BENCH_D / 2 - 0.28, mats.aluminum)

  // ���������񣨷�����󣬰�ʾ�ɹ��أ�
  const peg = new THREE.InstancedMesh(
    new THREE.CircleGeometry(0.035, 8),
    new THREE.MeshBasicMaterial({ color: 0x2a6f8e, transparent: true, opacity: 0.55 }),
    14 * 6
  )
  peg.instanceMatrix.setUsage(THREE.StaticDrawUsage)
  const dummy = new THREE.Object3D()
  let i = 0
  for (let row = 0; row < 6; row++) {
    for (let col = 0; col < 14; col++) {
      dummy.position.set(-9.5 + col * 1.45, 0.7 + row * 0.42, -BENCH_D / 2 - 0.21)
      dummy.rotation.x = 0
      dummy.updateMatrix()
      peg.setMatrixAt(i++, dummy.matrix)
    }
  }
  peg.instanceMatrix.needsUpdate = true
  group.add(peg)

  // ��������ż�
  addBox(group, BENCH_W - 1.2, 0.08, 0.28, 0, 2.35, -BENCH_D / 2 - 0.08, mats.brushed)
  addBox(group, BENCH_W - 1.2, 0.05, 0.22, 0, 2.28, -BENCH_D / 2 - 0.08, mats.darkMetal)

  // �ż��Ｘ��Ԥ���ߣ�װ�Σ�
  const cableColors = [0xc0392b, 0x1f6fb5, 0xd4a017, 0x2ecc71]
  for (let c = 0; c < 4; c++) {
    const cable = new THREE.Mesh(
      new THREE.CylinderGeometry(0.022, 0.022, BENCH_W - 2.4, 6),
      new THREE.MeshStandardMaterial({ color: cableColors[c], roughness: 0.55, metalness: 0.15 })
    )
    cable.rotation.z = Math.PI / 2
    cable.position.set(0, 2.32, -BENCH_D / 2 - 0.02 + c * 0.04)
    group.add(cable)
  }
}

function buildLegsAndSkirt(group, mats) {
  // ��ȹ���Ľ�������̧��ɳ�̡�̨��С�
  addBox(group, BENCH_W + 0.5, 0.9, 0.14, 0, -0.72, BENCH_D / 2 + 0.05, mats.darkMetal)
  addBox(group, BENCH_W + 0.5, 0.9, 0.14, 0, -0.72, -BENCH_D / 2 - 0.05, mats.darkMetal)
  addBox(group, 0.14, 0.9, BENCH_D, -BENCH_W / 2 - 0.05, -0.72, 0, mats.darkMetal)
  addBox(group, 0.14, 0.9, BENCH_D, BENCH_W / 2 + 0.05, -0.72, 0, mats.darkMetal)

  const posts = [
    [-BENCH_W / 2 - 0.15, -BENCH_D / 2 - 0.15],
    [BENCH_W / 2 + 0.15, -BENCH_D / 2 - 0.15],
    [-BENCH_W / 2 - 0.15, BENCH_D / 2 + 0.15],
    [BENCH_W / 2 + 0.15, BENCH_D / 2 + 0.15],
  ]
  for (const [x, z] of posts) {
    addBox(group, 0.22, 3.4, 0.22, x, 1.3, z, mats.aluminum, { cast: true })
    // �������۸߹���
    addBox(group, 0.04, 3.2, 0.04, x + 0.1, 1.3, z + 0.1, mats.accent)
  }

  // ����������Ϸ���
  addBox(group, BENCH_W + 0.5, 0.14, 0.14, 0, 2.95, -BENCH_D / 2 - 0.15, mats.aluminum)
}

function buildOverheadRail(group, mats) {
  // �����ƹ� + ���ε�
  addBox(group, BENCH_W - 2, 0.08, 0.16, 0, 3.45, -1.2, mats.darkMetal)
  addBox(group, BENCH_W - 2, 0.08, 0.16, 0, 3.45, 2.4, mats.darkMetal)

  for (const z of [-1.2, 2.4]) {
    const lamp = new THREE.Mesh(
      new THREE.BoxGeometry(BENCH_W - 3.2, 0.06, 0.28),
      glow(0xe8f4ff, 0xb8dfff, 1.4)
    )
    lamp.position.set(0, 3.38, z)
    group.add(lamp)
  }

  // �ƹ����⣨��Ͷ����Ӱ��ֻ�����գ�
  const soft = new THREE.PointLight(0xcfeaff, 0.55, 28, 2)
  soft.position.set(0, 3.2, 0.5)
  group.add(soft)
}

function buildSideShelf(group, mats, side = -1) {
  const x = side * (BENCH_W / 2 + 1.15)
  // ����
  addBox(group, 1.6, 0.1, 4.2, x, 0.55, -2.2, mats.panel, { cast: true })
  addBox(group, 1.6, 0.1, 4.2, x, 1.35, -2.2, mats.panel, { cast: true })
  addBox(group, 1.5, 1.9, 0.08, x, 1.0, -4.25, mats.darkMetal)
  addBox(group, 0.08, 1.9, 4.2, x - side * 0.76, 1.0, -2.2, mats.darkMetal)

  // ������ / �Ǳ���
  const boxes = [
    { y: 0.72, z: -3.4, color: 0xc45c26, w: 0.7, h: 0.28, d: 0.45 },
    { y: 0.72, z: -2.5, color: 0x2d6a4f, w: 0.55, h: 0.28, d: 0.4 },
    { y: 1.52, z: -3.2, color: 0x1d3557, w: 0.8, h: 0.22, d: 0.5 },
    { y: 1.52, z: -2.3, color: 0x457b9d, w: 0.5, h: 0.22, d: 0.35 },
  ]
  for (const b of boxes) {
    addBox(group, b.w, b.h, b.d, x, b.y, b.z, pbr(b.color, 'plastic'), { cast: true })
  }

  // �߾�
  const spool = new THREE.Mesh(
    new THREE.TorusGeometry(0.22, 0.08, 8, 16),
    pbr(0xb91c1c, 'rubber')
  )
  spool.position.set(x, 0.85, -1.5)
  spool.rotation.x = Math.PI / 2
  spool.castShadow = true
  group.add(spool)

  // ���ָʾ��
  addCyl(group, 0.04, 0.04, 0.04, x, 1.92, -4.15, glow(0x22c55e, 0x22c55e, 1.8), { cast: false, radial: 8 })
}

function buildFrontTray(group, mats) {
  // ̨��ǰ���߲����Դ�Ų�
  addBox(group, BENCH_W - 1.5, 0.12, 0.35, 0, 0.08, BENCH_D / 2 - 0.35, mats.brushed)
  addBox(group, BENCH_W - 2, 0.06, 0.22, 0, 0.16, BENCH_D / 2 - 0.35, mats.darkMetal)

  // �Ų屾��
  addBox(group, 3.2, 0.18, 0.32, -5.5, 0.28, BENCH_D / 2 - 0.35, mats.plastic, { cast: true })
  for (let i = 0; i < 5; i++) {
    addBox(group, 0.28, 0.04, 0.18, -6.7 + i * 0.55, 0.38, BENCH_D / 2 - 0.35, mats.darkMetal)
  }
  addCyl(group, 0.035, 0.035, 0.05, -4.1, 0.4, BENCH_D / 2 - 0.35, glow(0xf59e0b, 0xf59e0b, 1.2), { radial: 8 })
}

function buildZoneMarkers(group) {
  const zones = [
    { text: '�����', x: -7.5, color: '#5ec8e0' },
    { text: '�����봢��', x: -1.1, color: '#7eb8e8' },
    { text: '�ն˸���', x: 6.4, color: '#4fd0b8' },
  ]
  for (const z of zones) {
    const sprite = makeLabelSprite(z.text, z.color)
    sprite.position.set(z.x, 0.42, -BENCH_D / 2 + 0.85)
    group.add(sprite)
  }
}

function buildCornerInstruments(group, mats) {
  // ��ǰ�ǣ�����ʾ����/�Ǳ�̨
  const x = -BENCH_W / 2 + 1.4
  const z = BENCH_D / 2 - 1.6
  addBox(group, 1.4, 0.7, 0.9, x, 0.45, z, mats.panel, { cast: true })
  addBox(group, 1.1, 0.45, 0.08, x, 0.72, z - 0.35, glow(0x0a1628, 0x38bdf8, 0.55))
  // ��ť
  for (let i = 0; i < 3; i++) {
    addCyl(group, 0.05, 0.05, 0.06, x - 0.35 + i * 0.3, 0.82, z + 0.2, mats.aluminum, { radial: 8 })
  }

  // ��ǰ�ǣ�С�������
  const rx = BENCH_W / 2 - 1.5
  addBox(group, 1.2, 1.1, 0.45, rx, 0.65, z, mats.darkMetal, { cast: true })
  addBox(group, 0.9, 0.7, 0.04, rx, 0.7, z + 0.24, mats.panel)
  for (let i = 0; i < 4; i++) {
    addBox(group, 0.7, 0.06, 0.03, rx, 0.95 - i * 0.14, z + 0.27, pbr(0x334155, 'matte'))
  }
  addCyl(group, 0.04, 0.04, 0.04, rx + 0.35, 1.12, z + 0.24, glow(0x22c55e, 0x22c55e, 2), { radial: 8 })
}

export function createWorkbench() {
  const group = new THREE.Group()
  group.name = 'workbench'

  const mats = {
    panel: pbr(0x1a3348, 'paintedMetal'),
    darkMetal: pbr(0x122536, 'darkMetal'),
    aluminum: pbr(0x8aa4b5, 'brushed'),
    brushed: pbr(0x5b7388, 'brushed'),
    plastic: pbr(0x1e293b, 'plastic'),
    accent: glow(0x4eb9dd, 0x4eb9dd, 0.85),
  }

  buildLegsAndSkirt(group, mats)
  buildBackPanel(group, mats)
  buildOverheadRail(group, mats)
  buildSideShelf(group, mats, -1)
  buildSideShelf(group, mats, 1)
  buildFrontTray(group, mats)
  buildZoneMarkers(group)
  buildCornerInstruments(group, mats)

  // ̨���Ե΢������������ǰ��
  const edgeGlow = glow(0x1a3a52, 0x38bdf8, 0.35)
  const frontGlow = addBox(group, BENCH_W - 0.4, 0.03, 0.06, 0, 0.02, BENCH_D / 2 - 0.02, edgeGlow)
  const backGlow = addBox(group, BENCH_W - 0.4, 0.03, 0.06, 0, 0.02, -BENCH_D / 2 + 0.02, edgeGlow)

  return {
    group,
    update(dt) {
      const pulse = 0.28 + Math.sin(performance.now() * 0.0012) * 0.12
      if (frontGlow.material) frontGlow.material.emissiveIntensity = pulse
      if (backGlow.material) backGlow.material.emissiveIntensity = pulse
    },
    dispose() {
      group.traverse(obj => {
        if (obj.geometry) obj.geometry.dispose()
        if (obj.material) {
          if (Array.isArray(obj.material)) obj.material.forEach(m => m.dispose())
          else {
            obj.material.map?.dispose()
            obj.material.dispose()
          }
        }
      })
    },
  }
}
