# Tutor Net Backend — Domain Map

## Current bounded contexts

### Identity & Access

Status: ACTIVE / CURRENT SCOPE

Responsibilities currently justified:

- user identity state
- authentication accounts/providers
- local password credentials
- role and permission model
- authentication sessions
- authentication token/session lifecycle

It does not own future Tutor profile, Learner profile, social content,
recommendation, or learning-domain behavior.

## Future domains

No additional bounded context is approved yet.

Potential future capabilities such as Social, Learning, Scheduling,
Recommendation, or Moderation remain UNDISCOVERED/DEFERRED until requirements
research establishes their language, invariants, ownership, and transaction
boundaries.

Do not create these modules pre-emptively.
