"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { supabase } from "@/lib/supabase";

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setMessage("");
    try {
      const { error } = await supabase.auth.resetPasswordForEmail(email.trim(), {
        redirectTo: `${window.location.origin}/reset-password`,
      });
      if (error) throw error;
      setMessage("해당 이메일로 가입한 계정이 있다면 재설정 안내를 보내드립니다. 스팸함도 확인해 주세요.");
    } catch {
      setMessage("요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="flex flex-1 items-center justify-center px-4">
      <form onSubmit={submit} className="flex w-full max-w-sm flex-col gap-4">
        <h1 className="text-2xl font-bold">비밀번호 재설정</h1>
        <p className="text-sm text-zinc-500">가입한 이메일로 재설정 링크를 보내드립니다.</p>
        <label htmlFor="recovery-email">이메일</label>
        <input id="recovery-email" type="email" autoComplete="email" required maxLength={254} value={email} onChange={e => setEmail(e.target.value)} className="rounded-lg border p-3" />
        <button disabled={busy} className="rounded-lg bg-zinc-900 p-3 text-white disabled:opacity-50">{busy ? "요청 중…" : "재설정 메일 받기"}</button>
        <p role="status" className="text-sm">{message}</p>
        <Link href="/login" className="text-sm underline">로그인으로 돌아가기</Link>
      </form>
    </main>
  );
}
