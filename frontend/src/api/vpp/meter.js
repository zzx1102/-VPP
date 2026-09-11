/** VPP API - 户号资源 */
import request from '@/utils/request'

export function listMeter(query) {
  return request({ url: '/vpp/meter/list', method: 'get', params: query })
}

/** 下拉用：固定 /options，避免与 /{id} 冲突 */
export function meterOptions(query) {
  return request({ url: '/vpp/meter/options', method: 'get', params: query || {} })
}

export function getMeter(meterId) {
  return request({ url: '/vpp/meter/' + meterId, method: 'get' })
}

export function addMeter(data) {
  return request({ url: '/vpp/meter', method: 'post', data })
}

export function updateMeter(data) {
  return request({ url: '/vpp/meter', method: 'put', data })
}

export function delMeter(meterId) {
  return request({ url: '/vpp/meter/' + meterId, method: 'delete' })
}

export function exportMeter(query) {
  return request({ url: '/vpp/meter/export', method: 'post', params: query, responseType: 'blob' })
}
