import { pbr, glass, emissive } from '../core/materials.js';
import { cast } from '../core/lighting.js';
import { loadGLB } from '../core/model-loader.js';

const V = (x, y, z) => new BABYLON.Vector3(x, y, z);

export class ParkScene {
  constructor(scene, shadows, { onData = () => {}, onPickDevice = () => {} } = {}) {
    this.scene = scene;
    this.shadows = shadows;
    this.onData = onData;
    this.onPickDevice = onPickDevice;
    this.root = new BABYLON.TransformNode('ParkScene', scene);
    this.animations = [];
    this.instancingSources = [];
    this.state = {
      greenhouse: { temperature: 24, humidity: 68, co2: 650, soil: 54 },
      power: { pv: 118, load: 76, soc: 62 },
      fault: false,
    };
  }

  material(name, color, metallic = 0.4, roughness = 0.4) { return pbr(this.scene, name, color, metallic, roughness); }

  track(mesh, kind) {
    mesh.parent = this.root;
    mesh.metadata = { park: true, kind, data: this.state };
    return mesh;
  }

  box(name, position, size, material, kind) {
    const mesh = BABYLON.MeshBuilder.CreateBox(name, size, this.scene);
    mesh.position.copyFrom(position);
    mesh.material = material;
    this.track(mesh, kind || name);
    cast(this.shadows, mesh);
    return mesh;
  }

  build() {
    const ground = this.material('园区地面', '#3a4a44', 0.04, 0.95);
    const road = this.material('运维道路', '#2b353c', 0.08, 0.85);
    const frame = this.material('温室骨架', '#d5e0df', 0.85, 0.22);
    const steel = this.material('设备钢构', '#6d7f88', 0.85, 0.28);
    const dark = this.material('设备深灰', '#1f2b33', 0.7, 0.4);
    const glassMat = glass(this.scene);
    const pvMat = emissive(this.scene, '光伏蓝', '#2a86c9');
    const orangeMat = emissive(this.scene, '电力橙', '#ff7b28');
    const cropMat = emissive(this.scene, '作物绿', '#63d67b');

    this.box('园区地面', V(0, -0.4, 0), { width: 46, depth: 32, height: 0.6 }, ground, '园区地面');
    for (let z = -12; z <= 12; z += 6) this.box('运维道路', V(3, 0.02, z), { width: 42, depth: 1.8, height: 0.05 }, road, '田间运维道路');
    for (let x = -16; x <= 16; x += 8) this.box('运维道路', V(x, 0.03, 0), { width: 1.8, depth: 28, height: 0.05 }, road, '田间运维道路');

    this.buildGreenhouses(frame, glassMat, cropMat, orangeMat);
    this.buildStations(steel, dark, orangeMat);
    this.buildPower(pvMat);
    this.buildWindTurbine(steel, pvMat);
    this.buildSunShafts();
    this.loadPresetAsset();

    this.tickObserver = this.scene.onBeforeRenderObservable.add(() => this.tick());
    return this;
  }

  buildSunShafts() {
    try {
      const camera = this.scene.activeCamera;
      if (!camera) return;
      const sunMesh = BABYLON.MeshBuilder.CreateSphere('太阳光源体', { diameter: 6, segments: 12 }, this.scene);
      sunMesh.position.set(14, 16, -16);
      sunMesh.material = emissive(this.scene, '太阳发光', '#fff2d0');
      sunMesh.isPickable = false;
      sunMesh.parent = this.root;
      const shafts = new BABYLON.VolumetricLightScatteringPostProcess('greenhouse-godrays', camera, 0.6, this.scene, 40);
      shafts.mesh = sunMesh;
      shafts.exposure = 0.22;
      shafts.decay = 0.968;
      shafts.weight = 0.42;
      shafts.density = 0.94;
      this.sunShafts = shafts;
    } catch (error) {
      console.warn('volumetric light unavailable', error);
    }
  }

  async loadPresetAsset() {
    const asset = globalThis.VPP_PARK_GLB;
    if (!asset || !BABYLON.SceneLoader) return;
    try {
      const slash = asset.lastIndexOf('/');
      const root = slash >= 0 ? asset.slice(0, slash + 1) : './';
      const file = slash >= 0 ? asset.slice(slash + 1) : asset;
      const result = await loadGLB(this.scene, root, file);
      for (const node of result.meshes || []) { node.parent = this.root; node.isPickable = true; }
    } catch (error) {
      console.warn('ParkScene GLB asset unavailable', error);
    }
  }

