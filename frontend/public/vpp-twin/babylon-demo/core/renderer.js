export class Renderer {
  static async create(canvas){ const r=new Renderer(canvas); if(BABYLON.WebGPUEngine){ try{ const gpu=new BABYLON.WebGPUEngine(canvas,{antialias:true,adaptToDeviceRatio:true}); await gpu.initAsync(); r.engine=gpu; r.mode='WebGPU'; r.scene=new BABYLON.Scene(gpu); r.configure(); return r; }catch(e){} } r.mode='WebGL fallback'; r.configure(); return r; }
  constructor(canvas){ this.canvas=canvas; this.engine=new BABYLON.Engine(canvas,true,{preserveDrawingBuffer:true,stencil:true,adaptToDeviceRatio:true}); this.mode='WebGL fallback'; this.scene=new BABYLON.Scene(this.engine); this.configure(); }
  configure(){ this.scene.clearColor=new BABYLON.Color4(0.025,0.035,0.05,1); this.scene.imageProcessingConfiguration.toneMappingEnabled=true; this.scene.imageProcessingConfiguration.toneMappingType=BABYLON.ImageProcessingConfiguration.TONEMAPPING_ACES; this.scene.imageProcessingConfiguration.exposure=1.08; }
  run(){ this.engine.runRenderLoop(()=>this.scene.render()); addEventListener('resize',()=>this.engine.resize()); }
  dispose(){ this.engine.stopRenderLoop(); this.scene.dispose(); this.engine.dispose(); }
}

