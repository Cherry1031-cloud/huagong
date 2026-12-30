import { localStg } from '@/utils/storage';
import { request } from '../request';

export interface PageResult<T> {
  records: T[];
  total: number;
  current: number;
  size: number;
}

export interface RoleRef {
  id: string;
  code: string;
  name: string;
}

export interface UserView {
  id: string;
  username: string;
  realName: string | null;
  nickname: string | null;
  phone: string | null;
  email: string | null;
  deptId: string | null;
  deptName: string | null;
  postId: string | null;
  postName: string | null;
  status: number;
  roles: RoleRef[];
  companyIds: string[];
  employeeId: string | null;
  employeeNo: string | null;
  employeeName: string | null;
  createdAt: string;
}

export interface UserQuery {
  current: number;
  size: number;
  keyword?: string;
  status?: number;
  deptId?: string;
}

export interface UserPayload {
  username?: string;
  password?: string;
  realName?: string | null;
  nickname?: string | null;
  phone?: string | null;
  email?: string | null;
  deptId?: string | null;
  postId?: string | null;
  status?: number;
  roleIds?: string[];
  companyIds?: string[];
}

export interface DeptNode {
  id: string;
  parentId: string;
  name: string;
  code: string;
  leader: string | null;
  phone: string | null;
  sort: number;
  status: number;
  children: DeptNode[];
}

export interface Post {
  id: string;
  code: string;
  name: string;
  sort: number;
  status: number;
}

export interface Role {
  id: string;
  code: string;
  name: string;
  dataScope: string;
  sort: number;
  status: number;
  remark: string | null;
}

export interface RolePayload {
  code: string;
  name: string;
  dataScope: string;
  sort?: number;
  status?: number;
  remark?: string | null;
}

export interface MenuNode {
  id: string;
  parentId: string;
  routeName: string;
  title: string;
  type: string;
  path: string;
  component: string;
  redirect: string | null;
  permission: string | null;
  icon: string | null;
  sort: number;
  visible: number;
  keepAlive: number;
  constant: number;
  status: number;
  children?: MenuNode[];
}

export function fetchUserPage(params: UserQuery) {
  return request<PageResult<UserView>>({ url: '/system/users', method: 'get', params });
}

export function fetchUser(id: string) {
  return request<UserView>({ url: `/system/users/${id}` });
}

export function createUser(data: UserPayload) {
  return request<string>({ url: '/system/users', method: 'post', data });
}

export function updateUser(id: string, data: UserPayload) {
  return request<void>({ url: `/system/users/${id}`, method: 'put', data });
}

export function deleteUser(id: string) {
  return request<void>({ url: `/system/users/${id}`, method: 'delete' });
}

export function updateUserStatus(id: string, status: number) {
  return request<void>({ url: `/system/users/${id}/status`, method: 'put', data: { status } });
}

export function resetUserPassword(id: string, password: string) {
  return request<void>({ url: `/system/users/${id}/password`, method: 'put', data: { password } });
}

/** Clear a user's two-factor enrollment (lost device recovery) */
export function resetUserMfa(id: string) {
  return request<void>({ url: `/system/users/${id}/mfa`, method: 'delete' });
}

export function fetchDeptTree() {
  return request<DeptNode[]>({ url: '/system/depts/tree' });
}

export function fetchDeptOptions() {
  return request<DeptNode[]>({ url: '/system/depts/options', method: 'get' });
}

export interface OptionItem {
  id: string;
  code: string | null;
  name: string;
}

export function fetchCustomerOptions() {
  return request<OptionItem[]>({ url: '/crm/customers/options', method: 'get' });
}

export function fetchSupplierOptions() {
  return request<OptionItem[]>({ url: '/purchase/suppliers/options', method: 'get' });
}

export function fetchPosts() {
  return request<Post[]>({ url: '/system/posts' });
}

export function fetchRolePage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<Role>>({ url: '/system/roles', method: 'get', params });
}

export function fetchAllRoles() {
  return request<Role[]>({ url: '/system/roles/all' });
}

export function createRole(data: RolePayload) {
  return request<string>({ url: '/system/roles', method: 'post', data });
}

export function updateRole(id: string, data: RolePayload) {
  return request<void>({ url: `/system/roles/${id}`, method: 'put', data });
}

export function deleteRole(id: string) {
  return request<void>({ url: `/system/roles/${id}`, method: 'delete' });
}

export function fetchMenuTree() {
  return request<MenuNode[]>({ url: '/system/menus/tree' });
}

/** Menu tree constrained to the current workspace, used when assigning role permissions. */
export function fetchRoleMenuTree(tenantId?: string) {
  return request<MenuNode[]>({ url: '/system/roles/menu-tree', params: { tenantId } });
}

export interface DeptPayload {
  parentId: string;
  name: string;
  code: string;
  leader?: string | null;
  phone?: string | null;
  sort?: number;
  status?: number;
}

export function createDept(data: DeptPayload) {
  return request<string>({ url: '/system/depts', method: 'post', data });
}

export function updateDept(id: string, data: DeptPayload) {
  return request<void>({ url: `/system/depts/${id}`, method: 'put', data });
}

export function deleteDept(id: string) {
  return request<void>({ url: `/system/depts/${id}`, method: 'delete' });
}

export interface DictType {
  id: string;
  type: string;
  name: string;
  status: number;
  remark: string | null;
}

export interface DictItem {
  id: string;
  type: string;
  label: string;
  value: string;
  sort: number;
  color: string | null;
  status: number;
  remark: string | null;
}

export function fetchDictTypePage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<DictType>>({ url: '/system/dict-types', method: 'get', params });
}

export function fetchAllDictTypes() {
  return request<DictType[]>({ url: '/system/dict-types/all' });
}

export function createDictType(data: { type: string; name: string; status?: number; remark?: string | null }) {
  return request<string>({ url: '/system/dict-types', method: 'post', data });
}

export function updateDictType(
  id: string,
  data: { type: string; name: string; status?: number; remark?: string | null }
) {
  return request<void>({ url: `/system/dict-types/${id}`, method: 'put', data });
}

export function deleteDictType(id: string) {
  return request<void>({ url: `/system/dict-types/${id}`, method: 'delete' });
}

export function fetchDictItems(type: string) {
  return request<DictItem[]>({ url: '/system/dict-items', method: 'get', params: { type } });
}

export function createDictItem(data: {
  type: string;
  label: string;
  value: string;
  sort?: number;
  color?: string | null;
  status?: number;
  remark?: string | null;
}) {
  return request<string>({ url: '/system/dict-items', method: 'post', data });
}

export function updateDictItem(
  id: string,
  data: {
    type: string;
    label: string;
    value: string;
    sort?: number;
    color?: string | null;
    status?: number;
    remark?: string | null;
  }
) {
  return request<void>({ url: `/system/dict-items/${id}`, method: 'put', data });
}

export function deleteDictItem(id: string) {
  return request<void>({ url: `/system/dict-items/${id}`, method: 'delete' });
}

export interface AuditLog {
  id: string;
  module: string;
  action: string;
  method: string | null;
  path: string | null;
  targetId: string | null;
  beforeJson: string | null;
  afterJson: string | null;
  operatorId: string | null;
  operatorName: string | null;
  ip: string | null;
  ua: string | null;
  createdAt: string;
}

export interface LoginLog {
  id: string;
  username: string;
  ip: string | null;
  ua: string | null;
  success: number;
  message: string | null;
  createdAt: string;
}

export function fetchAuditLogs(params: {
  current: number;
  size: number;
  module?: string;
  action?: string;
  operatorId?: string;
  start?: string;
  end?: string;
}) {
  return request<PageResult<AuditLog>>({ url: '/system/audit-logs', method: 'get', params });
}

export function fetchLoginLogs(params: {
  current: number;
  size: number;
  username?: string;
  success?: number;
  start?: string;
  end?: string;
}) {
  return request<PageResult<LoginLog>>({ url: '/system/login-logs', method: 'get', params });
}

export interface RoleDetail extends Role {
  menuIds: string[];
  deptIds: string[];
  companyIds: string[];
}

export function fetchRoleDetail(id: string) {
  return request<RoleDetail>({ url: `/system/roles/${id}` });
}

export function assignRoleMenus(id: string, ids: string[]) {
  return request<void>({ url: `/system/roles/${id}/menus`, method: 'put', data: { ids } });
}

export function assignRoleDataScope(id: string, dataScope: string, deptIds: string[]) {
  return request<void>({ url: `/system/roles/${id}/data-scope`, method: 'put', data: { dataScope, deptIds } });
}

export function assignRoleCompanies(id: string, ids: string[]) {
  return request<void>({ url: `/system/roles/${id}/companies`, method: 'put', data: { ids } });
}

export interface MenuPayload {
  parentId: string;
  routeName: string;
  title: string;
  type: string;
  path?: string;
  component?: string;
  redirect?: string | null;
  permission?: string | null;
  icon?: string | null;
  sort?: number;
  visible?: number;
  keepAlive?: number;
  constant?: number;
  status?: number;
}

export function createMenu(data: MenuPayload) {
  return request<string>({ url: '/system/menus', method: 'post', data });
}

export function updateMenu(id: string, data: MenuPayload) {
  return request<void>({ url: `/system/menus/${id}`, method: 'put', data });
}

export function deleteMenu(id: string) {
  return request<void>({ url: `/system/menus/${id}`, method: 'delete' });
}

export interface ProfileRole {
  id: string;
  code: string;
  name: string;
}

export interface Profile {
  id: string;
  username: string;
  realName: string | null;
  nickname: string | null;
  phone: string | null;
  email: string | null;
  avatar: string | null;
  deptName: string | null;
  postName: string | null;
  roles: ProfileRole[];
  createdAt: string;
}

export function fetchProfile() {
  return request<Profile>({ url: '/auth/profile' });
}

export function updateProfile(data: {
  realName?: string | null;
  nickname?: string | null;
  phone?: string | null;
  email?: string | null;
}) {
  return request<Profile>({ url: '/auth/profile', method: 'put', data });
}

export function changePassword(oldPassword: string, newPassword: string) {
  return request<void>({ url: '/auth/password', method: 'put', data: { oldPassword, newPassword } });
}

export interface CustomerView {
  id: string;
  code: string;
  companyId: string | null;
  name: string;
  shortName: string | null;
  type: string;
  category: string | null;
  level: string | null;
  intentLevel: string | null;
  source: string | null;
  industry: string | null;
  region: string | null;
  ownerId: string | null;
  ownerName: string | null;
  employeeId: string | null;
  employeeNo: string | null;
  deptId: string | null;
  deptName: string | null;
  lastFollowUpOwnerName: string | null;
  lastFollowUpTime: string | null;
  phone: string | null;
  email: string | null;
  taxNo: string | null;
  address: string | null;
  creditLimit: number;
  status: number;
  remark: string | null;
  poolStatus?: string;
  poolAt?: string | null;
  poolReason?: string | null;
  createdAt: string;
}

export interface CustomerPayload {
  companyId?: string | null;
  name: string;
  shortName?: string | null;
  type?: string;
  category?: string | null;
  level?: string | null;
  intentLevel?: string | null;
  source?: string | null;
  industry?: string | null;
  region?: string | null;
  phone?: string | null;
  email?: string | null;
  taxNo?: string | null;
  address?: string | null;
  creditLimit?: number;
  status?: number;
  remark?: string | null;
}

export function fetchCustomerPage(params: {
  current: number;
  size: number;
  keyword?: string;
  level?: string;
  intentLevel?: string;
  status?: number;
}) {
  return request<PageResult<CustomerView>>({ url: '/crm/customers', method: 'get', params });
}

export function fetchCustomerDuplicates(name: string) {
  return request<CustomerView[]>({ url: '/crm/customers/duplicates', params: { name } });
}

export function transferCustomer(id: string, ownerId: string) {
  return request<void>({ url: `/crm/customers/${id}/transfer`, method: 'post', data: { ownerId } });
}

export function mergeCustomer(sourceId: string, targetId: string) {
  return request<void>({ url: `/crm/customers/${sourceId}/merge/${targetId}`, method: 'post' });
}

export interface MergePreview {
  sourceId: string;
  sourceName: string;
  targetId: string;
  targetName: string;
  contacts: number;
  followUps: number;
  contracts: number;
  quotations: number;
  attachments: number;
  mergeable: boolean;
  blockedReason: string | null;
}

export function fetchMergePreview(sourceId: string, targetId: string) {
  return request<MergePreview>({
    url: `/crm/customers/${sourceId}/merge-preview`,
    params: { targetId }
  });
}

export interface PoolLogView {
  id: string;
  action: string;
  fromOwnerId: string | null;
  fromOwnerName: string | null;
  toOwnerId: string | null;
  toOwnerName: string | null;
  operatorId: string;
  operatorName: string | null;
  reason: string | null;
  createdAt: string;
}

export function fetchCustomerPool(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<CustomerView>>({ url: '/crm/customers/pool', method: 'get', params });
}

export function releaseCustomerToPool(id: string, reason?: string) {
  return request<void>({ url: `/crm/customers/${id}/pool`, method: 'post', data: { reason } });
}

export function claimCustomer(id: string) {
  return request<void>({ url: `/crm/customers/${id}/claim`, method: 'post' });
}

export function assignPoolCustomer(id: string, ownerId: string, reason?: string) {
  return request<void>({ url: `/crm/customers/${id}/assign`, method: 'post', data: { ownerId, reason } });
}

export function recycleCustomer(id: string, reason?: string) {
  return request<void>({ url: `/crm/customers/${id}/recycle`, method: 'post', data: { reason } });
}

export function fetchPoolLogs(id: string) {
  return request<PoolLogView[]>({ url: `/crm/customers/${id}/pool-logs` });
}

export function fetchCustomer(id: string) {
  return request<CustomerView>({ url: `/crm/customers/${id}` });
}

export function createCustomer(data: CustomerPayload) {
  return request<string>({ url: '/crm/customers', method: 'post', data });
}

export function updateCustomer(id: string, data: CustomerPayload) {
  return request<void>({ url: `/crm/customers/${id}`, method: 'put', data });
}

export function deleteCustomer(id: string) {
  return request<void>({ url: `/crm/customers/${id}`, method: 'delete' });
}

export interface CreditView {
  customerId: string;
  customerName: string;
  creditLimit: number;
  usedAmount: number;
  availableAmount: number | null;
  overdueAmount: number;
  unpaidCount: number;
}

export function fetchCustomerCredit(id: string) {
  return request<CreditView>({ url: `/crm/customers/${id}/credit`, method: 'get' });
}

export interface Contact {
  id: string;
  customerId: string;
  name: string;
  gender: string | null;
  title: string | null;
  phone: string | null;
  mobile: string | null;
  email: string | null;
  wechat: string | null;
  isPrimary: number;
  remark: string | null;
  createdAt: string;
}

export interface ContactPayload {
  name: string;
  gender?: string | null;
  title?: string | null;
  phone?: string | null;
  mobile?: string | null;
  email?: string | null;
  wechat?: string | null;
  isPrimary?: number;
  remark?: string | null;
}

export function fetchContacts(customerId: string) {
  return request<Contact[]>({ url: `/crm/customers/${customerId}/contacts` });
}

export function createContact(customerId: string, data: ContactPayload) {
  return request<string>({ url: `/crm/customers/${customerId}/contacts`, method: 'post', data });
}

export function updateContact(customerId: string, contactId: string, data: ContactPayload) {
  return request<void>({ url: `/crm/customers/${customerId}/contacts/${contactId}`, method: 'put', data });
}

export function deleteContact(customerId: string, contactId: string) {
  return request<void>({ url: `/crm/customers/${customerId}/contacts/${contactId}`, method: 'delete' });
}

export interface FollowUpView {
  id: string;
  customerId: string;
  customerName: string | null;
  contactId: string | null;
  contactName: string | null;
  type: string | null;
  content: string;
  nextTime: string | null;
  ownerId: string | null;
  ownerName: string | null;
  deptId: string | null;
  deptName: string | null;
  createdAt: string;
}

export interface FollowUpPayload {
  customerId: string;
  contactId?: string | null;
  type?: string | null;
  content: string;
  nextTime?: string | null;
}

export function fetchCustomerFollowUps(customerId: string, params: { current: number; size: number }) {
  return request<PageResult<FollowUpView>>({
    url: `/crm/customers/${customerId}/follow-ups`,
    method: 'get',
    params
  });
}

export function fetchFollowUpReminders(scope: 'TODAY' | 'OVERDUE', params: { current: number; size: number }) {
  return request<PageResult<FollowUpView>>({
    url: '/crm/follow-ups/reminders',
    method: 'get',
    params: { ...params, scope }
  });
}

export function createFollowUp(data: FollowUpPayload) {
  return request<string>({ url: '/crm/follow-ups', method: 'post', data });
}

export function updateFollowUp(id: string, data: FollowUpPayload) {
  return request<void>({ url: `/crm/follow-ups/${id}`, method: 'put', data });
}

export function deleteFollowUp(id: string) {
  return request<void>({ url: `/crm/follow-ups/${id}`, method: 'delete' });
}

export interface WorkLogView {
  id: string;
  customerId: string;
  customerName: string | null;
  customerLevel: string | null;
  customerIntent: string | null;
  type: string | null;
  content: string;
  nextTime: string | null;
  ownerId: string | null;
  ownerName: string | null;
  deptId: string | null;
  deptName: string | null;
  createdAt: string;
}

export interface WorkLogSummary {
  date: string;
  followUpCount: number;
  visitCount: number;
  customerCount: number;
  highIntentCustomerCount: number;
  newCustomerCount: number;
  contractCount: number;
  contractAmount: number;
  receiptCount: number;
  receiptAmount: number;
  leadFollowUpCount: number;
  newLeadCount: number;
}

