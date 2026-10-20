import { setupLighting } from './lighting.js';
import { setupPostFX } from './postfx.js';
import { OrbitController } from './orbit-controls.js';
import { CameraPresets } from './camera-presets.js';
import { BenchScene } from '../scenes/BenchScene.js';
import { ParkScene } from '../scenes/ParkScene.js';

export class SceneManager {
  constructor(renderer, options = {}) {
    this.renderer = renderer;
    this.scene = renderer.scene;
    this.lights = setupLighting(this.scene);
    this.orbit = new OrbitController(this.scene);
    setupPostFX(this.scene, this.orbit.camera);
    this.presets = new CameraPresets(this.orbit);
    this.options = options;
    this.current = null;
    this.currentName = '';
  }

  switchTo(name) {
    if (this.current) this.current.dispose();
    this.currentName = name;
    this.current = name === 'park'
      ? new ParkScene(this.scene, this.lights.shadows, this.options)
      : new BenchScene(this.scene, this.lights.shadows);
    this.current.build();
    this.presets.go(name === 'park' ? 'overview' : 'bench');
    this.orbit.reset(name === 'park' ? new BABYLON.Vector3(0, 2, 0) : new BABYLON.Vector3(0, 1, 0));
    return this.current;
  }

  dispose() {
    this.presets.dispose();
    if (this.current) this.current.dispose();
    this.orbit.dispose();
    this.scene.dispose();
  }
}

