import type { BaseEntity } from './_shared';

import { requestClient } from '#/api/request';

import { createCrudApi } from './_shared';

/**
 * 模型实体。
 */
export interface AigcModelConfig {
  /** 向量模型输出维度。 */
  dimension?: number;
  /** 不同供应商、模型类型的差异化配置。 */
  [key: string]: unknown;
}

export interface AigcModel extends BaseEntity {
  apiKey?: string;
  baseUrl?: string;
  billingType?: string;
  configJson?: AigcModelConfig;
  endpoint?: string;
  inputPrice?: number;
  maxToken?: number;
  model?: string;
  name?: string;
  outputPrice?: number;
  provider?: string;
  secretKey?: string;
  temperature?: number;
  timeout?: number;
  timesPrice?: number;
  topP?: number;
  type?: string;
}

export const modelApi = createCrudApi<AigcModel>('/v1/aigc/models');

/** 按模型配置拉取厂商官方模型代号列表（失败返回空数组）。 */
export function fetchRemoteModelCatalogApi(id: string) {
  return requestClient.get<string[]>(`/v1/aigc/models/${id}/remote-catalog`);
}

/** 模型连通性测试结果。 */
export interface ModelConnectionTestResult {
  latencyMs?: number;
  message?: string;
  success: boolean;
}

/** 用给定模型配置发起一次连通性测试。 */
export function testConnectionApi(data: {
  apiKey?: string;
  baseUrl?: string;
  model?: string;
  provider?: string;
  type?: string;
}) {
  return requestClient.post<ModelConnectionTestResult>(
    '/v1/aigc/models/test-connection',
    data,
  );
}