export interface AttachmentView {
  id: string;
  fileId: string;
  name: string;
  size: number;
  contentType: string | null;
  uploaderName: string | null;
  createdAt: string | null;
  url: string;
}

export function fetchAttachments(bizType: string, bizId: string) {
  return request<AttachmentView[]>({
    url: '/files/attachments',
    method: 'get',
    params: { bizType, bizId }
  });
}

export async function uploadAttachment(bizType: string, bizId: string, file: File) {
  const data = new FormData();
  data.append('file', file);
  data.append('bizType', bizType);
  data.append('bizId', bizId);
  const token = localStg.get('token');
  const response = await fetch(
    `${import.meta.env.VITE_SERVICE_BASE_URL}/files/attachments?bizType=${encodeURIComponent(bizType)}&bizId=${encodeURIComponent(bizId)}`,
    {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: data
    }
  );
  const json = await response.json();
  if (json.code !== '0000') {
    return { data: null as AttachmentView | null, error: json };
  }
  return { data: json.data as AttachmentView, error: null };
}

export function deleteAttachment(id: string) {
  return request<void>({ url: `/files/attachments/${id}`, method: 'delete' });
}

export interface EmployeeActivity {
  ownerId: string | null;
  ownerName: string | null;
  employeeId: string | null;
  employeeNo: string | null;
  followUpCount: number;
  visitCount: number;
  customerCount: number;
  newCustomerCount: number;
  contractCount: number;
  contractAmount: number;
  approvalCount: number;
  receiptCount: number;
  receiptAmount: number;
  attendanceIssueCount: number;
  leadFollowUpCount: number;
  newLeadCount: number;
  clockIn: string | null;
  clockOut: string | null;
}

export interface LeadFollowView {
  id: string;
  leadId: string;
  leadName: string | null;
  content: string;
  nextFollowTime: string | null;
  ownerId: string | null;
  ownerName: string | null;
  createdAt: string | null;
}

export interface WorkLogReport {
  summary: WorkLogSummary;
  records: PageResult<WorkLogView>;
  employees: EmployeeActivity[];
  leadFollowUps: LeadFollowView[];
}

export function fetchWorkLogs(params: {
  current: number;
  size: number;
  date?: string;
  dateFrom?: string;
  dateTo?: string;
  ownerId?: string;
  type?: string;
}) {
  return request<WorkLogReport>({ url: '/crm/work-logs', method: 'get', params });
}

export interface ProductPriceEntry {
  id: string;
  type: 'PURCHASE' | 'SALE';
  date: string | null;
  code: string;
  batchNo: string | null;
  productName: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
}

export interface ProductPriceLedger {
  summary: {
    productId: string | null;
    productName: string | null;
    year: number;
    purchaseQuantity: number;
    purchaseAmount: number;
    purchaseAverage: number;
    saleQuantity: number;
    saleAmount: number;
    saleAverage: number;
  };
  entries: ProductPriceEntry[];
}

export function fetchProductPriceLedger(params: { productId?: string; year?: number }) {
  return request<ProductPriceLedger>({
    url: '/reports/product-price-ledger',
    method: 'get',
    params
  });
}

export function workLogExportUrl(params: { date?: string; ownerId?: string; type?: string }) {
  const query = new URLSearchParams();
  if (params.date) query.set('date', params.date);
  if (params.ownerId) query.set('ownerId', params.ownerId);
  if (params.type) query.set('type', params.type);
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/crm/work-logs/export?${query.toString()}`;
}

export interface ContractItemView {
  id: string;
  lineNo: number;
  productId: string | null;
  productName: string;
  spec: string | null;
  unit: string | null;
  quantity: number;
  deliveredQuantity: number;
  unitPrice: number;
  taxRate: number;
  discountRate: number;
  amountInclTax: number;
  amountExclTax: number;
  taxAmount: number;
  costPrice: number;
  costAmount: number;
  deliveryDate: string | null;
  remark: string | null;
}

export interface ContractView {
  id: string;
  code: string;
  customerId: string;
  customerName: string | null;
  title: string;
  type: string;
  status: string;
  signDate: string | null;
  startDate: string | null;
  endDate: string | null;
  ownerId: string | null;
  ownerName: string | null;
  employeeId: string | null;
  employeeNo: string | null;
  deptId: string | null;
  deptName: string | null;
  companyId: string | null;
  currency: string;
  exchangeRate: number;
  taxRate: number;
  amountExclTax: number;
  taxAmount: number;
  amountInclTax: number;
  discountAmount: number;
  freightAmount: number;
  totalAmount: number;
  baseTotalAmount: number;
  costAmount: number;
  deliveredCostAmount: number;
  grossProfit: number;
  actualGrossProfit: number;
  baseGrossProfit: number;
  paymentTerms: string | null;
  deliveryAddress: string | null;
  deliveryDate: string | null;
  remark: string | null;
  createdAt: string;
  items: ContractItemView[];
}

export interface ContractItemPayload {
  productId?: string | null;
  productName: string;
  spec?: string | null;
  unit?: string | null;
  quantity: number;
  unitPrice: number;
  taxRate?: number;
  discountRate?: number;
  costPrice?: number;
  deliveryDate?: string | null;
  remark?: string | null;
}

export interface ContractPayload {
  customerId: string;
  title: string;
  type?: string;
  signDate?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  currency?: string;
  exchangeRate?: number | null;
  taxRate?: number;
  discountAmount?: number;
  freightAmount?: number;
  paymentTerms?: string | null;
  deliveryAddress?: string | null;
  deliveryDate?: string | null;
  remark?: string | null;
  items: ContractItemPayload[];
  companyId?: string | null;
}

export function fetchContractPage(params: {
  current: number;
  size: number;
  keyword?: string;
  status?: string;
  customerId?: string;
}) {
  return request<PageResult<ContractView>>({ url: '/sales/contracts', method: 'get', params });
}

export function fetchContract(id: string) {
  return request<ContractView>({ url: `/sales/contracts/${id}` });
}

export function createContract(data: ContractPayload) {
  return request<string>({ url: '/sales/contracts', method: 'post', data });
}

export function updateContract(id: string, data: ContractPayload) {
  return request<void>({ url: `/sales/contracts/${id}`, method: 'put', data });
}

export function deleteContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}`, method: 'delete' });
}

export function submitContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}/submit`, method: 'post' });
}

export function activateContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}/activate`, method: 'post' });
}

export function completeContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}/complete`, method: 'post' });
}

export function closeContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}/close`, method: 'post' });
}

export function reopenContract(id: string) {
  return request<void>({ url: `/sales/contracts/${id}/reopen`, method: 'post' });
}

export interface PaymentPlanView {
  id: string;
  contractId: string;
  seq: number;
  planDate: string;
  ratio: number;
  amount: number;
  receivedAmount: number;
  status: string;
  remark: string | null;
  createdAt: string;
}

export interface PaymentPlanPayload {
  planDate: string;
  ratio?: number;
  amount: number;
  remark?: string | null;
}

export function fetchPaymentPlans(contractId: string) {
  return request<PaymentPlanView[]>({ url: `/sales/contracts/${contractId}/payment-plans` });
}

export function createPaymentPlan(contractId: string, data: PaymentPlanPayload) {
  return request<string>({ url: `/sales/contracts/${contractId}/payment-plans`, method: 'post', data });
}

export function updatePaymentPlan(id: string, data: PaymentPlanPayload) {
  return request<void>({ url: `/sales/payment-plans/${id}`, method: 'put', data });
}

export function deletePaymentPlan(id: string) {
  return request<void>({ url: `/sales/payment-plans/${id}`, method: 'delete' });
}

export function receivePaymentPlan(id: string, amount: number, remark?: string | null) {
  return request<void>({ url: `/sales/payment-plans/${id}/receive`, method: 'post', data: { amount, remark } });
}

export interface DashboardSummary {
  customerCount: number;
  newCustomerCount: number;
  contractCount: number;
  contractAmount: number;
  receivableAmount: number;
  overdueAmount: number;
}

export function fetchDashboardSummary() {
  return request<DashboardSummary>({ url: '/dashboard/summary' });
}

export function customerExportUrl(params: { keyword?: string; level?: string; intentLevel?: string; status?: number }) {
  const query = new URLSearchParams();
  if (params.keyword) query.set('keyword', params.keyword);
  if (params.level) query.set('level', params.level);
  if (params.intentLevel) query.set('intentLevel', params.intentLevel);
  if (params.status !== undefined && params.status !== null) query.set('status', String(params.status));
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/crm/customers/export?${query.toString()}`;
}

export function contractExportUrl(params: { keyword?: string; status?: string }) {
  const query = new URLSearchParams();
  if (params.keyword) query.set('keyword', params.keyword);
  if (params.status) query.set('status', params.status);
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/sales/contracts/export?${query.toString()}`;
}

export interface Product {
  id: string;
  code: string;
  name: string;
  spec: string | null;
  category: string | null;
  unit: string | null;
  barcode: string | null;
  storageZone?: string | null;
  hazardFlag?: number;
  purchasePrice: number;
  salePrice: number;
  safetyStock: number;
  status: number;
  remark: string | null;
  createdAt: string;
}

export interface ProductPayload {
  name: string;
  spec?: string | null;
  category?: string | null;
  unit?: string | null;
  barcode?: string | null;
  storageZone?: string | null;
  hazardFlag?: number;
  purchasePrice?: number;
  salePrice?: number;
  safetyStock?: number;
  status?: number;
  remark?: string | null;
}

export function fetchProductPage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<Product>>({ url: '/inventory/products', method: 'get', params });
}

export function createProduct(data: ProductPayload) {
  return request<string>({ url: '/inventory/products', method: 'post', data });
}

export function updateProduct(id: string, data: ProductPayload) {
  return request<void>({ url: `/inventory/products/${id}`, method: 'put', data });
}

export function deleteProduct(id: string) {
  return request<void>({ url: `/inventory/products/${id}`, method: 'delete' });
}

export interface Warehouse {
  id: string;
  code: string;
  name: string;
  address: string | null;
  manager: string | null;
  phone: string | null;
  status: number;
  remark: string | null;
  createdAt: string;
}

export interface WarehousePayload {
  code: string;
  name: string;
  address?: string | null;
  manager?: string | null;
  phone?: string | null;
  status?: number;
  remark?: string | null;
}

export function fetchWarehousePage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<Warehouse>>({ url: '/inventory/warehouses', method: 'get', params });
}

export function fetchWarehouseOptions() {
  return request<Warehouse[]>({ url: '/inventory/warehouses/options', method: 'get' });
}

export function createWarehouse(data: WarehousePayload) {
  return request<string>({ url: '/inventory/warehouses', method: 'post', data });
}

export function updateWarehouse(id: string, data: WarehousePayload) {
  return request<void>({ url: `/inventory/warehouses/${id}`, method: 'put', data });
}

export function deleteWarehouse(id: string) {
  return request<void>({ url: `/inventory/warehouses/${id}`, method: 'delete' });
}

export interface StockItemPayload {
  productId: string;
  quantity: number;
  unitPrice?: number | null;
  batchNo?: string | null;
  serialNos?: string[] | null;
  productionDate?: string | null;
  expiryDate?: string | null;
  remark?: string | null;
}

export interface StockDocumentPayload {
  companyId?: string | null;
  locationId?: string | null;
  warehouseId: string;
  customerId?: string | null;
  bizDate?: string | null;
  remark?: string | null;
  items: StockItemPayload[];
}