  buildGreenhouses(frame, glassMat, cropMat, orangeMat) {
    const near = BABYLON.MeshBuilder.CreateBox('温室单元', { width: 10.8, depth: 5.4, height: 3.6 }, this.scene);
    near.material = glassMat;
    near.position.set(-7, 2, -9);
    const far = BABYLON.MeshBuilder.CreateBox('温室低模', { width: 10.4, depth: 5, height: 3.4 }, this.scene);
    far.material = glassMat;
    far.isVisible = false;
    near.addLODLevel(34, far);
    this.instancingSources.push(near, far);
    for (let i = 0; i < 4; i++) {
      const z = -9 + i * 6;
      const shell = i === 0 ? near : near.createInstance('温室单元-' + i);
      shell.position.set(-7, 2, z);
      this.track(shell, '连片智能玻璃温室');
      for (const x of [-11, -7, -3]) {
        this.box('温室立柱', V(x, 0.1, z - 2.55), { width: 0.14, depth: 0.14, height: 4 }, frame, '温室骨架');
        this.box('温室立柱', V(x, 0.1, z + 2.55), { width: 0.14, depth: 0.14, height: 4 }, frame, '温室骨架');
      }
      const curtain = this.box('遮阳帘', V(-7, 3.6, z), { width: 10, depth: 0.06, height: 2.4 }, orangeMat, '遮阳帘');
      this.animations.push({ type: 'shade', mesh: curtain, phase: i * 0.5 });
      for (let j = 0; j < 16; j++) {
        const plant = BABYLON.MeshBuilder.CreateCylinder('育苗植株', { height: 1.1, diameter: 0.3 }, this.scene);
        plant.position.set(-10 + (j % 8) * 0.85, 0.58, z - 1.6 + Math.floor(j / 8) * 3.2);
        plant.material = cropMat;
        plant.parent = this.root;
        plant.isPickable = false;
      }
    }
    this.armPivot = new BABYLON.TransformNode('移栽机械臂', this.scene);
    this.armPivot.position.set(-7, 0.6, -9);
    this.armPivot.parent = this.root;
    const base = BABYLON.MeshBuilder.CreateBox('机械臂底座', { width: 1.4, depth: 1.4, height: 0.7 }, this.scene);
    base.position.set(-7, 0.45, -9);
    base.material = this.material('机械臂钢构', '#8d9aa1', 0.9, 0.25);
    this.track(base, '移栽机械臂');
    const arm = BABYLON.MeshBuilder.CreateBox('机械臂连杆', { width: 0.28, depth: 0.28, height: 3.2 }, this.scene);
    arm.material = orangeMat;
    arm.position.set(0, 1.6, 0);
    this.track(arm, '移栽机械臂');
    arm.parent = this.armPivot;
    this.animations.push({ type: 'arm', pivot: this.armPivot });
  }

  buildStations(steel, dark, orangeMat) {
    this.storage = this.box('储能电池舱', V(11, 1.7, -5), { width: 4.6, depth: 4, height: 3.2 }, this.material('储能舱体', '#2f9d68', 0.72, 0.28), '储能电池舱');
    this.box('育苗仓储中心', V(9, 2.1, 8), { width: 7, depth: 5.4, height: 4.2 }, steel, '育苗仓储中心');
    this.box('水肥一体化处理站', V(1, 1.5, 11), { width: 5, depth: 4, height: 3 }, dark, '水肥一体化处理站');
    this.pumpLight = this.box('水肥泵指示灯', V(1, 3.2, 9), { width: 0.34, depth: 0.34, height: 0.34 }, orangeMat, '水肥泵');
    this.box('微电网配电室', V(16, 1.6, 0), { width: 4.4, depth: 4.4, height: 3.2 }, dark, '微电网配电室');
    this.box('虚拟电厂集控中心', V(15, 2.5, 8), { width: 6.4, depth: 5.4, height: 5 }, steel, '虚拟电厂集控中心');
    this.box('集控调度屏', V(15, 3.4, 5.2), { width: 3.4, depth: 0.14, height: 1.3 }, emissive(this.scene, '集控屏', '#227fa7'), '虚拟电厂集控调度屏');
    this.fan = this.box('通风风机', V(-1, 2.3, -3), { width: 0.28, depth: 1.7, height: 1.7 }, orangeMat, '通风风机');
    this.animations.push({ type: 'fan', mesh: this.fan });
    this.alarmBeacon = this.box('声光告警灯', V(16, 3.6, 0), { width: 0.45, depth: 0.45, height: 0.45 }, emissive(this.scene, '告警红', '#f04450'), '声光告警');
    this.animations.push({ type: 'alarm', mesh: this.alarmBeacon });
  }

