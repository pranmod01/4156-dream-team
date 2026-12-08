# Integration Tests

This page explains what each integration test integrates with and what it
checks. The 21 tests are in four `*IT` classes in
`src/test/java/com/resourceallocator/integration/`. For tests of single
classes and endpoints, see [UNIT_TESTS.md](UNIT_TESTS.md) and
[API_TESTS.md](API_TESTS.md).
For which API and unit tests each integration test was built from, see
[TEST_REUSE.md](TEST_REUSE.md).

- **Internal**: classes inside the service working together.
- **External**: the service working with something outside it. PostgreSQL
  is the only external resource the service uses.

| Test class | Kind | Focus | Tests |
|---|---|---|---|
| `ClientIsolationIT` | Internal | Registration, API keys and keeping clients' data apart | 5 |
| `JobLifecycleIT` | Internal | Resources, jobs, usage limits and dispatching, from submission to deletion | 8 |
| `ConcurrencyIT` | Internal and external | Parallel requests and PostgreSQL's locks and unique constraint | 4 |
| `PostgresSchemaIT` | External | Flyway migrations, constraints and cascading deletes | 4 |

The internal tests also use the real database; the label says what each
class is mainly checking.

## How they run

`./mvnw verify` runs them through Maven Failsafe, and so does CI. Docker
must be running. To run only these tests:

```
./mvnw verify -Dtest=NoSuchTest -Dsurefire.failIfNoSpecifiedTests=false
```

All four classes extend `PostgresIntegrationTest`, which provides:

- **Nothing mocked.** The whole application runs on a random port, and
  tests send it real HTTP requests.
- **Real PostgreSQL 16.** Testcontainers starts one Docker container, shared
  by all four classes. The unit tests use mocks, and the API tests use
  in-memory H2.
- **Real commits.** Tests are not `@Transactional`, so every request commits
  as in production. All tables are emptied before each test instead.
- **Controlled time.** The background scheduler's interval is set to an hour
  so it can't interfere. To end a job's lease, tests call
  `JobDispatcher.dispatch` with a future time.

## ClientIsolationIT (internal)

| Test | Integrates | Checks |
|---|---|---|
| `issuedKeyWorksAndMissingOrUnknownKeysAreRejected` | `ClientService`, `ApiKeyHasher`, `ApiKeyAuthInterceptor`, `OrganizationRepository` | A key from `POST /clients` works on later requests. Missing and unknown keys get 401, even when the body is also invalid |
| `organizationCannotSeeOrTouchAnotherOrganizationsData` | `ApiKeyAuthInterceptor`, the resource, job and queue controllers, their services and repositories | One client gets 404 for another's job or resource, and its own lists stay empty |
| `jobIsNeverPlacedOnAnotherOrganizationsHardware` | `JobService`, `JobDispatcher`, `JobQueueService`, `ResourceRepository` | A job stays QUEUED with `NO_MATCHING_RESOURCE` when only another client has a suitable GPU |
| `organizationNamesAreUniqueAfterTrimming` | `ClientService`, `OrganizationRepository` | `"  acme  "` conflicts with `"acme"` (409), and only one row is stored |
| `storesOnlyHashOfIssuedKey` | `ClientService`, `ApiKeyHasher`, `OrganizationRepository` | The database holds a 64-character hash, never the raw key |

## JobLifecycleIT (internal)