export interface StockItemView {
  id: string;
  productId: string;
  productName: string;
  batchNo: string | null;
  serialNos: string[] | null;
  productionDate: string | null;
  expiryDate: string | null;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface StockDocumentView {
  id: string;
  code: string;
  warehouseId: string;
  warehouseName: string | null;
  customerId: string | null;
  customerName: string | null;
  locationId: string | null;
  locationName: string | null;
  bizDate: string | null;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: StockItemView[];
}

export interface StockQueryParams {
  current: number;
  size: number;
  keyword?: string;
  warehouseId?: string;
  status?: string;
}

export function fetchStockInPage(params: StockQueryParams) {
  return request<PageResult<StockDocumentView>>({ url: '/inventory/stock-ins', method: 'get', params });
}

export function fetchStockIn(id: string) {
  return request<StockDocumentView>({ url: `/inventory/stock-ins/${id}`, method: 'get' });
}

export function createStockIn(data: StockDocumentPayload) {
  return request<string>({ url: '/inventory/stock-ins', method: 'post', data });
}

export function updateStockIn(id: string, data: StockDocumentPayload) {
  return request<void>({ url: `/inventory/stock-ins/${id}`, method: 'put', data });
}

export function deleteStockIn(id: string) {
  return request<void>({ url: `/inventory/stock-ins/${id}`, method: 'delete' });
}

export function confirmStockIn(id: string) {
  return request<void>({ url: `/inventory/stock-ins/${id}/confirm`, method: 'post' });
}

export function fetchStockOutPage(params: StockQueryParams) {
  return request<PageResult<StockDocumentView>>({ url: '/inventory/stock-outs', method: 'get', params });
}

export function fetchStockOut(id: string) {
  return request<StockDocumentView>({ url: `/inventory/stock-outs/${id}`, method: 'get' });
}

export function createStockOut(data: StockDocumentPayload) {
  return request<string>({ url: '/inventory/stock-outs', method: 'post', data });
}

export function updateStockOut(id: string, data: StockDocumentPayload) {
  return request<void>({ url: `/inventory/stock-outs/${id}`, method: 'put', data });
}

export function deleteStockOut(id: string) {
  return request<void>({ url: `/inventory/stock-outs/${id}`, method: 'delete' });
}

export function confirmStockOut(id: string) {
  return request<void>({ url: `/inventory/stock-outs/${id}/confirm`, method: 'post' });
}

export interface InventoryView {
  id: string;
  productId: string;
  productCode: string | null;
  productName: string | null;
  spec: string | null;
  unit: string | null;
  warehouseId: string;
  warehouseName: string | null;
  quantity: number;
  avgCost: number;
  amount: number;
  updatedAt: string;
}

export interface InventoryTransactionView {
  id: string;
  bizType: string;
  bizNo: string | null;
  batchNo: string | null;
  expiryDate: string | null;
  direction: string;
  productId: string;
  productName: string | null;
  warehouseId: string;
  warehouseName: string | null;
  quantity: number;
  beforeQty: number;
  afterQty: number;
  unitPrice: number;
  unitCost: number;
  costAmount: number;
  occurredAt: string;
}

export interface InventoryQueryParams {
  current: number;
  size: number;
  keyword?: string;
  productId?: string;
  warehouseId?: string;
}

export function fetchInventoryPage(params: InventoryQueryParams) {
  return request<PageResult<InventoryView>>({ url: '/inventory/stocks', method: 'get', params });
}

export function fetchInventoryTransactions(params: InventoryQueryParams) {
  return request<PageResult<InventoryTransactionView>>({ url: '/inventory/transactions', method: 'get', params });
}

export interface TransferItemPayload {
  productId: string;
  quantity: number;
  unitPrice?: number | null;
  batchNo?: string | null;
  serialNos?: string[] | null;
  remark?: string | null;
}

export interface TransferPayload {
  companyId?: string | null;
  fromLocationId?: string | null;
  toLocationId?: string | null;
  fromWarehouseId: string;
  toWarehouseId: string;
  bizDate?: string | null;
  remark?: string | null;
  items: TransferItemPayload[];
}

export interface TransferItemView {
  id: string;
  productId: string;
  productName: string;
  batchNo: string | null;
  serialNos?: string | null;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface TransferView {
  id: string;
  code: string;
  fromWarehouseId: string;
  fromWarehouseName: string | null;
  toWarehouseId: string;
  toWarehouseName: string | null;
  bizDate: string | null;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: TransferItemView[];
}

export interface TransferQueryParams {
  current: number;
  size: number;
  keyword?: string;
  warehouseId?: string;
  status?: string;
}

export function fetchTransferPage(params: TransferQueryParams) {
  return request<PageResult<TransferView>>({ url: '/inventory/transfers', method: 'get', params });
}

export function fetchTransfer(id: string) {
  return request<TransferView>({ url: `/inventory/transfers/${id}`, method: 'get' });
}

export function createTransfer(data: TransferPayload) {
  return request<string>({ url: '/inventory/transfers', method: 'post', data });
}

export function updateTransfer(id: string, data: TransferPayload) {
  return request<void>({ url: `/inventory/transfers/${id}`, method: 'put', data });
}

export function deleteTransfer(id: string) {
  return request<void>({ url: `/inventory/transfers/${id}`, method: 'delete' });
}

export function confirmTransfer(id: string) {
  return request<void>({ url: `/inventory/transfers/${id}/confirm`, method: 'post' });
}

export interface StocktakeItemPayload {
  productId: string;
  actualQty: number;
  serialNos?: string[] | null;
  remark?: string | null;
}

export interface StocktakePayload {
  companyId?: string | null;
  locationId?: string | null;
  warehouseId: string;
  bizDate?: string | null;
  remark?: string | null;
  items?: StocktakeItemPayload[];
}

export interface StocktakeItemView {
  id: string;
  productId: string;
  productName: string;
  unit: string | null;
  bookQty: number;
  actualQty: number;
  diffQty: number;
  serialNos?: string | null;
  unitPrice: number;
  remark: string | null;
}

export interface StocktakeView {
  id: string;
  code: string;
  warehouseId: string;
  warehouseName: string | null;
  bizDate: string | null;
  status: string;
  totalQuantity: number;
  diffQuantity: number;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: StocktakeItemView[];
}

export interface StocktakeQueryParams {
  current: number;
  size: number;
  keyword?: string;
  warehouseId?: string;
  status?: string;
}

export function fetchStocktakePage(params: StocktakeQueryParams) {
  return request<PageResult<StocktakeView>>({ url: '/inventory/stocktakes', method: 'get', params });
}

export function fetchStocktake(id: string) {
  return request<StocktakeView>({ url: `/inventory/stocktakes/${id}`, method: 'get' });
}

export function createStocktake(data: StocktakePayload) {
  return request<string>({ url: '/inventory/stocktakes', method: 'post', data });
}

export function updateStocktake(id: string, data: StocktakePayload) {
  return request<void>({ url: `/inventory/stocktakes/${id}`, method: 'put', data });
}

export function deleteStocktake(id: string) {
  return request<void>({ url: `/inventory/stocktakes/${id}`, method: 'delete' });
}

export function confirmStocktake(id: string) {
  return request<void>({ url: `/inventory/stocktakes/${id}/confirm`, method: 'post' });
}

export interface BatchView {
  id: string;
  productId: string;
  productCode: string | null;
  productName: string | null;
  warehouseId: string;
  warehouseName: string | null;
  batchNo: string;
  productionDate: string | null;
  expiryDate: string | null;
  quantity: number;
  unitCost?: number;
  amount?: number;
  daysToExpiry: number | null;
  status: string;
  qualityStatus?: string;
}

export interface BatchQueryParams {
  current: number;
  size: number;
  keyword?: string;
  productId?: string;
  warehouseId?: string;
  expiryStatus?: string;
}

export function fetchBatchPage(params: BatchQueryParams) {
  return request<PageResult<BatchView>>({ url: '/inventory/batches', method: 'get', params });
}

export interface Supplier {
  id: string;
  code: string;
  name: string;
  contact: string | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  status: number;
  remark: string | null;
  createdAt: string;
}

export interface SupplierPayload {
  name: string;
  contact?: string | null;
  phone?: string | null;
  email?: string | null;
  address?: string | null;
  status?: number;
  remark?: string | null;
}

export function fetchSupplierPage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<Supplier>>({ url: '/purchase/suppliers', method: 'get', params });
}

export function createSupplier(data: SupplierPayload) {
  return request<string>({ url: '/purchase/suppliers', method: 'post', data });
}

export function updateSupplier(id: string, data: SupplierPayload) {
  return request<void>({ url: `/purchase/suppliers/${id}`, method: 'put', data });
}

export function deleteSupplier(id: string) {
  return request<void>({ url: `/purchase/suppliers/${id}`, method: 'delete' });
}

export interface OrderItemPayload {
  productId: string;
  quantity: number;
  unitPrice?: number | null;
  remark?: string | null;
}

export interface OrderPayload {
  companyId?: string | null;
  supplierId: string;
  orderDate?: string | null;
  expectedDate?: string | null;
  remark?: string | null;
  items: OrderItemPayload[];
}

export interface OrderItemView {
  id: string;
  productId: string;
  productName: string;
  unit: string | null;
  quantity: number;
  receivedQuantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface OrderView {
  id: string;
  code: string;
  supplierId: string;
  supplierName: string | null;
  orderDate: string | null;
  expectedDate: string | null;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  stockInId: string | null;
  stockInCode: string | null;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: OrderItemView[];
}

export interface OrderQueryParams {
  current: number;
  size: number;
  keyword?: string;
  supplierId?: string;
  status?: string;
}

export function fetchOrderPage(params: OrderQueryParams) {
  return request<PageResult<OrderView>>({ url: '/purchase/orders', method: 'get', params });
}

export function fetchOrder(id: string) {
  return request<OrderView>({ url: `/purchase/orders/${id}`, method: 'get' });
}

export function createOrder(data: OrderPayload) {
  return request<string>({ url: '/purchase/orders', method: 'post', data });
}

export function updateOrder(id: string, data: OrderPayload) {
  return request<void>({ url: `/purchase/orders/${id}`, method: 'put', data });
}

export function deleteOrder(id: string) {
  return request<void>({ url: `/purchase/orders/${id}`, method: 'delete' });
}

export function confirmOrder(id: string) {
  return request<void>({ url: `/purchase/orders/${id}/confirm`, method: 'post' });
}

export function receiveOrder(id: string, warehouseId: string, items?: { orderItemId: string; quantity: number }[]) {
  return request<string>({
    url: `/purchase/orders/${id}/receive`,
    method: 'post',
    data: { warehouseId, items }
  });
}

export function cancelOrder(id: string) {
  return request<void>({ url: `/purchase/orders/${id}/cancel`, method: 'post' });
}

export interface ReceivableView {
  id: string;
  contractId: string;
  contractCode: string | null;
  contractTitle: string | null;
  customerName: string | null;
  seq: number;
  planDate: string | null;
  amount: number;
  receivedAmount: number;
  outstandingAmount: number;
  status: string;
  remark: string | null;
}

export interface ReceivableQueryParams {
  current: number;
  size: number;
  keyword?: string;
  status?: string;
}

export function fetchReceivablePage(params: ReceivableQueryParams) {
  return request<PageResult<ReceivableView>>({ url: '/finance/receivables', method: 'get', params });
}

export interface ReceiveResult {
  status: string;
  approvalId: string | null;
}

export function receiveReceivable(id: string, data: { amount: number; remark?: string | null }) {
  return request<ReceiveResult>({ url: `/finance/receivables/${id}/receive`, method: 'post', data });
}

export interface PayableView {
  id: string;
  purchaseOrderId: string;
  orderCode: string;
  sourceType?: string | null;
  supplierId: string;
  supplierName: string | null;
  totalAmount: number;
  currency?: string;
  exchangeRate?: number;
  baseTotalAmount?: number;
  basePaidAmount?: number;
  paidAmount: number;
  outstandingAmount: number;
  dueDate: string | null;
  status: string;
  remark: string | null;
  createdAt: string;
}

export interface PaymentRecordView {
  id: string;
  amount: number;
  payDate: string | null;
  method: string | null;
  remark: string | null;
  createdAt: string;
}

export interface PayableQueryParams {
  current: number;
  size: number;
  keyword?: string;
  supplierId?: string;
  status?: string;
}

export interface PayablePaymentPayload {
  amount: number;
  payDate?: string | null;
  exchangeRate?: number | null;
  method?: string | null;
  remark?: string | null;
}

export function fetchPayablePage(params: PayableQueryParams) {
  return request<PageResult<PayableView>>({ url: '/finance/payables', method: 'get', params });
}

export function fetchPayablePayments(id: string) {
  return request<PaymentRecordView[]>({ url: `/finance/payables/${id}/payments`, method: 'get' });
}

export function payPayable(id: string, data: PayablePaymentPayload) {
  return request<PaymentResult>({ url: `/finance/payables/${id}/payments`, method: 'post', data });
}

export interface CommissionRule {
  id: string;
  name: string;
  minProfit: number;
  maxProfit: number | null;
  rate: number;
  status: number;
  remark: string | null;
}

export interface CommissionRulePayload {
  name: string;
  minProfit: number;
  maxProfit?: number | null;
  rate: number;
  status?: number;
  remark?: string | null;
}

export function fetchCommissionRulePage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<CommissionRule>>({ url: '/performance/commission-rules', method: 'get', params });
}

export function createCommissionRule(data: CommissionRulePayload) {
  return request<string>({ url: '/performance/commission-rules', method: 'post', data });
}

export function updateCommissionRule(id: string, data: CommissionRulePayload) {
  return request<void>({ url: `/performance/commission-rules/${id}`, method: 'put', data });
}

export function deleteCommissionRule(id: string) {
  return request<void>({ url: `/performance/commission-rules/${id}`, method: 'delete' });
}

export interface CommissionView {
  id: string;
  contractId: string;
  contractCode: string;
  contractTitle: string | null;
  userId: string;
  username: string | null;
  realName: string | null;
  employeeId: string | null;
  employeeNo: string | null;
  grossProfit: number;
  rate: number;
  amount: number;
  originalAmount: number;
  reversedAmount: number;
  period: string;
  status: string;
  remark: string | null;
}

export function fetchCommissionPage(params: {
  current: number;
  size: number;
  keyword?: string;
  userId?: string;
  period?: string;
}) {
  return request<PageResult<CommissionView>>({ url: '/performance/commissions', method: 'get', params });
}

export interface SalaryView {
  id: string;
  userId: string;
  username: string | null;
  realName: string | null;
  employeeNo: string | null;
  baseSalary: number;
  socialBase: number;
  socialRate: number;
  fundBase: number;
  fundRate: number;
  performanceBase: number;
  status: number;
  remark: string | null;
  createdAt: string;
}

export interface SalaryPayload {
  userId: string;
  baseSalary: number;
  socialBase?: number;
  socialRate?: number;
  fundBase?: number;
  fundRate?: number;
  performanceBase?: number;
  status?: number;
  remark?: string | null;
}

export function fetchSalaryPage(params: { current: number; size: number; keyword?: string; status?: number }) {
  return request<PageResult<SalaryView>>({ url: '/performance/salary-configs', method: 'get', params });
}

export function createSalary(data: SalaryPayload) {
  return request<string>({ url: '/performance/salary-configs', method: 'post', data });
}

export function updateSalary(id: string, data: SalaryPayload) {
  return request<void>({ url: `/performance/salary-configs/${id}`, method: 'put', data });
}

export function deleteSalary(id: string) {
  return request<void>({ url: `/performance/salary-configs/${id}`, method: 'delete' });
}

export interface PayrollView {
  id: string;
  period: string;
  userId: string;
  username: string | null;
  realName: string | null;
  employeeNo: string | null;
  baseSalary: number;
  standardDays: number;
  attendanceDays: number;
  attendanceDeduction: number;
  lateDeduction: number;
  lateCount?: number | null;
  lateMinutes?: number | null;
  attendanceChanged?: boolean | null;
  commissionAmount: number;
  performanceCoefficient: number;
  performanceAmount: number;
  socialInsurance: number;
  housingFund: number;
  specialDeduction?: number;
  incomeTax: number;
  grossAmount: number;
  bonusAmount: number;
  deductionAmount: number;
  netAmount: number;
  status: string;
  remark: string | null;
  createdAt: string;
}

export function fetchPayrollPage(params: {
  current: number;
  size: number;
  period?: string;
  keyword?: string;
  status?: string;
}) {
  return request<PageResult<PayrollView>>({ url: '/performance/payrolls', method: 'get', params });
}

export function fetchMyPayrolls(params: { current: number; size: number }) {
  return request<PageResult<PayrollView>>({ url: '/performance/payrolls/my', method: 'get', params });
}

export function generatePayroll(period: string) {
  return request<number>({ url: '/performance/payrolls/generate', method: 'post', data: { period } });
}

export function updatePayroll(
  id: string,
  data: { bonusAmount: number; deductionAmount: number; specialDeduction?: number | null; remark?: string | null }
) {
  return request<void>({ url: `/performance/payrolls/${id}`, method: 'put', data });
}

export function payPayroll(id: string) {
  return request<void>({ url: `/performance/payrolls/${id}/pay`, method: 'post' });
}

export interface TrendPoint {
  month: string;
  amount: number;
  grossProfit: number;
}

export interface AgingBucket {
  label: string;
  amount: number;
}

export interface LowStockItem {
  id: string;
  code: string;
  name: string;
  quantity: number;
  safetyStock: number;
}

export interface CompanySummary {
  companyId: string;
  code: string;
  name: string;
  customerCount: number;
  contractAmount: number;
  receivableAmount: number;
}

export function fetchCompanySummary() {
  return request<CompanySummary[]>({ url: '/dashboard/company-summary' });
}

export interface ShippedUnreceivedItem {
  contractId: string;
  code: string;
  title: string | null;
  customerName: string | null;
  deliveredAmount: number;
  receivedAmount: number;
  unpaidAmount: number;
  lastDeliveryDate: string | null;
}

export function fetchShippedUnreceived() {
  return request<ShippedUnreceivedItem[]>({ url: '/dashboard/shipped-unreceived' });
}

export interface DashboardInsights {
  salesTrend: TrendPoint[];
  purchaseTrend: TrendPoint[];
  receivableAging: AgingBucket[];
  lowStock: LowStockItem[];
  inventoryValue: number;
  monthSalesAmount: number;
  monthPurchaseAmount: number;
  monthGrossProfit: number;
  monthCommissionAmount: number;
}

export function fetchDashboardInsights() {
  return request<DashboardInsights>({ url: '/dashboard/insights', method: 'get' });
}

export interface ImportRowError {
  row: number;
  message: string;
}

export interface ImportResult {
  total: number;
  success: number;
  skipped?: number;
  errors: ImportRowError[];
}

export type ImportType =
  | 'customers'
  | 'suppliers'
  | 'products'
  | 'opening-stocks'
  | 'opening-receivables'
  | 'opening-payables';

export function importTemplateUrl(type: ImportType) {
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/import/templates/${type}`;
}

export async function importExcel(type: ImportType, file: File, onDuplicate: 'SKIP' | 'UPDATE' = 'SKIP') {
  const data = new FormData();
  data.append('file', file);
  const token = localStg.get('token');
  try {
    const response = await fetch(`${import.meta.env.VITE_SERVICE_BASE_URL}/import/${type}?onDuplicate=${onDuplicate}`, {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: data
    });
    const json = await response.json();
    if (json.code !== '0000') {
      return { data: null, error: json };
    }
    return { data: json.data as ImportResult, error: null };
  } catch (error) {
    return { data: null, error };
  }
}

export interface NotificationView {
  id: string;
  type: string;
  title: string;
  content: string | null;
  bizType: string | null;
  bizId: string | null;
  level: string;
  readFlag: number;
  createdAt: string;
}

export function fetchNotificationPage(params: { current: number; size: number; type?: string; readFlag?: number }) {
  return request<PageResult<NotificationView>>({ url: '/notifications', method: 'get', params });
}

export function fetchNotificationUnreadCount() {
  return request<number>({ url: '/notifications/unread-count', method: 'get' });
}

export function markNotificationRead(id: string) {
  return request<void>({ url: `/notifications/${id}/read`, method: 'post' });
}

export function markAllNotificationsRead() {
  return request<void>({ url: '/notifications/read-all', method: 'post' });
}

export interface InventorySummary {
  totalQuantity: number;
  totalAmount: number;
}

export function fetchInventorySummary(params: { keyword?: string; productId?: string; warehouseId?: string }) {
  return request<InventorySummary>({ url: '/inventory/stocks/summary', method: 'get', params });
}

export interface PeriodView {
  id: string;
  period: string;
  status: string;
  closedAt: string | null;
  closedByName: string | null;
  remark: string | null;
  updatedAt: string | null;
}

export function fetchPeriodPage(params: { current: number; size: number }) {
  return request<PageResult<PeriodView>>({ url: '/finance/periods', method: 'get', params });
}

export function closePeriod(period: string) {
  return request<PeriodView>({ url: `/finance/periods/${period}/close`, method: 'post' });
}

export function reopenPeriod(period: string) {
  return request<void>({ url: `/finance/periods/${period}/reopen`, method: 'post' });
}

function buildExportUrl(path: string, params: Record<string, string | number | undefined | null>) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') query.set(key, String(value));
  });
  const suffix = query.toString();
  return `${import.meta.env.VITE_SERVICE_BASE_URL}${path}${suffix ? `?${suffix}` : ''}`;
}

export function supplierExportUrl(params: { keyword?: string; status?: number | null }) {
  return buildExportUrl('/purchase/suppliers/export', params);
}

export function orderExportUrl(params: { keyword?: string; supplierId?: string | null; status?: string | null }) {
  return buildExportUrl('/purchase/orders/export', params);
}

export function stockInExportUrl(params: { keyword?: string; warehouseId?: string | null; status?: string | null }) {
  return buildExportUrl('/inventory/stock-ins/export', params);
}

export function stockOutExportUrl(params: { keyword?: string; warehouseId?: string | null; status?: string | null }) {
  return buildExportUrl('/inventory/stock-outs/export', params);
}

export function transferExportUrl(params: { keyword?: string; warehouseId?: string | null; status?: string | null }) {
  return buildExportUrl('/inventory/transfers/export', params);
}

export function stocktakeExportUrl(params: { keyword?: string; warehouseId?: string | null; status?: string | null }) {
  return buildExportUrl('/inventory/stocktakes/export', params);
}

export function inventoryExportUrl(params: { keyword?: string; warehouseId?: string | null }) {
  return buildExportUrl('/inventory/stocks/export', params);
}

export function receivableExportUrl(params: { keyword?: string; status?: string | null }) {
  return buildExportUrl('/finance/receivables/export', params);
}

export function payableExportUrl(params: { keyword?: string; status?: string | null }) {
  return buildExportUrl('/finance/payables/export', params);
}

export function commissionExportUrl(params: { keyword?: string; period?: string; userId?: string | null }) {
  return buildExportUrl('/performance/commissions/export', params);
}

export function payrollExportUrl(params: { period?: string; status?: string | null }) {
  return buildExportUrl('/performance/payrolls/export', params);
}

export function fetchPayroll(id: string) {
  return request<PayrollView>({ url: `/performance/payrolls/${id}`, method: 'get' });
}

export interface FlowStepView {
  id: string;
  stepNo: number;
  roleCode: string;
  roleName: string | null;
  approvalMode: string | null;
  approvalRatio: number | null;
  approvalCount: number | null;
  conditionOperator: string | null;
  conditionAmount: number | null;
  conditionExpression: string | null;
}

export interface FlowView {
  id: string;
  bizType: string;
  name: string;
  minAmount: number;
  enabled: number;
  remark: string | null;
  createdAt: string;
  steps: FlowStepView[];
}

export interface FlowStepPayload {
  roleCode: string;
  approvalMode?: string;
  approvalRatio?: number | null;
  approvalCount?: number | null;
  conditionOperator?: string;
  conditionAmount?: number | null;
  conditionExpression?: string | null;
}

export interface FlowPayload {
  bizType: string;
  name: string;
  minAmount: number;
  enabled: number;
  remark?: string | null;
  steps: FlowStepPayload[];
}

export function fetchFlowPage(params: { current: number; size: number }) {
  return request<PageResult<FlowView>>({ url: '/approval-flows', method: 'get', params });
}

export function createFlow(data: FlowPayload) {
  return request<string>({ url: '/approval-flows', method: 'post', data });
}

export function updateFlow(id: string, data: FlowPayload) {
  return request<void>({ url: `/approval-flows/${id}`, method: 'put', data });
}

export function deleteFlow(id: string) {
  return request<void>({ url: `/approval-flows/${id}`, method: 'delete' });
}

export interface ApprovalTaskView {
  id: string;
  stepNo: number;
  roleCode: string;
  approvalMode: string | null;
  status: string;
  approverId: string | null;
  approverName: string | null;
  comment: string | null;
  actedAt: string | null;
}

export interface ApprovalInstanceView {
  id: string;
  bizType: string;
  bizId: string;
  bizNo: string | null;
  title: string;
  amount: number;
  applicantId: string | null;
  applicantName: string | null;
  employeeNo: string | null;
  status: string;
  currentStep: number;
  totalSteps: number;
  createdAt: string;
  completedAt: string | null;
  canApprove: boolean;
  tasks: ApprovalTaskView[];
  canWithdraw?: boolean;
  payload?: string | null;
}

const approvalApiUrl = (import.meta.env.VITE_APPROVAL_API_URL || '').replace(/\/$/, '');

function approvalUrl(path: string) {
  return approvalApiUrl ? `${approvalApiUrl}${path}` : path;
}

export function fetchApprovalPage(params: {
  current: number;
  size: number;
  keyword?: string;
  bizType?: string;
  status?: string;
  employeeId?: string;
  deptId?: string;
  viewType?: string;
}) {
  return request<PageResult<ApprovalInstanceView>>({ url: approvalUrl('/approvals'), method: 'get', params });
}

export function withdrawApprovalInstance(id: string) {
  return request<void>({ url: `/approvals/${id}/withdraw`, method: 'post' });
}

export function fetchApproval(id: string) {
  return request<ApprovalInstanceView>({ url: approvalUrl(`/approvals/${id}`), method: 'get' });
}

export function approveApproval(id: string, comment?: string | null) {
  return request<void>({ url: approvalUrl(`/approvals/${id}/approve`), method: 'post', data: { comment } });
}

export function rejectApproval(id: string, comment?: string | null) {
  return request<void>({ url: approvalUrl(`/approvals/${id}/reject`), method: 'post', data: { comment } });
}

export function batchDecideApprovals(ids: string[], approve: boolean, comment?: string | null) {
  return request<number>({
    url: '/approvals/batch-decide',
    method: 'post',
    data: { ids, approve, comment }
  });
}

export interface PaymentResult {
  status: string;
  approvalId: string | null;
}

export interface StatementLine {
  code: string;
  title: string | null;
  date: string | null;
  amount: number;
  received: number;
  outstanding: number;
  status: string;
}

export interface CustomerStatementView {
  customerId: string;
  customerName: string;
  from: string | null;
  to: string | null;
  totalAmount: number;
  totalReceived: number;
  totalOutstanding: number;
  lines: StatementLine[];
}

export interface SupplierStatementView {
  supplierId: string;
  supplierName: string;
  from: string | null;
  to: string | null;
  totalAmount: number;
  totalPaid: number;
  totalOutstanding: number;
  lines: StatementLine[];
}

export function fetchCustomerStatement(id: string, params: { from?: string; to?: string }) {
  return request<CustomerStatementView>({
    url: `/finance/statements/customers/${id}`,
    method: 'get',
    params
  });
}

export function fetchSupplierStatement(id: string, params: { from?: string; to?: string }) {
  return request<SupplierStatementView>({
    url: `/finance/statements/suppliers/${id}`,
    method: 'get',
    params
  });
}

export interface ReturnItemPayload {
  productId: string;
  quantity: number;
  unitPrice?: number | null;
  remark?: string | null;
}

export interface ReturnPayload {
  supplierId: string;
  purchaseOrderId?: string | null;
  warehouseId: string;
  returnDate?: string | null;
  remark?: string | null;
  items: ReturnItemPayload[];
}

export interface ReturnItemView {
  id: string;
  productId: string;
  productName: string;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface ReturnView {
  id: string;
  code: string;
  supplierId: string;
  supplierName: string | null;
  purchaseOrderId: string | null;
  purchaseOrderCode: string | null;
  warehouseId: string;
  warehouseName: string | null;
  returnDate: string | null;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: ReturnItemView[];
}

export function fetchReturnPage(params: {
  current: number;
  size: number;
  keyword?: string;
  supplierId?: string;
  status?: string;
}) {
  return request<PageResult<ReturnView>>({ url: '/purchase/returns', method: 'get', params });
}

export function fetchReturn(id: string) {
  return request<ReturnView>({ url: `/purchase/returns/${id}`, method: 'get' });
}

export function createReturn(data: ReturnPayload) {
  return request<string>({ url: '/purchase/returns', method: 'post', data });
}

export function updateReturn(id: string, data: ReturnPayload) {
  return request<void>({ url: `/purchase/returns/${id}`, method: 'put', data });
}

export function deleteReturn(id: string) {
  return request<void>({ url: `/purchase/returns/${id}`, method: 'delete' });
}

export function confirmReturn(id: string) {
  return request<void>({ url: `/purchase/returns/${id}/confirm`, method: 'post' });
}

export interface SalesReturnItemPayload {
  productId: string;
  quantity: number;
  unitPrice?: number | null;
  remark?: string | null;
}

export interface SalesReturnPayload {
  customerId: string;
  contractId?: string | null;
  warehouseId: string;
  returnDate?: string | null;
  reason?: string | null;
  remark?: string | null;
  items: SalesReturnItemPayload[];
}

export interface SalesReturnItemView {
  id: string;
  productId: string;
  productName: string;
  spec: string | null;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface SalesReturnView {
  id: string;
  code: string;
  customerId: string;
  customerName: string | null;
  contractId: string | null;
  contractCode: string | null;
  warehouseId: string;
  warehouseName: string | null;
  returnDate: string | null;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  reason: string | null;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: SalesReturnItemView[];
}

export interface ReturnableItemView {
  contractItemId: string;
  productId: string | null;
  productName: string;
  spec: string | null;
  unit: string | null;
  quantity: number;
  returnedQuantity: number;
  returnableQuantity: number;
  unitPrice: number;
  costPrice: number;
  remark: string | null;
}

export function fetchSalesReturnPage(params: {
  current: number;
  size: number;
  keyword?: string;
  customerId?: string;
  status?: string;
}) {
  return request<PageResult<SalesReturnView>>({ url: '/sales/returns', method: 'get', params });
}

export function fetchSalesReturn(id: string) {
  return request<SalesReturnView>({ url: `/sales/returns/${id}`, method: 'get' });
}

export function fetchReturnableItems(contractId: string) {
  return request<ReturnableItemView[]>({ url: `/sales/returns/returnable/${contractId}`, method: 'get' });
}

export function createSalesReturn(data: SalesReturnPayload) {
  return request<string>({ url: '/sales/returns', method: 'post', data });
}

export function updateSalesReturn(id: string, data: SalesReturnPayload) {
  return request<void>({ url: `/sales/returns/${id}`, method: 'put', data });
}

export function deleteSalesReturn(id: string) {
  return request<void>({ url: `/sales/returns/${id}`, method: 'delete' });
}

export function withdrawExpense(id: string) {
  return request<void>({ url: `/finance/expenses/${id}/withdraw`, method: 'post' });
}

export function withdrawPurchaseOrder(id: string) {
  return request<void>({ url: `/purchase/orders/${id}/withdraw`, method: 'post' });
}

export function withdrawSalesReturn(id: string) {
  return request<void>({ url: `/sales/returns/${id}/withdraw`, method: 'post' });
}

export function withdrawKpiApproval(employeeId: string, period: string) {
  return request<void>({
    url: `/performance/kpi/summary/${employeeId}/withdraw-approval`,
    method: 'post',
    params: { period }
  });
}

export function fetchApprovalAttachments(id: string) {
  return request<AttachmentView[]>({ url: `/approvals/${id}/attachments`, method: 'get' });
}

export function confirmSalesReturn(id: string) {
  return request<void>({ url: `/sales/returns/${id}/confirm`, method: 'post' });
}

export interface RefundView {
  id: string;
  code: string;
  returnId: string;
  returnCode: string | null;
  contractId: string | null;
  contractCode: string | null;
  customerId: string;
  customerName: string | null;
  amount: number;
  status: string;
  refundedAt: string | null;
  remark: string | null;
  createdAt: string;
}

export function fetchSalesRefunds(params: { status?: string; customerId?: string; current?: number; size?: number }) {
  return request<PageResult<RefundView>>({ url: '/sales/returns/refunds/list', method: 'get', params });
}

export function paySalesRefund(id: string) {
  return request<void>({ url: `/sales/returns/refunds/${id}/pay`, method: 'post' });
}

export interface QuotationItemPayload {
  productId?: string | null;
  productName: string;
  spec?: string | null;
  unit?: string | null;
  quantity: number;
  unitPrice: number;
  taxRate?: number;
  discountRate?: number;
  costPrice?: number;
  remark?: string | null;
}

export interface QuotationPayload {
  companyId?: string | null;
  customerId: string;
  title: string;
  validUntil?: string | null;
  currency?: string;
  taxRate?: number;
  discountAmount?: number;
  freightAmount?: number;
  paymentTerms?: string | null;
  deliveryAddress?: string | null;
  remark?: string | null;
  items: QuotationItemPayload[];
}

export interface QuotationItemView {
  id: string;
  lineNo: number;
  productId: string | null;
  productName: string;
  spec: string | null;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  taxRate: number;
  discountRate: number;
  amountInclTax: number;
  amountExclTax: number;
  taxAmount: number;
  costPrice: number;
  costAmount: number;
  remark: string | null;
}

export interface QuotationView {
  id: string;
  code: string;
  customerId: string;
  customerName: string | null;
  title: string;
  status: string;
  validUntil: string | null;
  ownerId: string | null;
  ownerName: string | null;
  deptId: string | null;
  deptName: string | null;
  currency: string;
  taxRate: number;
  amountExclTax: number;
  taxAmount: number;
  amountInclTax: number;
  discountAmount: number;
  freightAmount: number;
  totalAmount: number;
  costAmount: number;
  grossProfit: number;
  paymentTerms: string | null;
  deliveryAddress: string | null;
  remark: string | null;
  contractId: string | null;
  contractCode: string | null;
  convertedAt: string | null;
  createdAt: string;
  items: QuotationItemView[];
}

export function fetchQuotationPage(params: {
  current: number;
  size: number;
  keyword?: string;
  status?: string;
  customerId?: string;
}) {
  return request<PageResult<QuotationView>>({ url: '/sales/quotations', method: 'get', params });
}

export function fetchQuotation(id: string) {
  return request<QuotationView>({ url: `/sales/quotations/${id}`, method: 'get' });
}

export function createQuotation(data: QuotationPayload) {
  return request<string>({ url: '/sales/quotations', method: 'post', data });
}

export function updateQuotation(id: string, data: QuotationPayload) {
  return request<void>({ url: `/sales/quotations/${id}`, method: 'put', data });
}

export function deleteQuotation(id: string) {
  return request<void>({ url: `/sales/quotations/${id}`, method: 'delete' });
}

export interface ContractChangeView {
  id: string;
  changeType: string;
  sourceType: string | null;
  sourceId: string | null;
  summary: string | null;
  operatorId: string | null;
  operatorName: string | null;
  createdAt: string;
}

export function fetchContractChanges(id: string) {
  return request<ContractChangeView[]>({ url: `/sales/contracts/${id}/changes` });
}

export function submitQuotation(id: string) {
  return request<void>({ url: `/sales/quotations/${id}/submit`, method: 'post' });
}

export function sendQuotation(id: string) {
  return request<void>({ url: `/sales/quotations/${id}/send`, method: 'post' });
}

export function acceptQuotation(id: string) {
  return request<void>({ url: `/sales/quotations/${id}/accept`, method: 'post' });
}

export function rejectQuotation(id: string) {
  return request<void>({ url: `/sales/quotations/${id}/reject`, method: 'post' });
}

export function convertQuotation(id: string) {
  return request<string>({ url: `/sales/quotations/${id}/convert`, method: 'post' });
}

export interface PricePolicyPayload {
  name: string;
  customerId?: string | null;
  productId?: string | null;
  discountRate: number;
  minQuantity?: number;
  priority?: number;
  startDate?: string | null;
  endDate?: string | null;
  status?: number;
  remark?: string | null;
}

export interface PricePolicyView {
  id: string;
  name: string;
  customerId: string | null;
  customerName: string | null;
  productId: string | null;
  productName: string | null;
  discountRate: number;
  minQuantity: number;
  priority: number;
  startDate: string | null;
  endDate: string | null;
  status: number;
  remark: string | null;
  createdAt: string;
}

export interface PriceMatchView {
  policyId: string | null;
  policyName: string | null;
  productId: string;
  productName: string;
  listPrice: number;
  discountRate: number;
  finalPrice: number;
}

export function fetchPricePolicyPage(params: {
  current: number;
  size: number;
  keyword?: string;
  status?: number | null;
  customerId?: string;
  productId?: string;
}) {
  return request<PageResult<PricePolicyView>>({ url: '/sales/price-policies', method: 'get', params });
}

export function createPricePolicy(data: PricePolicyPayload) {
  return request<string>({ url: '/sales/price-policies', method: 'post', data });
}

export function updatePricePolicy(id: string, data: PricePolicyPayload) {
  return request<void>({ url: `/sales/price-policies/${id}`, method: 'put', data });
}

export function deletePricePolicy(id: string) {
  return request<void>({ url: `/sales/price-policies/${id}`, method: 'delete' });
}

export function matchPricePolicy(params: { customerId?: string; productId: string; quantity?: number }) {
  return request<PriceMatchView>({ url: '/sales/price-policies/match', method: 'get', params });
}

export interface InvoicePayload {
  companyId?: string | null;
  direction: string;
  invoiceType?: string;
  currency?: string;
  exchangeRate?: number | null;
  invoiceCode?: string | null;
  invoiceNo: string;
  partnerId: string;
  invoiceDate?: string | null;
  totalAmount: number;
  taxRate?: number;
  contractId?: string | null;
  purchaseOrderId?: string | null;
  remark?: string | null;
}

export interface InvoiceView {
  id: string;
  direction: string;
  invoiceType: string;
  currency: string;
  exchangeRate: number;
  invoiceCode: string | null;
  invoiceNo: string;
  partnerId: string;
  partnerName: string;
  invoiceDate: string | null;
  amountExclTax: number;
  taxRate: number;
  taxAmount: number;
  totalAmount: number;
  baseAmountExclTax: number;
  baseTaxAmount: number;
  baseTotalAmount: number;
  contractId: string | null;
  contractCode: string | null;
  purchaseOrderId: string | null;
  purchaseOrderCode: string | null;
  status: string;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
}

export function fetchInvoicePage(params: {
  current: number;
  size: number;
  keyword?: string;
  direction?: string;
  status?: string;
  from?: string;
  to?: string;
}) {
  return request<PageResult<InvoiceView>>({ url: '/finance/invoices', method: 'get', params });
}

export function fetchInvoice(id: string) {
  return request<InvoiceView>({ url: `/finance/invoices/${id}`, method: 'get' });
}

export function createInvoice(data: InvoicePayload) {
  return request<string>({ url: '/finance/invoices', method: 'post', data });
}

export function updateInvoice(id: string, data: InvoicePayload) {
  return request<void>({ url: `/finance/invoices/${id}`, method: 'put', data });
}

export function deleteInvoice(id: string) {
  return request<void>({ url: `/finance/invoices/${id}`, method: 'delete' });
}

export function redInvoice(id: string, reason?: string) {
  return request<string>({ url: `/finance/invoices/${id}/red`, method: 'post', params: { reason } });
}

export function voidInvoice(id: string) {
  return request<void>({ url: `/finance/invoices/${id}/void`, method: 'post' });
}

export interface InvoiceMatchAllocation {
  receiptId: string;
  receiveDate: string | null;
  baseAmount: number;
}

export interface InvoiceMatchView {
  invoiceId: string;
  invoiceNo: string;
  invoiceAmount: number;
  matchedAmount: number;
  remainingAmount: number;
  allocations: InvoiceMatchAllocation[];
}

export function fetchInvoiceMatching(id: string) {
  return request<InvoiceMatchView>({ url: `/finance/invoices/${id}/matching`, method: 'get' });
}

export interface ReceiptOption {
  receiptId: string;
  receiveDate: string | null;
  amount: number;
  allocatedAmount: number;
  availableAmount: number;
}

export function fetchInvoiceReceiptOptions(id: string) {
  return request<ReceiptOption[]>({ url: `/finance/invoices/${id}/matching/receipts` });
}

export function manualMatchInvoice(id: string, receiptId: string, amount: number) {
  return request<InvoiceMatchView>({
    url: `/finance/invoices/${id}/matching`,
    method: 'post',
    data: { receiptId, amount }
  });
}

export function autoMatchInvoice(id: string) {
  return request<InvoiceMatchView>({ url: `/finance/invoices/${id}/matching/auto`, method: 'post' });
}

export function clearInvoiceMatching(id: string) {
  return request<void>({ url: `/finance/invoices/${id}/matching`, method: 'delete' });
}

export interface InvoiceReconRow {
  contractId: string;
  contractCode: string;
  contractTitle: string;
  customerName: string | null;
  contractAmount: number;
  invoicedAmount: number;
  uninvoicedAmount: number;
  receivedAmount: number;
  outstandingAmount: number;
  invoiceOutstandingAmount: number;
  invoiceCount: number;
  status: string;
}

export interface InvoiceReconSummary {
  contractCount: number;
  contractAmount: number;
  invoicedAmount: number;
  receivedAmount: number;
  uninvoicedAmount: number;
  outstandingAmount: number;
  unlinkedInvoiceCount: number;
  unlinkedInvoiceAmount: number;
}

export interface InvoiceReconView {
  rows: InvoiceReconRow[];
  summary: InvoiceReconSummary;
}

/** Contract-level invoice / receivable reconciliation (base currency) */
export function fetchInvoiceReconciliation(keyword?: string, from?: string, to?: string) {
  return request<InvoiceReconView>({
    url: '/finance/invoices/reconciliation',
    method: 'get',
    params: { keyword, from, to }
  });
}

export function invoiceReconExportUrl(keyword?: string, from?: string, to?: string) {
  const query = new URLSearchParams();
  if (keyword) query.set('keyword', keyword);
  if (from) query.set('from', from);
  if (to) query.set('to', to);
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/finance/invoices/reconciliation/export?${query.toString()}`;
}

export interface ExpenseItemPayload {
  expenseDate?: string | null;
  category?: string | null;
  amount: number;
  remark?: string | null;
}

export interface ExpensePayload {
  companyId?: string | null;
  title: string;
  expenseDate?: string | null;
  payee?: string | null;
  remark?: string | null;
  items: ExpenseItemPayload[];
}

export interface ExpenseItemView {
  id: string;
  expenseDate: string | null;
  category: string | null;
  amount: number;
  remark: string | null;
}

export interface ExpenseView {
  id: string;
  code: string;
  applicantId: string;
  applicantName: string | null;
  employeeNo: string | null;
  deptId: string | null;
  title: string;
  expenseDate: string | null;
  totalAmount: number;
  status: string;
  payee: string | null;
  remark: string | null;
  submittedAt: string | null;
  approvedAt: string | null;
  paidAt: string | null;
  createdAt: string;
  items: ExpenseItemView[];
}

export function fetchExpensePage(params: {
  current: number;
  size: number;
  keyword?: string;
  status?: string;
  applicantId?: string;
}) {
  return request<PageResult<ExpenseView>>({ url: '/finance/expenses', method: 'get', params });
}

export function fetchExpense(id: string) {
  return request<ExpenseView>({ url: `/finance/expenses/${id}`, method: 'get' });
}

export function createExpense(data: ExpensePayload) {
  return request<string>({ url: '/finance/expenses', method: 'post', data });
}

export function updateExpense(id: string, data: ExpensePayload) {
  return request<void>({ url: `/finance/expenses/${id}`, method: 'put', data });
}

export function deleteExpense(id: string) {
  return request<void>({ url: `/finance/expenses/${id}`, method: 'delete' });
}

export function submitExpense(id: string) {
  return request<void>({ url: `/finance/expenses/${id}/submit`, method: 'post' });
}

export function payExpense(id: string) {
  return request<void>({ url: `/finance/expenses/${id}/pay`, method: 'post' });
}

export interface AttendancePayload {
  userId: string;
  period: string;
  standardDays?: number;
  attendanceDays?: number;
  leaveDays?: number;
  absentDays?: number;
  overtimeHours?: number;
  lateCount?: number;
  remark?: string | null;
}

export interface AttendanceView {
  id: string;
  period: string;
  userId: string;
  username: string | null;
  realName: string | null;
  standardDays: number;
  attendanceDays: number;
  leaveDays: number;
  absentDays: number;
  overtimeHours: number;
  lateCount: number;
  remark: string | null;
  createdAt: string;
}

export function fetchAttendancePage(params: {
  current: number;
  size: number;
  period?: string;
  keyword?: string;
  userId?: string;
}) {
  return request<PageResult<AttendanceView>>({ url: '/hr/attendance', method: 'get', params });
}

export function createAttendance(data: AttendancePayload) {
  return request<string>({ url: '/hr/attendance', method: 'post', data });
}

export function updateAttendance(id: string, data: AttendancePayload) {
  return request<void>({ url: `/hr/attendance/${id}`, method: 'put', data });
}

export function deleteAttendance(id: string) {
  return request<void>({ url: `/hr/attendance/${id}`, method: 'delete' });
}

export interface AttendanceSetting {
  workStart: string;
  workEnd: string;
  flexMinutes: number;
  companyNetworkName: string | null;
  allowedIpCidrs: string | null;
  allowedSsids: string | null;
  allowedBssids: string | null;
}

export interface HolidayView {
  id: string;
  holidayDate: string;
  name: string;
  type: string;
}

export interface AttendanceClockView {
  id: string;
  workDate: string;
  clockType: 'IN' | 'OUT';
  clockTime: string;
  method: 'COMPANY' | 'FIELD' | 'MAKEUP' | string;
  status: string;
  reason: string | null;
  wifiSsid: string | null;
  slotNo?: number | null;
  slotLabel?: string | null;
  source?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  address?: string | null;
  device?: string | null;
}

export interface ClockStatus {
  date: string;
  workday: boolean;
  holidayName: string | null;
  onCompanyNetwork: boolean;
  networkLabel: string;
  companyNetworkName: string | null;
  workStart: string;
  workEnd: string;
  flexMinutes: number;
  canClockIn: boolean;
  canClockOut: boolean;
  records: AttendanceClockView[];
  groupName?: string | null;
  shiftName?: string | null;
  shiftType?: string | null;
  segments?: ClockSegment[];
  nextPunch?: NextPunch | null;
  canPunch?: boolean;
  punchHint?: string | null;
  locationMatched?: boolean;
  locationLabel?: string | null;
  locations?: ClockLocation[];
  fieldEnabled?: boolean;
  fieldNeedReason?: boolean;
  allowMakeup?: boolean;
  freeClock?: boolean;
  todayStatus?: string | null;
  lateMinutes?: number;
  earlyMinutes?: number;
  missingCount?: number;
  overtimeMinutes?: number;
}

export interface ClockSegment {
  slotNo: number;
  label: string | null;
  start: string | null;
  end: string | null;
  inTime: string | null;
  outTime: string | null;
  inStatus: string | null;
  outStatus: string | null;
  complete: boolean;
  missing: boolean;
}

export interface NextPunch {
  slotNo: number;
  clockType: 'IN' | 'OUT';
  label: string | null;
  start: string | null;
  end: string | null;
}

export interface ClockLocation {
  name: string;
  address: string | null;
  latitude: number;
  longitude: number;
  radius: number;
}

export interface ShiftSegment {
  start: string;
  end: string;
}

export interface ShiftView {
  id: string;
  name: string;
  shiftType: string;
  workStart: string;
  workEnd: string;
  segments: ShiftSegment[];
  flexStartMinutes: number;
  flexEndMinutes: number;
  workDays: string;
  color: string | null;
  status: number;
  sort: number;
}

export interface ShiftPayload {
  name: string;
  shiftType: string;
  workStart: string;
  workEnd: string;
  segments: ShiftSegment[];
  flexStartMinutes: number;
  flexEndMinutes: number;
  workDays: string;
  color?: string | null;
  status: number;
  sort: number;
}

export interface AttendanceGroupView {
  id: string;
  name: string;
  shiftId: string | null;
  shiftName: string | null;
  clockMethods: string[];
  wifiSsids: string | null;
  wifiBssids: string | null;
  allowedIpCidrs: string | null;
  locations: ClockLocation[];
  fieldEnabled: boolean;
  fieldNeedReason: boolean;
  lateGraceMinutes: number;
  earlyGraceMinutes: number;
  lateDeductEnabled: boolean;
  lateDeductMode: string;
  lateDeductAmount: number;
  lateDeductFreeCount: number;
  lateDeductCap: number;
  overtimeEnabled: boolean;
  overtimeThresholdMinutes: number;
  allowMakeup: boolean;
  isDefault: boolean;
  status: number;
  sort: number;
  userIds: string[];
  memberCount: number;
  createdAt: string | null;
}

export interface AttendanceGroupPayload {
  name: string;
  shiftId: string | null;
  clockMethods: string[];
  wifiSsids: string | null;
  wifiBssids: string | null;
  allowedIpCidrs: string | null;
  locations: ClockLocation[];
  fieldEnabled: boolean;
  fieldNeedReason: boolean;
  lateGraceMinutes: number;
  earlyGraceMinutes: number;
  lateDeductEnabled: boolean;
  lateDeductMode: string;
  lateDeductAmount: number;
  lateDeductFreeCount: number;
  lateDeductCap: number;
  overtimeEnabled: boolean;
  overtimeThresholdMinutes: number;
  allowMakeup: boolean;
  isDefault: boolean;
  status: number;
  sort: number;
  userIds: string[];
}

export interface AttendanceReportRow {
  userId: string;
  username: string | null;
  realName: string | null;
  groupName: string | null;
  shiftName: string | null;
  shouldDays: number;
  actualDays: number;
  lateCount: number;
  lateMinutes: number;
  earlyCount: number;
  earlyMinutes: number;
  missingCount: number;
  absentDays: number;
  leaveDays: number;
  overtimeHours: number;
}

export interface AttendanceDayView {
  workDate: string;
  dayType: string;
  status: string;
  inTime: string | null;
  outTime: string | null;
  lateMinutes: number;
  earlyMinutes: number;
  workMinutes: number;
  overtimeMinutes: number;
  missingCount: number;
  leaveDays: number;
  remark: string | null;
  manualOverride?: number;
}

export interface AttendanceApplyView {
  id: string;
  code: string;
  userId: string;
  username: string | null;
  realName: string | null;
  applyType: string;
  applyDate: string;
  startTime: string | null;
  endTime: string | null;
  slotNo: number | null;
  clockType: string | null;
  duration: number | null;
  reason: string;
  status: string;
  remark: string | null;
  createdAt: string;
  canApprove?: boolean;
}

export interface AttendanceApplyPayload {
  applyType: string;
  applyDate: string;
  startTime?: string | null;
  endTime?: string | null;
  slotNo?: number | null;
  clockType?: string | null;
  duration?: number | null;
  reason: string;
}

export function fetchShifts() {
  return request<ShiftView[]>({ url: '/hr/attendance/shifts' });
}

export function createShift(data: ShiftPayload) {
  return request<ShiftView>({ url: '/hr/attendance/shifts', method: 'post', data });
}

export function updateShift(id: string, data: ShiftPayload) {
  return request<ShiftView>({ url: `/hr/attendance/shifts/${id}`, method: 'put', data });
}

export function deleteShift(id: string) {
  return request<void>({ url: `/hr/attendance/shifts/${id}`, method: 'delete' });
}

export function fetchAttendanceGroups() {
  return request<AttendanceGroupView[]>({ url: '/hr/attendance/groups' });
}

export function createAttendanceGroup(data: AttendanceGroupPayload) {
  return request<AttendanceGroupView>({ url: '/hr/attendance/groups', method: 'post', data });
}

export function updateAttendanceGroup(id: string, data: AttendanceGroupPayload) {
  return request<AttendanceGroupView>({ url: `/hr/attendance/groups/${id}`, method: 'put', data });
}

export function deleteAttendanceGroup(id: string) {
  return request<void>({ url: `/hr/attendance/groups/${id}`, method: 'delete' });
}

export function fetchAttendanceReport(params: {
  period?: string;
  keyword?: string;
  userId?: string;
  current: number;
  size: number;
}) {
  return request<PageResult<AttendanceReportRow>>({ url: '/hr/attendance/report', method: 'get', params });
}

export function fetchAttendanceReportDetail(userId: string, period: string) {
  return request<AttendanceDayView[]>({
    url: '/hr/attendance/report/detail',
    method: 'get',
    params: { userId, period }
  });
}

export function recalculateAttendance(period: string, userId?: string) {
  return request<number>({
    url: '/hr/attendance/recalculate',
    method: 'post',
    params: { period, userId }
  });
}

export interface AttendanceSummary {
  month: string;
  shouldDays: number;
  actualDays: number;
  lateCount: number;
  lateMinutes: number;
  earlyCount: number;
  earlyMinutes: number;
  missingCount: number;
  absentDays: number;
  leaveDays: number;
  overtimeHours: number;
}

export function fetchMyAttendanceSummary(month: string) {
  return request<AttendanceSummary>({ url: '/hr/attendance/mine/summary', method: 'get', params: { month } });
}

export function fetchMyAttendanceCalendar(month: string) {
  return request<AttendanceDayView[]>({
    url: '/hr/attendance/mine/calendar',
    method: 'get',
    params: { month }
  });
}

export function approveAttendanceApply(id: string, comment?: string) {
  return request<void>({ url: `/hr/attendance/applies/${id}/approve`, method: 'post', data: { comment } });
}

export function rejectAttendanceApply(id: string, comment?: string) {
  return request<void>({ url: `/hr/attendance/applies/${id}/reject`, method: 'post', data: { comment } });
}

export interface AttendanceDayAdjustPayload {
  userId: string;
  workDate: string;
  action: 'NORMAL' | 'ABSENT' | 'CLOCK' | 'RESET';
  slotNo?: number;
  inTime?: string | null;
  outTime?: string | null;
  reason: string;
}

export function adjustAttendanceDay(data: AttendanceDayAdjustPayload) {
  return request<void>({ url: '/hr/attendance/days/adjust', method: 'put', data });
}

export function fetchAttendanceApplies(params: {
  current: number;
  size: number;
  status?: string;
  applyType?: string;
  month?: string;
  keyword?: string;
}) {
  return request<PageResult<AttendanceApplyView>>({ url: '/hr/attendance/applies', method: 'get', params });
}

export function fetchMyAttendanceApplies(params: { current: number; size: number }) {
  return request<PageResult<AttendanceApplyView>>({
    url: '/hr/attendance/applies/my',
    method: 'get',
    params
  });
}

export function submitAttendanceApply(data: AttendanceApplyPayload) {
  return request<AttendanceApplyView>({ url: '/hr/attendance/applies', method: 'post', data });
}

export function cancelAttendanceApply(id: string) {
  return request<void>({ url: `/hr/attendance/applies/${id}/cancel`, method: 'post' });
}

export function fetchClockStatus(params: {
  wifiSsid?: string;
  wifiBssid?: string;
  latitude?: number;
  longitude?: number;
}) {
  return request<ClockStatus>({ url: '/hr/attendance/clock/status', method: 'get', params });
}

export function clockAttendance(data: {
  clockType: 'IN' | 'OUT';
  reason?: string | null;
  wifiSsid?: string | null;
  wifiBssid?: string | null;
  slotNo?: number | null;
  latitude?: number | null;
  longitude?: number | null;
  address?: string | null;
  device?: string | null;
}) {
  return request<AttendanceClockView>({ url: '/hr/attendance/clock', method: 'post', data });
}

export function fetchAttendanceSetting() {
  return request<AttendanceSetting>({ url: '/hr/attendance/setting' });
}

export function updateAttendanceSetting(data: AttendanceSetting) {
  return request<AttendanceSetting>({ url: '/hr/attendance/setting', method: 'put', data });
}

export function fetchHolidays(year: number) {
  return request<HolidayView[]>({ url: '/hr/attendance/holidays', method: 'get', params: { year } });
}

export function createHoliday(data: { holidayDate: string; name: string; type: string }) {
  return request<string>({ url: '/hr/attendance/holidays', method: 'post', data });
}

export function deleteHoliday(id: string) {
  return request<void>({ url: `/hr/attendance/holidays/${id}`, method: 'delete' });
}

export function fetchMyClocks(month?: string) {
  return request<AttendanceClockView[]>({
    url: '/hr/attendance/clocks/mine',
    method: 'get',
    params: { month }
  });
}

export interface LeaveType {
  id: string;
  code: string;
  name: string;
  annualQuotaDays: number | null;
  usedDays: number;
  remainingDays: number | null;
}

export interface LeaveRequestView {
  id: string;
  code: string;
  userId: string;
  username: string | null;
  realName: string | null;
  typeId: string;
  typeName: string;
  startDate: string;
  endDate: string;
  days: number;
  halfDay: string | null;
  reason: string;
  status: string;
  createdAt: string;
}

export function fetchLeaveTypes() {
  return request<LeaveType[]>({ url: '/hr/leave/types' });
}

export function fetchMyLeaveRequests(params: { current: number; size: number }) {
  return request<PageResult<LeaveRequestView>>({ url: '/hr/leave/requests/my', method: 'get', params });
}

export function submitLeaveRequest(data: {
  typeId: string;
  startDate: string;
  endDate: string;
  halfDay?: string | null;
  reason: string;
}) {
  return request<LeaveRequestView>({ url: '/hr/leave/requests', method: 'post', data });
}

export function cancelLeaveRequest(id: string) {
  return request<void>({ url: `/hr/leave/requests/${id}/cancel`, method: 'post' });
}

export function fetchLeaveAdminPage(params: {
  current: number;
  size: number;
  status?: string;
  userId?: string;
  month?: string;
  keyword?: string;
}) {
  return request<PageResult<LeaveRequestView>>({ url: '/hr/leave/requests', method: 'get', params });
}

export function aggregateAttendance(period: string, userId?: string) {
  return request<number>({
    url: '/hr/attendance/aggregate',
    method: 'post',
    params: { period, userId }
  });
}

export interface AccountPayload {
  code: string;
  name: string;
  category: string;
  direction: string;
  parentId?: string | null;
  status?: number;
  remark?: string | null;
}

export interface AccountView {
  id: string;
  code: string;
  name: string;
  category: string;
  direction: string;
  parentId: string | null;
  parentName: string | null;
  level: number;
  status: number;
  remark: string | null;
  createdAt: string;
}

export function fetchAccountPage(params: {
  current: number;
  size: number;
  keyword?: string;
  category?: string;
  status?: number | null;
}) {
  return request<PageResult<AccountView>>({ url: '/finance/accounts', method: 'get', params });
}

export function fetchAccountOptions() {
  return request<AccountView[]>({ url: '/finance/accounts/options', method: 'get' });
}

export function createAccount(data: AccountPayload) {
  return request<string>({ url: '/finance/accounts', method: 'post', data });
}

export function updateAccount(id: string, data: AccountPayload) {
  return request<void>({ url: `/finance/accounts/${id}`, method: 'put', data });
}

export function deleteAccount(id: string) {
  return request<void>({ url: `/finance/accounts/${id}`, method: 'delete' });
}

export interface VoucherEntryPayload {
  accountId: string;
  summary?: string | null;
  debit?: number;
  credit?: number;
}

export interface VoucherPayload {
  companyId?: string | null;
  voucherDate: string;
  remark?: string | null;
  sourceType?: string | null;
  entries: VoucherEntryPayload[];
}

export interface VoucherEntryView {
  id: string;
  lineNo: number;
  accountId: string;
  accountCode: string;
  accountName: string;
  summary: string | null;
  debit: number;
  credit: number;
}

export interface VoucherView {
  id: string;
  code: string;
  voucherDate: string;
  period: string;
  status: string;
  sourceType: string | null;
  sourceNo: string | null;
  totalDebit: number;
  totalCredit: number;
  remark: string | null;
  postedAt: string | null;
  createdAt: string;
  entries: VoucherEntryView[];
}

export function fetchVoucherPage(params: {
  current: number;
  size: number;
  keyword?: string;
  period?: string;
  status?: string;
  sourceType?: string;
}) {
  return request<PageResult<VoucherView>>({ url: '/finance/vouchers', method: 'get', params });
}

export function fetchVoucher(id: string) {
  return request<VoucherView>({ url: `/finance/vouchers/${id}`, method: 'get' });
}

export function createVoucher(data: VoucherPayload) {
  return request<string>({ url: '/finance/vouchers', method: 'post', data });
}

export function updateVoucher(id: string, data: VoucherPayload) {
  return request<void>({ url: `/finance/vouchers/${id}`, method: 'put', data });
}

export function deleteVoucher(id: string) {
  return request<void>({ url: `/finance/vouchers/${id}`, method: 'delete' });
}

export function postVoucher(id: string) {
  return request<void>({ url: `/finance/vouchers/${id}/post`, method: 'post' });
}

export interface TrialBalanceRow {
  accountId: string;
  code: string;
  name: string;
  category: string | null;
  direction: string | null;
  debitTotal: number;
  creditTotal: number;
  balance: number;
}

export interface TrialBalanceView {
  from: string;
  to: string;
  totalDebit: number;
  totalCredit: number;
  rows: TrialBalanceRow[];
}

export function fetchTrialBalance(params: { from?: string; to?: string }) {
  return request<TrialBalanceView>({ url: '/finance/ledger/trial-balance', method: 'get', params });
}

export function closeProfit(period: string) {
  return request<string>({ url: '/finance/ledger/close-profit', method: 'post', params: { period } });
}

export interface BankAccountPayload {
  companyId?: string | null;
  name: string;
  accountNo: string;
  bankName?: string | null;
  glAccountCode?: string;
  currency?: string;
  openingBalance?: number;
  status?: number;
  remark?: string | null;
}

export interface BankAccountView {
  id: string;
  name: string;
  accountNo: string;
  bankName: string | null;
  glAccountCode: string;
  currency: string;
  openingBalance: number;
  status: number;
  remark: string | null;
  createdAt: string;
}

export function fetchBankAccountPage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<BankAccountView>>({ url: '/finance/bank-accounts', method: 'get', params });
}

