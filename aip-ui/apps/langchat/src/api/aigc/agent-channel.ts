import type { BaseEntity } from './_shared';

import { requestClient } from '#/api/request';

/**
 * Agent 发布渠道实体（批次④）。
 */
export interface AigcAgentChannel extends BaseEntity {
  agentId?: string;
  bindError?: string;
  bindStatus?: string;
  channelType?: string;
  configJson?: string;
  enabled?: number;
}

/** 支持的渠道类型（与后端 AgentChannelTypes.SUPPORTED 对齐；API 渠道为既有能力，不落表）。 */
export const AGENT_CHANNEL_TYPES = [
  'FEISHU',
  'WECOM',
  'WECHAT_MP',
  'WECHAT_MINI',
  'WECHAT_KF',
] as const;

export type AgentChannelType = (typeof AGENT_CHANNEL_TYPES)[number];

export function listAgentChannelsApi(agentId: string) {
  return requestClient.get<AigcAgentChannel[]>('/v1/agent-channel', {
    params: { agentId },
  });
}

/** 创建/更新渠道配置（后端按 agentId+channelType 唯一定位）。 */
export function saveAgentChannelApi(payload: Partial<AigcAgentChannel>) {
  return requestClient.post<AigcAgentChannel>('/v1/agent-channel', payload);
}

export function removeAgentChannelApi(id: string) {
  return requestClient.delete<boolean>(`/v1/agent-channel/${id}`);
}

/** 校验渠道凭证（真实换取厂商 token），返回更新后的绑定状态。 */
export function verifyAgentChannelApi(id: string) {
  return requestClient.post<AigcAgentChannel>(`/v1/agent-channel/${id}/verify`);
}
