"use client";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { apiRequest } from "@/lib/api/client";
type Ticket = { id: string; category: string; subject: string; message: string; reply?: string; status: string; createdAt: string };
type Notice = { id: string; message: string; createdAt: string; readByUser: boolean };
const statuses: Record<string,string> = { OPEN:"접수", IN_PROGRESS:"처리 중", RESOLVED:"답변 완료", REJECTED:"처리 불가" };
export default function HelpPage() {
  const [tickets,setTickets]=useState<Ticket[]>([]);
  const [notices,setNotices]=useState<Notice[]>([]);
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const load=useCallback(async()=>{
    try {
      const [t,n]=await Promise.all([
        apiRequest<Ticket[]>("/api/me/support",{errorMessage:"문의 목록을 불러오지 못했습니다."}),
        apiRequest<Notice[]>("/api/me/notifications",{errorMessage:"알림을 불러오지 못했습니다."})]);
      setTickets(t); setNotices(n);
    } catch(e) { setError(e instanceof Error?e.message:"조회 실패"); }
  },[]);
  useEffect(()=>{ const timer=window.setTimeout(()=>{void load();},0);return()=>window.clearTimeout(timer); },[load]);
  async function submit(e:FormEvent<HTMLFormElement>) {
    e.preventDefault(); if(busy)return; const form=e.currentTarget; const data=new FormData(form);
    setBusy(true);setError("");
    try { await apiRequest("/api/me/support",{method:"POST",body:JSON.stringify(Object.fromEntries(data)),errorMessage:"문의를 접수하지 못했습니다."}); form.reset(); await load(); }
    catch(e){setError(e instanceof Error?e.message:"접수 실패");}finally{setBusy(false);}
  }
  async function read(id:string) {
    try { await apiRequest(`/api/me/notifications/${id}/read`,{method:"POST",errorMessage:"알림을 읽음 처리하지 못했습니다."}); await load(); }
    catch(e){setError(e instanceof Error?e.message:"처리 실패");}
  }
  return <main className="mx-auto w-full max-w-3xl space-y-8 p-6">
    <h1 className="text-2xl font-bold">문의 및 알림</h1>
    {error&&<p role="alert" className="text-red-600">{error}</p>}
    <section className="space-y-3"><h2 className="text-lg font-semibold">새 문의</h2>
      <p className="text-sm text-zinc-500">개인정보 정정·삭제 또는 환불을 요청할 수 있습니다. 비밀번호와 전체 회의 원문은 입력하지 마세요.</p>
      <form onSubmit={submit} className="grid gap-3">
        <label>문의 유형<select name="category" className="ml-3 rounded border p-2"><option value="ERROR">오류 신고</option><option value="PRIVACY">개인정보</option><option value="PAYMENT">결제·환불</option><option value="OTHER">기타</option></select></label>
        <label>제목<input name="subject" required maxLength={2000} className="block w-full rounded border p-2" /></label>
        <label>내용<textarea name="message" required maxLength={10000} rows={5} className="block w-full rounded border p-2" /></label>
        <button disabled={busy} className="rounded bg-zinc-900 p-3 text-white disabled:opacity-50">{busy?"접수 중…":"문의 접수"}</button>
      </form>
    </section>
    <section className="space-y-3"><h2 className="text-lg font-semibold">내 문의</h2>{tickets.length===0&&<p>접수된 문의가 없습니다.</p>}
      {tickets.map(t=><article key={t.id} className="space-y-2 rounded border p-4"><p className="text-sm text-zinc-500">{statuses[t.status]??t.status} · {new Date(t.createdAt).toLocaleString("ko-KR")}</p><h3 className="font-semibold">{t.subject}</h3><p className="whitespace-pre-wrap">{t.message}</p>{t.reply&&<p className="whitespace-pre-wrap rounded bg-zinc-100 p-3 dark:bg-zinc-800">답변: {t.reply}</p>}</article>)}
    </section>
    <section className="space-y-3"><h2 className="text-lg font-semibold">결제·서비스 알림</h2>{notices.length===0&&<p>새 알림이 없습니다.</p>}
      {notices.map(n=><article key={n.id} className="flex items-center justify-between gap-4 rounded border p-4"><p>{n.message}</p>{!n.readByUser&&<button className="shrink-0 underline" onClick={()=>void read(n.id)}>읽음</button>}</article>)}
    </section>
  </main>;
}