export function fetchBankAccountOptions() {
  return request<BankAccountView[]>({ url: '/finance/bank-accounts/options', method: 'get' });
}

export function createBankAccount(data: BankAccountPayload) {
  return request<string>({ url: '/finance/bank-accounts', method: 'post', data });
}

export function updateBankAccount(id: string, data: BankAccountPayload) {
  return request<void>({ url: `/finance/bank-accounts/${id}`, method: 'put', data });
}

export function deleteBankAccount(id: string) {
  return request<void>({ url: `/finance/bank-accounts/${id}`, method: 'delete' });
}

export interface BankStatementPayload {
  bankAccountId: string;
  transactionDate: string;
  direction: string;
  amount: number;
  counterparty?: string | null;
  summary?: string | null;
  remark?: string | null;
}

export interface BankStatementView {
  id: string;
  bankAccountId: string;
  bankAccountName: string | null;
  transactionDate: string;
  direction: string;
  amount: number;
  counterparty: string | null;
  summary: string | null;
  externalId: string | null;
  status: string;
  matchedType: string | null;
  matchedId: string | null;
  matchedNo: string | null;
  matchedAt: string | null;
  remark: string | null;
  createdAt: string;
}

export interface BankMatchCandidate {
  id: string;
  code: string;
  voucherDate: string;
  sourceNo: string | null;
  totalDebit: number;
  totalCredit: number;
  remark: string | null;
}

