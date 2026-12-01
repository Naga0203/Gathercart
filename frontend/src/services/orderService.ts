import apiClient from './api';
import type { ApiResponse } from '../types/api';
import type { CancelOrderPayload, Order } from '../types/order';

const ORDERS_UPDATED_EVENT = 'gathercart:orders-updated';

const notifyOrdersUpdated = () => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event(ORDERS_UPDATED_EVENT));
  }
};

export const orderService = {
  checkout: async (): Promise<Order> => {
    const res = await apiClient.post<ApiResponse<Order>>('/orders/checkout');
    if (!res.data.data) {
      throw new Error(res.data.message || 'Failed to checkout');
    }
    notifyOrdersUpdated();
    return res.data.data;
  },

  getUserOrders: async (): Promise<Order[]> => {
    const res = await apiClient.get<ApiResponse<Order[]>>('/orders');
    return res.data.data || [];
  },

  getOrderById: async (id: number | string): Promise<Order> => {
    const res = await apiClient.get<ApiResponse<Order>>(`/orders/${id}`);
    if (!res.data.data) {
      throw new Error(res.data.message || 'Order not found');
    }
    return res.data.data;
  },

  cancelOrder: async (id: number | string, payload?: CancelOrderPayload): Promise<Order> => {
    const res = await apiClient.post<ApiResponse<Order>>(`/orders/${id}/cancel`, payload || {});
    if (!res.data.data) {
      throw new Error(res.data.message || 'Failed to cancel order');
    }
    notifyOrdersUpdated();
    return res.data.data;
  },

  submitUtrPayment: async (id: number | string, utrReference: string): Promise<Order> => {
    const res = await apiClient.post<ApiResponse<Order>>(`/orders/${id}/pay`, { utrReference });
    if (!res.data.data) {
      throw new Error(res.data.message || 'Failed to verify UTR payment');
    }
    notifyOrdersUpdated();
    return res.data.data;
  },

  onOrdersUpdated: (callback: () => void) => {
    if (typeof window === 'undefined') return () => {};
    window.addEventListener(ORDERS_UPDATED_EVENT, callback);
    return () => window.removeEventListener(ORDERS_UPDATED_EVENT, callback);
  },
};

