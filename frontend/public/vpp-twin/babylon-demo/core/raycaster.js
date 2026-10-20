export class Raycaster { constructor(scene,onPick){ this.scene=scene; this.onPick=onPick; this.obs=scene.onPointerObservable.add(i=>{ if(i.type!==BABYLON.PointerEventTypes.POINTERPICK)return; const p=i.pickInfo; if(p?.hit&&p.pickedMesh) onPick(p.pickedMesh,p.pickedPoint); }); } dispose(){ this.scene.onPointerObservable.remove(this.obs); } }

