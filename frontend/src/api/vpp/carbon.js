/** VPP API - 碳排放中和 */
import request from '@/utils/request'

export function getCarbonSummary(query) {
  return request({ url: '/vpp/carbon/summary', method: 'get', params: query })
}
