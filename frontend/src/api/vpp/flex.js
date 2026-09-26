/** VPP API - 可调能力申报 */
import request from '@/utils/request'

export function listFlex(query) {
  return request({ url: '/vpp/flex/list', method: 'get', params: query })
}

export function getFlex(id) {
  return request({ url: '/vpp/flex/' + id, method: 'get' })
}

/** 单日曲线叠加：仅已提交申报的上下调；草稿/撤回后为空 */
export function getSubmittedFlexCurve(query) {
  return request({ url: '/vpp/flex/submittedCurve', method: 'get', params: query })
}

export function saveFlex(data) {
  return request({ url: '/vpp/flex', method: 'post', data })
}

export function submitFlex(id) {
  return request({ url: '/vpp/flex/submit/' + id, method: 'put' })
}

export function withdrawFlex(id) {
  return request({ url: '/vpp/flex/withdraw/' + id, method: 'put' })
}

export function delFlex(id) {
  return request({ url: '/vpp/flex/' + id, method: 'delete' })
}
