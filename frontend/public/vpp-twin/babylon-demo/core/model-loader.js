export async function loadGLB(scene,rootUrl,fileName,onProgress){ if(!BABYLON.SceneLoader) return null; return BABYLON.SceneLoader.ImportMeshAsync(null,rootUrl,fileName,scene,e=>{ if(e.lengthComputable&&onProgress) onProgress(e.loaded/e.total); }); }
export function loadHDREnvironment(scene,url){ try{ const env=BABYLON.CubeTexture.CreateFromPrefilteredData(url,scene); scene.environmentTexture=env; return env; }catch(e){ return null; } }

