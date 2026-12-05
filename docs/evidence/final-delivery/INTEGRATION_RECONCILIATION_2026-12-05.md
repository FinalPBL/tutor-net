# Integration reconciliation — 2026-12-05

This record is an incremental W1 evidence checkpoint. It records read-only
GitHub/provider observations and local Git inspection; it does not authorize a
merge and does not mark any hosted or local gate as passed.

## Frozen source boundary

- Current `origin/dev`: `90d66cf27929efa185f0a6d4efe8bb7fa9d00ac5`.
- W1 worktree was clean at that SHA before this evidence file was added.
- Baseline plan set: `f096e5fd2cf4daf8562b9a497143e29ef22c00c4`.
- Newer delivery-doc branch: `a22640f6e617af419f8bb6433287d13728df5bd4`.
  It changes only the controller-handoff wording in four delivery documents;
  it does not change the merge dependency or service-ownership decisions.

## Exact provider ledger

The following values were read from the GitHub API on 2026-12-05. A provider
`mergeable` value is advisory and is not a local verification result.

| PR | Head SHA | Base ref / SHA | Provider state | Reviews / inline / issue comments | Checks summary |
|---:|---|---|---|---:|---|
| 65 | `b3b6db282fc6d4014748019334b428433e06bb9e` | `dev` / `0f483fc75a2d383820bb3f36f5ded8711b0e0606` | dirty/conflicting | 0 / 0 / 0 | failure 4, skipped 4 |
| 70 | `c9f58c36482afa0f69d688c6b62fda1faf682e83` | `dev` / `0f483fc75a2d383820bb3f36f5ded8711b0e0606` | dirty/conflicting | 0 / 0 / 0 | failure 5, skipped 8 |
| 86 | `5d23a4e712ae279f8a15f258bd1368c0fb57b8f2` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | no check runs returned |
| 90 | `dbfd8ee3e30c3ae824939121f5d9b2021f8779c5` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | failure 1, skipped 3, success 4 |
| 92 | `70e8683412e01d7b03ddc8e3a7ae805a83e32aae` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | failure 1, skipped 3, success 4 |
| 93 | `54e49a99b08de2ebe27cfd916f34ca1a49f61bc9` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting (draft) | 0 / 0 / 0 | failure 7, skipped 3, success 5 |
| 95 | `ac863c7190a3c566f36f3b2524e1bd97a24d2342` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 1 / 1 / 0 | failure 1, skipped 3, success 4 |
| 99 | `816820091d2a49247f4c568a9c9ffb69573aeda4` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | failure 13, success 6 |
| 118 | `28aa520e685d41d5249841d09f1de4c702c01101` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | failure 4, skipped 4 |
| 119 | `2dfee3d8ea509fa302a57a6f4e1eccfe4276f5cb` | `dev` / `5b65e75896a0152e17cbc529243a15cf14153e24` | dirty/conflicting | 0 / 0 / 0 | failure 9, skipped 4 |
| 173 | `c96085a6d6c58c41b1872db0a59fbf33bc6f25e8` | `dev` / `cbd941750ae5e5cac9568463c43d381824a89789` | unstable | 0 / 0 / 0 | failure 6, skipped 4 |
| 180 | `c70dc8c8ea4c2e45d40cd082a32f2df70470e898` | `dev` / `98c64f01ccb29310075fef3187ef7fd892b2393b` | unstable | 0 / 0 / 0 | failure 4, skipped 4 |
| 181 | `5c05a3816b8819c6074f530a4257846ff248ef70` | `dev` / `ca2c52f76e9f606498f07741f18372ac4ba2bc14` | unstable | 0 / 0 / 0 | failure 4, skipped 4 |
| 183 | `15852f39e931ff0f0eb8e77b3c0fe22f0cc3f1e5` | `ao/aws-kafka-reconcile/migration-compat-forward` / `ce7c4a5d166b36185558eaf5854163db3b9b3eba` | unstable | 0 / 0 / 0 | failure 4, skipped 4 |
| 185 | `c0ee8d77fdcc623f3f10a65beaa60cb70128b2c7` | `ao/aws-kafka-reconcile/search-snapshot-codec-parity` / `15852f39e931ff0f0eb8e77b3c0fe22f0cc3f1e5` | unstable | 0 / 0 / 0 | failure 4, skipped 4 |

## Review and branch-rule evidence

- #95 has one change-request review on `ac863c7190a3c566f36f3b2524e1bd97a24d2342`.
  The inline finding is that `frontend/web/tests/fixtures/account-menu-browser.jsx`
  must retain a benign JWT with a decodable `sub`; a plain marker makes profile
  reads silently skip the signed-in path. This remains unresolved.
- The other 14 PRs returned no submitted reviews, inline review comments, or
  issue comments from the provider API at this checkpoint.
- The hosted failure jobs for #173, #183 and #185 had zero executed steps;
  their verification jobs were skipped. The delivery baseline separately
  records the account-payment/spending-limit annotation. These are classified
  as provider-blocked, not source passes.
