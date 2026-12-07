import { apiRequest } from "./client";
export interface AccountStatus { status: string; needsConsent: boolean; marketing: boolean; version: string }
export interface ConsentEvent { id: string; item: string; documentVersion: string; agreed: boolean; recordedAt: string }
export interface DeletionPreview { enabled: boolean; projects: { id: string; name: string; transferRequired: boolean }[] }
export const getAccount = () => apiRequest<AccountStatus>("/api/me/account", { errorMessage: "가입 상태를 확인하지 못했습니다." });
export const acceptAccount = (input: { version: string; terms: boolean; privacy: boolean; age14: boolean; marketing: boolean }) => apiRequest<AccountStatus>("/api/me/account/consents", { method: "POST", body: JSON.stringify(input), errorMessage: "동의를 저장하지 못했습니다." });
export const consentHistory = () => apiRequest<ConsentEvent[]>("/api/me/account/consents", { errorMessage: "동의 이력을 불러오지 못했습니다." });
export const setMarketing = (enabled: boolean) => apiRequest<AccountStatus>("/api/me/account/marketing", { method: "PUT", body: JSON.stringify({ enabled }), errorMessage: "수신 설정을 저장하지 못했습니다." });
export const deletionPreview = () => apiRequest<DeletionPreview>("/api/me/account/deletion", { errorMessage: "탈퇴 정보를 불러오지 못했습니다." });
export const requestDeletion = (confirmSingleProjects: boolean) => apiRequest<{ status: string }>("/api/me/account/deletion", { method: "POST", body: JSON.stringify({ confirmSingleProjects }), errorMessage: "탈퇴를 접수하지 못했습니다." });
