# Assistant intelligence, memory and routing

## Why the assistant answered with unrelated reports

The local assistant used a chain of `matchesAny` keyword checks: the first regex that appeared anywhere in the message won. A request that merely mentioned finance got the finance snapshot, a request about privacy that mentioned money got the finance report, and anything unmatched fell back to a generic quick snapshot. There was no intent priority, no Bangla routing and no honest "I can't answer that" path.

## Routing (P0 fix)

`AssistantIntelligenceService` now runs after deterministic write commands (task creation, tool actions, memory writes) and before the generic report keywords, with whole-intent patterns in English and Bangla:

| Intent | Example trigger | Handler output |
|--------|-----------------|----------------|
| Profile | "personal profile", "about me", "আমার প্রোফাইল" | 9-section profile audit |
| Memory | "memory", "memories", "২০টি তথ্য", "স্মৃতি" | memory audit table with metadata |
| Contradictions | "contradiction", "conflict", "দ্বন্দ্ব" | traceable conflicts per domain |
| Privacy | "privacy audit", "গোপনীয়তা" | categories + protection status, no values |
| AI runtime | "AI reliability", "failover", "প্রোভাইডার" | real diagnostics |
| Language | "language consistency", "bilingual" | language policy + shared facts |
| Verification | "hallucination", "what is my bank balance", "আমার সিজিপিএ" | UNKNOWN/NOT AVAILABLE table |
| Habits/routines | "habit ... report", "habit and routine", "অভ্যাস ... রিপোর্ট" | two independent reports |
| Goals | "goal intelligence", "my goals", "আমার লক্ষ্য" | goal table with range preservation |
| Academics | "academic history", "exam status", "পরীক্ষার ইতিহাস" | current/historical/exam status |

If nothing matches and no LLM provider is available, the assistant returns an honest limitation - never an unrelated snapshot.

## Memory metadata and classification

Memories keep id, content, category, source, created/updated timestamps, importance, confirmation and `last_confirmed_at` (only set when the owner explicitly submits or edits the memory). Derived in the audit:

- **Confidence**: UNKNOWN without source/timestamp, LOW for AI-created or never-confirmed memories, MEDIUM for user-provided memories. HIGH is never assigned without an explicit verification step.
- **Verification**: USER_PROVIDED, UNVERIFIED (AI-created or unconfirmed) or UNKNOWN.
- **Validity**: CONFLICTED, HISTORICAL (content explicitly says previous/old), OUTDATED (not confirmed for 180+ days), CURRENT or UNKNOWN.

Duplicates are reported but never deleted. Conflicts are detected only when two memories in the same category state different values for the same `Key: value` fact; list-like fields can both be true. Bangla digits are normalised before counts are parsed.

Retrieval supports exact content lookup, token-overlap ranking, category, source, time range and a limit (maximum 100; audits ask for up to 20). Missing memories are never fabricated to fill a count.

## Habit and routine separation

Habit metrics come from habit records (total, completed today, pending, streaks, consistency). Routine metrics come from today's routine items (scheduled, completed, pending, skipped, completion %). The habit insight only names a strongest habit when its consistency is above zero, otherwise it returns "No habit currently has a measurable consistency advantage."

## Privacy-aware answers

Privacy audits report counts, categories and protection mechanisms (owner scoping, BCrypt, AES-256-GCM keys, cookie flags, TLS, log hygiene). Values such as phone numbers, balances or transaction descriptions are never printed by the audit. Profile summaries hide identifiers and family contact values.

Outbound AI prompts: credentials (passwords, API keys, bearer tokens, JWTs) are always removed by `SensitiveDataFilter`. Personal context is included for the owner - by the owner's explicit request the assistant receives the full profile and memories, not a minimized subset. Authorization rules still decide what each account can read.

## Unknown information

The verification handler answers only from stored data and marks everything else UNKNOWN or NOT AVAILABLE, explicitly refusing substitutions (transaction income for current income, a savings target for a balance, a target GPA for the current CGPA, planned study hours for actual hours, repository list for the latest commit).

## Tests

`AssistantIntelligenceIntegrationTest` (13 tests) covers the ten reported prompts and the edge cases: wrong-intent guards, unknown requests, empty memory database, duplicates, conflicting memories, Bangla/English consistency and the runtime diagnostics endpoint.
