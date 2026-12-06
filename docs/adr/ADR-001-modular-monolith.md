# ADR-001: Modular Monolith First, Extract Services Later

- **Status:** Accepted
- **Date:** 2026-11-23

## Context
LedgerFlow is built by two developers over 12 weeks. Starting with distributed microservices from day one introduces network latency, distributed debugging overhead, and complex local tooling before the domain boundaries are stable.

## Decision
1. Start with one Spring Boot core application (`apps/core`) organized by feature modules (`merchant`, `payment`, `risk`, `ledger`, `settlement`, `recon`, `webhook`, `audit`, `ai`).
2. Keep Chaos Bank (`apps/chaos-bank`) as a separate service from day one because a real bank is always external.
3. Enforce strict boundaries inside `core`: one PostgreSQL schema per module, zero cross-schema foreign keys, and cross-module calls only via public interfaces or domain events.
4. Extract `recon` + `ai` and `webhook` into standalone Kafka-backed microservices in Phase 2 (Week 9).

## Consequences
- Faster development, single ACID transaction boundaries where needed, and simple CI early on.
- Clean migration path to microservices once event schemas and domain boundaries are proven.