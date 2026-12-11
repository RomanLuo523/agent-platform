import type { BaseEntity } from './_shared';

import { requestClient } from '#/api/request';

/**
 * 提示词模板实体（提示词库）。
 */
export interface AigcPrompt extends BaseEntity {
  content?: string;
  description?: string;
  name?: string;
}

const basePath = '/v1/aigc/prompts';

export const promptApi = {
  create: (data: Partial<AigcPrompt>) =>
    requestClient.post<boolean>(basePath, data),
  detail: (id: string) => requestClient.get<AigcPrompt>(`${basePath}/${id}`),
  list: () => requestClient.get<AigcPrompt[]>(basePath),
  remove: (id: string) => requestClient.delete<boolean>(`${basePath}/${id}`),
  update: (id: string, data: Partial<AigcPrompt>) =>
    requestClient.put<boolean>(`${basePath}/${id}`, data),
};

/** LLM 提示词优化（modelId 可空，后端兜底首个 TEXT2TEXT 模型）。生成较慢，单独放宽超时。 */
export function optimizePromptApi(data: { modelId?: string; prompt: string }) {
  return requestClient.post<{ modelName: string; optimized: string }>(
    `${basePath}/optimize`,
    data,
    { timeout: 120_000 },
  );
}
