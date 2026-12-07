import request from '@/api/request'

/**
 * 微服务集群治理中心 API（网关本地聚合接口 /api/governance/**）
 */

/**
 * 获取集群全景监控数据（Eureka 实例拓扑、网关流量统计、Resilience4j 熔断器、链路追踪流）
 */
export const getGovernanceOverview = () => request.get('/governance/overview')

/**
 * 触发 Resilience4j 熔断降级演练
 * @param {boolean} simulateFailure true=注入下游 503 故障触发熔断，false=正常探测
 */
export const triggerCircuitDrill = (simulateFailure = false) =>
  request.post('/governance/circuit-drill', null, {
    params: { simulateFailure }
  })
