import {
  getRequestClientAuthHeaders,
  resolveRequestClientUrl,
} from '#/api/request';
import { requestClient } from '#/api/request';

import type { BaseEntity } from './_shared';

/** 工作流定义实体。 */
export interface AigcWorkflow extends BaseEntity {
  /** 画布类型：0=工作流 1=对话流。 */
  flowMode?: number;
  definitionJson?: string;
  description?: string;
  name?: string;
  publishedDefinitionJson?: string;
  status?: 'DISABLED' | 'DRAFT' | 'PUBLISHED';
  version?: number;
  versionNote?: string;
}

/** 工作流运行记录。 */
export interface AigcWorkflowRun extends BaseEntity {
  duration?: number;
  errorMessage?: string;
  id: string;
  status?: 'FAILED' | 'RUNNING' | 'SUCCESS';
  totalTokens?: number;
  triggerType?: 'AGENT' | 'TEST';
  workflowId: string;
}

/** 节点参数声明。 */
export interface WorkflowParamDef {
  defaultValue?: unknown;
  description?: string;
  name: string;
  paramType?: string;
  required?: boolean;
  upstreamRef?: string;
}

/** 节点目录项。 */
export interface NodeCatalogItem {
  category: string;
  enabled: boolean;
  inputParams: WorkflowParamDef[];
  label: string;
  outputParams: WorkflowParamDef[];
  type: string;
}

/** 画布节点（WorkflowDefinition.nodes 元素的可编辑形态）。 */
export interface WorkflowNode {
  description?: string;
  errorPolicy?: Record<string, unknown>;
  id: string;
  inputParams?: WorkflowParamDef[];
  name?: string;
  outputParams?: WorkflowParamDef[];
  type: string;
  // 类型专属配置平铺存储（LLM 的 modelId/systemPrompt 等由后端多态反序列化承载）
  [key: string]: unknown;
}

/** 画布连线。 */
export interface WorkflowEdge {
  from: string;
  sourcePort?: string;
  to: string;
}

/** 画布定义（WorkflowDefinition 序列化形态）。 */
export interface WorkflowDefinition {
  description?: string;
  edges: WorkflowEdge[];
  id?: string;
  name?: string;
  nodes: WorkflowNode[];
}

/** 校验问题。 */
export interface WorkflowValidationIssue {
  level: 'ERROR' | 'WARNING';
  message: string;
  nodeId?: string;
}

export const workflowApi = {
  catalog: () => requestClient.get<NodeCatalogItem[]>('/v1/workflow/catalog'),
  create: (payload: { description?: string; flowMode?: string; name: string }) =>
    requestClient.post<AigcWorkflow>('/v1/workflow', payload),
  detail: (id: string) => requestClient.get<AigcWorkflow>(`/v1/workflow/${id}`),
  list: () => requestClient.get<AigcWorkflow[]>('/v1/workflow'),
  publish: (
    id: string,
    payload: { action: 'DISABLE' | 'PUBLISH'; versionNote?: string },
  ) => requestClient.put<{ status: string; version: number }>(
    `/v1/workflow/${id}/publish`,
    payload,
  ),
  remove: (id: string) => requestClient.delete<boolean>(`/v1/workflow/${id}`),
  runs: (id: string) =>
    requestClient.get<AigcWorkflowRun[]>(`/v1/workflow/${id}/runs`),
  update: (id: string, payload: Partial<AigcWorkflow>) =>
    requestClient.put<boolean>(`/v1/workflow/${id}`, payload),
  validate: (id: string) =>
    requestClient.post<{
      errors: WorkflowValidationIssue[];
      warnings: WorkflowValidationIssue[];
    }>(`/v1/workflow/${id}/validate`),
};

/**
 * 试运行 SSE：POST /v1/workflow/{id}/run，返回逐行解析的异步迭代器。
 * 消费方式与聊天流一致（fetch + ReadableStream）。
 */
export async function runWorkflowStream(
  id: string,
  inputs: Record<string, unknown>,
  onEvent: (event: Record<string, unknown>) => void,
  signal?: AbortSignal,
  stopAtNodeId?: string,
) {
  const response = await fetch(
    resolveRequestClientUrl(`/v1/workflow/${id}/run`),
    {
      body: JSON.stringify({ inputs, stopAtNodeId }),
      headers: {
        ...getRequestClientAuthHeaders(),
        'Content-Type': 'application/json',
      },
      method: 'POST',
      signal,
    },
  );
  if (!response.ok || !response.body) {
    const errorText = await response.text().catch(() => '');
    throw new Error(errorText || `workflow run failed: HTTP ${response.status}`);
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let separator = buffer.indexOf('\n\n');
    while (separator >= 0) {
      const block = buffer.slice(0, separator);
      buffer = buffer.slice(separator + 2);
      let eventName = '';
      let dataRaw = '';
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          dataRaw = line.slice(5).trim();
        }
      }
      if (dataRaw) {
        try {
          const parsed = JSON.parse(dataRaw) as Record<string, unknown>;
          // 事件类型并入对象，消费方按 event 字段分发
          onEvent({ ...parsed, event: eventName || String(parsed.event || '') });
        } catch {
          // 忽略无法解析的块
        }
      }
      separator = buffer.indexOf('\n\n');
    }
  }
}
