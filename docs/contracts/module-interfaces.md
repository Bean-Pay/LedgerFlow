# Internal Module Contracts (LedgerFlow Core)

Modules inside `apps/core` must only communicate through public interfaces and domain events—never by importing another module's repositories or entities directly.

## 1. Risk Module (`com.ledgerflow.core.risk`)

**Public Service Signature:**
```java
RiskAssessmentResult assess(RiskContext context);
```

- **Input:** `RiskContext(UUID paymentId, UUID merchantId, long amountMinor, String currency, Instant timestamp)`
- **Output:** `RiskAssessmentResult(int score, RiskDecision decision, List<RiskSignal> signals)`
- **Decision mapping for `payment` module:**
  - `ALLOW` -> Proceed to call Chaos Bank (`authorize` / `capture`)
  - `REVIEW` -> Transition payment to `RISK_REVIEW` (wait for Ops Analyst approval)
  - `BLOCK` -> Transition payment to `RISK_BLOCKED` (final state)