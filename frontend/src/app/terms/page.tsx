import { LegalDocument } from "@/components/legal-document";
import { LEGAL_VERSION, termsSections } from "@/lib/legal-policy";
export const metadata = { title: "서비스 이용약관 | 팀플 AI 매니저" };
export default function TermsPage() {
  return <LegalDocument title="서비스 이용약관" effectiveDate={`버전 ${LEGAL_VERSION} · 정식 시행일은 출시 시 공지`} intro="회원과 서비스의 권리·의무 및 이용 조건입니다." sections={termsSections} />;
}
