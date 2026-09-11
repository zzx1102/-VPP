/** VPP API - 收益测算 */
import request from '@/utils/request'

export function listSettle(query) {
  return request({ url: '/vpp/settle/list', method: 'get', params: query })
}

export function generateSettle(planId) {
  return request({ url: '/vpp/settle/generate/' + planId, method: 'post' })
}
