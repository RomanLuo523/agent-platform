import type { BaseEntity } from './_shared';

import { requestClient } from '#/api/request';

/**
 * 插件实体（一组 HTTP API 工具，供画布插件节点执行）。
 */
export interface AigcPlugin extends BaseEntity {
  description?: string;
  iconUrl?: string;
  name?: string;
  /** 工具列表 JSON（name/description/method/path/parameters）。 */
  toolsJson?: string;
}

const basePath = '/v1/plugin';

export const pluginApi = {
  create: (data: Partial<AigcPlugin>) =>
    requestClient.post<AigcPlugin>(basePath, data),
  detail: (id: string) => requestClient.get<AigcPlugin>(`${basePath}/${id}`),
  importOpenApi: (data: { name: string; openApiJson: unknown }) =>
    requestClient.post<AigcPlugin>(`${basePath}/import`, data),
  list: () => requestClient.get<AigcPlugin[]>(basePath),
  remove: (id: string) =>
    requestClient.delete<boolean>(`${basePath}/${id}`),
  update: (id: string, data: Partial<AigcPlugin>) =>
    requestClient.put<boolean>(`${basePath}/${id}`, data),
};

/** 插件被引用处（agents 当前恒为空）。 */
export interface PluginUsage {
  agents: { id: string; name: string }[];
  workflows: { id: string; name: string }[];
}

/** 查询插件被哪些工作流/智能体引用。 */
export function pluginUsageApi(id: string) {
  return requestClient.get<PluginUsage>(`/v1/aigc/plugins/${id}/usage`);
}
