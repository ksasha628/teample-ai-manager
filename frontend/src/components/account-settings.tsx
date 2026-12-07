"use client";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { getAccount, setMarketing, consentHistory, deletionPreview, requestDeletion, type ConsentEvent, type DeletionPreview } from "@/lib/api/account";
import { supabase } from "@/lib/supabase";
import { hasAdminTestSession } from "@/lib/admin-test-auth";
import { clearLocalAuthStorage } from "@/lib/clear-local-auth";

export function AccountSettings() {
  const [marketing, updateMarketing] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [history, setHistory] = useState<ConsentEvent[] | null>(null);
  const [preview, setPreview] = useState<DeletionPreview | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const [otp, setOtp] = useState("");
  const [email, setEmail] = useState("");
  const [userId, setUserId] = useState("");
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (hasAdminTestSession()) return;
    let active = true;
    void getAccount().then(value => { if (active) { updateMarketing(value.marketing); setLoaded(true); } }).catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, []);
  async function action(work: () => Promise<void>) {
    setBusy(true); setError(""); setNotice("");
    try { await work(); } catch (e) { setError(e instanceof Error ? e.message : "요청에 실패했습니다."); }
    finally { setBusy(false); }
  }
  async function openDeletion() {
    const value = await deletionPreview();
    const { data, error } = await supabase.auth.getUser();
    if (error || !data.user) throw new Error("로그인을 확인해 주세요.");
    setEmail(data.user.email || ""); setUserId(data.user.id); setPreview(value); setConfirmed(false); setOtp("");
    dialog.current?.showModal();
  }
  async function sendOtp() {
    const { error } = await supabase.auth.signInWithOtp({ email, options: { shouldCreateUser: false } });
    if (error) throw new Error("인증 메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요.");
    setNotice("인증 메일의 코드를 입력해 주세요. 링크 방식이면 같은 브라우저에서 인증 후 다시 탈퇴 화면을 열어 주세요.");
  }
  async function withdraw() {
    if (otp.trim()) {
      const result = await supabase.auth.verifyOtp({ email, token: otp.trim(), type: "email" });
      if (result.error || result.data.user?.id !== userId) throw new Error("동일 계정의 인증 코드를 확인해 주세요.");
    }
    const current = await supabase.auth.getUser();
    if (current.data.user?.id !== userId) throw new Error("계정이 변경되었습니다. 다시 확인해 주세요.");
    await requestDeletion(confirmed);
    try { await supabase.auth.signOut(); } finally { clearLocalAuthStorage(); window.location.replace("/login?reason=withdrawal-requested"); }
  }
  return <section className="mt-6 space-y-4 rounded-lg border border-zinc-200 p-5 dark:border-zinc-700">
    <h2 className="font-semibold">동의·회원 관리</h2>
    <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={marketing} disabled={!loaded || busy} onChange={e => { const enabled = e.target.checked; void action(async () => { const value = await setMarketing(enabled); updateMarketing(value.marketing); setNotice(enabled ? "이메일 마케팅 수신에 동의했습니다." : "이메일 마케팅 수신 동의를 철회했습니다."); }); }} />[선택] 이메일 마케팅 정보 수신</label>
    <p className="text-xs text-zinc-500">서비스 소식·이벤트 안내에 이메일을 이용합니다. 언제든 철회할 수 있으며 미동의로 기본 기능 이용이 제한되지 않습니다.</p>
    <div className="flex flex-wrap gap-4 text-sm"><button disabled={!loaded || busy} onClick={() => void action(async () => setHistory(await consentHistory()))}>동의 이력 보기</button><button className="text-red-600" disabled={!loaded || busy} onClick={() => void action(openDeletion)}>회원탈퇴</button><Link href="/support">고객지원·개인정보 요청</Link></div>
    {history && <ul className="space-y-1 text-xs">{history.map(item => <li key={item.id}>{({ TERMS: "이용약관", PRIVACY_COLLECTION: "개인정보 수집·이용", AGE_14: "만 14세 이상 확인", MARKETING_EMAIL: "마케팅 수신" } as Record<string, string>)[item.item] || item.item} · {item.agreed ? "동의" : "미동의/철회"} · {item.documentVersion} · {item.recordedAt}</li>)}</ul>}
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}{notice && <p role="status" className="text-sm">{notice}</p>}
    <dialog ref={dialog} aria-labelledby="withdraw-title" className="m-auto w-[min(90vw,34rem)] space-y-4 rounded-xl bg-white p-6 text-zinc-900 backdrop:bg-black/40 dark:bg-zinc-900 dark:text-zinc-100">
      <h2 id="withdraw-title" className="text-lg font-semibold">회원탈퇴 확인</h2>
      <p className="text-sm">탈퇴 접수 후 계정 접근과 자동결제가 중단됩니다. 단독 프로젝트는 영구 삭제하며 다른 팀원이 있는 회의록·Todo는 유지합니다. 본문 속 개인정보는 고객지원에 별도로 삭제 요청할 수 있습니다. 법정 보존 정보는 분리 보관합니다.</p>
      <p className="text-sm">잔여 구독 기간을 이용하려면 탈퇴 대신 구독만 해지하세요. 법정 환불·청약철회는 고객지원에 요청할 수 있습니다.</p>
      {preview?.projects.map(project => <p key={project.id} className="text-sm"><Link className="underline" href={`/projects/${project.id}`}>{project.name}</Link> · {project.transferRequired ? "소유권 이전 필요 (불가 시 고객지원)" : "단독 프로젝트: 영구 삭제"}</p>)}
      {!preview?.enabled && <p className="text-sm">자동 탈퇴 처리 준비 전입니다. 고객지원으로 문의해 주세요.</p>}
      {email ? <><button className="underline text-sm" disabled={busy || !preview?.enabled} onClick={() => void action(sendOtp)}>본인 확인 이메일 보내기</button><input aria-label="이메일 인증 코드" className="block w-full rounded border p-2 dark:bg-zinc-800" value={otp} onChange={e => setOtp(e.target.value)} placeholder="이메일 인증 코드 (인증 링크 사용 시 생략)" autoComplete="one-time-code" /></> : <p>확인 가능한 이메일이 없어 온라인 본인 확인이 어렵습니다. 고객지원으로 문의해 주세요.</p>}
      <label className="flex gap-2 text-sm"><input type="checkbox" checked={confirmed} onChange={e => setConfirmed(e.target.checked)} />탈퇴와 단독 프로젝트 영구 삭제, 공동 데이터 유지 정책을 확인했습니다.</label>
      {error && <p role="alert" className="text-sm text-red-600">{error}</p>}{notice && <p role="status" className="text-sm">{notice}</p>}
      <div className="flex gap-4"><button disabled={busy} onClick={() => dialog.current?.close()}>취소</button><button className="text-red-600 disabled:opacity-40" disabled={busy || !confirmed || !email || !preview?.enabled || preview.projects.some(p => p.transferRequired)} onClick={() => void action(withdraw)}>탈퇴 요청</button></div>
    </dialog>
  </section>;
}
