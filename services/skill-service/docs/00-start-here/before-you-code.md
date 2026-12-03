# Before You Code

Read this before modifying or adding any production source code.

---

## The Decision Ladder

Answer these questions IN ORDER before writing a line of code:

### 1. Does this capability need to exist at all?

Apply YAGNI. If the feature has no current concrete user, stop here.

### 2. Does this repository already implement it?

Search by:
- Business/technical concept name
- Interface name
- Implementation class name
- Spring bean name
- `@ConfigurationProperties` prefix
- Migration table name
- Test class name

Use `docs/00-start-here/do-not-reimplement.md` for common lookups.

If found → **REUSE** (skip to step 7)

### 3. Does the JDK standard library already solve it?

Prefer `java.util`, `java.time`, `java.security`, `java.nio`, etc. before adding code.

### 4. Does Spring / the current platform natively solve it?

Check Spring Boot autoconfiguration and Spring Framework before adding beans.

### 5. Does an already-installed dependency solve it?

Review `pom.xml` dependencies. Do not add a new library for something an existing one covers.

### 6. Can the existing capability be safely extended or composed?

Consider:
- Does extending preserve layer semantics?
- Does it preserve transaction semantics?
- Does it preserve security boundaries?
- Does it preserve concurrency semantics?

If YES → **EXTEND** or **COMPOSE**

If extending would violate any of the above → **REPLACE_WITH_JUSTIFICATION**

### 7. Only now create the minimum new code required

If creating:
- Apply Code Placement Gate (see below)
- Add tests
- Update docs if adding a reusable capability

---

## Code Placement Gate

Before placing code in a package, answer:

**WHAT RESPONSIBILITY DOES THIS CODE HAVE?**

Then place by responsibility. See `code-placement-matrix.md`.

---

## Reuse vs. Correctness

REUSE FIRST does not mean REUSE BLINDLY.

Reuse only when:
- Responsibility matches
- Semantics match
- Layer placement remains correct
- Transaction semantics remain correct
- Security boundary remains correct
- Concurrency semantics remain correct

**Correctness, security, data integrity, and domain invariants outrank minimum line count.**

---

## When You Find an Existing Capability

1. Read its source — do not assume behavior from the name alone.
2. Read its tests — they document expected behavior.
3. Trace its runtime flow.
4. Verify its configuration properties.
5. Reuse it as documented.

---

## Classify Your Change

Before implementation, classify as exactly ONE:

| Classification | Meaning |
|---|---|
| `REUSE` | Use existing capability without modification |
| `EXTEND` | Add behavior to existing capability |
| `COMPOSE` | Combine existing capabilities to meet the need |
| `REPLACE_WITH_JUSTIFICATION` | Replace existing with documented reason |
| `CREATE` | New capability — justified by decision ladder |

Record the classification in your implementation notes.
