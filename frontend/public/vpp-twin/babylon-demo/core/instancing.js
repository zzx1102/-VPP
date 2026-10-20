export function instanceBoxes(scene,source,count,positions){ const out=[]; for(let i=0;i<count;i++){ const x=source.createInstance(source.name+'-instance-'+i); x.position=positions[i]||BABYLON.Vector3.Zero(); out.push(x); } return out; }