export interface BankSummaryView {
  bankAccountId: string;
  accountNo: string;
  bookBalance: number;
  statementBalance: number;
  difference: number;
  unmatchedCount: number;
}

export function fetchBankStatementPage(params: {
  current: number;
  size: number;
  bankAccountId?: string;
  status?: string;
  from?: string;
  to?: string;
}) {
  return request<PageResult<BankStatementView>>({ url: '/finance/bank-recon/statements', method: 'get', params });
}

export function createBankStatement(data: BankStatementPayload) {
  return request<string>({ url: '/finance/bank-recon/statements', method: 'post', data });
}

export function updateBankStatement(id: string, data: BankStatementPayload) {
  return request<void>({ url: `/finance/bank-recon/statements/${id}`, method: 'put', data });
}

export function deleteBankStatement(id: string) {
  return request<void>({ url: `/finance/bank-recon/statements/${id}`, method: 'delete' });
}

export function fetchBankMatchCandidates(id: string) {
  return request<BankMatchCandidate[]>({ url: `/finance/bank-recon/statements/${id}/candidates`, method: 'get' });
}

export function matchBankStatement(id: string, voucherId: string) {
  return request<void>({
    url: `/finance/bank-recon/statements/${id}/match`,
    method: 'post',
    params: { voucherId }
  });
}

