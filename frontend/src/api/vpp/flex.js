/** VPP API - 可调能力申报 */
import request from '@/utils/request'

export function listFlex(query) {
  return request({ url: '/vpp/flex/list', method: 'get', params: query })
}

export function getFlex(id) {
  return request({ url: '/vpp/flex/' + id, method: 'get' })
}

export function saveFlex(data) {
  return request({ url: '/vpp/flex', method: 'post', data })
}

export function submitFlex(id) {
  return request({ url: '/vpp/flex/submit/' + id, method: 'put' })
}

export function delFlex(id) {
  return request({ url: '/vpp/flex/' + id, method: 'delete' })
}
