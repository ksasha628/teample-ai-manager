import { LegalDocument } from "@/components/legal-document";
import { LEGAL_VERSION, privacySections } from "@/lib/legal-policy";
export const metadata = { title: "개인정보 처리방침 | 팀플 AI 매니저" };
export default function PrivacyPage() {
  return <LegalDocument title="개인정보 처리방침" effectiveDate={`버전 ${LEGAL_VERSION} · 정식 시행일은 출시 시 공지`} intro="개인정보 처리와 권리 행사 방법을 안내합니다. 미정인 운영 정보·외부 계약·보유기간은 출시 전 확정하여 공개합니다." sections={privacySections} />;
}
