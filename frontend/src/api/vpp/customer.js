/** VPP API - 聚合用户 */
import request from '@/utils/request'

export function listCustomer(query) {
  return request({ url: '/vpp/customer/list', method: 'get', params: query })
}

export function getCustomer(customerId) {
  return request({ url: '/vpp/customer/' + customerId, method: 'get' })
}

export function addCustomer(data) {
  return request({ url: '/vpp/customer', method: 'post', data })
}

export function updateCustomer(data) {
  return request({ url: '/vpp/customer', method: 'put', data })
}

export function delCustomer(customerId) {
  return request({ url: '/vpp/customer/' + customerId, method: 'delete' })
}

export function customerOptions() {
  return request({ url: '/vpp/customer/options', method: 'get' })
}
