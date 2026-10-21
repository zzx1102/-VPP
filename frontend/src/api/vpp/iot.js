import request from '@/utils/request'

/** Publish RGB color command to ESP32 via MQTT (topic vpp/cmd). */
export function dispatchRgb(color) {
  return request({
    url: '/iot/dispatch/rgb',
    method: 'post',
    data: { color }
  })
}
