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

export function fetchDeptTree() {
  return request<DeptNode[]>({ url: '/system/depts/tree' });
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
