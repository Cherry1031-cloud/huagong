export const INVENTORY_BIZ_LABELS: Record<string, string> = {
  STOCK_IN: '入库',
  STOCK_OUT: '出库',
  SALES_DELIVERY: '销售出库',
  SALES_RETURN: '销售退货',
  PURCHASE_RETURN: '采购退货',
  STOCK_TRANSFER: '库存调拨',
  STOCKTAKE: '库存盘点'
};

export function inventoryBizLabel(code?: string | null) {
  if (!code) return '-';
  return INVENTORY_BIZ_LABELS[code] || '其他';
}

export const CONTRACT_CHANGE_LABELS: Record<string, string> = {
  FROM_QUOTATION: '报价转合同',
  REOPEN: '重新打开'
};

export function contractChangeLabel(code?: string | null) {
  if (!code) return '-';
  return CONTRACT_CHANGE_LABELS[code] || code;
}