export function unmatchBankStatement(id: string) {
  return request<void>({ url: `/finance/bank-recon/statements/${id}/unmatch`, method: 'post' });
}

export function autoMatchBankStatements(bankAccountId: string) {
  return request<number>({
    url: '/finance/bank-recon/auto-match',
    method: 'post',
    params: { bankAccountId }
  });
}

export function fetchBankSummary(params: { bankAccountId: string; to?: string }) {
  return request<BankSummaryView>({ url: '/finance/bank-recon/summary', method: 'get', params });
}

export interface WebhookPayload {
  name: string;
  channel: string;
  webhookUrl: string;
  secret?: string | null;
  events?: string;
  enabled?: number;
  remark?: string | null;
}

export interface WebhookView {
  id: string;
  name: string;
  channel: string;
  webhookUrl: string;
  hasSecret: boolean;
  events: string;
  enabled: number;
  remark: string | null;
  createdAt: string;
}

export function fetchWebhookPage(params: { current: number; size: number; keyword?: string; enabled?: number | null }) {
  return request<PageResult<WebhookView>>({ url: '/system/webhooks', method: 'get', params });
}

export function createWebhook(data: WebhookPayload) {
  return request<string>({ url: '/system/webhooks', method: 'post', data });
}

export function updateWebhook(id: string, data: WebhookPayload) {
  return request<void>({ url: `/system/webhooks/${id}`, method: 'put', data });
}

export function deleteWebhook(id: string) {
  return request<void>({ url: `/system/webhooks/${id}`, method: 'delete' });
}

export function testWebhook(id: string) {
  return request<void>({ url: `/system/webhooks/${id}/test`, method: 'post' });
}

export interface CurrencyPayload {
  code: string;
  name: string;
  symbol?: string | null;
  rateToBase: number;
  status?: number;
  remark?: string | null;
}

export interface CurrencyView {
  id: string;
  code: string;
  name: string;
  symbol: string | null;
  rateToBase: number;
  status: number;
  remark: string | null;
  createdAt: string;
}

export function fetchCurrencyPage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<CurrencyView>>({ url: '/finance/currencies', method: 'get', params });
}

export function fetchCurrencyOptions() {
  return request<CurrencyView[]>({ url: '/finance/currencies/options', method: 'get' });
}

export function createCurrency(data: CurrencyPayload) {
  return request<string>({ url: '/finance/currencies', method: 'post', data });
}

export function updateCurrency(id: string, data: CurrencyPayload) {
  return request<void>({ url: `/finance/currencies/${id}`, method: 'put', data });
}

export function deleteCurrency(id: string) {
  return request<void>({ url: `/finance/currencies/${id}`, method: 'delete' });
}

export interface ApiKeyPayload {
  name: string;
  scopes: string;
  status?: number;
  remark?: string | null;
}

export interface ApiKeyView {
  id: string;
  name: string;
  accessKey: string;
  scopes: string;
  status: number;
  lastUsedAt: string | null;
  requestCount: number;
  remark: string | null;
  createdAt: string;
}

export interface ApiKeyCreatedView {
  id: string;
  accessKey: string;
  secret: string;
}

export function fetchApiKeyPage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<ApiKeyView>>({ url: '/system/api-keys', method: 'get', params });
}

export function createApiKey(data: ApiKeyPayload) {
  return request<ApiKeyCreatedView>({ url: '/system/api-keys', method: 'post', data });
}

export function updateApiKey(id: string, data: ApiKeyPayload) {
  return request<void>({ url: `/system/api-keys/${id}`, method: 'put', data });
}

export function deleteApiKey(id: string) {
  return request<void>({ url: `/system/api-keys/${id}`, method: 'delete' });
}

export function rotateApiKey(id: string) {
  return request<ApiKeyCreatedView>({ url: `/system/api-keys/${id}/rotate`, method: 'post' });
}

export interface EinvoicePayload {
  invoiceId: string;
  buyerName: string;
  buyerTaxNo?: string | null;
  sellerName: string;
  sellerTaxNo?: string | null;
  remark?: string | null;
}

export interface EinvoiceView {
  id: string;
  invoiceId: string;
  invoiceNo: string;
  einvoiceNo: string;
  buyerName: string;
  buyerTaxNo: string | null;
  sellerName: string;
  sellerTaxNo: string | null;
  currency: string;
  amountExclTax: number;
  taxAmount: number;
  totalAmount: number;
  baseTotalAmount: number;
  status: string;
  issuedAt: string | null;
  remark: string | null;
  createdAt: string;
}

export function fetchEinvoicePage(params: { current: number; size: number; keyword?: string; status?: string }) {
  return request<PageResult<EinvoiceView>>({ url: '/finance/einvoices', method: 'get', params });
}

export function fetchEinvoice(id: string) {
  return request<EinvoiceView>({ url: `/finance/einvoices/${id}`, method: 'get' });
}

export function issueEinvoice(data: EinvoicePayload) {
  return request<string>({ url: '/finance/einvoices/issue', method: 'post', data });
}

export function voidEinvoice(id: string) {
  return request<void>({ url: `/finance/einvoices/${id}/void`, method: 'post' });
}

export function bankStatementTemplateUrl() {
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/finance/bank-recon/statements/template`;
}

export async function importBankStatements(bankAccountId: string, file: File) {
  const data = new FormData();
  data.append('file', file);
  const token = localStg.get('token');
  try {
    const response = await fetch(
      `${import.meta.env.VITE_SERVICE_BASE_URL}/finance/bank-recon/statements/import?bankAccountId=${encodeURIComponent(bankAccountId)}`,
      {
        method: 'POST',
        headers: token ? { Authorization: `Bearer ${token}` } : {},
        body: data
      }
    );
    const json = await response.json();
    if (json.code !== '0000') {
      return { data: null, error: json };
    }
    return { data: json.data as ImportResult, error: null };
  } catch {
    return { data: null, error: { code: 'NETWORK', msg: '导入失败', traceId: '' } };
  }
}

export interface ChannelOrderItemView {
  id: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  amount: number;
  remark: string | null;
}

export interface ChannelOrderView {
  id: string;
  channel: string;
  externalNo: string;
  customerId: string;
  customerName: string;
  orderDate: string | null;
  totalAmount: number;
  status: string;
  contractId: string | null;
  contractCode: string | null;
  remark: string | null;
  createdAt: string;
  items: ChannelOrderItemView[];
}

export function fetchChannelOrderPage(params: {
  current: number;
  size: number;
  keyword?: string;
  channel?: string;
  status?: string;
}) {
  return request<PageResult<ChannelOrderView>>({ url: '/sales/channel-orders', method: 'get', params });
}

export function fetchChannelOrder(id: string) {
  return request<ChannelOrderView>({ url: `/sales/channel-orders/${id}`, method: 'get' });
}

export function channelOrderTemplateUrl() {
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/sales/channel-orders/template`;
}

export async function importChannelOrders(file: File) {
  const data = new FormData();
  data.append('file', file);
  const token = localStg.get('token');
  try {
    const response = await fetch(`${import.meta.env.VITE_SERVICE_BASE_URL}/sales/channel-orders/import`, {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: data
    });
    const json = await response.json();
    if (json.code !== '0000') {
      return { data: null, error: json };
    }
    return { data: json.data as ImportResult, error: null };
  } catch {
    return { data: null, error: { code: 'NETWORK', msg: '导入失败', traceId: '' } };
  }
}

export function convertChannelOrder(id: string) {
  return request<string>({ url: `/sales/channel-orders/${id}/convert`, method: 'post' });
}

export function deleteChannelOrder(id: string) {
  return request<void>({ url: `/sales/channel-orders/${id}`, method: 'delete' });
}

export interface FinancialReportRow {
  code: string;
  name: string;
  category: string | null;
  amount: number;
}

export interface IncomeStatementView {
  from: string;
  to: string;
  revenue: number;
  expense: number;
  profit: number;
  rows: FinancialReportRow[];
}

export interface BalanceSheetView {
  asOf: string;
  totalAssets: number;
  totalLiabilities: number;
  totalEquity: number;
  rows: FinancialReportRow[];
}

export function fetchIncomeStatement(params: { from?: string; to?: string }) {
  return request<IncomeStatementView>({ url: '/finance/ledger/income-statement', method: 'get', params });
}

export function fetchBalanceSheet(params: { asOf?: string }) {
  return request<BalanceSheetView>({ url: '/finance/ledger/balance-sheet', method: 'get', params });
}

export interface CashFlowRow {
  sourceType: string;
  label: string;
  category: string;
  amount: number;
}

export interface CashFlowView {
  from: string;
  to: string;
  operatingNet: number;
  investingNet: number;
  financingNet: number;
  net: number;
  rows: CashFlowRow[];
}

export function fetchCashFlow(params: { from?: string; to?: string }) {
  return request<CashFlowView>({ url: '/finance/ledger/cash-flow', method: 'get', params });
}

export interface EquityStatementRow {
  code: string;
  name: string;
  opening: number;
  increase: number;
  decrease: number;
  ending: number;
}

export interface EquityStatementView {
  asOf: string;
  openingTotal: number;
  increaseTotal: number;
  decreaseTotal: number;
  endingTotal: number;
  rows: EquityStatementRow[];
}

export function fetchEquityStatement(params: { asOf?: string }) {
  return request<EquityStatementView>({ url: '/finance/ledger/equity-statement', method: 'get', params });
}

export interface OpeningBalanceRow {
  accountId: string;
  code: string;
  name: string;
  category: string;
  direction: string;
  debit: number;
  credit: number;
}

export interface OpeningBalanceView {
  year: number;
  totalDebit: number;
  totalCredit: number;
  rows: OpeningBalanceRow[];
}

export function fetchOpeningBalances(year: number) {
  return request<OpeningBalanceView>({ url: '/finance/opening-balances', method: 'get', params: { year } });
}

export function saveOpeningBalances(data: {
  year: number;
  entries: { accountId: string; debit: number; credit: number }[];
}) {
  return request<void>({ url: '/finance/opening-balances', method: 'put', data });
}

export interface BankChannelPayload {
  name: string;
  bankAccountId: string;
  provider?: string;
  apiUrl: string;
  appKey?: string | null;
  appSecret?: string | null;
  enabled?: number;
  remark?: string | null;
}

export interface BankChannelView {
  id: string;
  name: string;
  bankAccountId: string;
  bankAccountName: string | null;
  provider: string;
  apiUrl: string;
  appKey: string | null;
  hasSecret: boolean;
  enabled: number;
  lastSyncAt: string | null;
  remark: string | null;
  createdAt: string;
}

export interface BankSyncResult {
  imported: number;
  skipped: number;
  message: string;
}

export function fetchBankChannelPage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<BankChannelView>>({ url: '/finance/bank-channels', method: 'get', params });
}

export function createBankChannel(data: BankChannelPayload) {
  return request<string>({ url: '/finance/bank-channels', method: 'post', data });
}

export function updateBankChannel(id: string, data: BankChannelPayload) {
  return request<void>({ url: `/finance/bank-channels/${id}`, method: 'put', data });
}

export function deleteBankChannel(id: string) {
  return request<void>({ url: `/finance/bank-channels/${id}`, method: 'delete' });
}

export function syncBankChannel(id: string) {
  return request<BankSyncResult>({ url: `/finance/bank-channels/${id}/sync`, method: 'post' });
}

export interface TenantPayload {
  code: string;
  name: string;
  plan?: string;
  maxUsers?: number;
  logoUrl?: string | null;
  themeColor?: string | null;
  domain?: string | null;
  billingEmail?: string | null;
  billingPhone?: string | null;
  autoRenew?: boolean;
  autoCharge?: boolean;
  paymentCustomerId?: string | null;
  requireMfa?: boolean;
  status?: number;
  expireAt?: string | null;
  adminUsername?: string | null;
  adminPassword?: string | null;
  remark?: string | null;
}