- The GitHub branch-protection endpoint returned HTTP 403 because the
  repository/account plan does not expose that feature. Required branch rules
  therefore remain unverified; no protection bypass is authorized.

## Dependency stack and compatibility surface

- #173 is based on an older `dev` boundary (`cbd94175…`) and is a 24-commit,
  four-service change. It adds Marketplace migrations `V404`, `V405`, optional
  outbox `V406`, Profile migrations `V302`/`V303`, Skill migration `V4`, and
  Subscription migration `V5`, plus matching/quota, search-export, snapshot,
  direct-JWKS, and startup/security tests. W2 owns its bounded local gate.
- #183 is exactly `ce7c4a5d…` → `15852f39…`, with Search snapshot decoding,
  strict-index mapping upgrade, and an explicit mapping-upgrade integration
  test. It has no database migration file in its diff.
- #185 is exactly `15852f39…` → `c0ee8d77…`, changing only Scheduling
  dependency/configuration and application configuration. It must remain
  stacked on #183 until the parent is reconciled.
- No item is merge-approved. Before any merge, refresh current `dev`, re-query
  the exact head/base, resolve the stack, inspect real review threads, and run
  the required local equivalent gates.

## Current disposition

`HOLD`: no merge, no force-push, no review bypass, no worktree cleanup, no AWS
mutation. Local verification for #173 is assigned to W2; W1 will consume only
the exact evidence and then continue serial reconciliation.

## Overlap and salvage map

This is a source-selection aid, not approval to cherry-pick or merge.

- #65, #86, #119, and #181 all touch Web authentication/integration surfaces;
  #86 is the broadest change, #181 is the focused fixture-removal candidate,
  and #119 additionally overlaps Gateway, Identity, Profile, and Messaging.
  Compare unique commits only after the current Web gate and #95 fixture review
  are resolved.
- #70 and #93 overlap Social Content, Social Graph, Feed, Messaging,
  Notification, contracts, and security/configuration. #70 is a large service
  implementation; #93 is a broad draft E2E stack. Neither is a safe direct
  merge candidate while conflicting.
- #90 overlaps #173 in Marketplace migrations, security, and lifecycle work;
  retain only behavior proved unique against the exact #173 head.
- #92 overlaps #180 in Notification. #180 also changes Messaging and the
  separately deployed AI-matching service, which conflicts with the Owner's
  13-service/Marketplace-and-Social-Graph ownership decision. Its Messaging
  and Notification work requires a split/reviewed extraction; its AI portion
  is not mergeable by default.
- #95 and #118 touch the same security-fixture and MiniStack surfaces. #95's
  unresolved decodable-`sub` review must be addressed before either can be
  treated as accepted fixture remediation.
- #99 is a small startup-diagnostic workflow change with no service source
  migration; it is useful only if its diagnostics are still needed after the
  current integration harness is inspected.
- #173 has the broadest core-service surface and all migration/security risk
  listed above; W2's exact local gate is the controlling next input.
- #183 and #185 are isolated from the older conflicting PRs: Search mapping
  and snapshot codec first, then Scheduling Boot/Jackson compatibility. Keep
  their exact parent chain intact.

## #183/#185 ancestry and bounded verification plan

Read-only Git checks against current `dev` (`90d66cf2…`) produced:

