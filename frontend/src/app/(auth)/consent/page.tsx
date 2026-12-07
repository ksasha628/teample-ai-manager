"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { getAccount, acceptAccount } from "@/lib/api/account";
import { getSafeNextPath } from "@/lib/safe-next";
import { LEGAL_VERSION } from "@/lib/legal-policy";
import { SignOutButton } from "@/components/sign-out-button";

function nextPath() {
  const target = getSafeNextPath(new URLSearchParams(window.location.search).get("next"));
  return target.startsWith("/consent") ? "/projects" : target;
}
export default function ConsentPage() {
  const [terms, setTerms] = useState(false);
  const [privacy, setPrivacy] = useState(false);
  const [age14, setAge14] = useState(false);
  const [marketing, setMarketing] = useState(false);
  const [ready, setReady] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [deleted, setDeleted] = useState(false);
  useEffect(() => { let active = true; void getAccount().then(state => {
    if (!active) return;
    if (state.status.startsWith("DELET")) { setDeleted(true); return; }
    if (!state.needsConsent) { window.location.replace(nextPath()); return; }
    if (state.version !== LEGAL_VERSION) throw new Error("문서 버전이 변경되었습니다. 새로고침해 주세요.");
    setReady(true);
  }).catch(e => { if (active) setError(e.message); }); return () => { active = false; }; }, []);
  async function submit() {
    setBusy(true); setError("");
    try { await acceptAccount({ version: LEGAL_VERSION, terms, privacy, age14, marketing }); window.location.replace(nextPath()); }
    catch (e) { setError(e instanceof Error ? e.message : "가입을 완료하지 못했습니다."); }
    finally { setBusy(false); }
  }
  return <main className="mx-auto w-full max-w-lg flex-1 space-y-5 px-4 py-12">
    <h1 className="text-2xl font-bold">서비스 가입 동의</h1>
    {deleted ? <p>탈퇴 처리 중이거나 탈퇴한 계정입니다. 서비스 이용은 중단되었습니다. 문의는 고객지원으로 접수해 주세요.</p> : <>
      <p className="text-sm text-zinc-500">인증 후 필수 항목을 확인하면 가입이 완료됩니다. 기존 회원도 필요한 최신 동의를 진행해 주세요.</p>
      <label className="flex gap-2"><input type="checkbox" checked={terms && privacy && age14 && marketing} onChange={e => { const value = e.target.checked; setTerms(value); setPrivacy(value); setAge14(value); setMarketing(value); }} />전체 동의 (선택 포함)</label>
      <label className="flex gap-2"><input type="checkbox" checked={age14} onChange={e => setAge14(e.target.checked)} />[필수] 만 14세 이상입니다.</label>
      <label className="flex gap-2"><input type="checkbox" checked={terms} onChange={e => setTerms(e.target.checked)} />[필수] 서비스 이용약관 동의 <Link className="underline" href={`/legal/${LEGAL_VERSION}/terms`} target="_blank">상세보기</Link></label>
      <label className="flex gap-2"><input type="checkbox" checked={privacy} onChange={e => setPrivacy(e.target.checked)} />[필수] 가입 개인정보 수집·이용 동의</label>
      <details className="text-sm"><summary className="cursor-pointer underline">개인정보 수집·이용 상세보기</summary><p className="mt-2">이메일, 이름·닉네임, 인증 계정 식별자를 회원 식별·연락·팀원 표시 목적으로 회원 유지 중 처리합니다. 탈퇴 시 삭제하며 동의·처리 이력은 탈퇴 완료 후 6개월, 법정 기록은 해당 법정 기간 동안 보관합니다. 거부할 수 있으나 가입은 완료되지 않습니다. 프로젝트·결제 등 계약 이행에 필요한 처리는 해당 근거로 구분합니다.</p><Link className="underline" href={`/legal/${LEGAL_VERSION}/privacy`} target="_blank">처리방침 전체보기</Link></details>
      <label className="flex gap-2"><input type="checkbox" checked={marketing} onChange={e => setMarketing(e.target.checked)} />[선택] 이메일 마케팅 정보 수신 동의</label>
      <details className="text-sm"><summary className="cursor-pointer underline">마케팅 동의 상세보기</summary><p>이메일을 서비스 소식·이벤트 안내에 이용합니다. 철회 또는 탈퇴 시 발송 대상에서 제외하며, 프로필에서 언제든 철회할 수 있습니다. 동의하지 않아도 가입·기본 기능 이용이 가능합니다. 동의 이력은 처리방침의 기간에 따라 보관합니다.</p></details>
      <button type="button" disabled={!ready || busy || !terms || !privacy || !age14} onClick={() => void submit()} className="w-full rounded-lg bg-zinc-900 px-4 py-3 text-white disabled:opacity-40 dark:bg-zinc-100 dark:text-zinc-900">{busy ? "저장 중…" : "동의하고 가입 완료"}</button>
    </>}
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex gap-4 text-sm"><Link href="/support">고객지원</Link><SignOutButton /></div>
  </main>;
}
