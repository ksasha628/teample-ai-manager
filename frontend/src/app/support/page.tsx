import Link from "next/link";
import { operatorConfig } from "@/lib/operator-config";
export const dynamic = "force-dynamic";
export default function SupportPage() {
  const config = operatorConfig();
  return <main className="mx-auto w-full max-w-2xl flex-1 space-y-6 px-4 py-12">
    <h1 className="text-2xl font-bold">고객지원·운영자 정보</h1>
    <Link href="/help" className="block rounded border p-3 font-semibold">문의 접수·답변·결제 알림 확인</Link>
    <p>서비스 문의, 오류·버그 신고 및 법정 환불·청약철회 요청은 팀 공용 이메일로 접수합니다.</p>
    {config.supportEmail ? <a className="block underline" href={`mailto:${config.supportEmail}?subject=${encodeURIComponent("팀플 AI 서비스 문의")}`}>{config.supportEmail}</a> : <p role="status">서비스 문의 이메일은 출시 전 설정 예정입니다. 현재 이메일 접수는 제공되지 않습니다.</p>}
    <p>개인정보 열람·정정·삭제·처리정지 또는 원문 속 개인정보 삭제 요청:</p>
    {config.privacyEmail ? <a className="block underline" href={`mailto:${config.privacyEmail}?subject=${encodeURIComponent("개인정보 권리 행사 요청")}`}>{config.privacyEmail}</a> : <p>개인정보 문의 이메일은 출시 전 설정 예정입니다.</p>}
    <p className="text-sm text-zinc-500">문의에는 유형·문제 설명과 회신에 필요한 정보만 포함하세요. 비밀번호·API 키·전체 회의 원문은 보내지 마세요. 일반 문의와 처리 이력은 접수일로부터 6개월 보관하며 법정 보존 대상은 예외입니다. 담당 팀원이 공용 메일함에서 처리 현황을 공유합니다.</p>
    <dl className="space-y-2 text-sm"><dt>운영자</dt><dd>{config.name || "출시 전 확정 예정"}</dd><dt>개인정보 보호 담당자</dt><dd>{config.privacyOfficer || "출시 전 확정 예정"}</dd></dl>
    <div className="flex gap-4 text-sm"><Link href="/terms">이용약관</Link><Link href="/privacy">개인정보 처리방침</Link><Link href="/profile">프로필</Link></div>
    <p className="text-xs text-zinc-500">© {new Date().getFullYear()} Teample AI Manager</p>
  </main>;
}
