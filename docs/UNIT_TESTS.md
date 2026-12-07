# Unit Tests

This page maps each unit's input partitions to the unit tests that cover
them. Unit tests test one class on its own: the services use Mockito mocks
for the repositories and the dispatcher, and the other classes are plain
JUnit tests. For the endpoints, see [API_TESTS.md](API_TESTS.md).

| Unit | Test class |
|---|---|
| `ClientService` | `service/ClientServiceTest` |
| `ResourceService` | `service/ResourceServiceTest` |
| `JobService` | `service/JobServiceTest` |
| `JobQueueService` | `service/JobQueueServiceTest` |
| `JobDispatcher` | `service/JobDispatcherTest` |
| `JobDispatchScheduler` | `service/JobDispatchSchedulerTest` |
| `RequestParams` | `controller/RequestParamsTest` |
| `JobResponse`, `JobQueueResponse`, `ResourceListResponse` | `dto/ResponseListCopyTest` |
| `ApiKeyAuthInterceptor` | `auth/ApiKeyAuthInterceptorTest` |
| `ApiKeyHasher` | `auth/ApiKeyHasherTest` |
| `ApiExceptionHandler` | `exception/ApiExceptionHandlerTest` |

All paths are under `src/test/java/com/resourceallocator/`.

Type: `V` = valid, `I` = invalid, `B` = boundary.

Unless a section says otherwise, the test organization's limits are
4 CPUs and 2 GPUs.

## ClientService

### createClient

