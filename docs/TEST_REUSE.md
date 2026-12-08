<!-- AI-generated (Claude Code, Claude Opus 5.5) -->
# Test Reuse: Replacing Test Doubles with Real Classes

Our class and integration tests re-run scenarios from the unit and API tests,
with test doubles swapped for the real classes or a more realistic environment.
This page lists which test each class or integration test was built from, and
what the swap adds.

| Level | Test doubles / environment | Swapped for | Tests |
|---|---|---|---|
| Unit → class | Mockito mocks of the repositories and `JobDispatcher` | The real repositories, the real `JobDispatcher` and the in-memory H2 database (`@SpringBootTest`, rolled back after each test) | `service/*ClassTest` |
| API → integration | In-memory H2, MockMvc (no real HTTP), `@Transactional` rollback | Real PostgreSQL 16 in Docker (Testcontainers), real HTTP on a random port, real commits | `integration/*IT` |

The scenarios are rewritten, not shared code. A unit test with a mock can only
check that the service *called* a collaborator correctly, for example "dispatch
was called after saving". The class or integration test version checks that
the call *had the right effect*, for example "the waiting job is now RUNNING".
Each test also runs several calls in a row, so state saved by one call has to
be read correctly by the next.

All paths are under `src/test/java/com/resourceallocator/`. For what each
integration test integrates with, see [INTEGRATION_TESTS.md](INTEGRATION_TESTS.md).

## Unit tests reused as class tests

### ClientServiceClassTest (from `ClientServiceTest`)

| Class test | Built from | What the real classes add |
|---|---|---|
| `updatedLimitsBelongToTheRegisteredClient` | `updateLimitsChangesGivenLimitAndKeepsTheOther` | The client is created with `createClient` and then updated, so the change is checked in the saved row |
| `successiveUpdatesEachKeepTheOmittedLimit` | `updateLimitsChangesGivenLimitAndKeepsTheOther` | Repeated updates each read the value the previous update saved |
| `omittedLimitComesFromTheDatabaseNotTheCallersCopy` | `updateLimitsReadsCurrentValuesFromTheLockedRow` | The locked row is read from the real database, not a stubbed return value |
| `rejectedUpdateLeavesLimitsUnchangedAndLaterUpdatesWork` | `updateLimitsRejectsGpuLimitBelowAQueuedJob` | A rejected update really leaves the stored limits unchanged |
| `onlyQueuedJobsOfThisClientAndTypeBlockLowering` | `updateLimitsChecksQueuedJobsAgainstTheNewLimits`, `updateLimitsRejectsCpuLimitBelowAQueuedJob` | Runs the real queued-job query, which the mock skipped, against other clients' jobs and other resource types |
| `lowerLimitHoldsNewJobsUntilRunningJobsFinish` | `updateLimitsLocksThenSavesThenDispatches` (and API test `ClientApiTest.loweringLimitKeepsRunningJobsAndHoldsNewOnes`) | The real dispatcher applies the lowered limit to the next job |
| `raisingLimitStartsWaitingJobsInTheSameCall` | `updateLimitsLocksThenSavesThenDispatches` | The unit test only verified that dispatch was called. Here the waiting job actually starts |

### JobServiceClassTest (from `JobServiceTest`)

| Class test | Built from | What the real classes add |
|---|---|---|
| `queuedJobCanBeLookedUpThenDeleted` | `addJobSavesQueuedJobAndDispatches`, `getJobStatusDispatchesThenReturnsJob`, `deleteJobDeletesQueuedJob` | Submit, look up and delete run in sequence on one stored job |
| `runningJobCanBeDeletedOnlyAfterItsLeaseEnds` | `deleteJobRejectsRunningJob`, `deleteJobFinishesExpiredLeasesWithoutDispatching` | The real dispatcher starts the job and later ends its lease |
| `laterJobStartsOnTheResourceAnEarlierJobFreed` | `addJobSavesQueuedJobAndDispatches` (and `JobDispatcherTest.finishesExpiredLeasesAndReusesTheirCapacity`) | The resource freed by the first job is really assigned to the second |
| `submissionUsesTheStoredLimitNotTheCallersCopy` | `addJobChecksTheLimitOnTheLockedRow` | The limit is read from the locked database row |

### ResourceServiceClassTest (from `ResourceServiceTest`)

