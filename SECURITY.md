# Security Policy

## Supported Versions

Security updates and patches are actively maintained for the following versions of SMSC Guard:

| Version | Supported          | Security State |
| ------- | ------------------ | -------------- |
| 2.2.x   | :white_check_mark: | Active (Libxposed API 102 & Service IPC) |
| 2.0.x – 2.1.x | :x: | Superseded (upgrade to `2.2.x`) |
| < 2.0.0 | :x: | Deprecated / EOL (`com.smscfixer` legacy) |

---

## Reporting a Vulnerability

SMSC Guard intercepts Android telephony calls through LSPosed. If you find a vulnerability or privacy bug (such as unintended PII logging or scope bypass), **do not open a public GitHub issue**.

### Reporting Channel
- **Email:** [minaalaa141@gmail.com](mailto:minaalaa141@gmail.com)
- **Subject Line:** `[SMSC Guard Security Advisory] <Short Description>`
- **GitHub Private Vulnerability Reporting:** If available on the repository, you may also submit reports via the GitHub Advisory Database tab.

### Report Contents
Please include the following details in your report:
1. **Description:** High-level summary of the issue.
2. **Impact:** Attack vector, affected components, or data exposure risks.
3. **Steps to Reproduce:** Exact steps, POC code, or log excerpts (ensure all personal PII is redacted).
4. **Environment:** Android version, ROM / OS, LSPosed framework release, and device model.
5. **Proposed Fix / Remediation:** If you have developed or identified a potential mitigation.

### Response Timeline
- **Initial Acknowledgment:** Within 48 hours.
- **Triage & Reproduction:** Within 5 business days.
- **Resolution & Release:** A patched release will be published alongside an advisory crediting the reporter (unless anonymity is requested).

---

## Security Principles & Privacy Guarantees

1. **No PII Logging:** Message bodies, recipient numbers, IMSI/IMEI values, and carrier secrets are never logged or persisted.
2. **Fail-Safe Defaults:** Ambiguous signals, exceptions, or carrier mismatches preserve the system's original SMSC.
3. **Service IPC Only:** Configuration sync uses `XposedService` contracts without `Context.MODE_WORLD_READABLE` or filesystem permission overrides.
4. **Scoped Injection:** Injection is limited to packages listed in `META-INF/xposed/scope.list` and configured in LSPosed.