> **Validated before the service is called.** `CreateClientRequest` uses bean validation, which Spring runs in the controller, so these rules never reach the service and are tested by the API tests instead ([POST /clients](API_TESTS.md#post-clients)): `orgName` not blank and at most 255 characters; `maxCpus` and `maxGpus` required and 0 or more.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| request | new name | `V` | saved; returns a fresh API key, only its hash is stored | `createClientStoresOnlyTheKeyHash` |
| request | two clients created | `V` | each gets a different key | `createClientIssuesDifferentKeysEachTime` |
| `orgName` | has surrounding spaces | `V` | trimmed before the name check and save | `createClientTrimsName` |
| `orgName` | already taken (found by the check) | `I` | `ConflictException`, nothing saved | `createClientRejectsTakenName` |
| `orgName` | taken by a concurrent request (unique-key violation on save) | `I` | `ConflictException` with the database error as cause | `createClientTurnsUniqueViolationIntoConflict` |

### updateLimits

> **Validated before the service is called.** `UpdateClientLimitsRequest` uses bean validation, which Spring runs in the controller, so these rules never reach the service and are tested by the API tests instead ([PATCH /clients/me](API_TESTS.md#patch-clientsme)): `maxCpus` and `maxGpus` 0 or more.

Fixture: the locked organization row has limits 8 CPUs and 2 GPUs.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| request | one limit given | `V` | that limit changes, the other is kept | `updateLimitsChangesGivenLimitAndKeepsTheOther` |
| request | locked row differs from the caller's copy | `V` | omitted limit keeps the locked row's value | `updateLimitsReadsCurrentValuesFromTheLockedRow` |
| request | both limits given | `V` | locks, saves, then dispatches, in that order | `updateLimitsLocksThenSavesThenDispatches` |
| request | no limit given | `I` | `InvalidRequestException`; no lock, no dispatch | `updateLimitsRequiresAtLeastOneLimit` |
| `maxCpus` | new value | `V` | queued jobs are checked against the new CPU and the kept GPU limit | `updateLimitsChecksQueuedJobsAgainstTheNewLimits` |
| `maxCpus` | below a queued CPU job's units | `I` | `ConflictException`; limit unchanged, no dispatch | `updateLimitsRejectsCpuLimitBelowAQueuedJob` |
| `maxGpus` | exactly a queued job's units | `B/V` | accepted; only jobs with *more* units block it | `updateLimitsAcceptsLimitEqualToTheLargestQueuedJob` |
| `maxGpus` | below a queued GPU job's units | `I` | `ConflictException`; limit unchanged, no dispatch | `updateLimitsRejectsGpuLimitBelowAQueuedJob` |
| `maxCpus`, `maxGpus` | 0 | `B/V` | accepted | `updateLimitsAcceptsZeroLimits` |
| organization | organization not found | `I` | `NotFoundException`, no dispatch | `updateLimitsOfMissingOrganizationIsNotFound` |

## ResourceService

### addResource

> **Validated before the service is called.** `AddResourceRequest` uses bean validation, which Spring runs in the controller, so these rules never reach the service and are tested by the API tests instead ([POST /resources](API_TESTS.md#post-resources)): `resourceType`, `memoryGb` and `online` required; `memoryGb` and `cores` above 0.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| request | CPU with cores | `V` | saved, owned by the caller | `addResourceSavesCpuOwnedByOrganization` |
| request | GPU without cores, offline | `V` | saved | `addResourceSavesGpuWithoutCores` |
| `cores` | missing for a CPU | `I` | `InvalidRequestException`, nothing saved | `addResourceRejectsCpuWithoutCores` |
| `cores` | set for a GPU | `I` | `InvalidRequestException`, nothing saved | `addResourceRejectsGpuWithCores` |

### updateResource

> **Validated before the service is called.** `UpdateResourceRequest` uses bean validation, which Spring runs in the controller, so these rules never reach the service and are tested by the API tests instead ([PATCH /resources/{id}](API_TESTS.md#patch-resourcesid)): `online` required.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `online` | `false`, resource free | `V` | resource goes offline | `updateResourceChangesOnlineState` |
| `online` | `true` | `V` | no in-use check is made | `updateResourceDoesNotCheckDispatcherWhenSettingOnline` |
| `online` | `false`, resource held by a running job | `I` | `ConflictException`, stays online | `updateResourceRejectsResourceInUse` |
| `resourceId` | unknown or another organization's | `I` | `NotFoundException` | `updateResourceRejectsUnknownOrForeignResource` |

### listResources

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| no filter | free, held and offline resources | `V` | statuses AVAILABLE, IN_USE (with job id), OFFLINE | `listResourcesReportsStatusOfEachResource` |
| no filter | — | `V` | dispatcher runs before resources are read | `listResourcesRunsDispatcherFirst` |
| `id` | caller's resource | `V` | only that resource | `listResourcesFiltersById` |
| `id` | unknown or another organization's resource | `I` | `NotFoundException` | `listResourcesRejectsUnknownOrForeignId` |
| `resourceType` + `minMemoryGb` | GPU, 64 GB; resources at 40 and 80 GB | `V` | only the 80 GB GPU | `listResourcesFiltersByTypeAndMemory` |
| `minCores` | 8; CPUs with 4 and 16 cores, plus a GPU | `V` | only the 16-core CPU | `listResourcesCoreFilterKeepsOnlyLargeEnoughCpus` |
| `minCores` | 0 | `B/I` | `InvalidRequestException` | `listResourcesRejectsNegativeMemoryAndZeroCores` |
| `minCores` | -1 | `I` | `InvalidRequestException`, no dispatch | `listResourcesRejectsNonPositiveMinimums` |
| `minMemoryGb` | 0 | `B/I` | `InvalidRequestException`, no dispatch | `listResourcesRejectsNonPositiveMinimums` |
| `minMemoryGb` | -1 | `I` | `InvalidRequestException` | `listResourcesRejectsNegativeMemoryAndZeroCores` |
| `minMemoryGb`, `minCores` | 1 (smallest valid) | `B` | accepted; the core filter leaves out GPUs | `listResourcesAcceptsSmallestPositiveMinimums` |
| `minMemoryGb`, `minCores` | resource exactly at, and one below, each minimum | `B` | only the resource exactly at both is kept | `listResourcesKeepsResourceExactlyAtTheMinimums` |
| summary | a filter is given | `V` | summary still counts every resource | `listResourcesSummaryIgnoresFilters` |
| summary | a running job uses the whole GPU limit | `B` | GPU remaining 0; offline CPU not counted as free | `listResourcesSummarizesUsageAgainstLimits` |

### deleteResource

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `resourceId` | free resource | `V` | deleted, id returned | `deleteResourceDeletesFreeResource` |
| `resourceId` | any | `V` | locks before looking up and deleting | `deleteResourceLocksBeforeLookingUpTheResource` |
| `resourceId` | held by a running job | `I` | `ConflictException`, not deleted | `deleteResourceRejectsResourceInUse` |
| `resourceId` | unknown or another organization's | `I` | `NotFoundException`, not deleted | `deleteResourceRejectsUnknownOrForeignResource` |

## JobService

### addJob

> **Validated before the service is called.** `AddJobRequest` uses bean validation, which Spring runs in the controller, so these rules never reach the service and are tested by the API tests instead ([POST /jobs](API_TESTS.md#post-jobs)): `resourceType`, `unitsRequested`, `minMemoryGb` and `maxDurationHours` required; `unitsRequested`, `minMemoryGb`, `maxDurationHours` and `minCores` above 0.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| request | valid CPU job | `V` | saved as QUEUED, then dispatched | `addJobSavesQueuedJobAndDispatches` |
| `unitsRequested` | exactly the limit (2 GPUs) | `B` | accepted | `addJobAcceptsRequestAtExactlyTheLimit` |
| `unitsRequested` | CPU job exactly at the CPU limit (4) | `B` | accepted | `addJobAcceptsCpuRequestAtExactlyTheCpuLimit` |
| `unitsRequested` | one over the limit (3) | `B/I` | `InvalidRequestException`, nothing saved | `addJobRejectsMoreUnitsThanTheLimit` |
| `unitsRequested` | CPU job one over the CPU limit (5) | `B/I` | `InvalidRequestException`, nothing saved | `addJobRejectsCpuRequestOverTheCpuLimit` |
| `unitsRequested` | within the caller's copy but over the locked row's limit | `I` | `InvalidRequestException` | `addJobChecksTheLimitOnTheLockedRow` |
| organization | locked row not found | `I` | `NotFoundException`, nothing saved | `addJobOfMissingOrganizationIsNotFound` |
| `minCores` | missing for a CPU job | `I` | `InvalidRequestException` | `addJobRejectsCpuJobWithoutCores` |
| `minCores` | set for a GPU job | `I` | `InvalidRequestException` | `addJobRejectsGpuJobWithCores` |

### getJobStatus

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `jobId` | caller's job | `V` | dispatches, then returns the job with its resources | `getJobStatusDispatchesThenReturnsJob` |
| `jobId` | unknown or another organization's | `I` | `NotFoundException` | `getJobStatusOfUnknownJobIsNotFound` |

### deleteJob

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `jobId` | queued job | `V` | deleted, id returned | `deleteJobDeletesQueuedJob` |
| `jobId` | queued job | `V` | expired leases finished, no dispatch | `deleteJobFinishesExpiredLeasesWithoutDispatching` |
| `jobId` | done job | `V` | deleted | `deleteJobDeletesDoneJob` |
| `jobId` | running job | `I` | `ConflictException`, not deleted | `deleteJobRejectsRunningJob` |
| `jobId` | unknown or another organization's | `I` | `NotFoundException` | `deleteJobOfUnknownJobIsNotFound` |

## JobQueueService

### getJobQueue

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| no filter | running and queued jobs | `V` | queued jobs numbered 1, 2… in submission order; running jobs have no position | `assignsQueuePositionsToQueuedJobsInSubmissionOrder` |
| no filter | — | `V` | dispatcher runs before jobs are read | `runsDispatcherBeforeReadingJobs` |
| `resourceType` | CPU | `V` | only CPU jobs, positions from the full queue | `resourceTypeFilterKeepsPositionsFromTheFullQueue` |
| `status` | DONE | `V` | only done jobs; summary counts every job | `summaryCountsAllJobsRegardlessOfFilters` |
| `status` | QUEUED; RUNNING | `V` | only jobs with that status | `statusFilterKeepsOnlyQueuedOrOnlyRunningJobs` |
| `start`, `end` | window | `V` | started jobs outside it are dropped, queued jobs kept | `timeWindowFiltersStartedJobsButKeepsQueuedOnes` |
| `start`, `end` | equal | `B` | allowed; jobs running at that instant | `windowWithEqualStartAndEndIsAllowed` |
| `start`, `end` | lease ends exactly at `start`, or job starts exactly at `end` | `B` | included (edges are inclusive) | `windowIncludesJobsTouchingItsEdges` |
| `start`, `end` | end before start | `I` | `InvalidRequestException` | `rejectsWindowEndingBeforeItStarts` |
| `limit` | 2, with 3 jobs | `V` | first 2 jobs | `limitCapsNumberOfResults` |
| `limit` | more than the number of jobs | `V` | every job | `limitAboveNumberOfJobsReturnsEveryJob` |
| `limit` | 1 | `B` | only the first job | `limitOfOneReturnsOnlyTheFirstJob` |
| `limit` | 0 | `B/I` | `InvalidRequestException`; dispatcher not run | `rejectsNonPositiveLimit`, `invalidFilterDoesNotRunDispatcher` |
| `start` | only `start` given | `V` | end left open | `windowWithOnlyStartLeavesTheEndOpen` |
| `end` | only `end` given | `V` | start left open | `windowWithOnlyEndLeavesTheStartOpen` |
| queued job | enough free matching resources | `V` | not blocked | `schedulableJobIsNotBlocked` |
| queued job | one matching resource busy, another free | `V` | not blocked | `freeMatchingResourceLetsJobRunDespiteBusyOnes` |
| queued job | fewer online matching resources than units (memory too small) | `I` | blocked, `NO_MATCHING_RESOURCE` | `flagsJobWhenTooFewOnlineResourcesMatch` |
| queued job | CPU with too few cores | `I` | blocked, `NO_MATCHING_RESOURCE` | `cpuWithTooFewCoresDoesNotMatch` |
| queued job | would go over the usage limit | `I` | blocked, `EXCEEDS_USAGE_LIMIT` | `flagsJobThatWouldExceedUsageLimit` |
| queued job | matching resources all held by running jobs | `I` | blocked, `RESOURCES_IN_USE` | `flagsJobWhenMatchingResourcesAreHeldByRunningJobs` |
| queued job | over the limit and resources busy | `I` | `EXCEEDS_USAGE_LIMIT` is reported first | `usageLimitIsReportedBeforeBusyResources` |

## JobDispatcher

### dispatch

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| organization | unknown | `I` | nothing assigned | `doesNothingForUnknownOrganization` |
| queued job | enough free matching resources | `V` | RUNNING, start time and lease set, resources assigned | `startsQueuedJobOnFreeMatchingResources` |
| queued job | running jobs plus this one exactly reach the limit | `B` | RUNNING | `startsJobThatBringsUsageExactlyToTheLimit` |
| queued job | resources have too little memory | `I` | stays QUEUED | `leavesJobQueuedWhenResourcesAreTooSmall` |
| queued job | only resources of the other type | `I` | stays QUEUED | `ignoresResourcesOfTheWrongType` |
| queued job | matching resource held by a running job | `I` | stays QUEUED | `leavesJobQueuedWhenMatchingResourcesAreBusy` |
| queued job | running jobs plus this one go over the limit | `I` | stays QUEUED | `leavesJobQueuedWhenRunningJobsReachTheUsageLimit` |
| queued CPU job | one CPU with too few cores, one with enough | `V` | runs on the larger CPU only | `matchesCpuJobsOnCoreCount` |
| queued CPU job | GPU limit used up, CPU limit free | `V` | RUNNING; each type counts against its own limit | `runningGpuJobsDoNotCountAgainstTheCpuLimit` |
| queued CPU job | resource memory and cores exactly at the job's minimums | `B` | RUNNING | `startsJobOnResourceExactlyAtItsMinimums` |
| running job | lease ends exactly now | `B` | DONE; its capacity goes to a queued job | `finishesExpiredLeasesAndReusesTheirCapacity` |
| running job | lease ends 1 second from now | `B` | stays RUNNING | `keepsUnexpiredLeasesRunning` |
| several queued jobs | older and newer jobs want the same resource | `V` | oldest runs first; a later job of another type still starts | `olderJobsGetResourcesFirstAndLaterJobsMayStillStart` |

### lockAndCheckResourceInUse

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `resourceId` | held by a running job | `V` | `true` | `lockAndCheckResourceInUseLocksAndReportsHeldResource` |
| `resourceId` | not held | `V` | `false` | `lockAndCheckResourceInUseLocksAndReportsHeldResource` |
| `resourceId` | held by a job whose lease ended | `B` | job marked DONE, returns `false` | `lockAndCheckResourceInUseFinishesExpiredLeasesFirst` |

### lockAndFinishExpiredLeases

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| running job | lease has ended | `V` | organization locked, job DONE, nothing started | `lockAndFinishExpiredLeasesFinishesLeasesButStartsNothing` |
| running job | lease has not ended | `V` | stays RUNNING | `lockAndFinishExpiredLeasesKeepsUnexpiredLeasesRunning` |

## JobDispatchScheduler

### dispatchAll

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| organizations with unfinished jobs | two | `V` | dispatches each one | `dispatchesEveryOrganizationWithUnfinishedJobs` |
| organizations with unfinished jobs | none | `B` | dispatcher not called | `doesNothingWhenNoJobsAreActive` |

## RequestParams

### parseEnum

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| value | lowercase with surrounding spaces | `V` | matching constant | `parseEnumAcceptsAnyCaseAndSurroundingSpaces` |
| value | `null` | `V` | `null` | `parseEnumOfMissingValueIsNull` |
| value | unknown | `I` | `InvalidRequestException` naming the parameter, with the cause kept | `parseEnumRejectsUnknownValueAndKeepsTheCause` |

## Response DTOs

`dto/ResponseListCopyTest` checks that each response keeps its own
unmodifiable copy of the list it was built from.

| Unit | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `JobResponse.resourceIds` | source list changed after building; returned list changed | `V` / `I` | copy unchanged; change throws | `jobResponseCopiesResourceIds` |
| `JobQueueResponse.jobs` | same | `V` / `I` | same | `jobQueueResponseCopiesJobs` |
| `ResourceListResponse.resources` | same | `V` / `I` | same | `resourceListResponseCopiesResources` |

## ApiKeyAuthInterceptor

### preHandle

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `API_KEY_HEADER` | known API key | `V` | adds request header as authorized, returns true | `preHandleAuthenticatesValidKey` |
| `API_KEY_HEADER` | unknown API key | `I` | throws UnauthorizedException, never changes request attributes | `preHandleRejectsUnrecognizedKey` |
| `API_KEY_HEADER` | empty string API key | `I` | throws UnauthorizedException, never changes request attributes | `preHandleRejectsEmptyString` |
| `API_KEY_HEADER` | whitespace string API key | `I` | throws UnauthorizedException, never changes request attributes | `preHandleRejectsWhitespaceString` |
| `API_KEY_HEADER` | null API key | `I` | throws UnauthorizedException, never changes request attributes | `preHandleRejectsNullKey` |

## ApiKeyHasher

### hash
| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `apiKey` | string | `V` | consistent 64-char hash digest, different from raw value | `hashReturnsLowercaseHexadecimal`, `hashReturnsConsistentResult`, `hashDifferentFromRaw` |
| `apiKey` | two different strings | `V` | different hashes | `hashDifferentWithDifferentKeys` |
| `apiKey` | empty string | `V` | valid 64-char hash digest | `hashHandlesEmptyString` |
| `apiKey` | null | `I` | throws NullPointerException | `hashRejectsNullString` |


## ApiExceptionHandler

Each handler turns an exception into an RFC 9457 problem detail.

### handleUnauthorized, handleInvalidRequest, handleConflict, handleNotFound

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `UnauthorizedException` | with a message | `V` | status 401, detail is the message | `unauthorizedReturns401`, `unauthorizedReturnsMessage` |
| `UnauthorizedException` | `null` message | `B` | status 401, detail `null` | `unauthorizedNullMessageNotSet` |
| `InvalidRequestException` | with a message | `V` | status 400, detail is the message | `invalidReturns400`, `invalidReturnsMessage` |
| `InvalidRequestException` | `null` message | `B` | detail `null` | `invalidNullMessageNotSet` |
| `ConflictException` | with a message | `V` | status 409, detail is the message | `conflictReturns409`, `conflictReturnsMessage` |
| `ConflictException` | `null` message | `B` | detail `null` | `conflictNullMessageNotSet` |
| `NotFoundException` | with a message | `V` | status 404, detail is the message | `notFoundReturns404`, `notFoundReturnsMessage` |
| `NotFoundException` | `null` message | `B` | detail `null` | `notFoundNullMessageNotSet` |

### handleInvalidBody

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| field errors | one | `V` | status 400, fixed detail, `errors` lists `field: message` | `invalidBodyReturns400WithFixedDetail`, `invalidBodyListsOneFieldError` |
| field errors | several | `V` | `errors` lists each one, in order | `invalidBodyListsEveryFieldErrorInOrder` |
| field errors | none | `B` | status 400, `errors` is empty | `invalidBodyWithNoFieldErrorsListsNone` |

## Classes without their own unit tests

The models and most DTOs have no test class of their own, because none has
multiple non-trivial units:

- **Models** (`Job`, `Organization`, `Resource`) only store data, through
  constructors, getters and setters. `JobStatus` and `ResourceType` are plain
  enums. The service tests use all of them as real objects, not mocks.
- **Request DTOs and filters** are records with no logic. Spring enforces the
  request DTOs' bean validation, so the [API tests](API_TESTS.md) cover it.
  The services check the filter values, so the service tests above cover
  those.
- **Response DTOs** are records, some with a `from` or `of` method that copies
  fields from a model. The only one that branches is
  `ResourceStatusEntry.from`, which picks the resource's status.
  `listResourcesReportsStatusOfEachResource` covers all three outcomes. The
  list copying in three response DTOs is tested under
  [Response DTOs](#response-dtos).
