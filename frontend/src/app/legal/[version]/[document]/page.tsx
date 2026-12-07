import { notFound } from "next/navigation";
import { LegalDocument } from "@/components/legal-document";
import { LEGAL_VERSION, termsSections, privacySections } from "@/lib/legal-policy";
export default async function VersionPage({ params }: { params: Promise<{ version: string; document: string }> }) {
  const { version, document } = await params;
  if (version !== LEGAL_VERSION || !["terms", "privacy"].includes(document)) notFound();
  return <LegalDocument title={document === "terms" ? "서비스 이용약관" : "개인정보 처리방침"} effectiveDate={`버전 ${version} · 정식 시행일은 출시 시 공지`} intro="동의 시 제공한 문서 버전입니다." sections={document === "terms" ? termsSections : privacySections} />;
}