export interface TenantView {
  id: string;
  code: string;
  name: string;
  plan: string;
  maxUsers: number;
  logoUrl: string | null;
  themeColor: string | null;
  domain: string | null;
  billingEmail: string | null;
  billingPhone: string | null;
  autoRenew: boolean;
  autoCharge: boolean;
  paymentCustomerId: string | null;
  requireMfa: boolean;
  status: number;
  expireAt: string | null;
  remark: string | null;
  createdAt: string;
}

export function fetchTenantPage(params: { current: number; size: number; keyword?: string }) {
  return request<PageResult<TenantView>>({ url: '/system/tenants', method: 'get', params });
}

export function createTenant(data: TenantPayload) {
  return request<string>({ url: '/system/tenants', method: 'post', data });
}

export function updateTenant(id: string, data: TenantPayload) {
  return request<void>({ url: `/system/tenants/${id}`, method: 'put', data });
}

export function resetTenantAdminPassword(id: string, password: string) {
  return request<void>({
    url: `/system/tenants/${id}/reset-admin-password`,
    method: 'post',
    data: { password }
  });
}

export interface TenantPlan {
  code: string;
  name: string;
  monthlyPrice: number;
  includedUsers: number;
  extraSeatPrice: number;
}

export interface TenantBill {
  id: string;
  tenantId: string;
  billNo: string;
  plan: string;
  seats: number;
  periodStart: string;
  periodEnd: string;
  amount: number;
  status: string;
  paidAt: string | null;
  notifiedAt: string | null;
  overdue: boolean;
  remark: string | null;
  createdAt: string;
}

export interface TenantSyncResult {
  menusAdded: number;
  menusUpdated: number;
  menusDisabled: number;
  roleMenusAdded: number;
  accountsAdded: number;
  dictTypesAdded: number;
  dictItemsAdded: number;
  configsAdded: number;
  numberRulesAdded: number;
}

export function fetchTenantPlans() {
  return request<TenantPlan[]>({ url: '/system/tenants/plans' });
}

export function fetchTenantBills(id: string, params: { current: number; size: number }) {
  return request<PageResult<TenantBill>>({ url: `/system/tenants/${id}/bills`, method: 'get', params });
}

export function createTenantBill(
  id: string,
  data: { periodStart: string; periodEnd: string; plan?: string; seats?: number; remark?: string | null }
) {
  return request<string>({ url: `/system/tenants/${id}/bills`, method: 'post', data });
}

export function fetchMyTenantBills(params: { current: number; size: number }) {
  return request<PageResult<TenantBill>>({ url: '/billing/my/bills', method: 'get', params });
}

export interface TenantPaymentOrder {
  id: string;
  billId: string;
  orderNo: string;
  channel: string;
  amount: number;
  status: string;
  payUrl: string;
  paidAt: string | null;
  createdAt: string;
}

export function createTenantPaymentOrder(billId: string) {
  return request<TenantPaymentOrder>({
    url: `/billing/bills/${billId}/payment-order`,
    method: 'post'
  });
}

export interface DunningMessage {
  id: string;
  billId: string;
  channel: string;
  recipient: string;
  status: string;
  attempts: number;
  deliveryStatus: string;
  lastError: string | null;
  nextAttemptAt: string | null;
  sentAt: string | null;
  createdAt: string;
}

export function fetchTenantDunning(id: string, params: { current: number; size: number; billId?: string }) {
  return request<PageResult<DunningMessage>>({ url: `/system/tenants/${id}/dunning`, method: 'get', params });
}

export function retryTenantDunning(messageId: string) {
  return request<void>({ url: `/system/tenants/dunning/${messageId}/retry`, method: 'post' });
}

export function payTenantBill(billId: string) {
  return request<void>({ url: `/system/tenants/bills/${billId}/pay`, method: 'post' });
}

export function voidTenantBill(billId: string) {
  return request<void>({ url: `/system/tenants/bills/${billId}/void`, method: 'post' });
}

export function syncTenant(id: string) {
  return request<TenantSyncResult>({ url: `/system/tenants/${id}/sync`, method: 'post' });
}

export function syncAllTenants() {
  return request<TenantSyncResult>({ url: '/system/tenants/sync', method: 'post' });
}

export function syncTenantFull(id: string) {
  return request<TenantSyncResult>({ url: `/system/tenants/${id}/sync/full`, method: 'post' });
}

export function syncAllTenantsFull() {
  return request<TenantSyncResult>({ url: '/system/tenants/sync/full', method: 'post' });
}

export interface DeliveryItemPayload {
  contractItemId: string;
  quantity: number;
  remark?: string | null;
}

export interface DeliveryPayload {
  contractId: string;
  warehouseId: string;
  deliveryDate?: string | null;
  logisticsCompany?: string | null;
  trackingNo?: string | null;
  remark?: string | null;
  items: DeliveryItemPayload[];
}

export interface DeliveryItemView {
  id: string;
  contractItemId: string;
  productId: string | null;
  productName: string;
  unit: string | null;
  quantity: number;
  unitPrice: number;
  amount: number;
  unitCost: number;
  costAmount: number;
  remark: string | null;
}

export interface DeliveryView {
  id: string;
  code: string;
  contractId: string;
  contractCode: string | null;
  warehouseId: string;
  warehouseName: string | null;
  deliveryDate: string | null;
  logisticsCompany: string | null;
  trackingNo: string | null;
  shippedAt: string | null;
  receivedAt: string | null;
  receiver: string | null;
  logisticsStatus: string;
  status: string;
  totalQuantity: number;
  totalAmount: number;
  totalCost: number;
  remark: string | null;
  employeeName: string | null;
  employeeNo: string | null;
  createdAt: string;
  items: DeliveryItemView[];
}

export function fetchDeliveryPage(params: {
  current: number;
  size: number;
  keyword?: string;
  contractId?: string;
  status?: string;
  logisticsStatus?: string;
  employeeId?: string;
  deptId?: string;
}) {
  return request<PageResult<DeliveryView>>({ url: '/sales/deliveries', method: 'get', params });
}

export function fetchDelivery(id: string) {
  return request<DeliveryView>({ url: `/sales/deliveries/${id}`, method: 'get' });
}

export function createDelivery(data: DeliveryPayload) {
  return request<string>({ url: '/sales/deliveries', method: 'post', data });
}

export function updateDelivery(id: string, data: DeliveryPayload) {
  return request<void>({ url: `/sales/deliveries/${id}`, method: 'put', data });
}

export function deleteDelivery(id: string) {
  return request<void>({ url: `/sales/deliveries/${id}`, method: 'delete' });
}

export function confirmDelivery(id: string) {
  return request<void>({ url: `/sales/deliveries/${id}/confirm`, method: 'post' });
}

export function shipDelivery(id: string, logisticsCompany: string, trackingNo: string) {
  return request<void>({ url: `/sales/deliveries/${id}/ship`, method: 'post', data: { logisticsCompany, trackingNo } });
}

export function receiveDelivery(id: string, receiver: string) {
  return request<void>({ url: `/sales/deliveries/${id}/receive`, method: 'post', data: { receiver } });
}

export interface Company {
  id: string;
  tenantId: string;
  code: string;
  name: string;
  sort: number;
  status: number;
  isDefault: boolean;
}

export interface CompanyPayload {
  tenantId?: string;
  code: string;
  name: string;
  sort?: number;
  status?: number;
  isDefault?: boolean;
}

export function fetchMyCompanies() {
  return request<Company[]>({ url: '/system/companies/my' });
}

export function fetchCurrentCompanies() {
  return request<Company[]>({ url: '/system/companies/current' });
}

export function fetchTenantCompanies(tenantId: string) {
  return request<Company[]>({ url: '/system/companies', params: { tenantId } });
}

export function createTenantCompany(data: CompanyPayload) {
  return request<string>({ url: '/system/companies', method: 'post', data });
}

export function updateTenantCompany(id: string, data: CompanyPayload) {
  return request<void>({ url: `/system/companies/${id}`, method: 'put', data });
}

export function deleteTenantCompany(id: string) {
  return request<void>({ url: `/system/companies/${id}`, method: 'delete' });
}

export function deleteTenant(id: string) {
  return request<void>({ url: `/system/tenants/${id}`, method: 'delete' });
}

export interface Employee {
  id: string;
  employeeNo: string;
  name: string;
  gender: string | null;
  phone: string | null;
  email: string | null;
  idCard: string | null;
  companyId: string | null;
  companyName: string | null;
  deptId: string | null;
  deptName: string | null;
  postId: string | null;
  postName: string | null;
  userId: string | null;
  userName: string | null;
  hireDate: string | null;
  status: string;
  address: string | null;
  emergencyContact: string | null;
  emergencyPhone: string | null;
  remark: string | null;
  createdAt: string;
}

export interface EmployeePayload {
  employeeNo: string;
  name: string;
  gender?: string | null;
  phone?: string | null;
  email?: string | null;
  idCard?: string | null;
  companyId?: string | null;
  deptId?: string | null;
  postId?: string | null;
  userId?: string | null;
  hireDate?: string | null;
  status?: string;
  address?: string | null;
  emergencyContact?: string | null;
  emergencyPhone?: string | null;
  remark?: string | null;
}

export interface EmployeeOverview {
  employeeNo: string;
  employeeName: string;
  deptName: string | null;
  username: string | null;
  customerCount: number;
  leadCount: number;
  contractCount: number;
  contractAmount: number;
  quotationCount: number;
  deliveryCount: number;
  salesReturnCount: number;
  afterSaleCount: number;
  receiptAmount: number;
  commissionAmount: number;
  purchaseOrderCount: number;
  purchaseReturnCount: number;
  expenseAmount: number;
  approvalCount: number;
  payrollCount: number;
}

export interface EmployeeContract {
  id: string;
  employeeId: string;
  contractNo: string;
  contractType: string;
  startDate: string | null;
  endDate: string | null;
  status: string;
  remark: string | null;
  createdAt: string;
}

export interface EmployeeChange {
  id: string;
  employeeId: string;
  changeType: string;
  effectiveDate: string | null;
  fromDeptId: string | null;
  toDeptId: string | null;
  fromPostId: string | null;
  toPostId: string | null;
  reason: string | null;
  status: string;
  createdAt: string;
}

export interface EmployeeOption {
  id: string;
  name: string;
  employeeNo: string;
  deptId: string | null;
}

export function fetchEmployeeOptions() {
  return request<EmployeeOption[]>({ url: '/hr/employees/options', method: 'get' });
}

export interface UserOption {
  id: string;
  username: string;
  realName: string | null;
  deptId: string | null;
  status: number | null;
}

export function fetchUserOptions() {
  return request<UserOption[]>({ url: '/system/users/options', method: 'get' });
}

export function fetchEmployeePage(params: { current: number; size: number; keyword?: string; status?: string }) {
  return request<PageResult<Employee>>({ url: '/hr/employees', method: 'get', params });
}

export function fetchEmployeeOverview(id: string) {
  return request<EmployeeOverview>({ url: `/hr/employees/${id}/overview`, method: 'get' });
}
export function createEmployee(data: EmployeePayload) {
  return request<string>({ url: '/hr/employees', method: 'post', data });
}
export function updateEmployee(id: string, data: EmployeePayload) {
  return request<void>({ url: `/hr/employees/${id}`, method: 'put', data });
}
export function deleteEmployee(id: string) {
  return request<void>({ url: `/hr/employees/${id}`, method: 'delete' });
}
export function fetchEmployeeContracts(id: string) {
  return request<EmployeeContract[]>({ url: `/hr/employees/${id}/contracts` });
}
export function createEmployeeContract(id: string, data: Omit<EmployeeContract, 'id' | 'employeeId' | 'createdAt'>) {
  return request<string>({ url: `/hr/employees/${id}/contracts`, method: 'post', data });
}
export function fetchEmployeeChanges(id: string) {
  return request<EmployeeChange[]>({ url: `/hr/employees/${id}/changes` });
}
export function createEmployeeChange(
  id: string,
  data: {
    changeType: string;
    effectiveDate?: string | null;
    toDeptId?: string | null;
    toPostId?: string | null;
    reason?: string | null;
  }
) {
  return request<string>({ url: `/hr/employees/${id}/changes`, method: 'post', data });
}

export interface Lead {
  id: string;
  companyId: string | null;
  companyName: string | null;
  name: string;
  contact: string | null;
  phone: string | null;
  email: string | null;
  source: string | null;
  status: string;
  ownerId: string | null;
  ownerName: string | null;
  deptId: string | null;
  deptName: string | null;
  nextFollowTime: string | null;
  convertedCustomerId: string | null;
  remark: string | null;
  createdAt: string;
}

export interface LeadPayload {
  name: string;
  contact?: string | null;
  phone?: string | null;
  email?: string | null;
  source?: string | null;
  status?: string;
  companyId?: string | null;
  nextFollowTime?: string | null;
  remark?: string | null;
}

export function fetchLeadPage(params: { current: number; size: number; keyword?: string; status?: string }) {
  return request<PageResult<Lead>>({ url: '/crm/leads', method: 'get', params });
}
export function createLead(data: LeadPayload) {
  return request<string>({ url: '/crm/leads', method: 'post', data });
}
export function updateLead(id: string, data: LeadPayload) {
  return request<void>({ url: `/crm/leads/${id}`, method: 'put', data });
}
export function deleteLead(id: string) {
  return request<void>({ url: `/crm/leads/${id}`, method: 'delete' });
}

export function fetchLeadFollowUps(leadId: string) {
  return request<LeadFollowView[]>({ url: `/crm/leads/${leadId}/follow-ups`, method: 'get' });
}

export function addLeadFollowUp(leadId: string, data: { content: string; nextFollowTime?: string | null }) {
  return request<LeadFollowView>({ url: `/crm/leads/${leadId}/follow-ups`, method: 'post', data });
}
export function convertLead(id: string) {
  return request<string>({ url: `/crm/leads/${id}/convert`, method: 'post' });
}

export interface AfterSale {
  id: string;
  companyId: string | null;
  companyName: string | null;
  ticketNo: string;
  customerId: string | null;
  customerName: string | null;
  contractId: string | null;
  contractCode: string | null;
  type: string;
  status: string;
  inventoryStatus: string | null;
  laborHours?: number;
  laborRate?: number;
  partsCost?: number;
  otherCost?: number;
  repairCost?: number;
  description: string | null;
  resolution: string | null;
  ownerId: string | null;
  ownerName: string | null;
  createdAt: string;
  items: AfterSaleItem[];
}

export interface AfterSaleItem {
  id: string;
  productId: string;
  productName: string;
  quantity: number;
  warehouseId: string;
  locationId: string | null;
  batchNo: string | null;
  replacementProductId: string | null;
  replacementQuantity: number | null;
  stockInId: string | null;
  stockOutId: string | null;
  stockInCode: string | null;
  stockOutCode: string | null;
}

export interface AfterSaleItemPayload {
  productId: string;
  quantity: number;
  warehouseId: string;
  locationId?: string | null;
  batchNo?: string | null;
  replacementProductId?: string | null;
  replacementQuantity?: number | null;
}

export interface AfterSalePayload {
  ticketNo: string;
  customerId?: string | null;
  contractId?: string | null;
  type?: string;
  status?: string;
  laborHours?: number | null;
  laborRate?: number | null;
  partsCost?: number | null;
  otherCost?: number | null;
  description?: string | null;
  resolution?: string | null;
  companyId?: string | null;
  items?: AfterSaleItemPayload[] | null;
}

export function fetchAfterSalePage(params: {
  current: number;
  size: number;
  keyword?: string;
  status?: string;
  type?: string;
}) {
  return request<PageResult<AfterSale>>({ url: '/sales/after-sales', method: 'get', params });
}
export function createAfterSale(data: AfterSalePayload) {
  return request<string>({ url: '/sales/after-sales', method: 'post', data });
}
export function updateAfterSale(id: string, data: AfterSalePayload) {
  return request<void>({ url: `/sales/after-sales/${id}`, method: 'put', data });
}
export function deleteAfterSale(id: string) {
  return request<void>({ url: `/sales/after-sales/${id}`, method: 'delete' });
}
export function confirmAfterSaleExchange(id: string) {
  return request<void>({ url: `/sales/after-sales/${id}/confirm-exchange`, method: 'post' });
}

export interface InventoryLocation {
  id: string;
  warehouseId: string;
  warehouseName: string | null;
  temperatureZone?: string;
  isolationType?: string;
  code: string;
  name: string;
  status: number;
  remark: string | null;
  createdAt: string;
}

export function fetchLocationPage(params: { current: number; size: number; keyword?: string; warehouseId?: string }) {
  return request<PageResult<InventoryLocation>>({ url: '/inventory/locations', method: 'get', params });
}
export function createLocation(data: {
  warehouseId: string;
  temperatureZone?: string;
  isolationType?: string;
  code: string;
  name: string;
  status?: number;
  remark?: string;
}) {
  return request<string>({ url: '/inventory/locations', method: 'post', data });
}
export function updateLocation(
  id: string,
  data: { warehouseId: string; code: string; name: string; status?: number; remark?: string }
) {
  return request<void>({ url: `/inventory/locations/${id}`, method: 'put', data });
}
export function deleteLocation(id: string) {
  return request<void>({ url: `/inventory/locations/${id}`, method: 'delete' });
}

export interface BatchTraceBatch {
  productId: string;
  productCode: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  batchNo: string;
  productionDate: string | null;
  expiryDate: string | null;
  quantity: number;
}

export interface BatchTraceEvent {
  direction: string;
  quantity: number;
  bizType: string | null;
  bizId: string | null;
  bizNo: string | null;
  occurredAt: string;
  warehouseName: string;
  party: string | null;
}