- `ce7c4a5d…` (the #183 base) **is an ancestor of current `dev`**. The
  migration-compat-forward parent work is therefore already represented in
  current `dev`; merging that parent branch again would duplicate history.
- #183's `c6c4171e…` and `15852f39…` are not ancestors of current `dev` and
  `git cherry dev ao/aws-kafka-reconcile/search-snapshot-codec-parity` marks
  both commits `+`; no patch-equivalent integrated copy was found.
- #185's `c0ee8d77…` is not an ancestor of current `dev` and
  `git cherry dev ao/aws-kafka-reconcile/startup-compatibility` marks all
  three stack commits `+`; no patch-equivalent copy was found.
- The minimal existing-PR strategy is therefore: do not merge the old parent
  branch; reconcile #183's two unique Search commits onto the current `dev`
  boundary, then reconcile #185's one Scheduling commit on top of the accepted
  Search result. This is a future integration decision, not an action taken in
  this checkpoint.

The service configuration confirms Failsafe owns integration-test execution.
The exact bounded commands to run later from each service directory are:

```text
services/search-service> .\mvnw.cmd -U -B -ntp -Dtest=ElasticsearchIndexTest,SearchDomainTest test
services/search-service> .\mvnw.cmd -U -B -ntp -Dit.test=ElasticsearchIndexMappingUpgradeIT verify
services/search-service> .\mvnw.cmd -U -B -ntp clean verify

services/scheduling-service> .\mvnw.cmd -U -B -ntp -Dtest=RestClientConfigurationTest,StartupConfigurationValidatorTest test
services/scheduling-service> .\mvnw.cmd -U -B -ntp clean verify
```

These commands were selected from the checked-in test classes and Maven
Failsafe configuration; none was executed in this reconciliation because the
coordinator reserved the writer slots and explicitly required read-only work.

## Provider rules and mergeability

- GitHub REST `branches/dev/protection` and repository `rulesets` both return
  HTTP 403 (“Upgrade to GitHub Pro or make this repository public”), so no
  required status/check or review rule can be asserted from those endpoints.
- GitHub GraphQL reports #173, #183, and #185 as `MERGEABLE` but
  `UNSTABLE`, with `reviewDecision: null`. Their check contexts contain failed
  provider-startup/security/path jobs and skipped verification jobs; this is
  not approval or a substitute for local gates.

No build, source edit, push, PR publication, or merge was performed for this
bounded reconciliation.

## Local non-published integration candidates

Using the clean evidence tip `599c2def` as the base, local-only candidate refs
were constructed without changing the existing PR refs or the parent branch:

- #183 candidate: `ao/tutornet-merge/pr183-candidate` at `04d6f96c`, created
  by clean cherry-picks of `c6c4171e` and `15852f39`.
  `git diff --check` passed; the candidate has exactly the eight #183 Search
  paths, no migration path, and no path outside `services/search-service`.
  Its Search source tree is identical to provider head `15852f39` (`git diff`
  exit 0), and its scoped patch-id matches the original (`6b13f234…`).
- #185 candidate: `ao/tutornet-merge/pr185-candidate` at `3b30ac13`, created
  by a clean cherry-pick of `c0ee8d77` on the #183 candidate.
  `git diff --check` passed; it has exactly the two #185 Scheduling paths,
  no migration path, and no path outside Search/Scheduling relative to the
  evidence base. Its scoped Search+Scheduling source tree is identical to
  provider head `c0ee8d77` (`git diff` exit 0), and its scoped patch-id matches
  the original (`53bf9472…`).
- The overall candidate tree hashes intentionally differ from provider heads
  because the local candidates preserve W1's evidence commits. The exact
  source-scope comparisons above exclude that documentation-only ancestry.
- W2's reported 28 forbidden Spring RestClient/Security/platform couplings
  are a source failure on the separate old follow-up `b7ea8566` after its
  compilation/architecture gate. That failure is not present in, and must
  not be attributed to, these #183/#185 candidates; no W2 source fix was
  applied here. W2's separate `4/4` PostgreSQL, `9/9` architecture, and
  `14/14` focused-unit evidence remains associated with its changed candidate
  only where W2 explicitly identifies it, while the old `b7ea8566` boundary
  remains recorded as the failing baseline.
- No Maven command was run. The bounded commands prepared earlier remain the
  next gate once capacity is released; full `clean verify` is still required
  before any merge decision.

## #181 local Web candidate and omissions

The #181 base `ca2c52f7…` is already an ancestor of current `dev`, and
`git cherry dev 5c05a381…` marks all 18 #181 commits `+`; no equivalent Web
patch is integrated in current `dev`. A no-commit merge of exact provider head
`5c05a381…` was conflict-free. The retained local merge candidate is
`ao/tutornet-merge/pr181-candidate` at `cea5e5ce`.

- The candidate changes exactly 67 Web paths (`1,158` insertions,
  `586` deletions), with no backend paths. Its `frontend/web` tree is
  identical to provider head `5c05a381…` and its scoped patch-id is
  `1c9856b6…` on both the original and simulated candidate diffs.
- `git diff --check` is not clean: four newly added fixture stores have a
  blank line at EOF: `tests/fixtures/conversationStore.js`,
  `notificationStore.js`, `onboardingStore.js`, and `postFixtures.js`.
  This is a candidate merge blocker; no formatting fix was applied.
- The fixture token in `tests/fixtures/account-menu-browser.jsx` is a benign
  synthetic JWT with a decodable `sub`, so the specific stale-session concern
  from #95's review is not reproduced by #181's exact head.
- Coordinator-provided provider evidence says Web `13/13` and production
  build `419` modules passed. Those are not local executions in this session;
  the local candidate still requires the declared `npm test`, `npm run build`,
  `npm run lint`, and bounded `npm run test:e2e` gates when capacity permits.

### Omitted work from overlapping Web PRs

These are omissions, not automatic cherry-pick recommendations:

- #65 has 22 Web paths; 4 overlap #181 and 18 are omitted, including the
  shared API client, Identity session APIs, Profile/Skill exports and
  catalog/form validation, plus API-contract, client-auth, profile, and skill
  integration tests. It may contain focused auth/catalog work not supplied by
  #181.
- #86 has 400 Web paths; 33 overlap #181 and 367 are omitted. The omitted
  surface includes package metadata, broad profile/chat/admin/opportunity
  adapters, many Selenium smoke flows, integration docs, and additional UI
  features. It is too broad/conflicting for direct stacking; salvage requires
  scoped comparison.
- #119 has 8 Web paths; 2 overlap #181 and 6 are omitted: `package.json`,
  `package-lock.json`, the messaging API/index, `useMessaging`, and the
  messaging-real-mode test. This is the useful unique messaging surface to
  compare against the existing #181 Web transport before integration.

W3's independent Social Content `CONNECTIONS`-vs-`PUBLIC` contract gap and
the queued Android verification remain separate blockers; #181 does not close
either. No source edit, build, push, provider mutation, or merge was performed.
