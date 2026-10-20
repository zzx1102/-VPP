import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'

export function createSiteInteraction({ renderer, camera, scene, root, onSelect, onFocus, onManualControl }) {
  const controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true; controls.dampingFactor = .075; controls.enablePan = true; controls.minDistance = 8; controls.maxDistance = 48; controls.maxPolarAngle = 1.42; controls.minPolarAngle = .2; controls.target.set(0, .4, 0); controls.update()
  controls.addEventListener('start', () => onManualControl?.())
  const raycaster = new THREE.Raycaster(); const pointer = new THREE.Vector2(); let hovered = null
  const pick = event => { const rect = renderer.domElement.getBoundingClientRect(); pointer.x = ((event.clientX - rect.left) / rect.width) * 2 - 1; pointer.y = -((event.clientY - rect.top) / rect.height) * 2 + 1; raycaster.setFromCamera(pointer, camera); const hits = raycaster.intersectObjects(root.children, true); return hits.find(hit => hit.object.userData.entity)?.object.userData.entity || null }
  renderer.domElement.addEventListener('pointermove', event => { hovered = pick(event); renderer.domElement.style.cursor = hovered ? 'pointer' : 'grab' })
  renderer.domElement.addEventListener('click', event => { const entity = pick(event); onSelect?.(entity); if (entity) onFocus?.(entity) })
  renderer.domElement.addEventListener('dblclick', event => { const entity = pick(event); if (entity) onFocus?.(entity) })
  return {
    controls,
    focus(entity, duration = .8) {
      if (!entity) return
      const target = entity.root?.position?.clone() || new THREE.Vector3()
      const offset = new THREE.Vector3(5.8, 4.2, 6.8)
      const fromPos = camera.position.clone(); const fromTarget = controls.target.clone(); let t = 0
      const tick = dt => { t = Math.min(1, t + dt / duration); const k = t * t * (3 - 2 * t); camera.position.lerpVectors(fromPos, target.clone().add(offset), k); controls.target.lerpVectors(fromTarget, target, k); return t >= 1 }
      this._focusTick = tick
    },
    update(dt) { if (this._focusTick?.(dt)) this._focusTick = null; controls.update() },
  }
}