export interface BatchTraceLink {
  sourceProductCode: string;
  sourceProductName: string;
  sourceBatchNo: string;
  targetProductCode: string;
  targetProductName: string;
  targetBatchNo: string;
  quantity: number;
  remark: string | null;
}

export interface BatchTraceView {
  batches: BatchTraceBatch[];
  events: BatchTraceEvent[];
  links: BatchTraceLink[];
}

export interface BatchLinkPayload {
  sourceProductId: string;
  sourceBatchNo: string;
  targetProductId: string;
  targetBatchNo: string;
  quantity: number;
  remark?: string | null;
}

export function createBatchLink(data: BatchLinkPayload) {
  return request<void>({ url: '/inventory/trace/batch/link', method: 'post', data });
}

export function fetchBatchTrace(params: { batchNo: string; productId?: string; warehouseId?: string }) {
  return request<BatchTraceView>({ url: '/inventory/trace/batch', method: 'get', params });
}

export interface SerialTraceView {
  serialNo: string;
  status: string;
  batchNo: string | null;
  productCode: string;
  productName: string;
  warehouseCode: string;
  warehouseName: string;
  stockInCode: string | null;
  stockInDate: string | null;
  stockOutCode: string | null;
  stockOutDate: string | null;
  customerName: string | null;
  inboundAt: string | null;
  outboundAt: string | null;
}

export function fetchSerialTrace(params: { serialNo: string; productId?: string }) {
  return request<SerialTraceView>({ url: '/inventory/trace/serial', method: 'get', params });
}

export interface LocationStockRow {
  productId: string;
  productCode: string;
  productName: string;
  warehouseId: string;
  warehouseName: string;
  locationId: string;
  locationCode: string;
  locationName: string;
  quantity: number;
}

export function fetchLocationStock(params: { warehouseId?: string; locationId?: string }) {
  return request<LocationStockRow[]>({ url: '/inventory/location-stock', method: 'get', params });
}

export interface LocationMovePayload {
  productId: string;
  warehouseId: string;
  fromLocationId?: string | null;
  toLocationId?: string | null;
  quantity: number;
  remark?: string | null;
}

export function upbinLocationStock(data: LocationMovePayload) {
  return request<void>({ url: '/inventory/location-stock/upbin', method: 'post', data });
}

export function pickLocationStock(data: LocationMovePayload) {
  return request<void>({ url: '/inventory/location-stock/pick', method: 'post', data });
}

export function moveLocationStock(data: LocationMovePayload) {
  return request<void>({ url: '/inventory/location-stock/move', method: 'post', data });
}

export interface RecycleBinRow {
  id: string;
  name: string | null;
  deletedAt: string | null;
}

export function fetchRecycleBin(params: { entity: string; current: number; size: number; keyword?: string }) {
  return request<PageResult<RecycleBinRow>>({ url: '/recycle-bin', method: 'get', params });
}

export function restoreRecycleItem(entity: string, id: string) {
  return request<void>({ url: `/recycle-bin/${entity}/${id}/restore`, method: 'post' });
}

export function batchRestoreRecycleItems(entity: string, ids: string[]) {
  return request<number>({ url: `/recycle-bin/${entity}/batch-restore`, method: 'post', data: { ids } });
}

export function batchPurgeRecycleItems(entity: string, ids: string[]) {
  return request<number>({ url: `/recycle-bin/${entity}/batch-purge`, method: 'post', data: { ids } });
}

export interface ApprovalConditionTestPayload {
  expression: string;
  bizType?: string | null;
  bizNo?: string | null;
  amount?: number | null;
  payload?: Record<string, string> | null;
}

export function testApprovalCondition(data: ApprovalConditionTestPayload) {
  const url = approvalApiUrl ? `${approvalApiUrl}/approval/condition-test` : '/approval-flows/condition-test';
  return request<boolean>({ url, method: 'post', data });
}

export interface ArReconciliationRow {
  customerId: string | null;
  customerName: string | null;
  subledgerOutstanding: number;
}

export interface ArReconciliationView {
  asOf: string;
  glBalance: number;
  subledgerBalance: number;
  difference: number;
  matched: boolean;
  rows: ArReconciliationRow[];
}

export function fetchArReconciliation(params: { asOf?: string }) {
  return request<ArReconciliationView>({ url: '/finance/ledger/ar-reconciliation', method: 'get', params });
}

export interface QualityInspection {
  id: string;
  companyId: string | null;
  code: string;
  inspectionType: string;
  productId: string | null;
  productName: string;
  batchNo: string | null;
  supplierId: string | null;
  purchaseOrderId: string | null;
  quantity: number;
  sampleSize: number;
  aql: number;
  acceptanceNumber: number;
  status: string;
  inspectorId: string | null;
  inspectorName: string | null;
  inspectedAt: string | null;
  conclusion: string | null;
  remark: string | null;
  createdAt: string;
}

export interface QualityInspectionPayload {
  code?: string | null;
  inspectionType: string;
  productId?: string | null;
  productName: string;
  batchNo?: string | null;
  supplierId?: string | null;
  purchaseOrderId?: string | null;
  quantity: number;
  sampleSize?: number | null;
  aql?: number | null;
  status?: string | null;
  conclusion?: string | null;
  remark?: string | null;
  companyId?: string | null;
}

export function fetchQualityInspectionPage(params: {
  current: number;
  size: number;
  keyword?: string;
  inspectionType?: string;
  status?: string;
}) {
  return request<PageResult<QualityInspection>>({
    url: '/quality/inspections',
    method: 'get',
    params
  });
}

export function createQualityInspection(data: QualityInspectionPayload) {
  return request<string>({ url: '/quality/inspections', method: 'post', data });
}

export function updateQualityInspection(id: string, data: QualityInspectionPayload) {
  return request<void>({ url: `/quality/inspections/${id}`, method: 'put', data });
}

export function deleteQualityInspection(id: string) {
  return request<void>({ url: `/quality/inspections/${id}`, method: 'delete' });
}

export interface UserPermissionView {
  effective: string[];
  grants: string[];
  denies: string[];
}

export function fetchPermissionCatalog() {
  return request<string[]>({ url: '/system/users/permission-catalog' });
}

export function fetchUserPermissions(id: string) {
  return request<UserPermissionView>({ url: `/system/users/${id}/permissions` });
}

export function updateUserPermissions(id: string, data: { grants: string[]; denies: string[] }) {
  return request<void>({ url: `/system/users/${id}/permissions`, method: 'put', data });
}

export function reportFrontendError(data: { message: string; stack?: string; pageUrl?: string; userAgent?: string }) {
  return request<void>({ url: '/system/frontend-errors', method: 'post', data });
}

export function fetchFrontendErrors(limit = 50) {
  return request<Record<string, unknown>[]>({ url: '/system/frontend-errors', params: { limit } });
}

export interface ReportSubscription {
  id: string;
  reportCode: string;
  title: string;
  cronExpression: string;
  params: Record<string, string>;
  ownerName: string | null;
  enabled: number;
  lastRunAt: string | null;
}

export function fetchReportSubscriptions() {
  return request<ReportSubscription[]>({ url: '/reports/subscriptions' });
}

export function createReportSubscription(data: {
  reportCode: string;
  title: string;
  cronExpression: string;
  params?: Record<string, string>;
  enabled?: number;
}) {
  return request<string>({ url: '/reports/subscriptions', method: 'post', data });
}

export function runReportSubscription(id: string) {
  return request<void>({ url: `/reports/subscriptions/${id}/run`, method: 'post' });
}

export function deleteReportSubscription(id: string) {
  return request<void>({ url: `/reports/subscriptions/${id}`, method: 'delete' });
}

export function onboardEmployee(
  id: string,
  data: {
    hireDate?: string | null;
    deptId?: string | null;
    postId?: string | null;
    reason?: string | null;
  }
) {
  return request<void>({ url: `/hr/employees/${id}/onboard`, method: 'post', data });
}

export function regularizeEmployee(
  id: string,
  data: {
    effectiveDate?: string | null;
    reason?: string | null;
  }
) {
  return request<void>({ url: `/hr/employees/${id}/regularize`, method: 'post', data });
}

export interface SalaryAdjustment {
  id: string;
  userId: string;
  beforeBase: number;
  afterBase: number;
  beforeSocial: number;
  afterSocial: number;
  beforeFund: number;
  afterFund: number;
  effectiveDate: string | null;
  reason: string | null;
  operatorId: string | null;
  operatorName: string | null;
  createdAt: string;
}

export function fetchSalaryAdjustments(configId: string) {
  return request<SalaryAdjustment[]>({ url: `/performance/salary-configs/${configId}/adjustments` });
}

export interface CoaDocument {
  id: string;
  code: string;
  lot_id: string | null;
  product_name: string;
  batch_no: string | null;
  status: string;
  issued_at: string | null;
  created_at: string;
}

export function fetchCoaPage(params: { keyword?: string; current?: number; size?: number }) {
  return request<PageResult<CoaDocument>>({ url: '/quality/coa', params });
}

export function createCoa(data: { lotId: string; content?: string | null }) {
  return request<string>({ url: '/quality/coa', method: 'post', data });
}

export function issueCoa(id: string) {
  return request<void>({ url: `/quality/coa/${id}/issue`, method: 'post' });
}

export interface MsdsDocument {
  id: string;
  product_id: string | null;
  product_name: string;
  doc_version: string;
  content: string;
  status: string;
  created_at: string;
}

export function fetchMsdsList(params: { keyword?: string }) {
  return request<MsdsDocument[]>({ url: '/quality/msds', params });
}

export function createMsds(data: {
  productId?: string | null;
  productName: string;
  docVersion: string;
  content: string;
  status?: string;
}) {
  return request<string>({ url: '/quality/msds', method: 'post', data });
}

export function updateMsds(
  id: string,
  data: {
    productId?: string | null;
    productName: string;
    docVersion: string;
    content: string;
    status?: string;
  }
) {
  return request<void>({ url: `/quality/msds/${id}`, method: 'put', data });
}

export function deleteMsds(id: string) {
  return request<void>({ url: `/quality/msds/${id}`, method: 'delete' });
}

export interface FieldPermissionRule {
  id: string;
  biz_type: string;
  field_key: string;
  role_id: string | null;
  user_id: string | null;
  mode: 'VISIBLE' | 'MASK' | 'HIDE';
}

export function fetchFieldPermissions(bizType: string) {
  return request<FieldPermissionRule[]>({ url: '/system/field-permissions', params: { bizType } });
}

export function upsertFieldPermission(data: {
  bizType: string;
  fieldKey: string;
  roleId?: string | null;
  userId?: string | null;
  mode: string;
}) {
  return request<void>({ url: '/system/field-permissions', method: 'post', data });
}

export function deleteFieldPermission(id: string) {
  return request<void>({ url: `/system/field-permissions/${id}`, method: 'delete' });
}

export interface ManufacturingRecord {
  [key: string]: unknown;
}

export function fetchManufacturingBoms(keyword?: string) {
  return request<ManufacturingRecord[]>({ url: '/manufacturing/boms', params: { keyword } });
}

export function createManufacturingBom(data: {
  code: string;
  productName: string;
  productId?: string | null;
  version?: string;
  items: { componentName: string; quantity: number; lossRate?: number }[];
}) {
  return request<string>({ url: '/manufacturing/boms', method: 'post', data });
}

export function activateManufacturingBom(id: string) {
  return request<void>({ url: `/manufacturing/boms/${id}/activate`, method: 'post' });
}

export function fetchWorkOrders(params: { keyword?: string; status?: string }) {
  return request<ManufacturingRecord[]>({ url: '/manufacturing/work-orders', params });
}

export function createWorkOrder(data: {
  bomId: string;
  warehouseId: string;
  plannedQuantity: number;
  plannedStart?: string | null;
  plannedEnd?: string | null;
  priority?: number;
  remark?: string | null;
}) {
  return request<string>({ url: '/manufacturing/work-orders', method: 'post', data });
}

export function workOrderAction(id: string, action: 'release' | 'start' | 'cancel') {
  return request<void>({ url: `/manufacturing/work-orders/${id}/${action}`, method: 'post' });
}

export function completeWorkOrder(
  id: string,
  data: {
    completedQuantity: number;
    sourceBatchNo?: string | null;
    finishedBatchNo?: string | null;
  }
) {
  return request<void>({ url: `/manufacturing/work-orders/${id}/complete`, method: 'post', data });
}

export function scheduleWorkOrder(
  id: string,
  data: {
    plannedStart?: string | null;
    plannedEnd?: string | null;
    priority?: number;
  }
) {
  return request<void>({ url: `/manufacturing/work-orders/${id}/schedule`, method: 'put', data });
}

export function workOrderCosts(
  id: string,
  data: {
    materialCost?: number;
    laborCost?: number;
    overheadCost?: number;
  }
) {
  return request<void>({ url: `/manufacturing/work-orders/${id}/costs`, method: 'put', data });
}

// ---- Performance KPI ----

export interface PerformanceMetric {
  id: string;
  code: string;
  name: string;
  dataSource: string;
  unit: string | null;
  weight: number;
  defaultTarget: number;
  direction: string;
  status: number;
  remark: string | null;
  salesOnly?: boolean;
}

export interface PerformanceMetricPayload {
  weight: number;
  defaultTarget: number;
  direction: string;
  status: number;
  remark?: string | null;
}

export interface PerformanceScore {
  metricCode: string;
  metricName: string;
  actualValue: number;
  targetValue: number;
  score: number;
  weight: number;
  weightedScore: number;
}

export interface PerformanceSummary {
  employeeId: string;
  employeeNo: string | null;
  employeeName: string;
  deptName: string | null;
  period: string;
  totalScore: number;
  grade: string;
  coefficient: number;
  performanceBase: number;
  performanceAmount: number;
  status: string;
  scores: PerformanceScore[];
}

export function fetchKpiMetrics() {
  return request<PerformanceMetric[]>({ url: '/performance/kpi/metrics', method: 'get' });
}

export function updateKpiMetric(id: string, data: PerformanceMetricPayload) {
  return request<void>({ url: `/performance/kpi/metrics/${id}`, method: 'put', data });
}

export function generateKpi(period: string) {
  return request<number>({ url: '/performance/kpi/generate', method: 'post', params: { period } });
}

export function fetchKpiSummaries(period: string) {
  return request<PerformanceSummary[]>({
    url: '/performance/kpi/summaries',
    method: 'get',
    params: { period }
  });
}

export function fetchKpiSummary(employeeId: string, period: string) {
  return request<PerformanceSummary>({
    url: `/performance/kpi/summary/${employeeId}`,
    method: 'get',
    params: { period }
  });
}

export interface PerformanceTarget {
  employeeId: string;
  metricCode: string;
  targetValue: number;
}

export function fetchKpiTargets(employeeId: string, period: string) {
  return request<PerformanceTarget[]>({
    url: '/performance/kpi/targets',
    method: 'get',
    params: { employeeId, period }
  });
}

export function saveKpiTarget(data: { employeeId: string; period: string; metricCode: string; targetValue: number }) {
  return request<void>({ url: '/performance/kpi/targets', method: 'put', data });
}

export function confirmKpiSummary(employeeId: string, period: string) {
  return request<void>({
    url: `/performance/kpi/summary/${employeeId}/confirm`,
    method: 'post',
    params: { period }
  });
}

export function lockKpiSummary(employeeId: string, period: string) {
  return request<void>({
    url: `/performance/kpi/summary/${employeeId}/lock`,
    method: 'post',
    params: { period }
  });
}

export function confirmAllKpiSummaries(period: string) {
  return request<number>({
    url: '/performance/kpi/summaries/confirm-all',
    method: 'post',
    params: { period }
  });
}

export function lockAllKpiSummaries(period: string) {
  return request<number>({
    url: '/performance/kpi/summaries/lock-all',
    method: 'post',
    params: { period }
  });
}

export function submitKpiApproval(employeeId: string, period: string) {
  return request<void>({
    url: `/performance/kpi/summary/${employeeId}/submit-approval`,
    method: 'post',
    params: { period }
  });
}

export interface AppReleaseView {
  id: string;
  platform: string;
  versionCode: number;
  versionName: string;
  fileName: string;
  fileSize: number;
  md5: string;
  notes: string;
  force: boolean;
  published: boolean;
  downloadCount: number;
  createdBy: string | null;
  createdAt: string | null;
  updatedAt: string | null;
  downloadUrl: string;
}

export function fetchAppReleases(platform = 'android') {
  return request<AppReleaseView[]>({ url: '/system/app-releases', method: 'get', params: { platform } });
}

export async function uploadAppRelease(params: {
  file: File;
  versionCode: number;
  versionName: string;
  notes?: string;
  force?: boolean;
  publish?: boolean;
}) {
  const data = new FormData();
  data.append('file', params.file);
  data.append('versionCode', String(params.versionCode));
  data.append('versionName', params.versionName);
  if (params.notes) data.append('notes', params.notes);
  data.append('force', String(Boolean(params.force)));
  data.append('publish', String(Boolean(params.publish)));
  const token = localStg.get('token');
  try {
    const response = await fetch(`${import.meta.env.VITE_SERVICE_BASE_URL}/system/app-releases`, {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: data
    });
    const json = await response.json();
    if (json.code !== '0000') {
      return { data: null, error: json as { code: string; msg?: string } };
    }
    return { data: json.data as AppReleaseView, error: null };
  } catch {
    return { data: null, error: { code: 'NETWORK', msg: '上传失败，请检查网络或文件大小' } };
  }
}

export function publishAppRelease(id: string) {
  return request<void>({ url: `/system/app-releases/${id}/publish`, method: 'post' });
}

export function unpublishAppRelease(id: string) {
  return request<void>({ url: `/system/app-releases/${id}/unpublish`, method: 'post' });
}

export function deleteAppRelease(id: string) {
  return request<void>({ url: `/system/app-releases/${id}`, method: 'delete' });
}
