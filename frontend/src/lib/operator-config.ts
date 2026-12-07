// Server-only callers: never expose credentials or invent contact details.
export function operatorConfig() {
  const email = (value?: string) => value && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()) ? value.trim() : null;
  return {
    supportEmail: email(process.env.SUPPORT_EMAIL),
    privacyEmail: email(process.env.PRIVACY_EMAIL),
    name: process.env.OPERATOR_NAME?.trim() || null,
    privacyOfficer: process.env.PRIVACY_OFFICER?.trim() || null,
  };
}
