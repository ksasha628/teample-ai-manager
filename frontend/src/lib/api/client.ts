import {
  clearAdminTestSession,
  getAdminTestSession,
} from "@/lib/admin-test-auth";
import { supabase } from "@/lib/supabase";

const apiUrl = process.env.NEXT_PUBLIC_API_URL?.trim().replace(/\/+$/, "");
let isRedirectingToLogin = false;

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
    this.name = "ApiError";
  }
}

type ApiRequestOptions = RequestInit & {
  errorMessage: string;
  /** "blob"이면 JSON 대신 바이너리(오디오 등)로 응답을 돌려준다. */
  responseType?: "json" | "blob";
};

type RequestAuth =
  | {
      mode: "ADMIN_TEST";
      adminId: string;
      password: string;
    }
  | {
      mode: "SUPABASE";
      accessToken: string;
    };

async function getErrorMessage(response: Response, fallback: string) {
  try {
    const data = (await response.json()) as { message?: string };
    return data.message || `${fallback} (${response.status})`;
  } catch {
    return `${fallback} (${response.status})`;
  }
}

export async function apiRequest<T>(
  path: string,
  { errorMessage, headers, responseType = "json", ...options }: ApiRequestOptions
): Promise<T> {
  if (!apiUrl) {
    throw new ApiError("백엔드 API 주소가 설정되지 않았습니다.", 0);
  }

  const auth = await resolveRequestAuth();
  return sendRequest<T>(path, errorMessage, headers, options, auth, true, responseType);
}

async function sendRequest<T>(
  path: string,
  errorMessage: string,
  headers: HeadersInit | undefined,
  options: Omit<RequestInit, "headers">,
  auth: RequestAuth,
  allowTokenRefresh: boolean,
  responseType: "json" | "blob"
): Promise<T> {
  const requestHeaders = new Headers(headers);
  applyAuthHeaders(requestHeaders, auth);

  // FormData는 브라우저가 boundary를 포함한 Content-Type을 직접 설정해야 한다.
  const isFormData =
    typeof FormData !== "undefined" && options.body instanceof FormData;
  if (options.body && !isFormData && !requestHeaders.has("Content-Type")) {
    requestHeaders.set("Content-Type", "application/json");
  }

  let response: Response;
  try {
    response = await fetch(`${apiUrl}${path}`, {
      ...options,
      headers: requestHeaders,
    });
  } catch (fetchError) {
    // 호출 측이 취소한 요청은 그대로 전달해 오류 UI로 처리되지 않게 한다.
    if (fetchError instanceof Error && fetchError.name === "AbortError") {
      throw fetchError;
    }
    throw new ApiError(
      "서버에 연결하지 못했습니다. 백엔드가 실행 중인지 확인해 주세요.",
      0
    );
  }

  if (
    response.status === 401 &&
    auth.mode === "SUPABASE" &&
    allowTokenRefresh &&
    !options.signal?.aborted
  ) {
    const refreshedToken = await refreshAccessToken();
    if (refreshedToken) {
      return sendRequest<T>(
        path,
        errorMessage,
        headers,
        options,
        { mode: "SUPABASE", accessToken: refreshedToken },
        false,
        responseType
      );
    }
  }

  if (!response.ok) {
    if (response.status === 428 && typeof window !== "undefined") {
      window.location.replace(`/consent?next=${encodeURIComponent(window.location.pathname + window.location.search)}`);
      throw new ApiError("필수 동의를 완료해 주세요.", 428);
    }
    if (response.status === 401) {
      if (auth.mode === "ADMIN_TEST") {
        clearAdminTestSession();
        void redirectToLogin("admin-session-expired", false);
        throw new ApiError(
          "관리자 테스트 인증이 만료되었습니다. 다시 로그인해 주세요.",
          401
        );
      }

      void redirectToLogin("session-expired", true);
      throw new ApiError(
        "로그인이 만료되었습니다. 다시 로그인해 주세요.",
        401
      );
    }

    if (response.status === 403) {
      throw new ApiError(
        await getErrorMessage(
          response,
          "이 프로젝트에 접근하거나 작업을 수행할 권한이 없습니다."
        ),
        403
      );
    }

    throw new ApiError(
      await getErrorMessage(response, errorMessage),
      response.status
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  if (responseType === "blob") {
    return (await response.blob()) as T;
  }

  try {
    return (await response.json()) as T;
  } catch {
    throw new ApiError("서버 응답 형식이 올바르지 않습니다.", response.status);
  }
}

async function resolveRequestAuth(): Promise<RequestAuth> {
  const adminSession = getAdminTestSession();
  if (adminSession) {
    return {
      mode: "ADMIN_TEST",
      adminId: adminSession.adminId,
      password: adminSession.password,
    };
  }

  return { mode: "SUPABASE", accessToken: await getAccessToken() };
}

function applyAuthHeaders(headers: Headers, auth: RequestAuth) {
  if (auth.mode === "ADMIN_TEST") {
    headers.delete("Authorization");
    headers.set("X-Admin-Id", auth.adminId);
    headers.set("X-Admin-Password", auth.password);
    return;
  }

  headers.delete("X-Admin-Id");
  headers.delete("X-Admin-Password");
  headers.set("Authorization", `Bearer ${auth.accessToken}`);
}

async function getAccessToken() {
  const { data, error } = await supabase.auth.getSession();

  if (error || !data.session?.access_token) {
    void redirectToLogin("login-required", false);
    throw new ApiError("로그인 후 이용해 주세요.", 401);
  }

  return data.session.access_token;
}

async function refreshAccessToken() {
  try {
    const { data, error } = await supabase.auth.refreshSession();
    if (error) return null;
    return data.session?.access_token || null;
  } catch {
    return null;
  }
}

async function redirectToLogin(
  reason: "login-required" | "session-expired" | "admin-session-expired",
  clearLocalSession: boolean
) {
  if (typeof window === "undefined" || isRedirectingToLogin) return;

  isRedirectingToLogin = true;
  const next = `${window.location.pathname}${window.location.search}`;

  if (clearLocalSession) {
    try {
      await supabase.auth.signOut({ scope: "local" });
    } catch {
      // 로그인 화면으로 이동해 사용자가 세션을 다시 만들 수 있게 합니다.
    }
  }

  const query = new URLSearchParams({
    next,
    reason,
  });
  window.location.replace(`/login?${query.toString()}`);
}
