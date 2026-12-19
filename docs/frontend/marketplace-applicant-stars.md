# Learner applicant Save/Star integration

In **My Requests**, a learner can expand an owned request's tutor applicant list and save or unsave an offer row. The saved object is the request-scoped offer identified by `OfferApplicant.id`. This action is a bookmark only; it never accepts, rejects, withdraws, or otherwise changes offer lifecycle state.

## Marketplace contract

- `GET /api/v1/opportunities/{opportunityId}/offers?page=0&size=20` returns a raw array of owner-visible applicant offers. Each row includes `id`, `opportunityId`, `tutorUserId`, `message`, `status`, `createdAt`, `updatedAt`, and persisted `savedByLearner` for the owning learner. Pages are ordered by `createdAt ASC, id ASC`; page is bounded to `0..10000`, size to `1..50`. The Web client loads the first page and fetches additional pages only when the learner asks to load more.
- `PUT /api/v1/opportunities/{opportunityId}/offers/{offerId}/save` saves the offer for the request owner and returns `204`.
- `DELETE /api/v1/opportunities/{opportunityId}/offers/{offerId}/save` removes that saved mark and returns `204`.
- Save and delete are idempotent. The FE updates its user-and-session-scoped query cache only after a successful response; failures remain visible and do not display a false saved state.
- `GET /api/v1/opportunities/{opportunityId}/saved-offers` is reserved for a future dedicated Saved view and is not fetched to hydrate applicant-page stars.

## Gateway status

Marketplace PR #319 supplies this contract. S269 has added the learner-owner PUT and DELETE save routes in Gateway source, but that Gateway change is still unpublished/unmerged, so current staging does not yet expose the mutations. The local Gateway route catalog also keeps the Marketplace family disabled until health is established. Gateway publication, local Compose route wiring, and Gateway verification are still needed before Web-to-Gateway save/unsave acceptance; this Web change does not modify Gateway configuration or claim Gateway E2E.

## Deferred local verification

At implementation time, the worktree did not have `frontend/web/node_modules/vitest`, and resource admission explicitly prohibited dependency installation. The approved local applicant test command for a later admitted slot is:

```powershell
npm run test -- --maxWorkers=1 src/entities/opportunity/api/marketplaceApplicantsApi.test.js tests/request-applicants.test.jsx
```

The production build command for a separately admitted slot is:

```powershell
npm run build
```

Until those commands run successfully, local Vitest/build verification remains `NOT_RUN`.