| Class test | Built from | What the real classes add |
|---|---|---|
| `resourceStatusFollowsTheJobUsingIt` | `listResourcesReportsStatusOfEachResource`, `updateResourceRejectsResourceInUse`, `deleteResourceRejectsResourceInUse` | Status comes from real job assignments made by the dispatcher, not stubbed ones |
| `reenabledResourceIsPickedUpByTheNextListing` | `updateResourceDoesNotCheckDispatcherWhenSettingOnline`, `listResourcesRunsDispatcherFirst` | The next listing's dispatch really places the waiting job on the resource that came back online |
| `deletingAResourceAFinishedJobUsedKeepsTheJob` | `deleteResourceDeletesFreeResource` | The finished job's row survives the real delete |
| `filtersNarrowTheListButNotTheSummary` | `listResourcesSummaryIgnoresFilters`, `listResourcesFiltersByTypeAndMemory` | The filters run on real rows |

### JobQueueServiceClassTest (from `JobQueueServiceTest`)

| Class test | Built from | What the real classes add |
|---|---|---|
| `positionsAndReasonsFollowDeletesAndNewResources` | `assignsQueuePositionsToQueuedJobsInSubmissionOrder`, `flagsJobWhenTooFewOnlineResourcesMatch` | Positions and blocked reasons are re-read after real deletes and new resources |
| `jobHeldByTheLimitStartsWhenTheRunningJobFinishes` | `flagsJobThatWouldExceedUsageLimit`, `runsDispatcherBeforeReadingJobs` | The real dispatcher runs before the queue is read, so the held job is shown RUNNING |
| `filtersKeepEachJobsPositionInTheFullQueue` | `resourceTypeFilterKeepsPositionsFromTheFullQueue`, `statusFilterKeepsOnlyQueuedOrOnlyRunningJobs` | Filters run on jobs stored in the database |
| `timeWindowDropsFinishedJobsOutsideItButKeepsQueuedOnes` | `timeWindowFiltersStartedJobsButKeepsQueuedOnes` | Real start and end times are set by the dispatcher |

### JobDispatcherClassTest (from `JobDispatcherTest`)

| Class test | Built from | What the real classes add |
|---|---|---|
| `jobsMoveThroughTheirLifecycleAcrossRuns` | `startsQueuedJobOnFreeMatchingResources`, `finishesExpiredLeasesAndReusesTheirCapacity` | Each run starts from the state the previous run saved |
| `usageLimitHoldsAJobUntilRunningUnitsAreReleased` | `leavesJobQueuedWhenRunningJobsReachTheUsageLimit` | Running units are counted from real assignments |
| `smallerJobRunsAheadOfABlockedOlderJobWhichStartsLater` | `olderJobsGetResourcesFirstAndLaterJobsMayStillStart` | Extends the scenario to a later run, where the older job starts |
| `offlineResourceIsUsedOnlyAfterItComesBackOnline` | `startsQueuedJobOnFreeMatchingResources` | In the unit tests, the mock returns only online resources. Only this test runs the real "online only" query |
| `resourceCheckFinishesExpiredLeasesFirst` | `lockAndCheckResourceInUseFinishesExpiredLeasesFirst` | The ended lease is saved, and the resource is then reported free |
| `runsForOneOrganizationLeaveOthersAlone` | none (new) | The mocks always return one organization's rows. This checks the real queries keep organizations apart |

## API tests reused as integration tests

### ClientIsolationIT

| Integration test | Built from | What PostgreSQL and real HTTP add |
|---|---|---|
| `issuedKeyWorksAndMissingOrUnknownKeysAreRejected` | `ClientApiTest.issuedApiKeyAuthenticatesTheNewClient`, the `*WithoutApiKeyIsUnauthorized` tests, `ResourceApiTest.invalidApiKeyIsRejectedBeforeBodyValidation` | The key goes in a real HTTP header and is checked against the committed row |
| `organizationCannotSeeOrTouchAnotherOrganizationsData` | `JobApiTest.getJobStatusHidesOtherOrganizationsJobs`, `JobApiTest.deleteOtherOrganizationsJobIsNotFound`, `ResourceApiTest.updateResourceOfAnotherOrganizationIsNotFound`, `ResourceApiTest.deleteOtherOrganizationsResourceIsNotFound`, `JobQueueApiTest.jobQueueListsOnlyCallersJobs` | All of these together, for two clients that both registered through the API |
| `jobIsNeverPlacedOnAnotherOrganizationsHardware` | `JobApiTest.addJobDoesNotUseOfflineOrOtherOrganizationsResources` | Runs on PostgreSQL |
| `organizationNamesAreUniqueAfterTrimming` | `ClientApiTest.createClientRejectsDuplicateName` (and `ClientServiceTest.createClientTrimsName`) | PostgreSQL's unique index enforces it |
| `storesOnlyHashOfIssuedKey` | `ClientServiceTest.createClientStoresOnlyTheKeyHash` | Reads the stored value back from PostgreSQL instead of checking the mock's argument |

