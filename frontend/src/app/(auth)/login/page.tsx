"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, type FormEvent, useEffect, useState } from "react";
import {
  clearAdminTestSession,
  hasAdminTestSession,
  setAdminTestSession,
} from "@/lib/admin-test-auth";
import { getSafeNextPath } from "@/lib/safe-next";
import { signInWithOAuth as signInWithSocialOAuth } from "@/lib/sign-in-with-oauth";
import { supabase } from "@/lib/supabase";
import { withTimeout } from "@/lib/with-timeout";

const ADMIN_TEST_ID = "admin";
const apiUrl = process.env.NEXT_PUBLIC_API_URL?.trim().replace(/\/+$/, "");

function LoginForm() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const next = getSafeNextPath(searchParams.get("next"));
  const reason = searchParams.get("reason");
  const redirectMessage =
    reason === "withdrawal-requested"
      ? "탈퇴 요청을 접수했습니다. 계정 접근은 중단되며 개인정보 삭제를 처리합니다."
      : reason === "session-expired"
      ? "로그인이 만료되었습니다. 다시 로그인해 주세요."
      : reason === "admin-session-expired"
        ? "관리자 테스트 인증이 만료되었습니다. 다시 로그인해 주세요."
        : reason === "login-required"
          ? "로그인이 필요한 페이지입니다."
          : searchParams.get("error")
            ? "로그인에 실패했습니다. 다시 시도해 주세요."
            : null;

  useEffect(() => {
    let isMounted = true;

    async function redirectIfSessionExists() {
      try {
        const {
          data: { session },
          error: sessionError,
        } = await supabase.auth.getSession();

        if (sessionError) throw sessionError;

        const hasExistingSession = session || hasAdminTestSession();
        const shouldStayOnLogin =
          reason === "session-expired" || reason === "admin-session-expired";

        if (hasExistingSession && isMounted && !shouldStayOnLogin) {
          router.replace(next);
          router.refresh();
        }
      } catch {
        if (isMounted) {
          setError("인증 서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }
      }
    }

    void redirectIfSessionExists();

    return () => {
      isMounted = false;
    };
  }, [next, reason, router]);

  async function signInWithEmail(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setIsLoading(true);

    try {
      const loginId = email.trim();
      const normalizedEmail = loginId.toLowerCase();
      const isAdminTestLogin = normalizedEmail === ADMIN_TEST_ID;

      if (isAdminTestLogin) {
        if (!apiUrl) {
          setError("백엔드 API 주소가 설정되지 않았습니다.");
          return;
        }

        const response = await fetch(`${apiUrl}/api/auth/admin/verify`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ id: ADMIN_TEST_ID, password }),
        });

        if (!response.ok) {
          setError("관리자 계정 또는 비밀번호를 확인해 주세요.");
          return;
        }

        // Supabase 서버에 닿지 않으면 signOut이 끝나지 않을 수 있으므로 3초만 기다리고 진행한다.
        try {
          await withTimeout(supabase.auth.signOut({ scope: "local" }), 3000);
        } catch {
          // 로컬 세션 정리에 실패해도 관리자 테스트 세션은 별도 저장소를 쓰므로 계속 진행한다.
        }
        setAdminTestSession(ADMIN_TEST_ID, password);
        router.replace(next);
        router.refresh();
        return;
      }

      if (!normalizedEmail.includes("@")) {
        setError("이메일 형식을 확인해 주세요.");
        return;
      }
      if (password.length < 6) {
        setError("비밀번호는 6자 이상 입력해 주세요.");
        return;
      }

      clearAdminTestSession();
      const { error: signInError } = await supabase.auth.signInWithPassword({
        email: normalizedEmail,
        password,
      });

      if (signInError) {
        setError("이메일 또는 비밀번호를 확인해 주세요.");
        return;
      }

      router.replace(next);
      router.refresh();
    } catch {
      setError("인증 서버에 연결하지 못했습니다. 환경 설정과 네트워크를 확인해 주세요.");
    } finally {
      setIsLoading(false);
    }
  }

  async function signInWithOAuth(provider: "google" | "kakao") {
    setError(null);
    setIsLoading(true);

    try {
      clearAdminTestSession();
      const { error: signInError } = await signInWithSocialOAuth(provider, next);

      if (signInError) {
        setError(`${provider === "google" ? "Google" : "카카오"} 로그인에 실패했습니다. 다시 시도해 주세요.`);
        setIsLoading(false);
      }
    } catch {
      setError("인증 서버에 연결하지 못했습니다. 환경 설정과 네트워크를 확인해 주세요.");
      setIsLoading(false);
    }
  }

  return (
    <main className="flex flex-1 flex-col items-center justify-center px-4">
      <div className="w-full max-w-sm">
        <h1 className="text-2xl font-bold mb-6 text-center">로그인</h1>
        <form
          onSubmit={signInWithEmail}
          noValidate
          className="flex flex-col gap-4"
        >
          <input
            type="text"
            inputMode="email"
            autoComplete="username"
            placeholder="이메일 또는 관리자 ID"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            required
            className="rounded-lg border border-zinc-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-zinc-900 dark:border-zinc-700 dark:bg-zinc-900"
          />
          <input
            type="password"
            placeholder="비밀번호"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            required
            minLength={6}
            className="rounded-lg border border-zinc-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-zinc-900 dark:border-zinc-700 dark:bg-zinc-900"
          />
          <button
            type="submit"
            disabled={isLoading}
            className="rounded-lg bg-zinc-900 px-4 py-2.5 text-sm font-medium text-white transition-colors hover:bg-zinc-800 dark:bg-zinc-100 dark:text-zinc-900 dark:hover:bg-zinc-200"
          >
            로그인
          </button>
        </form>
        <div className="my-5 flex items-center gap-3 text-xs text-zinc-400">
          <span className="h-px flex-1 bg-zinc-200 dark:bg-zinc-700" />
          또는
          <span className="h-px flex-1 bg-zinc-200 dark:bg-zinc-700" />
        </div>
        <button
          type="button"
          onClick={() => void signInWithOAuth("google")}
          disabled={isLoading}
          className="mb-3 flex w-full items-center justify-center gap-2 rounded-lg border border-zinc-300 bg-white px-4 py-3 text-sm font-semibold text-zinc-700 transition-colors hover:bg-zinc-50 disabled:cursor-not-allowed disabled:opacity-60 dark:border-zinc-700 dark:bg-zinc-900 dark:text-zinc-100 dark:hover:bg-zinc-800"
        >
          <svg aria-hidden="true" viewBox="0 0 24 24" className="h-5 w-5">
            <path fill="#4285F4" d="M21.35 12.27c0-.79-.07-1.55-.2-2.27H12v4.3h5.23a4.47 4.47 0 0 1-1.94 2.93v2.79h3.14c1.84-1.69 2.92-4.18 2.92-7.75Z" />
            <path fill="#34A853" d="M12 21.75c2.62 0 4.81-.87 6.42-2.36l-3.14-2.79c-.87.58-1.99.92-3.28.92-2.53 0-4.67-1.71-5.44-4.01H3.32v2.88A9.7 9.7 0 0 0 12 21.75Z" />
            <path fill="#FBBC05" d="M6.56 13.51A5.85 5.85 0 0 1 6.26 12c0-.52.1-1.02.3-1.51V7.61H3.32A9.7 9.7 0 0 0 2.25 12c0 1.57.38 3.05 1.07 4.39l3.24-2.88Z" />
            <path fill="#EA4335" d="M12 6.48c1.43 0 2.71.49 3.72 1.45l2.79-2.79C16.81 3.55 14.62 2.25 12 2.25a9.7 9.7 0 0 0-8.68 5.36l3.24 2.88c.77-2.3 2.91-4.01 5.44-4.01Z" />
          </svg>
          Google로 로그인
        </button>
        <button
          type="button"
          onClick={() => void signInWithOAuth("kakao")}
          disabled={isLoading}
          className="flex w-full items-center justify-center gap-2 rounded-lg bg-[#FEE500] px-4 py-3 text-sm font-semibold text-[#191919] transition-colors hover:bg-[#f5dc00] disabled:cursor-not-allowed disabled:opacity-60"
        >
          <span aria-hidden="true">💬</span>
          카카오로 로그인
        </button>
        {(error || redirectMessage) && (
          <p role="alert" className="mt-4 text-center text-sm text-red-600">
            {error ?? redirectMessage}
          </p>
        )}
        <p className="mt-4 text-center text-sm text-zinc-500">
          <Link href="/forgot-password" className="underline">비밀번호를 잊으셨나요?</Link>
        </p>
        <p className="mt-4 text-center text-sm text-zinc-500">
          계정이 없으신가요?{" "}
          <Link href="/signup" className="font-medium text-zinc-900 dark:text-zinc-100">
            회원가입
          </Link>
        </p>
        <p className="mt-6 flex justify-center gap-4 text-xs text-zinc-400">
          <Link href="/privacy" className="hover:underline">
            개인정보처리방침
          </Link>
          <Link href="/terms" className="hover:underline">
            이용약관
          </Link>
        </p>
      </div>
    </main>
  );
}

export default function LoginPage() {
  return (
    <Suspense fallback={<main className="flex flex-1 items-center justify-center px-4 text-sm text-zinc-500">로그인 화면을 불러오고 있습니다...</main>}>
      <LoginForm />
    </Suspense>
  );
}
