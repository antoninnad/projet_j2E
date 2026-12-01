import { createApiClient, type ApiClientOptions } from "@/lib/api-client"
import { paginate } from "@/lib/pagination"
import type { UploadProgress } from "@/lib/upload-request"
import type {
  ActivityEntry,
  ChangePasswordRequest,
  ChatMessage,
  ChatMessagePage,
  Colleague,
  Company,
  Conversation,
  CreateCompanyRequest,
  CreateCompanyResponse,
  CreateDepartmentRequest,
  Department,
  DepartmentMembership,
  DepartmentMember,
  DocumentNode,
  Favorite,
  LoginRequest,
  NodeDetail,
  NodeSearchQuery,
  NodeSearchResult,
  NodeSharingInfo,
  Page,
  PageQuery,
  Profile,
  RegisterRequest,
  RegistrationResponse,
  SendChatMessage,
  SessionResponse,
  UpdateProfileRequest,
  UpdateUserRequest,
  UpsertDepartmentMemberRequest,
  User,
  UserQuery,
} from "@/types/api"

export function createApi(options?: ApiClientOptions) {
  const { request, json, noContent, url } = createApiClient(options)

  return {
    register: (data: RegisterRequest, signal?: AbortSignal) =>
      json<RegistrationResponse>("/auth/register", { method: "POST", json: data, signal }),
    login: (data: LoginRequest, signal?: AbortSignal) =>
      json<SessionResponse>("/auth/login", { method: "POST", json: data, signal }),
    logout: (signal?: AbortSignal) => noContent("/auth/logout", { method: "POST", signal }),
    getSession: (signal?: AbortSignal) => json<SessionResponse>("/auth/session", { signal }),
    createCompany: (data: CreateCompanyRequest, signal?: AbortSignal) =>
      json<CreateCompanyResponse>("/companies", { method: "POST", json: data, signal }),
    getCompany: (id: number, signal?: AbortSignal) => json<Company>(`/companies/${id}`, { signal }),
    listUsers: (query?: UserQuery, signal?: AbortSignal) => json<Page<User>>("/users", { query, signal }),
    listColleagues: async (query: Pick<PageQuery, "page" | "size" | "search">, signal?: AbortSignal) => {
      const result = await json<Page<Colleague> | Colleague[]>("/colleagues", {
        query: query.search ? { search: query.search } : undefined,
        signal,
      })
      return Array.isArray(result) ? paginate(result, query.page, query.size) : result
    },
    getUser: (id: number, signal?: AbortSignal) => json<User>(`/users/${id}`, { signal }),
    updateUser: (id: number, data: UpdateUserRequest, signal?: AbortSignal) =>
      json<User>(`/users/${id}`, { method: "PATCH", json: data, signal }),
    approveUser: (id: number, signal?: AbortSignal) => json<User>(`/users/${id}/approve`, { method: "POST", signal }),
    declineUser: (id: number, signal?: AbortSignal) => noContent(`/users/${id}/decline`, { method: "POST", signal }),
    getMyProfile: (signal?: AbortSignal) => json<Profile>("/profiles/me", { signal }),
    updateMyProfile: (data: UpdateProfileRequest, signal?: AbortSignal) =>
      json<Profile>("/profiles/me", { method: "PATCH", json: data, signal }),
    changeMyPassword: (data: ChangePasswordRequest, signal?: AbortSignal) =>
      noContent("/profiles/me/password", { method: "POST", json: data, signal }),
    getUserProfile: (id: number, signal?: AbortSignal) =>
      json<Profile>(`/users/${id}/profile`, { signal }),
    listConversations: (page: number, signal?: AbortSignal) =>
      json<Page<Conversation>>("/conversations", { query: { page }, signal }),
    openConversation: (peerId: number, signal?: AbortSignal) =>
      json<Conversation>("/conversations", { method: "POST", json: { peerId }, signal }),
    getChatUnread: (signal?: AbortSignal) =>
      json<{ total: number }>("/conversations/unread", { signal }),
    listChatMessages: (id: number, query?: { before?: number; after?: number }, signal?: AbortSignal) =>
      json<ChatMessagePage>(`/conversations/${id}/messages`, { query, signal }),
    sendChatMessage: (id: number, data: SendChatMessage) =>
      json<ChatMessage>(`/conversations/${id}/messages`, { method: "POST", json: data }),
    markChatRead: (id: number, lastMessageId: number, signal?: AbortSignal) =>
      json<Conversation>(`/conversations/${id}/read`, { method: "POST", json: { lastMessageId }, signal }),
    listDepartments: (query?: PageQuery, signal?: AbortSignal) =>
      json<Page<Department>>("/departments", { query, signal }),
    createDepartment: (data: CreateDepartmentRequest, signal?: AbortSignal) =>
      json<Department>("/departments", { method: "POST", json: data, signal }),
    listDepartmentMembers: (departmentId: number, signal?: AbortSignal) =>
      json<DepartmentMember[]>(`/departments/${departmentId}/members`, { signal }),
    upsertDepartmentMember: (
      departmentId: number,
      data: UpsertDepartmentMemberRequest,
      signal?: AbortSignal,
    ) =>
      json<DepartmentMembership>(`/departments/${departmentId}/members`, {
        method: "PUT",
        json: data,
        signal,
      }),
    removeDepartmentMember: (departmentId: number, userId: number, signal?: AbortSignal) =>
      noContent(`/departments/${departmentId}/members/${userId}`, { method: "DELETE", signal }),
    listRootFolders: (signal?: AbortSignal) => json<DocumentNode[]>("/folders/roots", { signal }),
    listFolderChildren: (id: number, query?: Pick<PageQuery, "page" | "size">, signal?: AbortSignal) =>
      json<Page<DocumentNode>>(`/folders/${id}/children`, { query, signal }),
    getNode: (id: number, signal?: AbortSignal) => json<NodeDetail>(`/nodes/${id}`, { signal }),
    searchNodes: (query: NodeSearchQuery & Pick<PageQuery, "page" | "size">, signal?: AbortSignal) =>
      json<Page<NodeSearchResult>>("/search", { query, signal }),
    listFavorites: (query: Pick<PageQuery, "page" | "size">, signal?: AbortSignal) =>
      json<Page<Favorite>>("/favorites", { query, signal }),
    addFavorite: (id: number) => json<DocumentNode>(`/favorites/${id}`, { method: "PUT" }),
    removeFavorite: (id: number) => noContent(`/favorites/${id}`, { method: "DELETE" }),
    getFileContent: (id: number, signal?: AbortSignal) => request(`/files/${id}/content`, { signal }),
    fileDownloadUrl: (id: number) => url(`/files/${id}/download`),
    saveFileText: (id: number, content: string, version: number) =>
      json<DocumentNode>(`/files/${id}/content`, { method: "PUT", json: { content, version } }),
    replaceFile: (id: number, file: File, version: number) => {
      const body = new FormData()
      body.set("file", file)
      body.set("version", String(version))
      return json<DocumentNode>(`/files/${id}/replace`, { method: "POST", body })
    },
    deleteFile: (id: number, version: number) =>
      noContent(`/files/${id}`, { method: "DELETE", query: { version } }),
    createFolder: (parentId: number, name: string) =>
      json<DocumentNode>("/folders", { method: "POST", json: { parentId, name } }),
    renameFolder: (id: number, name: string, version: number) =>
      json<DocumentNode>(`/folders/${id}`, { method: "PATCH", json: { name, version } }),
    moveNode: (id: number, targetFolderId: number, version: number) =>
      json<DocumentNode>(`/nodes/${id}/move`, { method: "POST", json: { targetFolderId, version } }),
    deleteFolder: (id: number, version: number) =>
      noContent(`/folders/${id}`, { method: "DELETE", query: { version } }),
    uploadFile: (folderId: number, file: File, onProgress: UploadProgress, signal?: AbortSignal) => {
      const body = new FormData()
      body.set("file", file)
      return json<DocumentNode>(`/folders/${folderId}/files`, {
        method: "POST", body, onProgress, signal,
      })
    },
    getNodeSharing: (nodeId: string, signal?: AbortSignal) =>
      json<NodeSharingInfo>(`/nodes/${encodeURIComponent(nodeId)}/sharing`, { signal }),
    updateNodeThreshold: (nodeId: string, minAccessLevel: number, signal?: AbortSignal) =>
      json<NodeSharingInfo>(`/nodes/${encodeURIComponent(nodeId)}/threshold`, {
        method: "PATCH",
        json: { minAccessLevel },
        signal,
      }),
    addNodeContributor: (nodeId: string, userId: number, permission: "VIEW" | "EDIT" = "EDIT", signal?: AbortSignal) =>
      json<NodeSharingInfo>(`/nodes/${encodeURIComponent(nodeId)}/contributors`, {
        method: "POST",
        json: { userId, permission },
        signal,
      }),
    removeNodeContributor: (nodeId: string, userId: number, signal?: AbortSignal) =>
      json<NodeSharingInfo>(`/nodes/${encodeURIComponent(nodeId)}/contributors/${userId}`, {
        method: "DELETE",
        signal,
      }),
    listActivity: (query?: Pick<PageQuery, "page" | "size">, signal?: AbortSignal) =>
      json<Page<ActivityEntry>>("/activity", { query, signal }),
    listNodeActivity: (
      nodeId: number,
      query?: Pick<PageQuery, "page" | "size">,
      signal?: AbortSignal,
    ) => json<Page<ActivityEntry>>(`/nodes/${nodeId}/activity`, { query, signal }),
  }
}

export const api = createApi()
export type Api = ReturnType<typeof createApi>
