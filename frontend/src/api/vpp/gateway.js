import request from '@/utils/request'

export function listGateways() {
  return request({ url: '/vpp/gateway/list', method: 'get' })
}