| Test | Integrates | Checks |
|---|---|---|
| `jobRunsQueuesBehindLimitAndStartsWhenFirstFinishes` | `JobService`, `JobDispatcher`, `ResourceService`, `JobQueueService` | With a one-GPU limit, the first job runs and the second waits. The resource list and queue agree. When the first lease ends, the second job gets the GPU |
| `jobWaitsForBusyResourceWhenUnderLimit` | `JobService`, `JobDispatcher`, `JobQueueService` | A job within the limit waits with `RESOURCES_IN_USE` when the only GPU is busy |
| `cpuJobIsPlacedOnlyOnResourceWithEnoughCores` | `JobService`, `JobDispatcher`, `ResourceRepository` | A job needing 8 cores runs on the 16-core CPU, not the 4-core one |
| `busyResourceCannotBeTakenOfflineOrDeletedUntilJobFinishes` | `ResourceService`, `JobDispatcher`, `JobQueueService` | Taking a busy GPU offline or deleting it gets 409 and changes nothing. After the lease ends it can go offline, and new jobs then have no match |
| `bringingResourceBackOnlineDispatchesWaitingJob` | `ResourceService`, `JobService`, `JobDispatcher` | A waiting job starts once its GPU is back online and the job is next read |
| `queuedJobIsDeletedEvenWhenItCouldNowStart` | `JobService`, `JobDispatcher`, `ResourceService` | Deleting a queued job doesn't start it first, and the free GPU stays available |
| `runningJobCannotBeDeletedUntilItsLeaseEnds` | `JobService`, `JobDispatcher` | Deleting a running job gets 409. After its lease ends, the job is deleted |
| `changedLimitsApplyToQueuedJobsButNeverStopRunningOnes` | `ClientService`, `JobService`, `JobDispatcher`, `JobQueueService`, `JobRepository` | Raising the GPU limit through `PATCH /clients/me` starts a waiting job in the same request. A limit below a queued job's request gets 409 and the stored limit is unchanged. Lowering the limit keeps running jobs running, and the next job waits with `EXCEEDS_USAGE_LIMIT` |

## ConcurrencyIT (internal and external)

The service prevents races by locking the organization's database row. H2
locks differently from PostgreSQL, so only these tests can check that. Each
test releases its requests at the same moment from separate threads.

| Test | Integrates | Checks |
|---|---|---|
| `parallelSubmissionsNeverDoubleBookOneGpu` | `JobService` and `JobDispatcher` with PostgreSQL row locks | 8 jobs at once for one GPU: exactly 1 runs and 7 wait |
| `parallelSubmissionsNeverExceedUsageLimit` | `JobService` and `JobDispatcher` with PostgreSQL row locks | 8 jobs at once, 8 GPUs, limit of 2: exactly 2 run |
| `takingGpuOfflineWhileJobIsSubmittedNeverLeavesJobOnOfflineGpu` | `ResourceService`, `JobService` and `JobDispatcher` with PostgreSQL row locks | Whichever request wins, no job ends up on an offline GPU. Repeated 10 times |
| `parallelRegistrationsOfOneNameCreateExactlyOneOrganization` | `ClientService` with PostgreSQL's unique constraint | 8 registrations of one name at once: one 201, the rest 409, one row stored |

## PostgresSchemaIT (external)

| Test | Integrates with | Checks |
|---|---|---|
| `runsAgainstRealPostgres` | PostgreSQL in Docker | The database is PostgreSQL 16, not H2 |
| `appliesEveryMigrationSuccessfully` | Flyway and PostgreSQL | Migrations V1 and V2 both succeeded |
| `databaseRejectsRowsThatBreakCheckConstraints` | PostgreSQL check and foreign-key constraints | The database itself rejects a resource with no memory, a CPU without cores, a GPU with cores, or an unknown organization |
| `deletingResourceUsedByFinishedJobCascadesItsAssignments` | `ResourceService` and `JobDispatcher` with the V2 cascade | Deleting a resource removes its job assignments but keeps the finished job |

## Not covered by integration tests

- **Changing limits at the same time as job submissions.**
  `PATCH /clients/me` and `POST /jobs` both lock the organization's row, but
  no test sends them in parallel on PostgreSQL. Which request wins changes
  how many jobs start, so there is no single expected outcome to check.
- **The background scheduler.** It is effectively turned off here, so
  `JobDispatchScheduler` calling the real `JobDispatcher` is untested. Its
  unit tests use mocks.
