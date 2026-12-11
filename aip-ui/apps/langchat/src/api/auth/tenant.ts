import { requestClient } from '#/api/request';

export interface AigcTenant {
  id?: string;
  name?: string;
  status?: number;
  remark?: string;
}

export const tenantApi = {
  create: (data: Partial<AigcTenant>) =>
    requestClient.post<boolean>('/v1/tenants', data),
  list: () => requestClient.get<AigcTenant[]>('/v1/tenants'),
  remove: (id: string) => requestClient.delete<boolean>(`/v1/tenants/${id}`),
  update: (id: string, data: Partial<AigcTenant>) =>
    requestClient.put<boolean>(`/v1/tenants/${id}`, data),
};
