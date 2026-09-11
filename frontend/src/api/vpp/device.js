/** VPP API - device ledger (meter 1:N) */
import request from '@/utils/request'

export function listDevice(query) {
  return request({ url: '/vpp/device/list', method: 'get', params: query })
}

export function getDevice(deviceId) {
  return request({ url: '/vpp/device/' + deviceId, method: 'get' })
}

export function listDeviceByMeter(meterId) {
  return request({ url: '/vpp/device/byMeter/' + meterId, method: 'get' })
}

export function addDevice(data) {
  return request({ url: '/vpp/device', method: 'post', data })
}

export function updateDevice(data) {
  return request({ url: '/vpp/device', method: 'put', data })
}

export function delDevice(deviceId) {
  return request({ url: '/vpp/device/' + deviceId, method: 'delete' })
}

/** Seed first device from meter summary fields */
export function seedDeviceFromMeter(meterId) {
  return request({ url: '/vpp/device/seed/' + meterId, method: 'post' })
}
