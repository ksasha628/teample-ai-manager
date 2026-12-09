"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { supabase } from "@/lib/supabase";

export default function ResetPasswordPage() {
  const [ready, setReady] = useState(false);
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);
  const [message, setMessage] = useState("인증 링크를 확인하고 있습니다.");

  useEffect(() => {
    let active = true;
    // Supabase validates the recovery token; URL parameters alone never authorize a change.
    const { data: { subscription } } = supabase.auth.onAuthStateChange((event, session) => {
      if (active && event === "PASSWORD_RECOVERY" && session) {
        setReady(true);
        setMessage("");
      }
    });
    // Also supports reloads after the SDK consumed the one-time recovery link.
    void supabase.auth.getUser().then(({ data, error }) => {
      if (!active) return;
      setReady(!error && !!data.user);
      setMessage(error || !data.user ? "링크가 만료되었거나 유효하지 않습니다. 재설정 메일을 다시 요청해 주세요." : "");
    }).catch(() => {
      if (active) setMessage("인증 서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    });
    return () => { active = false; subscription.unsubscribe(); };
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!ready || busy) return;
    if (password !== confirmation) { setMessage("비밀번호가 일치하지 않습니다."); return; }
    setBusy(true);
    try {
      const { error } = await supabase.auth.updateUser({ password });
      if (error) { setMessage("비밀번호를 변경하지 못했습니다. 비밀번호 정책과 인증 링크를 확인해 주세요."); return; }
      setDone(true);
      setPassword("");
      setConfirmation("");
      setMessage("비밀번호를 변경했습니다.");
      await supabase.auth.signOut({ scope: "global" });
    } catch { setMessage("연결을 확인한 뒤 다시 시도해 주세요."); }
    finally { setBusy(false); }
  }

  return (
    <main className="flex flex-1 items-center justify-center px-4">
      <form onSubmit={submit} className="flex w-full max-w-sm flex-col gap-4">
        <h1 className="text-2xl font-bold">새 비밀번호 설정</h1>
        {ready && !done && <>
          <label htmlFor="new-password">새 비밀번호 (8자 이상)</label>
          <input id="new-password" type="password" autoComplete="new-password" minLength={8} maxLength={128} required value={password} onChange={e => setPassword(e.target.value)} className="rounded-lg border p-3" />
          <label htmlFor="confirm-password">새 비밀번호 확인</label>
          <input id="confirm-password" type="password" autoComplete="new-password" minLength={8} maxLength={128} required value={confirmation} onChange={e => setConfirmation(e.target.value)} className="rounded-lg border p-3" />
          <button disabled={busy} className="rounded-lg bg-zinc-900 p-3 text-white disabled:opacity-50">{busy ? "변경 중…" : "비밀번호 변경"}</button>
        </>}
        <p role="status" className="text-sm">{message}</p>
        <Link href={done ? "/login" : "/forgot-password"} className="text-sm underline">{done ? "로그인하기" : "재설정 메일 다시 받기"}</Link>
      </form>
    </main>
  );
}
