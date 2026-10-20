export class CameraPresets {
  constructor(orbit){ this.orbit=orbit; this.timer=null; this.running=false; this.items={ overview:{target:[0,2,0],alpha:-1.05,beta:1.05,radius:40}, greenhouse:{target:[-7,2,-3],alpha:-1.55,beta:1.16,radius:15}, power:{target:[8,2,-2],alpha:-2.1,beta:1.05,radius:17}, control:{target:[14,3,6],alpha:-2.55,beta:1.12,radius:13} }; }
  go(name){ const p=this.items[name]||this.items.overview; const c=this.orbit.camera; c.alpha=p.alpha; c.beta=p.beta; c.radius=p.radius; c.setTarget(new BABYLON.Vector3(p.target[0],p.target[1],p.target[2])); }
  start(){ if(this.running)return; this.running=true; const names=Object.keys(this.items); let i=0; this.go('overview'); this.timer=setInterval(()=>this.go(names[i++%names.length]),6500); }
  stop(){ this.running=false; if(this.timer)clearInterval(this.timer); this.timer=null; }
  dispose(){ this.stop(); }
}
