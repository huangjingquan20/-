import { ref } from 'vue';
import { request } from './api';

export const pendingAlertsCount = ref(0);

export async function refreshPendingAlerts() {
  try {
    const data = await request('/admin/alerts/pending-count');
    pendingAlertsCount.value = Number(data?.pendingCount || 0);
  } catch {
    // 忽略静默刷新异常
  }
}
