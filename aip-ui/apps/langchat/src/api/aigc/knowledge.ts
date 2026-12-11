import type { BaseEntity } from './_shared';

import { requestClient } from '#/api/request';

import { createCrudApi } from './_shared';

/**
 * 知识库实体。
 */
export interface AigcKnowledge extends BaseEntity {
  coverUrl?: string;
  description?: string;
  maxResults?: number;
  minScore?: number;
  name?: string;
  tags?: string;
  vectorModelId?: string;
  vectorStoreId?: string;
}

export const knowledgeApi = createCrudApi<AigcKnowledge>('/v1/aigc/knowledges');

/** 召回测试命中结果。 */
export interface KnowledgeRecallHit {
  content?: string;
  docsName?: string;
  knowledgeName?: string;
  score?: number;
}

/** 按问题验证知识库向量召回效果。 */
export function recallTestApi(
  id: string,
  data: { query: string; topK?: number },
) {
  return requestClient.post<KnowledgeRecallHit[]>(
    `/v1/aigc/knowledges/${id}/recall-test`,
    data,
  );
}
