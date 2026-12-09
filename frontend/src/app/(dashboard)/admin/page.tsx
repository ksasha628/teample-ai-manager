"use client";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { apiRequest } from "@/lib/api/client";
type Ticket={id:string;subject:string;message:string;category:string;status:string;reply?:string};
type Deletion={userId:string;status:string;deletionRequestedAt:string;deletionAttempts:number;deletionLastError?:string};
type FileJob={id:string;attempts:number;lastError?:string;createdAt:string};
type Usage={id:string;userId:string;kind:string;status:string;inputTokens:number;outputTokens:number;durationMs:number;costMicros:number;reservedMicros:number};
type Audit={id:string;actor:string;action:string;target:string;result:string;performedAt:string};
export default function AdminPage(){
  const [tickets,setTickets]=useState<Ticket[]>([]);const [deletions,setDeletions]=useState<Deletion[]>([]);const [files,setFiles]=useState<FileJob[]>([]);
  const [usage,setUsage]=useState<Usage[]>([]);const [audits,setAudits]=useState<Audit[]>([]);const [message,setMessage]=useState("");const [busy,setBusy]=useState(false);const [allowed,setAllowed]=useState(false);
  const load=useCallback(async()=>{
    try{const [t,d,f,u,a]=await Promise.all([
      apiRequest<Ticket[]>("/api/admin/support",{errorMessage:"관리자 권한을 확인해 주세요."}),
      apiRequest<Deletion[]>("/api/admin/operations/deletions",{errorMessage:"탈퇴 목록 조회 실패"}),
      apiRequest<FileJob[]>("/api/admin/operations/files",{errorMessage:"파일 목록 조회 실패"}),
      apiRequest<Usage[]>("/api/admin/ai-usage",{errorMessage:"사용량 조회 실패"}),
      apiRequest<Audit[]>("/api/admin/operations/audits",{errorMessage:"작업 이력 조회 실패"})]);
      setTickets(t);setDeletions(d);setFiles(f);setUsage(u);setAudits(a);setAllowed(true);
    }catch(e){setMessage(e instanceof Error?e.message:"조회 실패");}
  },[]);
  useEffect(()=>{const timer=window.setTimeout(()=>{void load();},0);return()=>window.clearTimeout(timer);},[load]);
  async function action(path:string,body?:unknown,method="POST"){
    if(busy)return;setBusy(true);setMessage("");
    try{await apiRequest(path,{method,body:body===undefined?undefined:JSON.stringify(body),errorMessage:"요청 처리 실패"});setMessage("처리했습니다.");await load();}
    catch(e){setMessage(e instanceof Error?e.message:"처리 실패");}finally{setBusy(false);}
  }
  function refund(e:FormEvent<HTMLFormElement>){e.preventDefault();const d=new FormData(e.currentTarget);void action(`/api/admin/payments/${encodeURIComponent(String(d.get("paymentId")))}/refund`,{reason:d.get("reason")});}
  function redact(e:FormEvent<HTMLFormElement>){e.preventDefault();const d=new FormData(e.currentTarget);void action(`/api/admin/support/${encodeURIComponent(String(d.get("ticketId")))}/redact`,{minutesId:d.get("minutesId"),find:d.get("find"),replacement:d.get("replacement"),identityVerified:d.has("verified"),deleteRecording:d.has("recording")});}
  const input="block w-full rounded border p-2";
  return <main className="mx-auto w-full max-w-5xl space-y-8 p-6"><h1 className="text-2xl font-bold">운영 관리</h1><p role="status">{message}</p>
    {allowed&&<>
    <section className="space-y-3"><h2 className="text-xl font-semibold">고객 문의</h2>{tickets.map(t=><article key={t.id} className="space-y-2 rounded border p-4"><h3 className="font-semibold">{t.subject} · {t.status}</h3><p className="text-sm">접수번호: {t.id}</p><p className="whitespace-pre-wrap">{t.message}</p>
      <form onSubmit={e=>{e.preventDefault();const d=new FormData(e.currentTarget);void action(`/api/admin/support/${t.id}`,{status:d.get("status"),reply:d.get("reply")},"PUT");}} className="grid gap-2">
        <label>처리 상태<select name="status" defaultValue={t.status} className={input}><option value="OPEN">접수</option><option value="IN_PROGRESS">처리 중</option><option value="RESOLVED">완료</option><option value="REJECTED">처리 불가</option></select></label>
        <label>답변<textarea name="reply" defaultValue={t.reply} maxLength={10000} className={input}/></label><button disabled={busy} className="rounded border p-2">저장</button>
      </form></article>)}</section>
    <section className="space-y-3"><h2 className="text-xl font-semibold">탈퇴·파일 파기 대기</h2>
      {deletions.map(d=><div key={d.userId} className="rounded border p-3"><p>{d.userId} · {d.status} · 실패 {d.deletionAttempts}회</p><p>{d.deletionRequestedAt} · {d.deletionLastError}</p><button disabled={busy} onClick={()=>void action(`/api/admin/operations/deletions/${encodeURIComponent(d.userId)}/retry`)} className="underline">재처리</button></div>)}
      {files.map(f=><div key={f.id} className="rounded border p-3"><p>{f.id} · 실패 {f.attempts}회 · {f.lastError}</p><button disabled={busy} onClick={()=>void action(`/api/admin/operations/files/${f.id}/retry`)} className="underline">파일 파기 재시도</button></div>)}
    </section>
    <section><h2 className="mb-3 text-xl font-semibold">전액 환불</h2><form onSubmit={refund} className="grid gap-3"><label>결제 기록 ID<input name="paymentId" required className={input}/></label><label>환불 사유<input name="reason" required maxLength={200} className={input}/></label><label><input type="checkbox" required/> 환불 대상과 정책을 확인했습니다.</label><button disabled={busy} className="rounded border p-3">전액 환불 처리</button></form></section>
    <section><h2 className="mb-3 text-xl font-semibold">개인정보 정정·삭제</h2><form onSubmit={redact} className="grid gap-3">
      <label>개인정보 문의 접수번호<input name="ticketId" required className={input}/></label><label>대상 회의록 ID<input name="minutesId" required className={input}/></label><label>정정할 정확한 문구<input name="find" required minLength={2} maxLength={1000} className={input}/></label><label>대체 문구 (삭제는 비워 두기)<input name="replacement" maxLength={1000} className={input}/></label>
      <label><input name="verified" type="checkbox" required/> 요청자 본인과 해당 기록 처리 권한을 확인했습니다.</label><label><input name="recording" type="checkbox"/> 연결된 원본 녹음도 삭제합니다.</label><p className="text-sm">회의록·전사·연결된 업무의 일치 문구를 정정하고 기존 인용 근거를 제거합니다. 복구할 수 없습니다.</p><button disabled={busy} className="rounded border p-3">정정·삭제 실행</button>
    </form></section>
    <section><h2 className="text-xl font-semibold">최근 AI 사용량 (최대 200건)</h2><div className="overflow-x-auto"><table className="w-full text-left text-sm"><thead><tr><th>사용자</th><th>유형·상태</th><th>입력/출력 토큰</th><th>전사 분</th><th>예상 비용 USD</th></tr></thead><tbody>{usage.map(u=><tr key={u.id}><td>{u.userId}</td><td>{u.kind} {u.status}</td><td>{u.inputTokens}/{u.outputTokens}</td><td>{(u.durationMs/60000).toFixed(1)}</td><td>{(u.costMicros/1000000).toFixed(4)}</td></tr>)}</tbody></table></div></section>
    <section><h2 className="text-xl font-semibold">최근 관리자 작업 이력</h2>{audits.map(a=><p key={a.id} className="border-b py-2 text-sm">{a.performedAt} · {a.actor} · {a.action} · {a.target} · {a.result}</p>)}</section>
    </>}
  </main>;
}