### JobLifecycleIT

| Integration test | Built from | What PostgreSQL and real HTTP add |
|---|---|---|
| `jobRunsQueuesBehindLimitAndStartsWhenFirstFinishes` | `JobApiTest.addJobStartsAtOnceWhenAResourceIsFree`, `JobApiTest.addJobStaysQueuedWhenNoResourceIsFree`, `JobApiTest.expiredLeaseIsReportedDoneAndFreesTheResource` | Combined into one sequence, with the resource list and queue checked at each step |
| `jobWaitsForBusyResourceWhenUnderLimit` | `JobQueueApiTest.jobQueueFlagsJobWhoseOnlyResourceIsHeldByRunningJob` | Runs on PostgreSQL |
| `cpuJobIsPlacedOnlyOnResourceWithEnoughCores` | `JobApiTest.addCpuJobStartsOnCpuWithEnoughCores` | Runs on PostgreSQL |
| `busyResourceCannotBeTakenOfflineOrDeletedUntilJobFinishes` | `ResourceApiTest.updateResourceHeldByRunningJobIsConflict`, `ResourceApiTest.deleteResourceHeldByRunningJobIsConflict`, `ResourceApiTest.updateResourceHeldByExpiredJobGoesOffline` | Checks that a refused request changed nothing in the committed data |
| `bringingResourceBackOnlineDispatchesWaitingJob` | `ResourceApiTest.updateResourceCanBringOfflineResourceOnline`, `JobQueueApiTest.jobQueueStartsJobThatCanRunBeforeListingIt` | Combined into one sequence |
| `queuedJobIsDeletedEvenWhenItCouldNowStart` | `JobApiTest.deleteQueuedJobThatCouldNowStartDeletesIt` | Runs on PostgreSQL |
| `runningJobCannotBeDeletedUntilItsLeaseEnds` | `JobApiTest.deleteRunningJobIsConflict`, `JobApiTest.deleteJobWithExpiredLeaseDeletesIt` | Runs on PostgreSQL |
| `changedLimitsApplyToQueuedJobsButNeverStopRunningOnes` | `ClientApiTest.raisingLimitStartsWaitingJobsAtOnce`, `ClientApiTest.updateLimitsRejectsLimitBelowAQueuedJob`, `ClientApiTest.loweringLimitKeepsRunningJobsAndHoldsNewOnes` | Combined into one sequence, with the job statuses and the stored limit read straight from PostgreSQL |

### ConcurrencyIT

These tests can't run on H2, which locks rows differently, so they have no API
test counterpart. They check, with real parallel requests, what the unit tests
could only check by verifying mock calls:

| Integration test | Unit test it backs up |
|---|---|
| `parallelSubmissionsNeverDoubleBookOneGpu`, `parallelSubmissionsNeverExceedUsageLimit` | `JobServiceTest.addJobChecksTheLimitOnTheLockedRow` (the lock is requested, not that it works) |
| `takingGpuOfflineWhileJobIsSubmittedNeverLeavesJobOnOfflineGpu` | `ResourceServiceTest.updateResourceRejectsResourceInUse` (stubs `lockAndCheckResourceInUse`; here the lock is real) |
| `parallelRegistrationsOfOneNameCreateExactlyOneOrganization` | `ClientServiceTest.createClientTurnsUniqueViolationIntoConflict` (the mock throws the violation; here PostgreSQL does) |

### PostgresSchemaIT

| Integration test | Built from | What PostgreSQL adds |
|---|---|---|
| `deletingResourceUsedByFinishedJobCascadesItsAssignments` | `ResourceApiTest.deleteResourceUsedByFinishedJobRemovesItsAssignments` | The real V2 migration's `ON DELETE CASCADE` |
| `databaseRejectsRowsThatBreakCheckConstraints` | `ResourceApiTest.addResourceRejectsZeroMemory`, `ResourceApiTest.addResourceRejectsCpuWithoutCores`, `ResourceApiTest.addResourceRejectsGpuWithCores` | The API tests check the service's validation. This checks that the database also refuses such rows if validation is bypassed |
| `runsAgainstRealPostgres`, `appliesEveryMigrationSuccessfully` | none | Checks the test environment itself |
