# SMSC Guard Documentation

Index of repository documentation under `docs/`.

## Brand & UI
- [Folded Ribbon SIM-Prism Icon](brand/smsc-guard-icon.md) — Adaptive icon specs, colors, and asset paths.
- [Settings UI Design](brand/settings-ui-design.md) — Jetpack Compose dashboard layout, tokens, and validation rules.

## Operations
- [Runbook](operations/runbook.md) — Operational checks and triage procedures.
- [Device Compatibility Registry](operations/device-compatibility-registry.md) — Tested device and ROM matrix.
- [Branch Protection Expectations](operations/branch-protection-expectations.md) — Required CI and merge rules.
- [Post-Release Validation Cadence](operations/post-release-validation-cadence.md) — Recurring verification schedule.
- [Incident Template](operations/incident-template.md) — Template for documenting regressions.

## Production & Rollback
- [Release & Rollback Evidence](production/release-and-rollback-evidence.md) — Operator verification worksheet.
- [Rollback Procedure](production/rollback.md) — Reversion steps for production releases.
- [Migrations](production/migrations.md) — Preference/configuration migration notes.
- [Monitoring & Alerts](production/monitoring-alerts.md) — Signal and failure monitoring notes.
- [SMSC Guard v2 Migration](production/smsc-guard-v2-migration.md) — Legacy `com.smscfixer` to `io.github.lonevertex.smscguard` migration guide.

## Releases
- [v2.2.0 Release Notes](releases/v2.2.0.md)
- [v2.1.0 Release Notes](releases/v2.1.0.md) | [v2.1.0 Identity Evidence](releases/v2.1.0-identity-evidence.md)
- [v2.0.0 Release Notes](releases/v2.0.0.md) | [v2.0.0 Identity Evidence](releases/v2.0.0-identity-evidence.md)

## Security
- [Configuration-Sharing ADR](security/configuration-sharing-decision.md) — Why Service IPC replaced `xposedsharedprefs`.
- [Threat Model](security/threat-model.md) — Principal threats, mitigations, and residual risks.
- [Logging Policy](security/logging-policy.md) — Redaction rules and zero-PII boundaries.
- [Dependency Maintenance](security/dependency-maintenance.md) — Dependency update policy.

## Testing
- [Test Strategy](testing/test-strategy.md) — Unit, lint, and device testing scope.
- [Validation Matrix](testing/validation-matrix.md) — Dual-SIM and signal-edge-case test cases (`D-01`+).

## Historical Audit Records
Engineering reviews and remediation logs kept for history:
- [AGP Compatibility Research](audit/agp-compatibility-research.md)
- [AI Engineering Pack Application](audit/ai-engineering-pack-application.md)
- [AI Engineering Pack Issue Registry](audit/ai-engineering-pack-issue-registry.md)
- [Dependency & Build Review](audit/dependency-and-build-review.md)
- [Next-Stage Independent Review](audit/next-stage-independent-review.md)
- [Next-Stage Review Package](audit/next-stage-review-package.md)
- [PR Portfolio Deep Audit](audit/pr-portfolio-deep-audit.md)
- [Remediation Baseline](audit/remediation-baseline.md)
- [Remediation Implementation Record](audit/remediation-implementation-record.md)
