# AOOP implementation notes

## Review 2 gap mapping

| Gap | Implementation | Demonstration |
| --- | --- | --- |
| G1 / U5 | Request keys, pending state, retry and compensating transfer | Demo lab and Activity |
| G2 / U6 | Ordered wallet locks and balance checks | ContractChecks opposing transfers and concurrent debits |
| G3 / U7 | Domain, payment facade, notification observer and simulated bank adapter | Source boundaries and receipt flow |
| G4 / U1–U3 | Integer paise, VPA and transaction ID values, sealed transaction types | ContractChecks value and conservation checks |
| G5 / U4 | Decorated payment policy and notification observer | Demo limit and notification bell |

## Domain and contracts

Money, Vpa and TransactionId are value objects. Wallet is an entity with a stable address and private mutable balance. The transfer operation requires distinct wallets, a positive amount and sufficient funds. It ensures the debit and credit equal the requested amount. Balances remain non-negative and the sum is conserved. Wallet addresses are unique in the demo registry.

The sealed TransactionType permits Transfer and Reversal. PaymentService serializes request-key lookup and state transitions. Wallet.move locks wallets in address order. The lock-order argument assumes distinct wallets have distinct addresses.

The BankPort contract specifies the two simulated outcomes. ContractChecks runs the same checks against two implementations and verifies that a deliberately incorrect implementation is detected. PaymentPolicy permits additional business-rule rejection while requiring rejection of zero. The base policy and its decorator run through shared checks.

## Patterns and change impact

| Abstraction | Named axis of change | Cost |
| --- | --- | --- |
| BankPort | Bank simulation behavior | One interface and adapter contract |
| PaymentPolicy | Payment acceptance rules | Extra delegation and policy tests |
| PaymentObserver | Notification delivery | Event ordering and observer failure handling need more work |
| PaymentService | Payment orchestration | A coordinating class and synchronization |
| Money | Monetary representation | Conversion at the HTTP boundary |

For a bank simulation change, the intended edit surface is the adapter and its contract checks. A policy change should touch the policy and its checks. A new UI presentation can use the existing API.

## Measured change impact

An isolated copy changed the review limit from ₹50,000 to ₹40,000 and updated its error message. Both versions were compiled with the same JDK and Java 21 target. Comparing source files and compiled class hashes found one changed source file out of four, and one changed class, PaymentService$ReviewLimit. The UI and API were unchanged. This is one controlled change experiment. Broader changes may have a larger impact.

## Current limits and next review

Implemented for the Review 3 demonstration are local transfers, receipts, status filtering, pending retry, reversal, notifications and executable domain checks. The in-memory records reset on restart. The sample review limit is ₹50,000. The UI does not implement a full fraud model.

For Review 4, planned work includes persistent storage, database transaction boundaries, durable idempotency, reconciliation of ambiguous bank outcomes, observer failure handling, broader interface tests and additional change-impact experiments. The current pending simulation performs no debit before retry. It does not represent a real bank with an unknown settlement outcome.

## Demonstration evidence

Run check.bat and capture the passing message. For presentation screenshots, capture Overview, the payment form, Activity with a pending entry, a receipt and Demo lab after retry or reversal. Use the running application to obtain actual screenshots.