  buildPower(pvMat) {
    for (let i = 0; i < 12; i++) {
      const panel = this.box('棚顶光伏阵列', V(-1 + (i % 6) * 2.2, 4.5, -12 + Math.floor(i / 6) * 4.5), { width: 1.95, depth: 3.2, height: 0.1 }, pvMat, '分布式光伏阵列');
      panel.rotation.x = -0.3;
    }
    const line = this.box('微电网输电线', V(6, 0.16, -4), { width: 22, depth: 0.09, height: 0.09 }, emissive(this.scene, '电流橙', '#ff8a34'), '微电网输电线');
    this.animations.push({ type: 'power', mesh: line });
  }

  buildWindTurbine(steel, pvMat) {
    this.box('风力发电机塔筒', V(19, 3.2, -10), { width: 0.55, depth: 0.55, height: 6.4 }, steel, '风力发电机');
    this.blades = new BABYLON.TransformNode('风机叶片组', this.scene);
    this.blades.position.set(19, 6.4, -10);
    this.blades.parent = this.root;
    for (let i = 0; i < 3; i++) {
      const blade = BABYLON.MeshBuilder.CreateBox('风机叶片', { width: 0.2, depth: 2.9, height: 0.12 }, this.scene);
      blade.material = pvMat;
      blade.parent = this.blades;
      blade.position.set(0, 1.3, 0);
      blade.rotation.x = i * (Math.PI * 2) / 3;
    }
    this.animations.push({ type: 'wind', node: this.blades });
  }

  tick() {
    const t = performance.now() / 1000;
    for (const anim of this.animations) {
      if (anim.type === 'wind') anim.node.rotation.z = t * 1.6;
      else if (anim.type === 'fan') anim.mesh.rotation.z = t * 2.6;
      else if (anim.type === 'power') anim.mesh.material.emissiveColor = BABYLON.Color3.FromHexString(Math.floor(t * 8) % 2 ? '#ff9b48' : '#ff6a26');
      else if (anim.type === 'shade') anim.mesh.position.y = 3.2 + Math.sin(t * 0.6 + anim.phase) * 0.5;
      else if (anim.type === 'alarm') anim.mesh.isVisible = Boolean(this.state.fault) && Math.floor(t * 5) % 2 === 0;
      else if (anim.type === 'arm') {
        const phase = (t % 12) / 12;
        const pivot = anim.pivot;
        pivot.rotation.z = phase < 0.2 ? 0 : phase < 0.4 ? -0.7 : phase < 0.7 ? 0.5 : phase < 0.85 ? 0.2 : 0;
        pivot.position.y = 0.6 + (phase > 0.35 && phase < 0.5 ? 0.8 * Math.sin((phase - 0.35) * 20) : 0);
      }
    }
    if (this.storage) {
      const soc = Math.max(0, Math.min(100, Number(this.state.power.soc) || 0));
      this.storage.material.albedoColor = BABYLON.Color3.Lerp(
        BABYLON.Color3.FromHexString('#c94b4b'),
        BABYLON.Color3.FromHexString('#36c982'),
        soc / 100,
      );
    }
    this.onData(this.state);
  }

  applyData(data) {
    if (!data) return;
    this.state = {
      greenhouse: { ...this.state.greenhouse, ...(data.greenhouse || {}) },
      power: { ...this.state.power, ...(data.power || {}) },
      fault: Boolean(data.fault),
    };
  }

  dispose() {
    if (this.tickObserver) this.scene.onBeforeRenderObservable.remove(this.tickObserver);
    if (this.sunShafts) this.sunShafts.dispose(this.sunShafts.mesh);
    this.root.dispose();
    for (const source of this.instancingSources) source.dispose();
  }
}
